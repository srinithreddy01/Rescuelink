package com.rescuelink.rescuelink

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager as AndroidBluetoothManager
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.BluetoothLeAdvertiser
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.ParcelUuid
import android.util.Log
import java.util.UUID

@SuppressLint("MissingPermission")
class BluetoothManager(context: Context) {

    private val appContext = context.applicationContext

    private val bluetoothManager =
        appContext.getSystemService(
            Context.BLUETOOTH_SERVICE
        ) as? AndroidBluetoothManager

    private val bluetoothAdapter: BluetoothAdapter?
        get() = bluetoothManager?.adapter

    private val serviceUuid = ParcelUuid(
        UUID.fromString(
            "7a1e0001-5b5a-4d3c-9f2a-123456789abc"
        )
    )

    private var advertiser: BluetoothLeAdvertiser? = null

    private var scanner: BluetoothLeScanner? = null

    private var advertiseCallback: AdvertiseCallback? = null

    private var scanCallback: ScanCallback? = null

    private val discoveredDevices =
        mutableSetOf<String>()

    var isAdvertising = false
        private set

    var isScanning = false
        private set

    private fun hasPermission(permission: String): Boolean {
        return appContext.checkSelfPermission(permission) ==
                PackageManager.PERMISSION_GRANTED
    }

