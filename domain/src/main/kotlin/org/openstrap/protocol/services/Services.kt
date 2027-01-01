package org.openstrap.protocol.services

import org.openstrap.protocol.ByteReader
import org.openstrap.protocol.bytesOf
import org.openstrap.protocol.u8

/** Channel endpoint ids (docs/protocol/01 §4). */
object Endpoints {
    const val SERVICES = 0x0000
    const val CONNECT = 0x0015
    const val USER_INFO = 0x0017
    const val MOTOR_VIBRATE = 0x0018
    const val FIND_DEVICE = 0x001A
    const val OPEN_APP = 0x001D
    const val REALTIME_ACTIVITY = 0x0016
    const val BATTERY = 0x0029
    const val DEVICE_INFO = 0x0043
    const val TIME = 0x0047
    const val HEART_RATE = 0x0048
    const val HISTORY = 0x004B
    const val FIRMWARE = 0x000C
    const val SETTINGS = 0x000A
    const val ALARMS = 0x000F
    const val READINESS = 0x0049
    const val PAI = 0x0022
    const val SLEEP = 0x0032
    const val AUTH = 0x0082
}

/**
 * ConnectModule 0x0015 (02 §11): `01` → `02 n u16` (payload MTU, also pushed when it changes); the strap's
 * `03` ping is answered with a `04` pong.
 */
object ConnectCodec {
    val MTU_QUERY: ByteArray = bytesOf(0x01)
    val PING: ByteArray = bytesOf(0x03)
    val PONG: ByteArray = bytesOf(0x04)
}

/** Supported endpoints and whether each requires encryption (§4). */
data class ServiceList(val endpoints: Map<Int, Boolean>) {
    fun has(endpoint: Int) = endpoint in endpoints
    fun requiresEncryption(endpoint: Int) = endpoints[endpoint] == true

    /**
     * Applies the strap's unsolicited `05 op endpoint u16 requireEncryption` push (02 §6.3): op 1 adds the
     * endpoint, 2 removes it. Returns null for anything else.
     */
    fun applyChange(push: ByteArray): ServiceList? {
        if (push.size < 4 || push.u8(0) != CHANGED) return null
        val endpoint = push.u8(2) or (push.u8(3) shl 8)
        return when (push.u8(1)) {
            1 -> ServiceList(endpoints + (endpoint to (push.size > 4 && push.u8(4) != 0)))
            2 -> ServiceList(endpoints - endpoint)
            else -> null
        }
    }

    companion object {
        val REQUEST: ByteArray = bytesOf(0x03)
        const val CHANGED = 0x05

        /** Parses the v2 reply `04 count(u16) {endpoint u16, requireEncryption bool}*`. */
        fun parse(reply: ByteArray): ServiceList {
            require(reply.isNotEmpty() && reply.u8(0) == 0x04) { "Not a v2 services reply" }
            val r = ByteReader(reply, 1)
            val count = r.u16()
            val map = LinkedHashMap<Int, Boolean>()
            repeat(count) { map[r.u16()] = r.bool() }
            require(r.remaining == 0) { "Trailing bytes in services list" }
            return ServiceList(map)
        }
    }
}

/** Channel version reply on 0016 (§2.1): `02 version [encryptEnable] [supportBT] [featureFlag u16]`. */
data class ChannelVersion(val version: Int, val encryptEnable: Boolean?) {
    companion object {
        val REQUEST: ByteArray = bytesOf(0x01)

        fun parse(reply: ByteArray): ChannelVersion? {
            if (reply.size < 2 || reply.u8(0) != 0x02) return null
            return ChannelVersion(reply.u8(1), if (reply.size >= 3) reply.u8(2) != 0 else null)
        }
    }
}

/** Real-time heart rate (§5.6): asks for it, keeps it coming and ends it. None of these changes a setting. */
object LiveHeartRate {
    // Endpoint 0x001D, [Endpoints.OPEN_APP].
    val OPEN: ByteArray = bytesOf(0x04, 0x01)
    val KEEP_ALIVE: ByteArray = bytesOf(0x04, 0x02)
    val CLOSE: ByteArray = bytesOf(0x04, 0x00)
    const val OPEN_REPLY = 0x05

    // Endpoint 0x0048, [Endpoints.HEART_RATE].
    val SUBSCRIBE: ByteArray = bytesOf(0x03, 0x01)
    val UNSUBSCRIBE: ByteArray = bytesOf(0x03, 0x00)
    const val SUBSCRIBE_REPLY = 0x04

    const val KEEP_ALIVE_MS = 10_000L

    /** Channel push on 0x0048: `05 hr(u16)`. */
    fun parsePush(payload: ByteArray): Int? =
        if (payload.size >= 3 && payload.u8(0) == 0x05) (payload.u8(1) or (payload.u8(2) shl 8)).takeIf { it in 1..250 } else null
}

/** BatteryInfo (§5.1). Only the fields the UI needs. */
data class BatteryInfo(val level: Int, val charging: Boolean?) {
    companion object {
        val GET: ByteArray = bytesOf(0x03)

        /** Module version query, sent once per connection before [GET] as Zepp does (`g54`, `yst.X0`). */
        val VERSION: ByteArray = bytesOf(0x01)
        const val VERSION_REPLY = 0x02

        /** Parses a raw BatteryInfo (legacy 0006 value, or channel payload after the `04`/`05` byte). */
        fun parse(info: ByteArray): BatteryInfo {
            val flags = info.u8(0)
            val level = info.u8(1)
            val charging = if (flags and 0x01 != 0 && info.size > 2) info.u8(2) in 1..2 else null
            return BatteryInfo(level, charging)
        }

        /** Channel reply or push: `04`/`05` + BatteryInfo. */
        fun parseChannel(payload: ByteArray): BatteryInfo? =
            if (payload.size >= 3 && (payload.u8(0) == 0x04 || payload.u8(0) == 0x05)) parse(payload.copyOfRange(1, payload.size)) else null
    }
}
