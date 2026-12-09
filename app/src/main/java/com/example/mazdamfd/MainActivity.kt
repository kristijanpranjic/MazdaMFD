package com.example.mazdamfd

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle

class MainActivity : ComponentActivity() {
    private val vm: MfdViewModel by viewModels()

    @SuppressLint("MissingPermission")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        setContent {
            val state by vm.state.collectAsStateWithLifecycle()
            var showPicker by remember { mutableStateOf(false) }
            var devices by remember { mutableStateOf(listOf<BluetoothDevice>()) }

            fun loadDevices() {
                val bm = getSystemService(BluetoothManager::class.java)
                val adapter: BluetoothAdapter? = bm?.adapter
                devices = adapter?.bondedDevices?.toList() ?: emptyList()
                showPicker = true
            }

            val permLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { granted -> if (granted) loadDevices() }

            fun openPicker() {
                if (Build.VERSION.SDK_INT >= 31 &&
                    ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT)
                    != PackageManager.PERMISSION_GRANTED
                ) {
                    permLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                } else {
                    loadDevices()
                }
            }

            MfdScreen(
                state = state,
                onDisp = { vm.startDemo() },
                onReturn = { vm.disconnect() },
                onMenu = { openPicker() },
                onMode = { vm.toggleUnits() },
            )

            if (showPicker) {
                Dialog(onDismissRequest = { showPicker = false }) {
                    Column(Modifier.background(Color(0xFF1A1A1A)).padding(16.dp)) {
                        Text("Pick your paired ELM327 adapter", color = Color.White, fontSize = 16.sp)
                        Spacer(Modifier.height(8.dp))
                        if (devices.isEmpty()) {
                            Text(
                                "No paired devices. Pair the OBD-II adapter in Android Bluetooth settings first (PIN is usually 1234 or 0000).",
                                color = Color.LightGray, fontSize = 13.sp,
                            )
                        }
                        LazyColumn {
                            items(devices) { d ->
                                Text(
                                    "${d.name ?: "Unknown"}  ${d.address}",
                                    color = Color.White,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { showPicker = false; vm.connect(d) }
                                        .padding(vertical = 12.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
