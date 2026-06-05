package com.example.pong.bt

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.io.PrintWriter
import java.util.UUID

/**
 * Manages Bluetooth Classic RFCOMM connection (host + client side).
 *
 * Responsibilities:
 * - startHosting(): opens BluetoothServerSocket, blocks until client connects
 * - connectToHost(): opens BluetoothSocket and connects to given device
 * - HELLO handshake after raw socket connection
 * - Newline-delimited JSON packet I/O via coroutines
 * - Timeout watchdog (5 s without packets → ERROR state)
 * - send(): enqueues packet to writer channel
 * - close(): tears down cleanly
 *
 * All BT I/O runs on an internal ioScope (Dispatchers.IO).
 * Callers observe [connectionState] and [incomingPackets] from any thread/scope.
 */
@SuppressLint("MissingPermission")
class BtManager(private val adapter: BluetoothAdapter) {

    companion object {
        val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
        private const val TIMEOUT_MS = 5_000L
        private const val SERVICE_NAME = "PongGame"
    }

    /** Overridable for tests — lower value speeds up watchdog timeout tests. */
    internal var timeoutMs: Long = TIMEOUT_MS

    private val _connectionState = MutableStateFlow(BtConnectionState.IDLE)
    val connectionState: StateFlow<BtConnectionState> = _connectionState.asStateFlow()

    /**
     * Incoming packets from the remote side. SharedFlow with buffer so late subscribers
     * don't miss bursts of packets during the brief window before GameRepository starts.
     */
    private val _incomingPackets = MutableSharedFlow<BtPacket>(extraBufferCapacity = 64)
    val incomingPackets: SharedFlow<BtPacket> = _incomingPackets.asSharedFlow()

    /** Outgoing packet queue, written by callers via [send], drained by writer coroutine. */
    private val sendChannel = Channel<BtPacket>(capacity = Channel.BUFFERED)

    private var serverSocket: BluetoothServerSocket? = null
    private var socket: BluetoothSocket? = null
    private var ioScope: CoroutineScope? = null

    /** Name of the remote device (available after CONNECTED). */
    var connectedDeviceName: String = ""
        private set

    // -------------------------------------------------------------------------
    // Public API
    // -------------------------------------------------------------------------

    /**
     * Start listening as HOST. Blocks internally (on IO) until a client connects,
     * performs HELLO handshake, then transitions to CONNECTED.
     */
    fun startHosting() {
        if (_connectionState.value == BtConnectionState.CONNECTING ||
            _connectionState.value == BtConnectionState.CONNECTED) return
        while (sendChannel.tryReceive().isSuccess) {}
        _connectionState.value = BtConnectionState.CONNECTING
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        ioScope = scope
        scope.launch {
            try {
                serverSocket = adapter.listenUsingRfcommWithServiceRecord(SERVICE_NAME, SPP_UUID)
                val btSocket = serverSocket!!.accept() // blocking
                serverSocket?.close()
                serverSocket = null
                connectedDeviceName = btSocket.remoteDevice?.name ?: btSocket.remoteDevice?.address ?: "Unknown"
                socket = btSocket
                runIo(btSocket)
            } catch (e: Exception) {
                if (_connectionState.value == BtConnectionState.CONNECTING) {
                    _connectionState.value = BtConnectionState.ERROR
                }
            }
        }
    }

    /**
     * Connect as CLIENT to the given device. Performs HELLO handshake on success.
     */
    fun connectToHost(device: BluetoothDevice) {
        if (_connectionState.value == BtConnectionState.CONNECTING ||
            _connectionState.value == BtConnectionState.CONNECTED) return
        while (sendChannel.tryReceive().isSuccess) {}
        _connectionState.value = BtConnectionState.CONNECTING
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        ioScope = scope
        scope.launch {
            try {
                val btSocket = device.createRfcommSocketToServiceRecord(SPP_UUID)
                // Cancel ongoing discovery to speed up connect
                if (adapter.isDiscovering) adapter.cancelDiscovery()
                btSocket.connect() // blocking
                connectedDeviceName = device.name ?: device.address ?: "Unknown"
                socket = btSocket
                runIo(btSocket)
            } catch (e: Exception) {
                _connectionState.value = BtConnectionState.ERROR
            }
        }
    }

