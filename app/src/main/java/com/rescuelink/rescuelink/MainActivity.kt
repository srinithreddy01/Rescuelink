package com.rescuelink.rescuelink

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext

private val Background = Color(0xFF0B1424)
private val CardColor = Color(0xFF17243A)
private val AccentRed = Color(0xFFFF4545)
private val AccentGreen = Color(0xFF35D39A)
private val TextWhite = Color(0xFFF5F7FA)
private val TextGray = Color(0xFFA5B1C2)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            MaterialTheme {
                RescueLinkHome()
            }
        }
    }
}

@Composable
fun RescueLinkHome() {

    var sosActivated by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val sosTransport = remember(context) { SosTransport(context) }
    var sosStatus by remember { mutableStateOf("No SOS sent.") }
    var receivedSos by remember { mutableStateOf("") }
    var pendingAlerts by remember { mutableStateOf(PendingAlerts()) }
    val locationCapture = remember(context) { LocationCapture(context) }
    var pendingAddress by remember { mutableStateOf<String?>(null) }
    var locationPending by remember { mutableStateOf(false) }
    val locationLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { permissions ->
            val address = pendingAddress
            pendingAddress = null
            if (address == null || permissions.values.none { it }) {
                locationPending = false
                sosStatus = "Location permission denied; SOS not sent. Use SOS without location."
            } else {
                sosStatus = "Getting a fresh location..."
                locationCapture.request { fix, message ->
                    locationPending = false
                    if (fix == null) {
                        sosStatus = "$message. SOS not sent; use SOS without location."
                    } else {
                        sosStatus = "Sending SOS with location..."
                        sosTransport.send(address, false, fix) { sosStatus = it }
                    }
                }
            }
        }

    var selectedPeer by remember { mutableStateOf<Pair<String, String>?>(null) }

    val bluetoothManager = remember(context) {
        BluetoothManager(context)
    }

    val nearbyDevices = remember {
        mutableStateListOf<Pair<String, String>>()
    }

    var isScanning by remember {
        mutableStateOf(false)
    }

    var bluetoothMessage by remember {
        mutableStateOf("Bluetooth scanning not started")
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        if (permissions.values.all { it }) {
            nearbyDevices.clear()
            bluetoothManager.startScanning(
                onDeviceFound = { address: String, name: String? ->
                    if (nearbyDevices.none { it.first == address }) {
                        nearbyDevices.add(address to (name ?: "Unknown Device"))
                    }
                },
                onStatus = { status ->
                    isScanning = bluetoothManager.isScanning
                    bluetoothMessage = status
                }
            )
        } else {
            isScanning = false
            bluetoothMessage = "Bluetooth permissions denied."
        }
    }

    var advertising by remember { mutableStateOf(false) }
    var advertisingStarting by remember { mutableStateOf(false) }
    var advertisingMessage by remember { mutableStateOf("Advertising not started") }
    DisposableEffect(bluetoothManager) {
        onDispose { locationCapture.cancel(); bluetoothManager.release(); sosTransport.close() }
    }
    val advertisePermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        if (permissions.values.all { it }) {
            advertisingStarting = true
            advertisingMessage = "Starting advertising..."
            sosTransport.startReceiver(onReceived = { address, isTest, fix ->
                receivedSos =
                    (if (isTest || fix?.test == true) "TEST SOS" else "SOS") + " received from $address (unverified peer)." + (fix?.let {
                        (if (it.test) "\nTEST coordinates: " else "\nLocation: ") + LocationPacket.describe(
                            it
                        )
                    } ?: "")
                pendingAlerts = pendingAlerts.enqueue(receivedSos)
            }, onReady = { ready ->
                if (!ready) {
                    advertisingStarting = false; advertising = false; advertisingMessage =
                        "SOS receiver could not start."; sosTransport.stopReceiver()
                } else {
                    bluetoothManager.startAdvertising { status ->
                        advertisingStarting = false; advertising =
                        bluetoothManager.isAdvertising; advertisingMessage =
                        status; if (!advertising) sosTransport.stopReceiver()
                    }
                }
            })

        } else {
            advertisingMessage = "Bluetooth permissions denied."
        }
    }
    if (pendingAlerts.messages.isNotEmpty()) {
        val alert = pendingAlerts.messages.first(); AlertDialog(
            onDismissRequest = {
                pendingAlerts = pendingAlerts.dismiss()
            },
            title = { Text(if (alert.startsWith("TEST SOS")) "TEST SOS" else "Incoming SOS") },
            text = { Text(alert + "\n\nDismissal does not notify the sender.\nPending after this: ${pendingAlerts.messages.size - 1}" + (if (pendingAlerts.omitted > 0) "\n${pendingAlerts.omitted} additional alerts not queued; only latest remains in panel." else "")) },
            confirmButton = {
                TextButton(onClick = {
                    pendingAlerts = pendingAlerts.dismiss()
                }) { Text("Dismiss") }
            })
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(20.dp)
        ) {

            // HEADER

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .background(AccentRed, RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "R",
                        color = TextWhite,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column {
                    Text(
                        text = "RescueLink",
                        color = TextWhite,
                        fontSize = 25.sp,
                        fontWeight = FontWeight.Bold
                    )

                    Text(
                        text = "OFFLINE RESCUE NETWORK",
                        color = TextGray,
                        fontSize = 10.sp,
                        letterSpacing = 1.sp
                    )
                }

                Spacer(modifier = Modifier.weight(1f))

                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .background(AccentGreen, CircleShape)
                )
            }

            Spacer(modifier = Modifier.height(30.dp))

            // WELCOME SECTION

            Text(
                text = "Emergency Dashboard",
                color = TextWhite,
                fontSize = 23.sp,
                fontWeight = FontWeight.Bold
            )

            Text(
                text = "Your safety. Our priority.",
                color = TextGray,
                fontSize = 14.sp
            )

            Spacer(modifier = Modifier.height(24.dp))

            // SOS CARD

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(
                    containerColor = CardColor
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {

                    Text(
                        text = "NEED EMERGENCY HELP?",
                        color = TextWhite,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )

                    Spacer(modifier = Modifier.height(20.dp))

                    Box(
                        modifier = Modifier
                            .size(165.dp)
                            .background(AccentRed, CircleShape)
                            .clickable {
                                sosActivated = !sosActivated
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "SOS",
                                color = Color.White,
                                fontSize = 43.sp,
                                fontWeight = FontWeight.ExtraBold
                            )

                            Text(
                                text = "TAP FOR HELP",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    Text(
                        text = if (sosActivated)
                            "Choose a nearby peer to send an SOS"
                        else
                            "Tap SOS to choose a peer",

                        color = if (sosActivated)
                            AccentRed
                        else
                            TextGray,

                        fontSize = 12.sp,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    SosPanel(
                        sosActivated,
                        nearbyDevices,
                        receivedSos,
                        sosStatus
                    ) { address, isTest, withLocation ->
                        if (locationPending) sosStatus =
                            "Location request already in progress." else if (isTest) sosTransport.send(
                            address,
                            true,
                            SharedFix(0.0, 0.0, 100f, System.currentTimeMillis(), true)
                        ) { sosStatus = "TEST: " + it } else if (withLocation) {
                            pendingAddress = address; locationPending = true; sosStatus =
                                "Requesting location..."; locationLauncher.launch(
                                arrayOf(
                                    android.Manifest.permission.ACCESS_FINE_LOCATION,
                                    android.Manifest.permission.ACCESS_COARSE_LOCATION
                                )
                            )
                        } else sosTransport.send(address, false) { sosStatus = it }
                    }
                }
            }


            Spacer(modifier = Modifier.height(28.dp))

            // DEVICE STATUS

            Text(
                text = "Connectivity Status",
                color = TextWhite,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StatusCard(
                    icon = "ᛒ",
                    title = "Bluetooth",
                    status = "Not connected",
                    modifier = Modifier.weight(1f)
                )

                StatusCard(
                    icon = "◎",
                    title = "GPS",
                    status = "Not checked",
                    modifier = Modifier.weight(1f)
                )

                StatusCard(
                    icon = "⌁",
                    title = "Network",
                    status = "Not checked",
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(28.dp))

            // NEARBY DEVICES

            Text(
                text = "Nearby Rescue Devices",
                color = TextWhite,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(12.dp))

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = CardColor
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp)
                ) {
                    Text(
                        text = if (nearbyDevices.isEmpty()) "No devices discovered" else "${nearbyDevices.size} device(s) discovered",
                        color = TextWhite,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = if (nearbyDevices.isEmpty()) "Nearby RescueLink devices will appear here when scanning is active." else nearbyDevices.joinToString(
                            "\n\n"
                        ) { "${it.second}\n${it.first}" },
                        color = TextGray,
                        fontSize = 12.sp
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Button(
                onClick = {
                    if (advertising || advertisingStarting) {
                        bluetoothManager.stopAdvertising()
                        sosTransport.stopReceiver()
                        advertising = false
                        advertisingStarting = false
                        advertisingMessage = "Advertising stopped"
                    } else {
                        advertisePermissionLauncher.launch(BluetoothPermissions.requiredPermissions())
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (advertising || advertisingStarting) "Stop advertising" else "Start advertising")
            }
            Text(text = advertisingMessage, color = TextGray, fontSize = 12.sp)
            Spacer(modifier = Modifier.height(12.dp))

            Button(
                onClick = {

                    if (isScanning) {

                        bluetoothManager.stopScanning()
                        isScanning = false
                        bluetoothMessage = "Scanning stopped"

                    } else {

                        permissionLauncher.launch(
                            BluetoothPermissions.requiredPermissions()
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (isScanning) {
                        "Stop Scanning"
                    } else {
                        "Start Scanning"
                    }
                )
            }

            Text(
                text = bluetoothMessage,
                color = TextGray,
                fontSize = 12.sp
            )


            Spacer(modifier = Modifier.height(25.dp))

            // EMERGENCY ACTIVITY

            Text(
                text = "Recent Activity",
                color = TextWhite,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(12.dp))

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = CardColor
                )
            ) {
                Column(
                    modifier = Modifier.padding(18.dp)
                ) {
                    Text(
                        text = "No recent emergency activity",
                        color = TextGray,
                        fontSize = 13.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(30.dp))

            Text(
                text = "RescueLink v1.0 • Offline Emergency Network",
                color = TextGray,
                fontSize = 11.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}


@Composable
fun StatusCard(
    icon: String,
    title: String,
    status: String,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(15.dp),
        colors = CardDefaults.cardColors(
            containerColor = CardColor
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 16.dp, horizontal = 5.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = icon,
                color = AccentGreen,
                fontSize = 23.sp
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = title,
                color = TextWhite,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(5.dp))

            Text(
                text = status,
                color = TextGray,
                fontSize = 9.sp,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun SosPanel(
    expanded: Boolean,
    peers: List<Pair<String, String>>,
    received: String,
    status: String,
    onSend: (String, Boolean, Boolean) -> Unit
) {
    var selected by remember { mutableStateOf<Pair<String, String>?>(null) }
    Text(
        "Experimental: foreground Bluetooth to one nearby peer only. No relay or emergency services. Delivery is not guaranteed.",
        color = TextGray,
        fontSize = 11.sp,
        textAlign = TextAlign.Center
    )
    if (received.isNotEmpty()) Text(received, color = AccentRed, fontWeight = FontWeight.Bold)
    Text(status, color = TextWhite, fontSize = 12.sp)
    if (expanded && peers.isEmpty()) Text(
        "Start scanning below; the other phone must be receiving.",
        color = TextGray,
        fontSize = 12.sp
    )
    if (expanded) peers.forEach { peer ->
        Button(
            onClick = { selected = peer },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Send SOS to ${peer.second} (${peer.first})") }
    }
    selected?.let { peer ->
        Text("Send SOS to ${peer.second} (${peer.first})?", color = TextWhite)
        Text(
            "Unverified peer. SOS + location shares your position. If location fails, no SOS is sent.",
            color = TextGray
        )
        Button(onClick = {
            onSend(peer.first, true, true); selected = null
        }) { Text("Send TEST SOS (synthetic)") }
        Button(onClick = {
            onSend(peer.first, false, true); selected = null
        }) { Text("Send SOS + location") }
        Button(onClick = {
            onSend(peer.first, false, false); selected = null
        }) { Text("Send SOS without location") }
        TextButton(onClick = { selected = null }) { Text("Cancel") }

    }
}