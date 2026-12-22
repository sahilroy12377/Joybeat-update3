package com.joybeat.app

import android.Manifest
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

class DeviceEventReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val device = extractBluetoothDevice(intent)

        val safeName = readDeviceNameSafely(context, device)
        val rawMac = readDeviceMacSafely(context, device)
        val safeMac = if (AudioTelemetryEngine.isMaskedMacAddress(rawMac)) "" else rawMac
        val rssiDbm = SignalAnalyzer.readRssiFromIntent(intent)
            ?: SignalAnalyzer.tryReadDeviceRssi(device)

        when (action) {
            BluetoothDevice.ACTION_ACL_CONNECTED -> {
                val battery = readBatteryLevel(intent, device)
                val svc = Intent(context, AudioForegroundService::class.java).apply {
                    this.action = AudioForegroundService.ACTION_BT_CONNECTED
                    putExtra(AudioForegroundService.EXTRA_DEVICE_NAME, safeName)
                    putExtra(AudioForegroundService.EXTRA_DEVICE_MAC, safeMac)
                    putExtra(AudioForegroundService.EXTRA_MAC_MASKED, AudioTelemetryEngine.isMaskedMacAddress(rawMac))
                    if (battery != null) putExtra(AudioForegroundService.EXTRA_BATTERY_PCT, battery)
                    if (rssiDbm != null) putExtra(AudioForegroundService.EXTRA_RSSI_DBM, rssiDbm)
                }
                startServiceCompat(context, svc)
            }

            BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                val svc = Intent(context, AudioForegroundService::class.java).apply {
                    this.action = AudioForegroundService.ACTION_BT_DISCONNECTED
                    putExtra(AudioForegroundService.EXTRA_DEVICE_NAME, safeName)
                    putExtra(AudioForegroundService.EXTRA_DEVICE_MAC, safeMac)
                    putExtra(AudioForegroundService.EXTRA_MAC_MASKED, AudioTelemetryEngine.isMaskedMacAddress(rawMac))
                    if (rssiDbm != null) putExtra(AudioForegroundService.EXTRA_RSSI_DBM, rssiDbm)
                }
                startServiceCompat(context, svc)
            }

            ACTION_BATTERY_LEVEL_CHANGED -> {
                val battery = readBatteryLevel(intent, device) ?: return
                val svc = Intent(context, AudioForegroundService::class.java).apply {
                    this.action = AudioForegroundService.ACTION_BATTERY_UPDATED
                    putExtra(AudioForegroundService.EXTRA_DEVICE_NAME, safeName)
                    putExtra(AudioForegroundService.EXTRA_DEVICE_MAC, safeMac)
                    putExtra(AudioForegroundService.EXTRA_BATTERY_PCT, battery)
                }
                startServiceCompat(context, svc)
            }

            BluetoothDevice.ACTION_BOND_STATE_CHANGED -> {
                val bondState = intent.getIntExtra(
                    BluetoothDevice.EXTRA_BOND_STATE,
                    BluetoothDevice.BOND_NONE
                )
                if (bondState == BluetoothDevice.BOND_BONDED) {
                    val svc = Intent(context, AudioForegroundService::class.java).apply {
                        this.action = AudioForegroundService.ACTION_SYNC_STATE
                    }
                    startServiceCompat(context, svc)
                }
            }
        }
    }

    private fun extractBluetoothDevice(intent: Intent): BluetoothDevice? {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
            }
        }.getOrNull()
    }

    private fun hasBluetoothConnectPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun readDeviceNameSafely(context: Context, device: BluetoothDevice?): String {
        if (device == null || !hasBluetoothConnectPermission(context)) return ""
        return runCatching {
            val alias = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                device.alias
            } else {
                null
            }
            alias?.takeIf { it.isNotBlank() } ?: device.name.orEmpty()
        }.getOrDefault("")
    }

    private fun readDeviceMacSafely(context: Context, device: BluetoothDevice?): String {
        if (device == null || !hasBluetoothConnectPermission(context)) return ""
        return runCatching { device.address.orEmpty() }.getOrDefault("")
    }

    private fun readBatteryLevel(intent: Intent, device: BluetoothDevice?): Int? {
        val fromExtra = intent.getIntExtra(EXTRA_BATTERY_LEVEL, -1)
        if (fromExtra in 0..100) return fromExtra
        if (device == null) return null
        return runCatching {
            val method = device.javaClass.getMethod("getBatteryLevel")
            val level = (method.invoke(device) as? Int) ?: -1
            level.takeIf { it in 0..100 }
        }.getOrNull()
    }

    private fun startServiceCompat(context: Context, intent: Intent) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }

    companion object {
        const val ACTION_BATTERY_LEVEL_CHANGED =
            "android.bluetooth.device.action.BATTERY_LEVEL_CHANGED"
        const val EXTRA_BATTERY_LEVEL =
            "android.bluetooth.device.extra.BATTERY_LEVEL"
    }
}
