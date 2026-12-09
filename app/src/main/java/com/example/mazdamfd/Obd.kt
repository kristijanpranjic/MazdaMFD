package com.example.mazdamfd

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID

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

/** Minimal ELM327 client over classic Bluetooth SPP. */
class ObdClient {
    private var socket: BluetoothSocket? = null
    private var input: InputStream? = null
    private var output: OutputStream? = null
    private var baroKpa: Float = 101.3f

    @SuppressLint("MissingPermission") // permission is requested in MainActivity
    suspend fun connect(device: BluetoothDevice) = withContext(Dispatchers.IO) {
        val s = device.createRfcommSocketToServiceRecord(SPP_UUID)
        s.connect()
        socket = s
        input = s.inputStream
        output = s.outputStream
        // reset, echo off, linefeeds off, spaces off, headers off, auto protocol
        for (cmd in listOf("ATZ", "ATE0", "ATL0", "ATS0", "ATH0", "ATSP0")) {
            send(cmd)
        }
        // warm up protocol detection (Mazda 6 GG uses ISO 15765-4 CAN 11bit/500k)
        send("0100")
        send("0133")?.let { parse(it, "33") }?.firstOrNull()?.let { baroKpa = it.toFloat() }
    }

    fun close() {
        try { socket?.close() } catch (_: Exception) {}
        socket = null
    }

    /** Returns the decoded value for this gauge, or null if the ECU doesn't support the PID. */
    suspend fun read(g: GaugeDef): Float? = withContext(Dispatchers.IO) {
        val raw = send("01${g.pid}") ?: return@withContext null
        val bytes = parse(raw, g.pid) ?: return@withContext null
        val v = g.decode(bytes) ?: return@withContext null
        if (g.pid == "0B") (v - baroKpa) / 100f else v // kPa gauge -> x100kPa
    }

    private fun send(cmd: String): String? {
        val out = output ?: return null
        val inp = input ?: return null
        out.write((cmd + "\r").toByteArray())
        out.flush()
        val sb = StringBuilder()
        val deadline = System.currentTimeMillis() + 2500
        while (System.currentTimeMillis() < deadline) {
            if (inp.available() > 0) {
                val c = inp.read().toChar()
                if (c == '>') break
                sb.append(c)
            } else {
                Thread.sleep(5)
            }
        }
        return sb.toString().trim()
    }

    /** Extracts data bytes from a reply like "41 0C 1A F8" (spaces already off: "410C1AF8"). */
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

    companion object {
        private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    }
}
