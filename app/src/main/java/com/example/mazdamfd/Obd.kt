package com.example.mazdamfd

/**
 * One row on the MFD. [pid] is the standard OBD-II mode 01 PID (hex string, e.g. "05").
 * [decode] turns the raw data bytes into a display value. A null value is shown as "---".
 */
data class GaugeDef(
    val label: String,
    val icon: GaugeIcon,
    val pid: String,
    val unit: String,
    val min: Float,
    val max: Float,
    val decimals: Int,
    val decode: (IntArray) -> Float?,
)

enum class GaugeIcon { TURBO, RPM, LOAD, OIL_TEMP, WATER_TEMP, THROTTLE, INTAKE_TEMP }

/**
 * What a stock Mazda 6 GG (non-turbo) actually exposes on the generic OBD-II port.
 * Boost is derived from MAP (PID 0B) minus barometric pressure (PID 33); on a naturally
 * aspirated engine it will read 0 or negative (vacuum), which is shown as a bar from zero.
 * Oil temp (PID 5C) is optional in the standard and many Mazda ECUs of this era do not
 * answer it, in which case the row shows "---" exactly like the R34 does without a sensor.
 */
object Gauges {
    val all = listOf(
        GaugeDef("BOOST", GaugeIcon.TURBO, "0B", "x100kPa", -1.0f, 2.0f, 2) { b ->
            // value is MAP in kPa; baro is subtracted later in the client
            b.getOrNull(0)?.toFloat()
        },
        GaugeDef("RPM", GaugeIcon.RPM, "0C", "rpm", 0f, 7000f, 0) { b ->
            if (b.size >= 2) (b[0] * 256 + b[1]) / 4f else null
        },
        GaugeDef("LOAD", GaugeIcon.LOAD, "04", "%", 0f, 100f, 1) { b ->
            b.getOrNull(0)?.let { it * 100f / 255f }
        },
        GaugeDef("OIL-TEMP", GaugeIcon.OIL_TEMP, "5C", "°C", 40f, 160f, 0) { b ->
            b.getOrNull(0)?.let { it - 40f }
        },
        GaugeDef("W-TEMP", GaugeIcon.WATER_TEMP, "05", "°C", 40f, 150f, 0) { b ->
            b.getOrNull(0)?.let { it - 40f }
        },
        GaugeDef("THROTTLE", GaugeIcon.THROTTLE, "11", "%", 0f, 100f, 1) { b ->
            b.getOrNull(0)?.let { it * 100f / 255f }
        },
        GaugeDef("INT-TEMP", GaugeIcon.INTAKE_TEMP, "0F", "°C", -20f, 80f, 0) { b ->
            b.getOrNull(0)?.let { it - 40f }
        },
    )
}

/** ELM327 client. Works over any [ObdTransport] (classic Bluetooth or Bluetooth LE). */
class ObdClient(private val transport: ObdTransport) {
    private var baroKpa: Float = 101.3f

    suspend fun connect() {
        transport.open()
        // reset, echo off, linefeeds off, spaces off, headers off, auto protocol
        transport.request("ATZ", 4000)
        for (cmd in listOf("ATE0", "ATL0", "ATS0", "ATH0", "ATSP0")) {
            transport.request(cmd)
        }
        // warm up protocol detection (Mazda 6 GG uses ISO 15765-4 CAN 11bit/500k)
        transport.request("0100", 8000)
        parse(transport.request("0133"), "33")?.firstOrNull()?.let { baroKpa = it.toFloat() }
    }

    fun close() = transport.close()

    /** Returns the decoded value for this gauge, or null if the ECU doesn't support the PID. */
    suspend fun read(g: GaugeDef): Float? {
        val bytes = parse(transport.request("01${g.pid}"), g.pid) ?: return null
        val v = g.decode(bytes) ?: return null
        return if (g.pid == "0B") (v - baroKpa) / 100f else v // kPa gauge -> x100kPa
    }

    /** Extracts data bytes from a reply like "410C1AF8" (spaces off). */
    private fun parse(reply: String, pid: String): IntArray? {
        val clean = reply.replace("\r", "").replace("\n", "").replace(" ", "").uppercase()
        if (clean.contains("NODATA") || clean.contains("?") || clean.contains("ERROR")) return null
        val marker = "41$pid"
        val i = clean.indexOf(marker)
        if (i < 0) return null
        val hex = clean.substring(i + marker.length)
        val n = hex.length / 2
        if (n == 0) return null
        return IntArray(n) { hex.substring(it * 2, it * 2 + 2).toIntOrNull(16) ?: return null }
    }
}
