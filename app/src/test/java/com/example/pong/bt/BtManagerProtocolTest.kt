package com.example.pong.bt

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.mock
import java.io.PipedInputStream
import java.io.PipedOutputStream

/**
 * Integration tests for the BtManager RFCOMM protocol layer.
 *
 * Uses PipedInputStream/PipedOutputStream to simulate two devices connected
 * over Bluetooth — no real hardware required. BluetoothAdapter is mocked
 * because BtManager needs it in the constructor, but none of its methods are
 * called (startHosting/connectToHost are bypassed by connectForTest).
 *
 * Key pattern in each test: async { subscribe } → delay(50) → send → await.
 * SharedFlow has no replay so we must subscribe BEFORE emitting the packet.
 *
 * Coverage:
 *  1. HELLO handshake — both sides reach CONNECTED
 *  2. Host sends STATE — client receives via incomingPackets
 *  3. Client sends INPUT — host receives via incomingPackets
 *  4. EVENT(GAME_OVER) round-trip
 *  5. EVENT(PAUSE) round-trip
 *  6. EVENT(RESUME) round-trip
 *  7. DISCONNECT packet received by the other side
 *  8. Malformed JSON line is silently ignored (connection stays up)
 *  9. close() transitions to IDLE, not ERROR
 * 10. Timeout watchdog emits ERROR after inactivity
 * 11. Multiple STATE packets in sequence — all received in order
 * 12. Full duplex — A sends STATE while B sends INPUT simultaneously
 */
class BtManagerProtocolTest {

    private lateinit var managerA: BtManager
    private lateinit var managerB: BtManager

    // A writes to aToBOut → aToBIn is read by B
    // B writes to bToAOut → bToAIn is read by A
    private lateinit var aToBOut: PipedOutputStream
    private lateinit var aToBIn: PipedInputStream
    private lateinit var bToAOut: PipedOutputStream
    private lateinit var bToAIn: PipedInputStream

    @Before
    fun setUp() {
        val adapter = mock<android.bluetooth.BluetoothAdapter>()
        managerA = BtManager(adapter)
        managerB = BtManager(adapter)

        aToBOut = PipedOutputStream()
        aToBIn = PipedInputStream(aToBOut, /* bufferSize= */ 65536)
        bToAOut = PipedOutputStream()
        bToAIn = PipedInputStream(bToAOut, /* bufferSize= */ 65536)
    }

    @After
    fun tearDown() {
        managerA.close()
        managerB.close()
        runCatching { aToBOut.close() }
        runCatching { aToBIn.close() }
        runCatching { bToAOut.close() }
        runCatching { bToAIn.close() }
    }

    /** Wire A↔B and wait for both to reach CONNECTED. */
    private fun connectBothAndWait(timeoutMs: Long = 3_000L) = runBlocking {
        managerA.connectForTest(rawIn = bToAIn, rawOut = aToBOut)
        managerB.connectForTest(rawIn = aToBIn, rawOut = bToAOut)
        withTimeout(timeoutMs) { managerA.connectionState.first { it == BtConnectionState.CONNECTED } }
        withTimeout(timeoutMs) { managerB.connectionState.first { it == BtConnectionState.CONNECTED } }
    }

    // -------------------------------------------------------------------------
    // Test 1: HELLO handshake
    // -------------------------------------------------------------------------

    @Test
    fun `handshake both sides reach CONNECTED state`() {
        connectBothAndWait()
        assertEquals(BtConnectionState.CONNECTED, managerA.connectionState.value)
        assertEquals(BtConnectionState.CONNECTED, managerB.connectionState.value)
    }

    // -------------------------------------------------------------------------
    // Test 2: STATE packet — A sends, B receives
    // -------------------------------------------------------------------------

