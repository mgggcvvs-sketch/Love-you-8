package com.example.device

data class LocalParsedCommand(
    val actionType: String,
    val target: String = "",
    val body: String = "",
    val replyText: String
)

/**
 * Fast, zero-network local command router for Hindi, Hinglish, and English phone controls.
 * Runs automatically when offline or as a fast fallback if cloud AI hits a network issue.
 */
object LocalCommandRouter {

    private val TIME_REGEX = Regex("\\b(\\d{1,2})[:.](\\d{2})\\b")
    private val HOUR_ONLY_REGEX = Regex("\\b(\\d{1,2})\\s*(am|pm|baje)?\\b", RegexOption.IGNORE_CASE)
    private val NUMBER_REGEX = Regex("(\\+?\\d[\\d\\s\\-]{6,15}\\d)")
    private val DIGITS_REGEX = Regex("\\b(\\d+)\\b")

    fun parse(rawInput: String): LocalParsedCommand? {
        val text = rawInput.trim()
        val lower = text.lowercase()
        if (lower.isBlank()) return null

        // 1. Flashlight / Torch
        if (lower.contains("torch") || lower.contains("flashlight") || lower.contains("फ्लैश") || lower.contains("टॉर्च")) {
            val turnOff = lower.contains("off") || lower.contains("band") || lower.contains("बंद") || lower.contains("stop")
            return if (turnOff) {
                LocalParsedCommand("TORCH_OFF", replyText = "टॉर्च बंद कर दी है। (Flashlight OFF)")
            } else {
                LocalParsedCommand("TORCH_ON", replyText = "टॉर्च चालू कर दी है। (Flashlight ON)")
            }
        }

        // 2. Volume controls
        if (lower.contains("volume") || lower.contains("आवाज़") || lower.contains("आवाज") || lower.contains("sound") || lower.contains("mute")) {
            return when {
                lower.contains("mute") || lower.contains("silent") || lower.contains("चुप") ->
                    LocalParsedCommand("VOLUME_MUTE", replyText = "वॉल्यूम म्यूट कर दिया है। (Muted)")
                lower.contains("down") || lower.contains("kam") || lower.contains("कम") || lower.contains("low") || lower.contains("decrease") ->
                    LocalParsedCommand("VOLUME_DOWN", replyText = "वॉल्यूम कम कर दिया है। (Volume Down)")
                else ->
                    LocalParsedCommand("VOLUME_UP", replyText = "वॉल्यूम बढ़ा दिया है। (Volume Up)")
            }
        }

        // 3. System Settings shortcuts
        if (lower.contains("wifi") || lower.contains("wi-fi") || lower.contains("वाई-फाई") || lower.contains("वाईफाई")) {
            return LocalParsedCommand("OPEN_WIFI_SETTINGS", replyText = "Wi-Fi सेटिंग्स खोल दी हैं।")
        }
        if (lower.contains("bluetooth") || lower.contains("ब्लूटूथ")) {
            return LocalParsedCommand("OPEN_BLUETOOTH_SETTINGS", replyText = "Bluetooth सेटिंग्स खोल दी हैं।")
        }
        if (lower.contains("brightness") || lower.contains("display") || lower.contains("ब्राइटनेस")) {
            return LocalParsedCommand("OPEN_DISPLAY_SETTINGS", replyText = "Display सेटिंग्स खोल दी हैं।")
        }
        if (lower.contains("battery") || lower.contains("बैटरी")) {
            return LocalParsedCommand("OPEN_BATTERY_SETTINGS", replyText = "Battery सेटिंग्स खोल दी हैं।")
        }
        if (lower.contains("location") || lower.contains("gps") || lower.contains("लोकेशन")) {
            return LocalParsedCommand("OPEN_LOCATION_SETTINGS", replyText = "Location सेटिंग्स खोल दी हैं।")
        }
        if (lower.contains("settings") || lower.contains("सेटिंग")) {
            return LocalParsedCommand("OPEN_SETTINGS", replyText = "फोन की Settings खोल दी हैं।")
        }

        // 4. Camera
        if (lower.contains("camera") || lower.contains("कैमरा") || lower.contains("photo khicho") || lower.contains("selfie")) {
            return LocalParsedCommand("OPEN_CAMERA", replyText = "कैमरा खोल दिया है।")
        }

        // 5. Alarm & Timer
        if (lower.contains("alarm") || lower.contains("अलार्म")) {
            val timeMatch = TIME_REGEX.find(lower)
            val targetTime = if (timeMatch != null) {
                val h = timeMatch.groupValues[1].toIntOrNull()?.coerceIn(0, 23) ?: 7
                val m = timeMatch.groupValues[2].toIntOrNull()?.coerceIn(0, 59) ?: 0
                String.format("%02d:%02d", h, m)
            } else {
                val hMatch = HOUR_ONLY_REGEX.find(lower)
                var h = hMatch?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 7
                val amPm = hMatch?.groupValues?.getOrNull(2)?.lowercase().orEmpty()
                if (amPm == "pm" && h in 1..11) h += 12
                String.format("%02d:00", h.coerceIn(0, 23))
            }
            return LocalParsedCommand("SET_ALARM", target = targetTime, body = "Saarthi Alarm", replyText = "$targetTime का अलार्म सेट कर रहा हूँ।")
        }

        if (lower.contains("timer") || lower.contains("टाइमर")) {
            val num = DIGITS_REGEX.find(lower)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 5
            val seconds = if (lower.contains("sec") || lower.contains("सेकंड")) num else num * 60
            return LocalParsedCommand("SET_TIMER", target = seconds.toString(), body = "Saarthi Timer", replyText = "${seconds} सेकंड का टाइमर लगा रहा हूँ।")
        }

        // 6. Dial / Call
        if (lower.startsWith("call ") || lower.contains("call kar") || lower.contains("फोन लगा") || lower.contains("कॉल कर")) {
            val phone = NUMBER_REGEX.find(text)?.value?.filter { it.isDigit() || it == '+' }.orEmpty()
            return LocalParsedCommand("DIAL_NUMBER", target = phone, replyText = if (phone.isNotBlank()) "$phone पर कॉल डायल कर रहा हूँ।" else "डायलर खोल दिया है।")
        }

        // 7. WhatsApp / SMS Message
        val wantsMessage = lower.contains("message") || lower.contains("msg") ||
            lower.contains("bhejo") || lower.contains("send") || lower.contains("likho") ||
            lower.contains("मैसेज") || lower.contains("भेजो")
        if ((lower.contains("whatsapp") || lower.contains("व्हाट्सएप")) && wantsMessage) {
            val phone = NUMBER_REGEX.find(text)?.value?.filter { it.isDigit() }.orEmpty()
            val body = text.replace(Regex("whatsapp|message|msg|bhejo|karo|send|likho|on|to|व्हाट्सएप|मैसेज|भेजो|करो", RegexOption.IGNORE_CASE), "").trim()
            return LocalParsedCommand("SEND_WHATSAPP", target = phone, body = body, replyText = "WhatsApp मैसेज तैयार करके खोल दिया है।")
        }
        if (lower.contains("sms") || lower.contains("message ") || lower.contains("मैसेज")) {
            val phone = NUMBER_REGEX.find(text)?.value?.filter { it.isDigit() || it == '+' }.orEmpty()
            val body = text.replace(Regex("sms|message|bhejo|karo|send|to|मैसेज|भेजो|करो", RegexOption.IGNORE_CASE), "").trim()
            return LocalParsedCommand("SEND_SMS", target = phone, body = body, replyText = "SMS मैसेज कंपोज़र खोल दिया है।")
        }

        // 8. Maps / Navigation
        if (lower.startsWith("navigate ") || lower.contains("directions to") || lower.contains("rasta dikhao") || lower.contains("maps ")) {
            val query = text.replace(Regex("navigate|directions to|rasta dikhao|maps|open", RegexOption.IGNORE_CASE), "").trim()
            return LocalParsedCommand("OPEN_MAPS", target = query, replyText = "Maps खोल रहा हूँ।")
        }

        // 9. YouTube / Google search
        if (lower.contains("youtube") && (lower.contains("search") || lower.contains("play") || lower.contains("चला") || lower.contains("खोज"))) {
            val query = text.replace(Regex("youtube|par|on|search|play|karo|chala|chalao|open|खोलो|चलाओ", RegexOption.IGNORE_CASE), "").trim()
            if (query.isNotBlank()) {
                return LocalParsedCommand("YOUTUBE_SEARCH", target = query, replyText = "YouTube पर '$query' खोज रहा हूँ।")
            }
        }
        if (lower.startsWith("search ") || lower.startsWith("google ")) {
            val query = text.replaceFirst(Regex("^(search|google)\\s+", RegexOption.IGNORE_CASE), "").trim()
            if (query.isNotBlank()) {
                return LocalParsedCommand("WEB_SEARCH", target = query, replyText = "Google पर '$query' खोज रहा हूँ।")
            }
        }

        // 10. Open / Launch any app ("open X", "X chalao", "X kholo", "launch X")
        val openPrefixes = listOf("open ", "launch ", "start ", "chala ", "chalao ", "kholo ")
        val openSuffixes = listOf(" chalao", " chala", " kholo", " khol", " open", " चलाओ", " खोलो", " चला")
        var appTarget: String? = null
        for (prefix in openPrefixes) {
            if (lower.startsWith(prefix)) {
                appTarget = text.substring(prefix.length).trim()
                break
            }
        }
        if (appTarget == null) {
            for (suffix in openSuffixes) {
                if (lower.endsWith(suffix)) {
                    appTarget = text.substring(0, text.length - suffix.length).trim()
                    break
                }
            }
        }
        if (!appTarget.isNullOrBlank()) {
            return LocalParsedCommand("OPEN_APP", target = appTarget, replyText = "$appTarget खोलने की कोशिश कर रहा हूँ।")
        }

        return null
    }
}
