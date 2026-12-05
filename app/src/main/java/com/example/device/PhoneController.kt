package com.example.device

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.BatteryManager
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings

data class InstalledAppInfo(
    val label: String,
    val packageName: String,
    val icon: Drawable? = null
)

data class DeviceTelemetry(
    val batteryPercent: Int,
    val isCharging: Boolean,
    val networkStatus: String,
    val isOnline: Boolean,
    val mediaVolumePercent: Int,
    val hasFlashlight: Boolean
)

data class ActionExecutionResult(
    val success: Boolean,
    val badge: String,
    val message: String
)

class PhoneController(private val context: Context) {

    fun isInternetAvailable(): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))
        } catch (_: Exception) {
            false
        }
    }

    fun hasFlashlightHardware(): Boolean {
        return try {
            val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            cm.cameraIdList.any { id ->
                cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
        } catch (_: Exception) {
            false
        }
    }

    fun getInstalledLaunchableApps(): List<InstalledAppInfo> {
        return try {
            val pm = context.packageManager
            val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
            }
            val resolved = pm.queryIntentActivities(mainIntent, PackageManager.MATCH_ALL)
            resolved
                .filter { it.activityInfo.packageName != context.packageName }
                .map { info ->
                    InstalledAppInfo(
                        label = info.loadLabel(pm).toString(),
                        packageName = info.activityInfo.packageName,
                        icon = runCatching { info.loadIcon(pm) }.getOrNull()
                    )
                }
                .distinctBy { it.packageName }
                .sortedBy { it.label.lowercase() }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun readDeviceTelemetry(): DeviceTelemetry {
        val batteryIntent = runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val batteryPercent = if (level >= 0 && scale > 0) (level * 100) / scale else 100
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = runCatching { cm.getNetworkCapabilities(cm.activeNetwork) }.getOrNull()
        val isOnline = isInternetAvailable()
        val networkStatus = when {
            !isOnline || caps == null -> "Offline"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile Data"
            else -> "Online"
        }

        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val curVol = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        val volPercent = (curVol * 100) / maxVol

        return DeviceTelemetry(
            batteryPercent = batteryPercent,
            isCharging = isCharging,
            networkStatus = networkStatus,
            isOnline = isOnline,
            mediaVolumePercent = volPercent,
            hasFlashlight = hasFlashlightHardware()
        )
    }

    fun launchPackage(packageName: String, label: String): ActionExecutionResult {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)
        return if (launchIntent != null) {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startSafeIntent(launchIntent, "OPEN_APP", "Opened $label")
        } else {
            ActionExecutionResult(false, "OPEN_APP", "Could not launch $label")
        }
    }

    fun executeAction(type: String, target: String, body: String): ActionExecutionResult {
        return when (type.uppercase()) {
            "NONE" -> ActionExecutionResult(true, "", "")
            "OPEN_APP" -> openMatchingApp(target)
            "OPEN_CAMERA" -> openCamera()
            "TORCH_ON" -> setFlashlight(true)
            "TORCH_OFF" -> setFlashlight(false)
            "VOLUME_UP" -> adjustVolume(AudioManager.ADJUST_RAISE)
            "VOLUME_DOWN" -> adjustVolume(AudioManager.ADJUST_LOWER)
            "VOLUME_MUTE" -> adjustVolume(AudioManager.ADJUST_MUTE)
            "SEND_SMS" -> openSmsComposer(target, body)
            "SEND_WHATSAPP" -> openWhatsAppMessage(target, body)
            "DIAL_NUMBER" -> openDialer(target)
            "SET_ALARM" -> setAlarm(target, body)
            "SET_TIMER" -> setTimer(target, body)
            "OPEN_WIFI_SETTINGS" -> openSettingsScreen(Settings.ACTION_WIFI_SETTINGS, "Wi-Fi Settings")
            "OPEN_BLUETOOTH_SETTINGS" -> openSettingsScreen(Settings.ACTION_BLUETOOTH_SETTINGS, "Bluetooth Settings")
            "OPEN_DISPLAY_SETTINGS" -> openSettingsScreen(Settings.ACTION_DISPLAY_SETTINGS, "Display Settings")
            "OPEN_LOCATION_SETTINGS" -> openSettingsScreen(Settings.ACTION_LOCATION_SOURCE_SETTINGS, "Location Settings")
            "OPEN_BATTERY_SETTINGS" -> openSettingsScreen(Settings.ACTION_BATTERY_SAVER_SETTINGS, "Battery Settings")
            "OPEN_SETTINGS" -> openSettingsScreen(Settings.ACTION_SETTINGS, "Phone Settings")
            "OPEN_MAPS" -> openMaps(target)
            "COPY_TEXT" -> copyToClipboard(body.ifBlank { target })
            "WEB_SEARCH" -> openWebSearch(target)
            "YOUTUBE_SEARCH" -> openYouTubeSearch(target)
            else -> ActionExecutionResult(false, type, "Unknown command: $type")
        }
    }

    private fun openMatchingApp(appQuery: String): ActionExecutionResult {
        val q = appQuery.trim().lowercase()
        if (q.isBlank()) return ActionExecutionResult(false, "OPEN_APP", "Which app should I open?")
        if (q.contains("setting")) return openSettingsScreen(Settings.ACTION_SETTINGS, "Phone Settings")
        if (q.contains("camera") || q.contains("कैमरा")) return openCamera()

        val apps = getInstalledLaunchableApps()
        val match = apps.firstOrNull { it.label.lowercase() == q }
            ?: apps.firstOrNull { it.label.lowercase().contains(q) }
            ?: apps.firstOrNull { q.contains(it.label.lowercase()) }
            ?: apps.firstOrNull { it.packageName.lowercase().contains(q.replace(" ", "")) }

        return if (match != null) {
            launchPackage(match.packageName, match.label)
        } else {
            ActionExecutionResult(false, "OPEN_APP", "App '$appQuery' is not installed on this phone.")
        }
    }

    private fun openCamera(): ActionExecutionResult {
        val camIntent = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val res = startSafeIntent(camIntent, "OPEN_CAMERA", "Opened Camera")
        if (res.success) return res
        return openMatchingApp("camera")
    }

    fun setFlashlight(enable: Boolean): ActionExecutionResult {
        return try {
            val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val cameraId = cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
            if (cameraId != null) {
                cm.setTorchMode(cameraId, enable)
                ActionExecutionResult(
                    true,
                    if (enable) "TORCH_ON" else "TORCH_OFF",
                    if (enable) "Flashlight turned ON" else "Flashlight turned OFF"
                )
            } else {
                ActionExecutionResult(false, "TORCH", "No flashlight hardware found on this device.")
            }
        } catch (e: Exception) {
            ActionExecutionResult(false, "TORCH", "Flashlight busy or unavailable: ${e.localizedMessage ?: "error"}")
        }
    }

    private fun adjustVolume(direction: Int): ActionExecutionResult {
        return try {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)
            val label = when (direction) {
                AudioManager.ADJUST_RAISE -> "Volume increased"
                AudioManager.ADJUST_LOWER -> "Volume decreased"
                else -> "Media muted"
            }
            ActionExecutionResult(true, "VOLUME", label)
        } catch (e: Exception) {
            ActionExecutionResult(false, "VOLUME", "Could not change volume: ${e.localizedMessage ?: "error"}")
        }
    }

    private fun openSmsComposer(phone: String, body: String): ActionExecutionResult {
        val cleanPhone = phone.filter { it.isDigit() || it == '+' }
        if (cleanPhone.isNotBlank()) {
            val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$cleanPhone")).apply {
                putExtra("sms_body", body)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val direct = startSafeIntent(intent, "SEND_SMS", "Opened SMS composer")
            if (direct.success) return direct
        }
        val fallback = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, body)
        }
        val chooser = Intent.createChooser(fallback, "Send SMS / Message").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return startSafeIntent(chooser, "SEND_SMS", "Opened message composer")
    }

    private fun openWhatsAppMessage(target: String, body: String): ActionExecutionResult {
        val cleanDigits = target.filter { it.isDigit() }
        if (cleanDigits.length >= 8) {
            val waUrlIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://api.whatsapp.com/send?phone=$cleanDigits&text=${Uri.encode(body)}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val res = startSafeIntent(waUrlIntent, "SEND_WHATSAPP", "Opened WhatsApp chat")
            if (res.success) return res
        }

        for (pkg in listOf("com.whatsapp", "com.whatsapp.w4b")) {
            val waPkgIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                setPackage(pkg)
                putExtra(Intent.EXTRA_TEXT, body)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val res = startSafeIntent(waPkgIntent, "SEND_WHATSAPP", "Opened WhatsApp")
            if (res.success) return res
        }

        val fallbackShare = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, body)
        }
        val chooser = Intent.createChooser(fallbackShare, "Send Message").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return startSafeIntent(chooser, "SEND_MESSAGE", "Opened message share sheet")
    }

    private fun openDialer(phone: String): ActionExecutionResult {
        val cleanPhone = phone.filter { it.isDigit() || it == '+' || it == '*' || it == '#' }
        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$cleanPhone")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return startSafeIntent(intent, "DIAL_NUMBER", "Opened phone dialer")
    }

    private fun setAlarm(timeStr: String, label: String): ActionExecutionResult {
        val parts = timeStr.trim().split(":")
        val hour = parts.getOrNull(0)?.filter { it.isDigit() }?.toIntOrNull()?.coerceIn(0, 23) ?: 7
        val minute = parts.getOrNull(1)?.filter { it.isDigit() }?.toIntOrNull()?.coerceIn(0, 59) ?: 0
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour)
            putExtra(AlarmClock.EXTRA_MINUTES, minute)
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            if (label.isNotBlank()) putExtra(AlarmClock.EXTRA_MESSAGE, label)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val res = startSafeIntent(intent, "SET_ALARM", String.format("Set alarm for %02d:%02d", hour, minute))
        if (res.success) return res
        return openMatchingApp("clock")
    }

    private fun setTimer(secondsStr: String, label: String): ActionExecutionResult {
        val seconds = secondsStr.filter { it.isDigit() }.toIntOrNull()?.coerceIn(1, 86400) ?: 60
        val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, seconds)
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            if (label.isNotBlank()) putExtra(AlarmClock.EXTRA_MESSAGE, label)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val res = startSafeIntent(intent, "SET_TIMER", "Started ${seconds}s timer")
        if (res.success) return res
        return openMatchingApp("clock")
    }

    private fun openSettingsScreen(action: String, label: String): ActionExecutionResult {
        val intent = Intent(action).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val res = startSafeIntent(intent, "SETTINGS", "Opened $label")
        if (res.success) return res
        // Fallback to general Android Settings if OEM doesn't expose specific sub-panel
        if (action != Settings.ACTION_SETTINGS) {
            return startSafeIntent(
                Intent(Settings.ACTION_SETTINGS).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) },
                "SETTINGS",
                "Opened Phone Settings"
            )
        }
        return res
    }

    private fun openMaps(query: String): ActionExecutionResult {
        val uri = if (query.isBlank()) {
            Uri.parse("geo:0,0")
        } else {
            Uri.parse("geo:0,0?q=${Uri.encode(query)}")
        }
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val res = startSafeIntent(intent, "OPEN_MAPS", "Opened Maps")
        if (res.success) return res
        return openWebSearch("maps $query")
    }

    private fun copyToClipboard(text: String): ActionExecutionResult {
        if (text.isBlank()) return ActionExecutionResult(false, "COPY_TEXT", "Nothing to copy")
        return try {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("Saarthi AI", text))
            ActionExecutionResult(true, "COPY_TEXT", "Copied to clipboard")
        } catch (e: Exception) {
            ActionExecutionResult(false, "COPY_TEXT", "Clipboard error")
        }
    }

    private fun openWebSearch(query: String): ActionExecutionResult {
        val intent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://www.google.com/search?q=${Uri.encode(query)}")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return startSafeIntent(intent, "WEB_SEARCH", "Searched Google for '$query'")
    }

    private fun openYouTubeSearch(query: String): ActionExecutionResult {
        val intent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://www.youtube.com/results?search_query=${Uri.encode(query)}")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return startSafeIntent(intent, "YOUTUBE_SEARCH", "Searched YouTube for '$query'")
    }

    private fun startSafeIntent(intent: Intent, badge: String, successMsg: String): ActionExecutionResult {
        return try {
            context.startActivity(intent)
            ActionExecutionResult(true, badge, successMsg)
        } catch (_: Exception) {
            ActionExecutionResult(false, badge, "No compatible app found for this action.")
        }
    }
}