    @Test
    fun `A sends STATE packet B receives it`() = runBlocking {
        connectBothAndWait()

        // Subscribe before sending — SharedFlow has no replay
        val deferred = async { managerB.incomingPackets.first { it is BtPacket.State } }
        delay(50)

        val sentState = BtPacket.State(
            paddleHostX = 0.45f, paddleClientX = 0.62f,
            ballX = 0.52f, ballY = 0.31f,
            scoreHost = 3, scoreClient = 2,
            ts = 1712345678901L
        )
        managerA.send(sentState)

        val received = withTimeout(2_000L) { deferred.await() } as BtPacket.State
        assertEquals(sentState.paddleHostX, received.paddleHostX, 0.001f)
        assertEquals(sentState.paddleClientX, received.paddleClientX, 0.001f)
        assertEquals(sentState.ballX, received.ballX, 0.001f)
        assertEquals(sentState.ballY, received.ballY, 0.001f)
        assertEquals(sentState.scoreHost, received.scoreHost)
        assertEquals(sentState.scoreClient, received.scoreClient)
        assertEquals(sentState.ts, received.ts)
    }

    // -------------------------------------------------------------------------
    // Test 3: INPUT packet — B sends, A receives
    // -------------------------------------------------------------------------

    @Test
    fun `B sends INPUT packet A receives it`() = runBlocking {
        connectBothAndWait()

        val deferred = async { managerA.incomingPackets.first { it is BtPacket.Input } }
        delay(50)

        managerB.send(BtPacket.Input(paddleX = 0.73f, ts = 999L))

        val received = withTimeout(2_000L) { deferred.await() } as BtPacket.Input
        assertEquals(0.73f, received.paddleX, 0.001f)
        assertEquals(999L, received.ts)
    }

    // -------------------------------------------------------------------------
    // Test 4: EVENT(GAME_OVER)
    // -------------------------------------------------------------------------

    @Test
    fun `EVENT GAME_OVER sent by A received by B`() = runBlocking {
        connectBothAndWait()

        val deferred = async {
            managerB.incomingPackets.first { it is BtPacket.Event && (it as BtPacket.Event).name == BtPacket.Event.GAME_OVER }
        }
        delay(50)

        managerA.send(BtPacket.Event(BtPacket.Event.GAME_OVER))

        val received = withTimeout(2_000L) { deferred.await() } as BtPacket.Event
        assertEquals(BtPacket.Event.GAME_OVER, received.name)
    }

    // -------------------------------------------------------------------------
    // Test 5: EVENT(PAUSE)
    // -------------------------------------------------------------------------

    @Test
    fun `EVENT PAUSE sent by A received by B`() = runBlocking {
        connectBothAndWait()

        val deferred = async {
            managerB.incomingPackets.first { it is BtPacket.Event && (it as BtPacket.Event).name == BtPacket.Event.PAUSE }
        }
        delay(50)

        managerA.send(BtPacket.Event(BtPacket.Event.PAUSE))

        val received = withTimeout(2_000L) { deferred.await() } as BtPacket.Event
        assertEquals(BtPacket.Event.PAUSE, received.name)
    }

    // -------------------------------------------------------------------------
    // Test 6: EVENT(RESUME)
    // -------------------------------------------------------------------------

    @Test
    fun `EVENT RESUME sent by A received by B`() = runBlocking {
        connectBothAndWait()

        val deferred = async {
            managerB.incomingPackets.first { it is BtPacket.Event && (it as BtPacket.Event).name == BtPacket.Event.RESUME }
        }
        delay(50)

        managerA.send(BtPacket.Event(BtPacket.Event.RESUME))

        val received = withTimeout(2_000L) { deferred.await() } as BtPacket.Event
        assertEquals(BtPacket.Event.RESUME, received.name)
    }

    // -------------------------------------------------------------------------
    // Test 7: DISCONNECT
    // -------------------------------------------------------------------------

    @Test
    fun `DISCONNECT sent by A received by B`() = runBlocking {
        connectBothAndWait()

        val deferred = async { managerB.incomingPackets.first { it is BtPacket.Disconnect } }
        delay(50)

        managerA.send(BtPacket.Disconnect)

        val received = withTimeout(2_000L) { deferred.await() }
        assertNotNull(received)
        assertTrue(received is BtPacket.Disconnect)
    }

    // -------------------------------------------------------------------------
    // Test 8: Malformed JSON — connection stays up
    // -------------------------------------------------------------------------

