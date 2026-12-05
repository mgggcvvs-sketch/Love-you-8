package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.model.ChatMessage
import com.example.model.FinanceEntry
import com.example.model.MemoryCategory
import com.example.model.MemoryItem
import com.example.model.MentorTone
import com.example.model.PreferredLanguage
import com.example.model.TaskItem
import com.example.model.TaskPriority
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "SaarthiAiEngine"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class SaarthiTurnResult(
    val reply: String,
    val deviceActionType: String,
    val actionTarget: String,
    val actionBody: String,
    val saveMemoryTitle: String,
    val saveMemoryDetail: String,
    val saveMemoryCategory: MemoryCategory,
    val createTaskTitle: String,
    val createTaskPriority: TaskPriority
)

data class GeneratedBlueprint(
    val appName: String,
    val summary: String,
    val featuresText: String,
    val techPlan: String
)

class SaarthiAiEngine {

    private val assistantSchema = Schema.obj(
        properties = mapOf(
            "reply" to Schema.string(
                description = "Conversational reply to the user in their preferred language (Hinglish, Hindi, or English). Be warm, smart, remember past facts, and honestly correct them if they are wasting time or making a bad decision."
            ),
            "deviceActionType" to Schema.enumeration(
                values = listOf(
                    "NONE",
                    "OPEN_APP",
                    "OPEN_CAMERA",
                    "SEND_SMS",
                    "SEND_WHATSAPP",
                    "DIAL_NUMBER",
                    "TORCH_ON",
                    "TORCH_OFF",
                    "VOLUME_UP",
                    "VOLUME_DOWN",
                    "VOLUME_MUTE",
                    "SET_ALARM",
                    "SET_TIMER",
                    "OPEN_WIFI_SETTINGS",
                    "OPEN_BLUETOOTH_SETTINGS",
                    "OPEN_DISPLAY_SETTINGS",
                    "OPEN_LOCATION_SETTINGS",
                    "OPEN_BATTERY_SETTINGS",
                    "OPEN_SETTINGS",
                    "OPEN_MAPS",
                    "COPY_TEXT",
                    "WEB_SEARCH",
                    "YOUTUBE_SEARCH"
                ),
                description = "Phone control action to execute immediately if requested, else NONE."
            ),
            "actionTarget" to Schema.string(
                description = "Target for the action: app name (e.g. YouTube, WhatsApp, Chrome), phone number, search query, HH:MM for alarm, or seconds for timer. Empty string if not applicable."
            ),
            "actionBody" to Schema.string(
                description = "Message body for SMS/WhatsApp or label for alarm. Empty string if not applicable."
            ),
            "saveMemoryTitle" to Schema.string(
                description = "Short title if the user shared an important personal fact, goal, habit, money rule, or mistake to remember long-term. Empty string if nothing new to store."
            ),
            "saveMemoryDetail" to Schema.string(
                description = "Concise detail to remember across sessions. Empty string if saveMemoryTitle is empty."
            ),
            "saveMemoryCategory" to Schema.enumeration(
                values = listOf("PERSONAL", "GOAL", "HABIT", "MONEY", "CORRECTION", "REMINDER"),
                description = "Category of the memory if saving one."
            ),
            "createTaskTitle" to Schema.string(
                description = "Short actionable task title if the user asked to track a todo or agreed on a next step. Empty string if none."
            ),
            "createTaskPriority" to Schema.enumeration(
                values = listOf("HIGH", "MEDIUM", "LOW"),
                description = "Priority of the task if created."
            )
        )
    )

    private val blueprintSchema = Schema.obj(
        properties = mapOf(
            "appName" to Schema.string(description = "Catchy 1-3 word app name."),
            "summary" to Schema.string(description = "Clear summary of what the app does and who it helps, in user's language."),
            "featuresText" to Schema.string(description = "Numbered A-to-Z feature list and user flow."),
            "techPlan" to Schema.string(description = "Practical Android Kotlin / Jetpack Compose / Firebase architecture and APK launch steps.")
        )
    )

