package com.example.pong.bt

import org.json.JSONObject

/**
 * Sealed class representing all Bluetooth packets exchanged between HOST and CLIENT.
 * Serialized as newline-delimited JSON over RFCOMM stream.
 */
sealed class BtPacket {

    abstract val type: String

    data class Hello(val version: Int = PROTOCOL_VERSION) : BtPacket() {
        override val type = TYPE_HELLO
    }

    data class State(
        val paddleHostX: Float,
        val paddleClientX: Float,
        val ballX: Float,
        val ballY: Float,
        val scoreHost: Int,
        val scoreClient: Int,
        val ts: Long = System.currentTimeMillis()
    ) : BtPacket() {
        override val type = TYPE_STATE
    }

    data class Input(
        val paddleX: Float,
        val ts: Long = System.currentTimeMillis()
    ) : BtPacket() {
        override val type = TYPE_INPUT
    }

    data class Event(val name: String) : BtPacket() {
        override val type = TYPE_EVENT

        companion object {
            const val POINT = "POINT"
            const val PAUSE = "PAUSE"
            const val RESUME = "RESUME"
            const val GAME_OVER = "GAME_OVER"
        }
    }

    object Disconnect : BtPacket() {
        override val type = TYPE_DISCONNECT
    }

    fun toJson(): String {
        val obj = JSONObject()
        obj.put("type", type)
        when (this) {
            is Hello -> obj.put("version", version)
            is State -> {
                obj.put("paddleHostX", paddleHostX.toDouble())
                obj.put("paddleClientX", paddleClientX.toDouble())
                obj.put("ballX", ballX.toDouble())
                obj.put("ballY", ballY.toDouble())
                obj.put("scoreHost", scoreHost)
                obj.put("scoreClient", scoreClient)
                obj.put("ts", ts)
            }
            is Input -> {
                obj.put("paddleX", paddleX.toDouble())
                obj.put("ts", ts)
            }
            is Event -> obj.put("name", name)
            is Disconnect -> { /* no extra fields */ }
        }
        return obj.toString()
    }

    companion object {
        const val PROTOCOL_VERSION = 1
        private const val TYPE_HELLO = "HELLO"
        private const val TYPE_STATE = "STATE"
        private const val TYPE_INPUT = "INPUT"
        private const val TYPE_EVENT = "EVENT"
        private const val TYPE_DISCONNECT = "DISCONNECT"

        fun fromJson(json: String): BtPacket? {
            return try {
                val obj = JSONObject(json)
                when (obj.getString("type")) {
                    TYPE_HELLO -> Hello(version = obj.optInt("version", PROTOCOL_VERSION))
                    TYPE_STATE -> State(
                        paddleHostX = obj.getDouble("paddleHostX").toFloat(),
                        paddleClientX = obj.getDouble("paddleClientX").toFloat(),
                        ballX = obj.getDouble("ballX").toFloat(),
                        ballY = obj.getDouble("ballY").toFloat(),
                        scoreHost = obj.getInt("scoreHost"),
                        scoreClient = obj.getInt("scoreClient"),
                        ts = obj.getLong("ts")
                    )
                    TYPE_INPUT -> Input(
                        paddleX = obj.getDouble("paddleX").toFloat(),
                        ts = obj.getLong("ts")
                    )
                    TYPE_EVENT -> Event(name = obj.getString("name"))
                    TYPE_DISCONNECT -> Disconnect
                    else -> null
                }
            } catch (e: Exception) {
                null
            }
        }
    }
}
