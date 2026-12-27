package com.rescuelink.rescuelink

import android.annotation.SuppressLint
import android.bluetooth.*
import android.content.Context
import android.os.Handler
import android.os.Looper
import java.util.UUID

@SuppressLint("MissingPermission")
class SosTransport(context: Context) {
    private val app = context.applicationContext
    private val manager =
        app.getSystemService(Context.BLUETOOTH_SERVICE) as android.bluetooth.BluetoothManager
    private val handler = Handler(Looper.getMainLooper())
    private val serviceId = UUID.fromString("7a1e0001-5b5a-4d3c-9f2a-123456789abc")
    private val charId = UUID.fromString("7a1e0002-5b5a-4d3c-9f2a-123456789abc")
    private var server: BluetoothGattServer? = null
    private var client: BluetoothGatt? = null
    private var timeout: Runnable? = null
    @Volatile
    private var generation = 0
    fun startReceiver(onReceived: (String, Boolean, SharedFix?) -> Unit, onReady: (Boolean) -> Unit) {
        stopReceiver()
        val current = generation
        val callback = object : BluetoothGattServerCallback() {
            override fun onServiceAdded(status: Int, service: BluetoothGattService) {
                handler.post {
                    if (current == generation && server != null && service.uuid == serviceId) onReady(
                        status == BluetoothGatt.GATT_SUCCESS
                    )
                }
            }

            override fun onCharacteristicWriteRequest(
                device: BluetoothDevice,
                requestId: Int,
                characteristic: BluetoothGattCharacteristic,
                preparedWrite: Boolean,
                responseNeeded: Boolean,
                offset: Int,
                value: ByteArray
            ) {
                val isTest = value.contentEquals("TEST SOS".toByteArray()); val ok = current == generation && characteristic.uuid == charId && !preparedWrite && responseNeeded && offset == 0 && (isTest || value.contentEquals("SOS".toByteArray()) || LocationPacket.decode(value) != null)
                if (current == generation && responseNeeded) try {
                    server?.sendResponse(
                        device,
                        requestId,
                        if (ok) BluetoothGatt.GATT_SUCCESS else BluetoothGatt.GATT_FAILURE,
                        0,
                        null
                    )
                } catch (_: SecurityException) {
                }
                if (ok) {
                    val address = try {
                        device.address
                    } catch (_: SecurityException) {
                        "unknown"
                    }; handler.post { if (current == generation) onReceived(address, isTest, LocationPacket.decode(value)) }
                }

            }

        }
        val s = (try {
            manager.openGattServer(app, callback)
        } catch (_: Exception) {
            null
        }) ?: run { onReady(false); return }
        server = s
        val service = BluetoothGattService(serviceId, BluetoothGattService.SERVICE_TYPE_PRIMARY)
        service.addCharacteristic(
            BluetoothGattCharacteristic(
                charId,
                BluetoothGattCharacteristic.PROPERTY_WRITE,
                BluetoothGattCharacteristic.PERMISSION_WRITE
            )
        )
        if (!(try {
                s.addService(service)
            } catch (_: Exception) {
                false
            })
        ) {
            stopReceiver(); onReady(false)
        }

    }

    fun stopReceiver() {
        generation++; try {
            server?.close()
        } catch (_: Exception) {
        }; server = null
    }

    fun send(address: String, isTest: Boolean, fix: SharedFix? = null, onStatus: (String) -> Unit) {
        if (client != null) {
            onStatus("A send is already in progress."); return
        }
        val payload = if (fix == null) (if (isTest) "TEST SOS" else "SOS").toByteArray() else LocationPacket.encode(fix)
        if (payload == null) return onStatus("Invalid location; SOS not sent.")
        val device = (try {
            manager.adapter?.getRemoteDevice(address)
        } catch (_: Exception) {
            null
        }) ?: run { onStatus("Invalid or unavailable peer."); return }
        val callback = object : BluetoothGattCallback() {
            override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                handler.post {
                    if (client === gatt) {
                        if (status == BluetoothGatt.GATT_SUCCESS && newState == BluetoothProfile.STATE_CONNECTED) {
                            val started = try {
                                gatt.discoverServices()
                            } catch (_: Exception) {
                                false
                            }; if (!started) finish(
                                gatt,
                                "Service discovery failed; SOS not confirmed.",
                                onStatus
                            )
                        } else if (status != BluetoothGatt.GATT_SUCCESS || newState == BluetoothProfile.STATE_DISCONNECTED) finish(
                            gatt,
                            "Connection failed or closed; SOS not confirmed.",
                            onStatus
                        )
                    }
                }
            }

            override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
                handler.post {
                    if (client === gatt) {
                        try {
                            val ch =
                                if (status == BluetoothGatt.GATT_SUCCESS) gatt.getService(serviceId)
                                    ?.getCharacteristic(charId) else null; if (ch == null) finish(
                                gatt,
                                "SOS service unavailable.",
                                onStatus
                            ) else {
                                ch.writeType =
                                    BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT; ch.value =
                                    payload; if (!gatt.writeCharacteristic(ch)) finish(
                                    gatt,
                                    "SOS write could not start.",
                                    onStatus
                                )
                            }
                        } catch (_: Exception) {
                            finish(gatt, "SOS write failed.", onStatus)
                        }
                    }
                }
            }

            override fun onCharacteristicWrite(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                status: Int
            ) {
                handler.post {
                    if (client === gatt && characteristic.uuid == charId) finish(
                        gatt,
                        if (status == BluetoothGatt.GATT_SUCCESS) "Peer accepted SOS over Bluetooth; no human acknowledgement." else "SOS write failed.",
                        onStatus
                    )
                }
            }

        }
        val g = (try {
            device.connectGatt(app, false, callback, BluetoothDevice.TRANSPORT_LE)
        } catch (_: Exception) {
            null
        }) ?: run { onStatus("Could not connect to peer."); return }
        client = g
        onStatus("Connecting to selected peer...")
        val task = Runnable {
            if (client === g) finish(
                g,
                "SOS timed out; delivery not confirmed.",
                onStatus
            )
        }
        timeout = task
        handler.postDelayed(task, 15000)


    }

    private fun finish(gatt: BluetoothGatt, message: String, onStatus: (String) -> Unit) {
        if (client !== gatt) return; timeout?.let { handler.removeCallbacks(it) }; timeout =
            null; client = null; try {
            gatt.disconnect(); gatt.close()
        } catch (_: Exception) {
        }; onStatus(message)
    }

    fun close() {
        stopReceiver(); timeout?.let { handler.removeCallbacks(it) }; timeout = null;
        val g = client; client = null; try {
            g?.disconnect(); g?.close()
        } catch (_: Exception) {
        }
    }

}