    private fun assistantConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = assistantSchema
        maxOutputTokens = 4096
        thinkingConfig = com.google.firebase.ai.type.thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun blueprintConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = blueprintSchema
        maxOutputTokens = 4096
        thinkingConfig = com.google.firebase.ai.type.thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun textConfig(level: ThinkingLevel) = generationConfig {
        maxOutputTokens = 2048
        thinkingConfig = com.google.firebase.ai.type.thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryAssistantModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = assistantConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackAssistantModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = assistantConfig(ThinkingLevel.MINIMAL)
        )
    }

    private val primaryBlueprintModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = blueprintConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackBlueprintModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = blueprintConfig(ThinkingLevel.MINIMAL)
        )
    }

    private val primaryTextModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = textConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackTextModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = textConfig(ThinkingLevel.MINIMAL)
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    private fun languageInstruction(language: PreferredLanguage, tone: MentorTone): String {
        val langRule = when (language) {
            PreferredLanguage.HINGLISH -> "Reply naturally in conversational Hinglish (mix of simple Hindi in Devanagari or Romanized Hindi and clear English, matching the user's style)."
            PreferredLanguage.HINDI -> "Reply in clear, natural Hindi (Devanagari script) with simple everyday words."
            PreferredLanguage.ENGLISH -> "Reply in crisp, clear English while still understanding Hindi/Hinglish commands."
        }
        val toneRule = when (tone) {
            MentorTone.STRICT -> "Be a bold, no-nonsense personal mentor: directly point out procrastination, wasted time, or bad habits and push the user to do better."
            MentorTone.GENTLE -> "Be a warm, encouraging elder-sibling mentor: gently explain mistakes and guide the user onto the right path."
            MentorTone.BALANCED -> "Be a smart, caring, honest personal companion & mentor: friendly yet firm when the user makes a mistake or wastes time."
        }
        return "$langRule $toneRule"
    }

    private fun buildContextBlock(
        userName: String,
        memories: List<MemoryItem>,
        tasks: List<TaskItem>,
        recentMessages: List<ChatMessage>,
        installedAppNames: List<String>
    ): String {
        val memoryText = if (memories.isEmpty()) {
            "No saved long-term memories yet."
        } else {
            memories.take(20).joinToString("\n") {
                "- [${it.category}] ${it.title}: ${it.detail}"
            }
        }
        val taskText = if (tasks.isEmpty()) {
            "No active tasks."
        } else {
            tasks.filter { !it.completed }.take(10).joinToString("\n") {
                "- (${it.priority}) ${it.title}"
            }.ifBlank { "All tasks completed!" }
        }
        val historyText = if (recentMessages.isEmpty()) {
            "No prior messages."
        } else {
            recentMessages.takeLast(12).joinToString("\n") {
                "${it.role}: ${it.text.take(260)}"
            }
        }
        val appsText = installedAppNames.take(35).joinToString(", ")

        return """
            User Name: $userName
            Long-Term Memories (oldest & newest facts to ALWAYS remember):
            $memoryText

            Pending Tasks & Goals:
            $taskText

            Installed Phone Apps Available to Launch:
            $appsText

            Recent Conversation History:
            $historyText
        """.trimIndent()
    }

    suspend fun generateProactiveCheckIn(
        userName: String,
        elapsedMinutes: Long,
        isFirstLaunch: Boolean,
        language: PreferredLanguage,
        tone: MentorTone,
        memories: List<MemoryItem>,
        tasks: List<TaskItem>,
        recentMessages: List<ChatMessage>
    ): String {
        val gapDescription = when {
            isFirstLaunch -> "First time opening the app"
            elapsedMinutes < 2 -> "Less than 2 minutes since last check-in"
            elapsedMinutes < 60 -> "$elapsedMinutes minutes since last opened"
            elapsedMinutes < 1440 -> "${elapsedMinutes / 60} hours (${elapsedMinutes % 60} min) since last opened"
            else -> "${elapsedMinutes / 1440} days since last opened"
        }

        val contextBlock = buildContextBlock(userName, memories, tasks, recentMessages, emptyList())
        val prompt = """
            You are Saarthi AI, the user's personal A-to-Z AI companion, phone controller, and life mentor.
            ${languageInstruction(language, tone)}

            Time away: $gapDescription.

            Context:
            $contextBlock

            Task:
            Generate a proactive opening greeting BEFORE the user speaks!
            - If this is NOT the first launch, ask them directly in a caring but observant tone why they took so long ("आपने इतना टाइम क्यों लगा दिया? कहाँ थे और क्या कर रहे थे?"), referencing the real time gap ($gapDescription).
            - Mention 1 specific remembered goal, pending task, or past conversation if available, and ask if they stayed on track or got distracted.
            - If this IS the first launch, warmly introduce yourself as Saarthi AI, tell them you will remember their oldest-to-newest talks, control their phone, help with money/apps, and keep them on the right path—and ask what they are working on right now.
            - Keep it punchy (2 to 4 sentences), human, and direct. Do not use markdown headers or JSON.
        """.trimIndent()

        return runWithFallback(primaryTextModel, fallbackTextModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) buffer.append(delta)
            }
            buffer.toString().trim()
        }
    }

    suspend fun sendTurn(
        userPrompt: String,
        attachedBitmap: Bitmap?,
        userName: String,
        language: PreferredLanguage,
        tone: MentorTone,
        memories: List<MemoryItem>,
        tasks: List<TaskItem>,
        recentMessages: List<ChatMessage>,
        installedAppNames: List<String>
    ): SaarthiTurnResult {
        val contextBlock = buildContextBlock(userName, memories, tasks, recentMessages, installedAppNames)
        val systemPrompt = """
            You are Saarthi AI, an all-in-one personal AI assistant, phone controller, memory keeper, money coach, and app architect.
            ${languageInstruction(language, tone)}

            Capabilities & Rules:
            1. Phone Control: If the user asks to open an app ("YouTube chalao", "open WhatsApp"), open camera ("camera kholo"), toggle flashlight ("torch on/off"), send SMS/WhatsApp ("message kar"), dial a number, change volume, set alarm/timer, open Wi-Fi/Bluetooth/Display/Location/Battery/Settings, open Maps/navigation ("rasta dikhao"), copy text ("COPY_TEXT"), or search Google/YouTube, fill `deviceActionType`, `actionTarget`, and `actionBody` accurately.
               - For SET_ALARM, put 24h time like "06:30" in `actionTarget`.
               - For SET_TIMER, put total seconds as digits like "300" in `actionTarget`.
               - For SEND_SMS / DIAL_NUMBER, put phone number (if given, else empty) in `actionTarget` and message text in `actionBody`.
               - For SEND_WHATSAPP, put message text in `actionBody` and optional phone/contact in `actionTarget`.
               - For OPEN_MAPS, put destination/place in `actionTarget`. For COPY_TEXT, put exact text to copy in `actionBody` (or `actionTarget`).
            2. Long-Term Memory: If the user tells you something personal, a preference, a promise, a money goal, a habit, or admits a mistake you should remember forever, set `saveMemoryTitle`, `saveMemoryDetail`, and `saveMemoryCategory`. Otherwise leave `saveMemoryTitle` as "".
            3. Honest Guidance: If the user mentions doing something harmful, dishonest, wasteful, or unproductive, clearly explain why it's wrong and guide them to a better choice.
            4. Tasks: If the user commits to doing something, set `createTaskTitle` and `createTaskPriority`. Otherwise leave `createTaskTitle` as "".
            5. Money & App Requests: Give concrete, practical, honest steps (no get-rich-quick scams). If an image is attached, analyze it thoroughly.

            Context:
            $contextBlock

            User Message:
            $userPrompt
        """.trimIndent()

        val rawJson = runWithFallback(primaryAssistantModel, fallbackAssistantModel) { model ->
            val buffer = StringBuilder()
            val stream = if (attachedBitmap != null) {
                val inputContent = content {
                    image(attachedBitmap)
                    text(systemPrompt)
                }
                model.generateContentStream(inputContent)
            } else {
                model.generateContentStream(systemPrompt)
            }
            stream.collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) buffer.append(delta)
            }
            buffer.toString()
        }

        if (rawJson.isBlank()) {
            throw IllegalStateException("Saarthi AI returned an empty response.")
        }

        val json = JSONObject(rawJson)
        return SaarthiTurnResult(
            reply = json.optString("reply", "").ifBlank { "Done!" },
            deviceActionType = json.optString("deviceActionType", "NONE"),
            actionTarget = json.optString("actionTarget", ""),
            actionBody = json.optString("actionBody", ""),
            saveMemoryTitle = json.optString("saveMemoryTitle", ""),
            saveMemoryDetail = json.optString("saveMemoryDetail", ""),
            saveMemoryCategory = MemoryCategory.fromRaw(json.optString("saveMemoryCategory", "PERSONAL")),
            createTaskTitle = json.optString("createTaskTitle", ""),
            createTaskPriority = TaskPriority.fromRaw(json.optString("createTaskPriority", "MEDIUM"))
        )
    }

    suspend fun generateAppBlueprint(
        ideaPrompt: String,
        language: PreferredLanguage
    ): GeneratedBlueprint {
        val langNote = when (language) {
            PreferredLanguage.HINGLISH -> "Write summary and features in clear Hinglish."
            PreferredLanguage.HINDI -> "Write summary and features in clear Hindi."
            PreferredLanguage.ENGLISH -> "Write summary and features in clear English."
        }
        val prompt = """
            You are Saarthi AI's Senior App Architect.
            $langNote
            Design a complete, practical, installable Android/mobile app blueprint for this user idea:
            "$ideaPrompt"
        """.trimIndent()

        val rawJson = runWithFallback(primaryBlueprintModel, fallbackBlueprintModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) buffer.append(delta)
            }
            buffer.toString()
        }
        if (rawJson.isBlank()) throw IllegalStateException("Blueprint generation returned empty response.")
        val json = JSONObject(rawJson)
        return GeneratedBlueprint(
            appName = json.optString("appName", "Custom App"),
            summary = json.optString("summary", ""),
            featuresText = json.optString("featuresText", ""),
            techPlan = json.optString("techPlan", "")
        )
    }

    suspend fun generateMoneyCoaching(
        entries: List<FinanceEntry>,
        userGoalQuestion: String,
        language: PreferredLanguage,
        tone: MentorTone
    ): String {
        val ledger = if (entries.isEmpty()) {
            "No income/expense entries logged yet."
        } else {
            entries.take(25).joinToString("\n") {
                "- [${it.entryType}] ${it.title}: ₹${it.amountInr}"
            }
        }
        val prompt = """
            You are Saarthi AI's Practical Money & Wealth Mentor.
            ${languageInstruction(language, tone)}
            Analyze the user's financial entries and question, expose wasteful spending honestly, and give 3-5 realistic ways to cut expenses, save daily, and build genuine skills/income.
            
            User Ledger:
            $ledger

            User Question:
            $userGoalQuestion
        """.trimIndent()

        return runWithFallback(primaryTextModel, fallbackTextModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) buffer.append(delta)
            }
            buffer.toString().trim()
        }
    }
}