    /** Enqueue a packet to be sent. Non-blocking (drops if buffer full). */
    fun send(packet: BtPacket) {
        sendChannel.trySend(packet)
    }

    /** Stop hosting (before a client has connected). Safe to call from any thread. */
    fun stopHosting() {
        // Set IDLE first so the catch block in startHosting won't emit ERROR
        _connectionState.value = BtConnectionState.IDLE
        try { serverSocket?.close() } catch (_: Exception) {}
        serverSocket = null
        ioScope?.cancel()
        ioScope = null
    }

    /** Close connection and clean up. Idempotent. */
    fun close() {
        // Set IDLE first so the reader coroutine's finally block won't re-emit ERROR
        _connectionState.value = BtConnectionState.IDLE
        try { socket?.close() } catch (_: Exception) {}
        try { serverSocket?.close() } catch (_: Exception) {}
        socket = null
        serverSocket = null
        ioScope?.cancel()
        ioScope = null
    }

    // -------------------------------------------------------------------------
    // Internal I/O
    // -------------------------------------------------------------------------

    /** Thin wrapper — delegates to the stream-based overload. */
    private suspend fun runIo(btSocket: BluetoothSocket) {
        runIo(btSocket.inputStream, btSocket.outputStream) {
            try { btSocket.close() } catch (_: Exception) {}
        }
    }

    /**
     * HELLO handshake + reader/writer loops.
     * Extracted with [internal] visibility so unit tests can inject [PipedInputStream]/
     * [PipedOutputStream] pairs without touching real Bluetooth hardware.
     *
     * @param rawIn   incoming byte stream from the remote peer
     * @param rawOut  outgoing byte stream to the remote peer
     * @param closeCallback  called once when the connection should be torn down
     */
    internal suspend fun runIo(
        rawIn: InputStream,
        rawOut: OutputStream,
        closeCallback: () -> Unit = {}
    ) {
        val reader = BufferedReader(InputStreamReader(rawIn))
        val writer = PrintWriter(rawOut, /* autoFlush= */ true)

        try {
            // --- HELLO handshake ---
            writer.println(BtPacket.Hello().toJson())

            val helloLine = withTimeoutOrNull(timeoutMs) {
                withContext(Dispatchers.IO) { reader.readLine() }
            }

            if (helloLine == null) {
                _connectionState.value = BtConnectionState.ERROR
                return
            }

            val hello = BtPacket.fromJson(helloLine)
            if (hello !is BtPacket.Hello) {
                _connectionState.value = BtConnectionState.ERROR
                return
            }

            _connectionState.value = BtConnectionState.CONNECTED

            // --- Start writer coroutine ---
            var lastReceivedMs = System.currentTimeMillis()

            val writerJob: Job = ioScope!!.launch {
                for (packet in sendChannel) {
                    try {
                        writer.println(packet.toJson())
                    } catch (_: Exception) {
                        break
                    }
                }
            }

            // --- Timeout watchdog ---
            val watchdogJob: Job = ioScope!!.launch {
                while (isActive) {
                    delay(1_000L)
                    if (System.currentTimeMillis() - lastReceivedMs > timeoutMs) {
                        _connectionState.value = BtConnectionState.ERROR
                        closeCallback()
                        break
                    }
                }
            }

            // --- Reader loop ---
            try {
                while (true) {
                    val line = withContext(Dispatchers.IO) { reader.readLine() } ?: break
                    lastReceivedMs = System.currentTimeMillis()
                    val packet = BtPacket.fromJson(line) ?: continue
                    _incomingPackets.emit(packet)
                }
            } finally {
                watchdogJob.cancel()
                writerJob.cancel()
            }

        } catch (_: Exception) {
            // Connection lost or interrupted
        } finally {
            if (_connectionState.value == BtConnectionState.CONNECTED) {
                _connectionState.value = BtConnectionState.ERROR
            }
            closeCallback()
        }
    }

    /**
     * For testing only — bypasses Bluetooth hardware by wiring up raw streams.
     * Sets state to CONNECTING and launches [runIo] on an internal IO scope.
     */
    internal fun connectForTest(rawIn: InputStream, rawOut: OutputStream) {
        if (_connectionState.value != BtConnectionState.IDLE) return
        _connectionState.value = BtConnectionState.CONNECTING
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        ioScope = scope
        scope.launch { runIo(rawIn, rawOut) }
    }
}
