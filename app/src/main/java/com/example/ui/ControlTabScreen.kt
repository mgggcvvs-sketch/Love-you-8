package com.example.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.FlashlightOff
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.device.PhoneController

@Composable
fun ControlTabScreen(
    phoneController: PhoneController,
    onQuickVoiceAction: (String) -> Unit
) {
    val context = LocalContext.current
    var telemetry by remember { mutableStateOf(phoneController.readDeviceTelemetry()) }
    var torchOn by remember { mutableStateOf(false) }
    var appFilter by remember { mutableStateOf("") }
    var msgPhone by remember { mutableStateOf("") }
    var msgBody by remember { mutableStateOf("") }

    val allApps = remember(phoneController) { phoneController.getInstalledLaunchableApps() }
    val filteredApps = remember(allApps, appFilter) {
        val q = appFilter.trim().lowercase()
        if (q.isBlank()) allApps else allApps.filter { it.label.lowercase().contains(q) }
    }

    val runAndToast = { type: String, target: String, body: String ->
        val res = phoneController.executeAction(type, target, body)
        telemetry = phoneController.readDeviceTelemetry()
        if (res.message.isNotBlank()) {
            Toast.makeText(context, res.message, Toast.LENGTH_SHORT).show()
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "Phone Command & Control",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = "सीधे अपने फोन के ऐप्स, टॉर्च, वॉल्यूम, अलार्म और मैसेज चलाएं",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Real Hardware Telemetry Strip
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.clickable { telemetry = phoneController.readDeviceTelemetry() }
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        TelemetryStat(
                            icon = Icons.Rounded.BatteryChargingFull,
                            label = "Battery",
                            value = "${telemetry.batteryPercent}%${if (telemetry.isCharging) " ⚡" else ""}"
                        )
                        TelemetryStat(
                            icon = Icons.Rounded.Wifi,
                            label = "Network",
                            value = telemetry.networkStatus
                        )
                        TelemetryStat(
                            icon = Icons.AutoMirrored.Rounded.VolumeUp,
                            label = "Media",
                            value = "${telemetry.mediaVolumePercent}%"
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = if (telemetry.isOnline) {
                            "● Internet Active • Torch: ${if (telemetry.hasFlashlight) "Ready" else "N/A"} • Tap to refresh"
                        } else {
                            "● Offline Mode — Local Phone Controls & Memory active • Tap to refresh"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (telemetry.isOnline) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        // Hardware & System Controls Grid
        item {
            Text(
                text = "Hardware & System Controls",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ControlTile(
                        icon = if (torchOn) Icons.Rounded.FlashlightOn else Icons.Rounded.FlashlightOff,
                        label = if (torchOn) "Torch ON" else "Torch OFF",
                        highlighted = torchOn,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("control_torch_btn"),
                        onClick = {
                            torchOn = !torchOn
                            val res = phoneController.setFlashlight(torchOn)
                            if (!res.success) torchOn = false
                            Toast.makeText(context, res.message, Toast.LENGTH_SHORT).show()
                        }
                    )
                    ControlTile(
                        icon = Icons.AutoMirrored.Rounded.VolumeUp,
                        label = "Vol +",
                        modifier = Modifier
                            .weight(1f)
                            .testTag("control_vol_up_btn"),
                        onClick = { runAndToast("VOLUME_UP", "", "") }
                    )
                    ControlTile(
                        icon = Icons.AutoMirrored.Rounded.VolumeDown,
                        label = "Vol -",
                        modifier = Modifier
                            .weight(1f)
                            .testTag("control_vol_down_btn"),
                        onClick = { runAndToast("VOLUME_DOWN", "", "") }
                    )
                    ControlTile(
                        icon = Icons.AutoMirrored.Rounded.VolumeOff,
                        label = "Mute",
                        modifier = Modifier
                            .weight(1f)
                            .testTag("control_mute_btn"),
                        onClick = { runAndToast("VOLUME_MUTE", "", "") }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ControlTile(
                        icon = Icons.Rounded.Wifi,
                        label = "Wi-Fi",
                        modifier = Modifier
                            .weight(1f)
                            .testTag("control_wifi_btn"),
                        onClick = { runAndToast("OPEN_WIFI_SETTINGS", "", "") }
                    )
                    ControlTile(
                        icon = Icons.Rounded.Bluetooth,
                        label = "Bluetooth",
                        modifier = Modifier
                            .weight(1f)
                            .testTag("control_bt_btn"),
                        onClick = { runAndToast("OPEN_BLUETOOTH_SETTINGS", "", "") }
                    )
                    ControlTile(
                        icon = Icons.Rounded.Alarm,
                        label = "Alarm 7AM",
                        modifier = Modifier
                            .weight(1f)
                            .testTag("control_alarm_btn"),
                        onClick = { runAndToast("SET_ALARM", "07:00", "Saarthi Wakeup") }
                    )
                    ControlTile(
                        icon = Icons.Rounded.Settings,
                        label = "Settings",
                        modifier = Modifier
                            .weight(1f)
                            .testTag("control_settings_btn"),
                        onClick = { runAndToast("OPEN_SETTINGS", "", "") }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ControlTile(
                        icon = Icons.Rounded.CameraAlt,
                        label = "Camera",
                        modifier = Modifier
                            .weight(1f)
                            .testTag("control_camera_btn"),
                        onClick = { runAndToast("OPEN_CAMERA", "", "") }
                    )
                    ControlTile(
                        icon = Icons.Rounded.LocationOn,
                        label = "Maps",
                        modifier = Modifier
                            .weight(1f)
                            .testTag("control_maps_btn"),
                        onClick = { runAndToast("OPEN_MAPS", "", "") }
                    )
                    ControlTile(
                        icon = Icons.Rounded.GpsFixed,
                        label = "Location",
                        modifier = Modifier
                            .weight(1f)
                            .testTag("control_location_btn"),
                        onClick = { runAndToast("OPEN_LOCATION_SETTINGS", "", "") }
                    )
                    ControlTile(
                        icon = Icons.Rounded.BatterySaver,
                        label = "Battery",
                        modifier = Modifier
                            .weight(1f)
                            .testTag("control_battery_btn"),
                        onClick = { runAndToast("OPEN_BATTERY_SETTINGS", "", "") }
                    )
                }
            }
        }

        // Quick SMS / WhatsApp / Call Composer
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Quick Message & Call (SMS / WhatsApp / Dial)",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    OutlinedTextField(
                        value = msgPhone,
                        onValueChange = { msgPhone = it },
                        label = { Text("Phone number (optional for WhatsApp)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("control_phone_input")
                    )
                    OutlinedTextField(
                        value = msgBody,
                        onValueChange = { msgBody = it },
                        label = { Text("Message text") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("control_msg_input")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { runAndToast("SEND_WHATSAPP", msgPhone, msgBody) },
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("control_whatsapp_btn")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("WhatsApp")
                        }
                        FilledTonalButton(
                            onClick = { runAndToast("SEND_SMS", msgPhone, msgBody) },
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("control_sms_btn")
                        ) {
                            Text("SMS")
                        }
                        FilledTonalButton(
                            onClick = { runAndToast("DIAL_NUMBER", msgPhone, "") },
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("control_dial_btn")
                        ) {
                            Icon(Icons.Rounded.Call, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Call")
                        }
                    }
                }
            }
        }

        // Installed Apps Launcher
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Launch Installed Apps (${filteredApps.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                FilledTonalButton(
                    onClick = { onQuickVoiceAction("Mere phone ke top apps aur time-wasting apps ka audit karo") },
                    modifier = Modifier.testTag("control_ai_audit_btn")
                ) {
                    Text("AI Audit")
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = appFilter,
                onValueChange = { appFilter = it },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                placeholder = { Text("Search installed apps...") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("control_app_search")
            )
        }

        items(filteredApps, key = { it.packageName }) { app ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable {
                        val res = phoneController.launchPackage(app.packageName, app.label)
                        Toast.makeText(context, res.message, Toast.LENGTH_SHORT).show()
                    }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = app.label,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = app.packageName,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = "Open ${app.label}",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun TelemetryStat(icon: ImageVector, label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        Spacer(modifier = Modifier.height(4.dp))
        Text(text = value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(text = label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ControlTile(
    icon: ImageVector,
    label: String,
    highlighted: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (highlighted) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
        tonalElevation = 3.dp,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 14.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