    private fun hasConnectPermission(): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                hasPermission(
                    Manifest.permission.BLUETOOTH_CONNECT
                )
    }

    private fun hasScanPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            hasPermission(
                Manifest.permission.BLUETOOTH_SCAN
            ) && hasConnectPermission()
        } else {
            hasPermission(
                Manifest.permission.ACCESS_FINE_LOCATION
            )
        }
    }

    private fun hasAdvertisePermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            hasPermission(
                Manifest.permission.BLUETOOTH_ADVERTISE
            ) && hasConnectPermission()
        } else {
            true
        }
    }

    fun isBluetoothEnabled(): Boolean {
        if (!hasConnectPermission()) return false

        return try {
            bluetoothAdapter?.isEnabled == true
        } catch (e: SecurityException) {
            false
        }
    }

    // ---------------------------------
    // START BLE ADVERTISING
    // ---------------------------------

    fun startAdvertising(
        onStatus: (String) -> Unit = {}
    ) {
        if (!hasAdvertisePermission()) {
            onStatus("Advertising permission required")
            return
        }

        if (!isBluetoothEnabled()) {
            onStatus("Bluetooth is disabled")
            return
        }

        if (advertiseCallback != null) {
            onStatus("Advertising already started or pending")
            return
        }

        try {
            val bleAdvertiser =
                bluetoothAdapter?.bluetoothLeAdvertiser

            if (bleAdvertiser == null) {
                onStatus("BLE advertising unavailable")
                return
            }

            advertiser = bleAdvertiser

            val settings = AdvertiseSettings.Builder()
                .setAdvertiseMode(
                    AdvertiseSettings.ADVERTISE_MODE_BALANCED
                )
                .setTxPowerLevel(
                    AdvertiseSettings.ADVERTISE_TX_POWER_MEDIUM
                )
                .setConnectable(true)
                .setTimeout(0)
                .build()

            val data = AdvertiseData.Builder()
                .setIncludeDeviceName(false)
                .setIncludeTxPowerLevel(false)
                .addServiceUuid(serviceUuid)
                .build()

            val callback = object : AdvertiseCallback() {

                override fun onStartSuccess(
                    settingsInEffect: AdvertiseSettings
                ) {
                    if (advertiseCallback !== this) return

                    isAdvertising = true

                    Log.d(
                        "RescueLink",
                        "Advertising started"
                    )

                    onStatus("RescueLink advertising started")
                }

                override fun onStartFailure(errorCode: Int) {
                    if (advertiseCallback !== this) return

                    isAdvertising = false
                    advertiseCallback = null
                    advertiser = null

                    Log.e(
                        "RescueLink",
                        "Advertising failed: $errorCode"
                    )

                    onStatus(
                        "Advertising failed: $errorCode"
                    )
                }
            }

            advertiseCallback = callback

            bleAdvertiser.startAdvertising(
                settings,
                data,
                callback
            )

        } catch (e: SecurityException) {
            advertiseCallback = null
            advertiser = null
            isAdvertising = false

            onStatus("Advertising permission denied")

        } catch (e: IllegalStateException) {
            advertiseCallback = null
            advertiser = null
            isAdvertising = false

            onStatus("Bluetooth unavailable")
        }
    }

    // ---------------------------------
    // STOP BLE ADVERTISING
    // ---------------------------------

    fun stopAdvertising() {
        val callback = advertiseCallback ?: return

        try {
            advertiser?.stopAdvertising(callback)

            Log.d(
                "RescueLink",
                "Advertising stopped"
            )

        } catch (e: SecurityException) {
            Log.e(
                "RescueLink",
                "Cannot stop advertising",
                e
            )

        } catch (e: IllegalStateException) {
            Log.e(
                "RescueLink",
                "Bluetooth unavailable",
                e
            )

        } finally {
            isAdvertising = false
            advertiseCallback = null
            advertiser = null
        }
    }

    // ---------------------------------
    // START RESCUELINK SCANNING
    // ---------------------------------

    fun startScanning(
        onDeviceFound: (BluetoothDevice) -> Unit
    ) {
        startScanning(onDeviceFound, {})
    }

    fun startScanning(
        onDeviceFound: (BluetoothDevice) -> Unit,
        onStatus: (String) -> Unit
    ) {
        if (!hasScanPermission()) {
            onStatus("Bluetooth scan permission required")
            return
        }

        if (!isBluetoothEnabled()) {
            onStatus("Bluetooth is disabled")
            return
        }

        if (scanCallback != null) {
            onStatus("Scanning already running")
            return
        }

        try {
            val bleScanner =
                bluetoothAdapter?.bluetoothLeScanner

            if (bleScanner == null) {
                onStatus("BLE scanner unavailable")
                return
            }

            scanner = bleScanner

            discoveredDevices.clear()

            val filter = ScanFilter.Builder()
                .setServiceUuid(serviceUuid)
                .build()

            val settings = ScanSettings.Builder()
                .setScanMode(
                    ScanSettings.SCAN_MODE_LOW_LATENCY
                )
                .build()

            val callback = object : ScanCallback() {

                override fun onScanResult(
                    callbackType: Int,
                    result: ScanResult
                ) {
                    if (scanCallback !== this) return

                    val uuids =
                        result.scanRecord?.serviceUuids

                    if (uuids?.contains(serviceUuid) != true) {
                        return
                    }

                    val device = result.device
                    val address = device.address

                    if (discoveredDevices.add(address)) {

                        Log.d(
                            "RescueLink",
                            "RescueLink device discovered"
                        )

                        onDeviceFound(device)
                    }
                }

                override fun onScanFailed(errorCode: Int) {
                    if (scanCallback !== this) return

                    isScanning = false
                    scanCallback = null
                    scanner = null

                    Log.e(
                        "RescueLink",
                        "Scan failed: $errorCode"
                    )

                    onStatus("Scan failed: $errorCode")
                }
            }

            scanCallback = callback

            bleScanner.startScan(
                listOf(filter),
                settings,
                callback
            )

            isScanning = true

            onStatus("Scanning for RescueLink devices")

        } catch (e: SecurityException) {
            scanCallback = null
            scanner = null
            isScanning = false

            onStatus("Scanning permission denied")

        } catch (e: IllegalStateException) {
            scanCallback = null
            scanner = null
            isScanning = false

            onStatus("Bluetooth unavailable")
        }
    }

    // ---------------------------------
    // STOP SCANNING
    // ---------------------------------

    fun stopScanning() {
        val callback = scanCallback ?: return

        try {
            scanner?.stopScan(callback)

            Log.d(
                "RescueLink",
                "Scanning stopped"
            )

        } catch (e: SecurityException) {
            Log.e(
                "RescueLink",
                "Cannot stop scanning",
                e
            )

        } catch (e: IllegalStateException) {
            Log.e(
                "RescueLink",
                "Bluetooth unavailable",
                e
            )

        } finally {
            isScanning = false
            scanCallback = null
            scanner = null
        }
    }

    // ---------------------------------
    // RELEASE BLUETOOTH RESOURCES
    // ---------------------------------

    fun release() {
        stopScanning()
        stopAdvertising()
    }

    @SuppressLint("MissingPermission")
    fun startScanning(
        onDeviceFound: (String, String?) -> Unit,
        onStatus: (String) -> Unit
    ): Boolean {
        startScanning(
            onDeviceFound = { device: BluetoothDevice ->
                val address = try {
                    device.address
                } catch (_: SecurityException) {
                    null
                }
                val name = try {
                    device.name
                } catch (_: SecurityException) {
                    null
                }
                if (address != null) onDeviceFound(address, name)
            },
            onStatus = onStatus
        )
        return isScanning
    }
}