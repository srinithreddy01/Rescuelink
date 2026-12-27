package com.rescuelink.rescuelink

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager as AndroidBluetoothManager
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

class BluetoothManager_backup(private val context: Context) {

    private val bluetoothManager =
        context.getSystemService(Context.BLUETOOTH_SERVICE)
                as AndroidBluetoothManager

    private val bluetoothAdapter: BluetoothAdapter?
        get() = bluetoothManager.adapter

    private val scanner: BluetoothLeScanner?
        get() = bluetoothAdapter?.bluetoothLeScanner

    private var onDeviceFound: (String, String?) -> Unit = { _, _ -> }

    private val scanCallback = object : ScanCallback() {

        override fun onScanResult(
            callbackType: Int,
            result: ScanResult
        ) {
            val device = result.device

            val deviceName = try {
                device.name ?: "Unknown RescueLink Device"
            } catch (_: SecurityException) {
                "Unknown RescueLink Device"
            }

            onDeviceFound(device.address, deviceName)
        }

        override fun onScanFailed(errorCode: Int) {
            // Scanning failed.
        }
    }

    fun isBluetoothAvailable(): Boolean {
        return bluetoothAdapter != null
    }

    fun isBluetoothEnabled(): Boolean {
        return bluetoothAdapter?.isEnabled == true
    }

    fun hasScanPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_SCAN
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun startScanning(
        onDeviceFound: (String, String?) -> Unit
    ): Boolean {

        if (!isBluetoothEnabled() || !hasScanPermission()) {
            return false
        }

        val bleScanner = scanner ?: return false

        this.onDeviceFound = onDeviceFound

        return try {
            bleScanner.startScan(scanCallback)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    fun stopScanning() {
        if (!hasScanPermission()) return

        try {
            scanner?.stopScan(scanCallback)
        } catch (_: SecurityException) {
            // Permission may have changed.
        }
    }
}
