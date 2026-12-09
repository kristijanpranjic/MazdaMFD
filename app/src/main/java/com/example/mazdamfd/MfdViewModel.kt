package com.example.mazdamfd

import android.bluetooth.BluetoothDevice
import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

data class MfdState(
    val values: Map<String, Float?> = emptyMap(),
    val status: String = "NOT CONNECTED",
    val demo: Boolean = true,
    val fahrenheit: Boolean = false,
)

class MfdViewModel : ViewModel() {
    private val _state = MutableStateFlow(MfdState())
    val state: StateFlow<MfdState> = _state

    private var client: ObdClient? = null
    private var job: Job? = null

    init { startDemo() }

    fun startDemo() {
        stop()
        _state.value = _state.value.copy(demo = true, status = "DEMO")
        job = viewModelScope.launch {
            var t = 0f
            while (true) {
                val s = (sin(t) + 1f) / 2f
                val m = mapOf(
                    "BOOST" to (-0.6f + 0.9f * s),
                    "RPM" to (900f + 5500f * s),
                    "LOAD" to (15f + 80f * s),
                    "OIL-TEMP" to 96f,
                    "W-TEMP" to 90f,
                    "THROTTLE" to (5f + 90f * s),
                    "INT-TEMP" to 34f,
                )
                _state.value = _state.value.copy(values = m)
                t += (2 * PI / 120).toFloat()
                delay(50)
            }
        }
    }

    fun connect(context: Context, device: BluetoothDevice, ble: Boolean) {
        stop()
        _state.value = _state.value.copy(demo = false, status = "CONNECTING...", values = emptyMap())
        job = viewModelScope.launch {
            val transport = if (ble) BleTransport(context.applicationContext, device) else ClassicTransport(device)
            val c = ObdClient(transport)
            client = c
            try {
                c.connect()
                _state.value = _state.value.copy(status = "CONNECTED")
                while (true) {
                    val m = HashMap<String, Float?>()
                    for (g in Gauges.all) {
                        m[g.label] = c.read(g)
                    }
                    _state.value = _state.value.copy(values = m)
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = _state.value.copy(status = "ERROR: ${e.message ?: "connection lost"}")
            } finally {
                c.close()
            }
        }
    }

    fun disconnect() {
        stop()
        _state.value = _state.value.copy(demo = false, status = "NOT CONNECTED", values = emptyMap())
    }

    fun toggleUnits() {
        _state.value = _state.value.copy(fahrenheit = !_state.value.fahrenheit)
    }

    private fun stop() {
        job?.cancel()
        job = null
        client?.close()
        client = null
    }

    override fun onCleared() {
        stop()
    }
}
