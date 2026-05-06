package com.zalexdev.whisperpair

import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.os.Handler
import android.os.Looper
import java.util.UUID

private val BATTERY_SERVICE_UUID: UUID = UUID.fromString("0000180F-0000-1000-8000-00805F9B34FB")
private val BATTERY_LEVEL_UUID: UUID = UUID.fromString("00002A19-0000-1000-8000-00805F9B34FB")

fun readBatteryPercent(context: Context, address: String, timeoutMs: Long = 8000L, onResult: (Int?) -> Unit) {
    val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    val adapter = bluetoothManager?.adapter
    if (adapter == null || !adapter.isEnabled) {
        onResult(null)
        return
    }

    val device = try {
        adapter.getRemoteDevice(address)
    } catch (_: Exception) {
        onResult(null)
        return
    }

    val mainHandler = Handler(Looper.getMainLooper())
    var finished = false
    var gattRef: BluetoothGatt? = null

    fun finish(value: Int?) {
        if (finished) return
        finished = true
        mainHandler.removeCallbacksAndMessages(null)
        try {
            gattRef?.disconnect()
        } catch (_: Exception) {
        }
        try {
            gattRef?.close()
        } catch (_: Exception) {
        }
        gattRef = null
        onResult(value)
    }

    mainHandler.postDelayed({ finish(null) }, timeoutMs)

    gattRef = device.connectGatt(context, false, object : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                gatt.discoverServices()
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                finish(null)
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            val service = gatt.getService(BATTERY_SERVICE_UUID)
            val characteristic = service?.getCharacteristic(BATTERY_LEVEL_UUID)
            if (characteristic == null) {
                finish(null)
                return
            }

            if (!gatt.readCharacteristic(characteristic)) {
                finish(null)
            }
        }

        override fun onCharacteristicRead(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, status: Int) {
            if (characteristic.uuid != BATTERY_LEVEL_UUID) return
            if (status != BluetoothGatt.GATT_SUCCESS) {
                finish(null)
                return
            }
            val value = characteristic.value
            val percent = value?.firstOrNull()?.toInt()?.and(0xFF)
            finish(percent?.takeIf { it in 0..100 })
        }
    }, BluetoothDevice.TRANSPORT_LE)
}

