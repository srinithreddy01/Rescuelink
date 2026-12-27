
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
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->

        val allGranted = permissions.values.all { it }

        if (allGranted) {

            val started = bluetoothManager.startScanning { address, name ->

                if (nearbyDevices.none { it.first == address }) {
                    nearbyDevices.add(
                        address to (name ?: "Unknown Device")
                    )
                }
            }

            if (started) {
                isScanning = true
                bluetoothMessage = "Searching for nearby devices..."
            } else {
                bluetoothMessage =
                    "Bluetooth unavailable or permission missing."
            }

        } else {
            bluetoothMessage = "Bluetooth permissions denied."
        }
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
                            "SOS activated – Demo mode only"
                        else
                            "Tap SOS to preview emergency activation",

                        color = if (sosActivated)
                            AccentRed
                        else
                            TextGray,

                        fontSize = 12.sp,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = "No emergency message is transmitted yet.",
                        color = TextGray,
                        fontSize = 11.sp,
                        textAlign = TextAlign.Center
                    )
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
                        text = "No devices discovered",
                        color = TextWhite,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = "Nearby RescueLink devices will appear here when Bluetooth discovery is implemented.",
                        color = TextGray,
                        fontSize = 12.sp
                    )
                }
            }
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

            nearbyDevices.forEach { device ->

                Text(
                    text = "${device.second}\n${device.first}",
                    color = AccentGreen,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(vertical = 6.dp)
                )
            }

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
