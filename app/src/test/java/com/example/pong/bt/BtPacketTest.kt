package com.example.pong.bt

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BtPacketTest {

    // -------------------------------------------------------------------------
    // Hello
    // -------------------------------------------------------------------------

    @Test
    fun `Hello serializes with type and version`() {
        val json = BtPacket.Hello(version = 1).toJson()
        assertTrue(json.contains("\"type\":\"HELLO\""))
        assertTrue(json.contains("\"version\":1"))
    }

    @Test
    fun `Hello deserializes correctly`() {
        val json = """{"type":"HELLO","version":1}"""
        val packet = BtPacket.fromJson(json)
        assertTrue(packet is BtPacket.Hello)
        assertEquals(1, (packet as BtPacket.Hello).version)
    }

    @Test
    fun `Hello round-trip preserves version`() {
        val original = BtPacket.Hello(version = 1)
        val parsed = BtPacket.fromJson(original.toJson())
        assertTrue(parsed is BtPacket.Hello)
        assertEquals(original.version, (parsed as BtPacket.Hello).version)
    }

    @Test
    fun `Hello uses default protocol version`() {
        val hello = BtPacket.Hello()
        assertEquals(BtPacket.PROTOCOL_VERSION, hello.version)
    }

    // -------------------------------------------------------------------------
    // State
    // -------------------------------------------------------------------------

    @Test
    fun `State serializes all required fields`() {
        val packet = BtPacket.State(
            paddleHostX = 0.45f,
            paddleClientX = 0.62f,
            ballX = 0.52f,
            ballY = 0.31f,
            scoreHost = 3,
            scoreClient = 2,
            ts = 1712345678901L
        )
        val json = packet.toJson()
        assertTrue(json.contains("\"type\":\"STATE\""))
        assertTrue(json.contains("\"scoreHost\":3"))
        assertTrue(json.contains("\"scoreClient\":2"))
        assertTrue(json.contains("\"ts\":1712345678901"))
    }

    @Test
    fun `State round-trip preserves all values`() {
        val original = BtPacket.State(
            paddleHostX = 0.45f,
            paddleClientX = 0.62f,
            ballX = 0.52f,
            ballY = 0.31f,
            scoreHost = 3,
            scoreClient = 2,
            ts = 1712345678901L
        )
        val parsed = BtPacket.fromJson(original.toJson()) as BtPacket.State
        assertEquals(original.scoreHost, parsed.scoreHost)
        assertEquals(original.scoreClient, parsed.scoreClient)
        assertEquals(original.ts, parsed.ts)
        assertEquals(original.paddleHostX, parsed.paddleHostX, 0.001f)
        assertEquals(original.paddleClientX, parsed.paddleClientX, 0.001f)
        assertEquals(original.ballX, parsed.ballX, 0.001f)
        assertEquals(original.ballY, parsed.ballY, 0.001f)
    }

    @Test
    fun `State deserializes example from design doc`() {
        val json = """{"type":"STATE","paddleHostX":0.45,"paddleClientX":0.62,"ballX":0.52,"ballY":0.31,"scoreHost":3,"scoreClient":2,"ts":1712345678901}"""
        val packet = BtPacket.fromJson(json)
        assertNotNull(packet)
        assertTrue(packet is BtPacket.State)
        val state = packet as BtPacket.State
        assertEquals(3, state.scoreHost)
        assertEquals(2, state.scoreClient)
        assertEquals(0.45f, state.paddleHostX, 0.001f)
    }

    // -------------------------------------------------------------------------
    // Input
    // -------------------------------------------------------------------------

    @Test
    fun `Input round-trip preserves paddleX`() {
        val original = BtPacket.Input(paddleX = 0.73f, ts = 1000L)
        val parsed = BtPacket.fromJson(original.toJson()) as BtPacket.Input
        assertEquals(original.paddleX, parsed.paddleX, 0.001f)
        assertEquals(original.ts, parsed.ts)
    }

    @Test
    fun `Input serializes type correctly`() {
        val json = BtPacket.Input(paddleX = 0.5f).toJson()
        assertTrue(json.contains("\"type\":\"INPUT\""))
        assertTrue(json.contains("\"paddleX\""))
    }

    // -------------------------------------------------------------------------
    // Event
    // -------------------------------------------------------------------------

    @Test
    fun `Event round-trip for PAUSE`() {
        val original = BtPacket.Event(BtPacket.Event.PAUSE)
        val parsed = BtPacket.fromJson(original.toJson()) as BtPacket.Event
        assertEquals(BtPacket.Event.PAUSE, parsed.name)
    }

    @Test
    fun `Event round-trip for GAME_OVER`() {
        val original = BtPacket.Event(BtPacket.Event.GAME_OVER)
        val parsed = BtPacket.fromJson(original.toJson()) as BtPacket.Event
        assertEquals(BtPacket.Event.GAME_OVER, parsed.name)
    }

    @Test
    fun `Event round-trip for RESUME`() {
        val original = BtPacket.Event(BtPacket.Event.RESUME)
        val parsed = BtPacket.fromJson(original.toJson()) as BtPacket.Event
        assertEquals(BtPacket.Event.RESUME, parsed.name)
    }

    // -------------------------------------------------------------------------
    // Disconnect
    // -------------------------------------------------------------------------

    @Test
    fun `Disconnect round-trip`() {
        val json = BtPacket.Disconnect.toJson()
        assertTrue(json.contains("\"type\":\"DISCONNECT\""))
        val parsed = BtPacket.fromJson(json)
        assertTrue(parsed is BtPacket.Disconnect)
    }

    // -------------------------------------------------------------------------
    // Error handling
    // -------------------------------------------------------------------------

    @Test
    fun `fromJson returns null for malformed JSON`() {
        val result = BtPacket.fromJson("not valid json {{{")
        assertNull(result)
    }

    @Test
    fun `fromJson returns null for unknown type`() {
        val result = BtPacket.fromJson("""{"type":"UNKNOWN"}""")
        assertNull(result)
    }

    @Test
    fun `fromJson returns null for empty string`() {
        val result = BtPacket.fromJson("")
        assertNull(result)
    }

    @Test
    fun `fromJson returns null for missing required field in State`() {
        // ballX is missing
        val json = """{"type":"STATE","paddleHostX":0.45,"paddleClientX":0.62,"ballY":0.31,"scoreHost":3,"scoreClient":2,"ts":123}"""
        val result = BtPacket.fromJson(json)
        assertNull(result)
    }
}