    @Test
    fun `malformed JSON line ignored connection stays CONNECTED`() = runBlocking {
        connectBothAndWait()

        // Subscribe for a valid packet that arrives AFTER the garbage line
        val deferred = async { managerB.incomingPackets.first { it is BtPacket.Input } }
        delay(50)

        // Inject garbage directly into A's outgoing pipe
        aToBOut.write("not valid json {{{\n".toByteArray())
        aToBOut.flush()
        delay(100) // let B process the garbage

        // Both should still be CONNECTED
        assertEquals(BtConnectionState.CONNECTED, managerA.connectionState.value)
        assertEquals(BtConnectionState.CONNECTED, managerB.connectionState.value)

        // A valid packet should still arrive after the bad one
        managerA.send(BtPacket.Input(paddleX = 0.5f, ts = 1L))
        val received = withTimeout(2_000L) { deferred.await() }
        assertNotNull(received)
    }

    // -------------------------------------------------------------------------
    // Test 9: close() → IDLE not ERROR
    // -------------------------------------------------------------------------

    @Test
    fun `close transitions to IDLE not ERROR`() = runBlocking {
        connectBothAndWait()
        managerA.close()
        assertEquals(BtConnectionState.IDLE, managerA.connectionState.value)
    }

    // -------------------------------------------------------------------------
    // Test 10: Timeout watchdog → ERROR
    // -------------------------------------------------------------------------

    @Test
    fun `watchdog emits ERROR after timeout with no incoming packets`() = runBlocking {
        managerA.timeoutMs = 500L
        managerB.timeoutMs = 500L

        connectBothAndWait()

        // Closing B's output pipe causes A's reader to get EOF;
        // watchdog fires once lastReceivedMs crosses the threshold
        bToAOut.close()

        withTimeout(3_000L) {
            managerA.connectionState.first { it == BtConnectionState.ERROR }
        }

        assertEquals(BtConnectionState.ERROR, managerA.connectionState.value)
    }

    // -------------------------------------------------------------------------
    // Test 11: Multiple STATE packets in sequence
    // -------------------------------------------------------------------------

    @Test
    fun `multiple STATE packets sent by A all received by B in order`() = runBlocking {
        connectBothAndWait()

        val count = 5
        val received = mutableListOf<BtPacket.State>()

        val collectJob = CoroutineScope(Dispatchers.Default).launch {
            managerB.incomingPackets.collect { packet ->
                if (packet is BtPacket.State) received.add(packet)
            }
        }
        delay(50)

        repeat(count) { i ->
            managerA.send(
                BtPacket.State(
                    paddleHostX = 0.1f * i, paddleClientX = 0.2f,
                    ballX = 0.5f, ballY = 0.5f,
                    scoreHost = i, scoreClient = 0, ts = i.toLong()
                )
            )
        }

        withTimeout(3_000L) {
            while (received.size < count) delay(50)
        }
        collectJob.cancel()

        assertEquals(count, received.size)
        for (i in 0 until count) {
            assertEquals("packet $i scoreHost mismatch", i, received[i].scoreHost)
        }
    }

    // -------------------------------------------------------------------------
    // Test 12: Full duplex
    // -------------------------------------------------------------------------

    @Test
    fun `full duplex A sends STATE B sends INPUT simultaneously`() = runBlocking {
        connectBothAndWait()

        val stateAtB = async { managerB.incomingPackets.first { it is BtPacket.State } }
        val inputAtA = async { managerA.incomingPackets.first { it is BtPacket.Input } }
        delay(50)

        managerA.send(BtPacket.State(0.4f, 0.6f, 0.5f, 0.5f, 1, 0, 100L))
        managerB.send(BtPacket.Input(paddleX = 0.33f, ts = 200L))

        val s = withTimeout(2_000L) { stateAtB.await() } as BtPacket.State
        val inp = withTimeout(2_000L) { inputAtA.await() } as BtPacket.Input

        assertEquals(1, s.scoreHost)
        assertEquals(0.33f, inp.paddleX, 0.001f)
    }
}
