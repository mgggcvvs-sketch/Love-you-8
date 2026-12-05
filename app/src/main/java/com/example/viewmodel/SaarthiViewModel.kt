package com.example.viewmodel

import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.SaarthiAiEngine
import com.example.ai.SaarthiTurnResult
import com.example.data.SaarthiRepository
import com.example.device.LocalCommandRouter
import com.example.model.AppBlueprint
import com.example.model.ChatMessage
import com.example.model.FinanceEntry
import com.example.model.FinanceEntryType
import com.example.model.MemoryCategory
import com.example.model.MemoryItem
import com.example.model.MentorTone
import com.example.model.PreferredLanguage
import com.example.model.TaskItem
import com.example.model.TaskPriority
import com.example.model.UiState
import com.example.model.UserProfile
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "SaarthiViewModel"
private const val STOP_TIMEOUT_MILLIS = 5000L

data class PendingDeviceAction(
    val type: String,
    val target: String,
    val body: String
)

class SaarthiViewModel(
    private val repository: SaarthiRepository,
    private val aiEngine: SaarthiAiEngine,
    private val currentUserId: String,
    private val userDisplayName: String,
    private val isOnline: () -> Boolean = { true }
) : ViewModel() {

    private fun <T> Flow<T>.toUiStateFlow(errorLabel: String): StateFlow<UiState<T>> =
        map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, errorLabel, rootError)
                emit(UiState.Error(rootError.message ?: errorLabel))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val profileState: StateFlow<UiState<UserProfile?>> =
        repository.observeProfile(currentUserId).toUiStateFlow("Failed to load profile")

    val memoriesState: StateFlow<UiState<List<MemoryItem>>> =
        repository.observeMemories(currentUserId).toUiStateFlow("Failed to load memories")

    val messagesState: StateFlow<UiState<List<ChatMessage>>> =
        repository.observeMessages(currentUserId).toUiStateFlow("Failed to load messages")

    val tasksState: StateFlow<UiState<List<TaskItem>>> =
        repository.observeTasks(currentUserId).toUiStateFlow("Failed to load tasks")

    val financeState: StateFlow<UiState<List<FinanceEntry>>> =
        repository.observeFinanceEntries(currentUserId).toUiStateFlow("Failed to load finance log")

    val blueprintsState: StateFlow<UiState<List<AppBlueprint>>> =
        repository.observeBlueprints(currentUserId).toUiStateFlow("Failed to load blueprints")

    private val _isAiThinking = MutableStateFlow(false)
    val isAiThinking: StateFlow<Boolean> = _isAiThinking.asStateFlow()

    private val _aiError = MutableStateFlow<String?>(null)
    val aiError: StateFlow<String?> = _aiError.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _ttsEnabled = MutableStateFlow(true)
    val ttsEnabled: StateFlow<Boolean> = _ttsEnabled.asStateFlow()

    private val _isGeneratingBlueprint = MutableStateFlow(false)
    val isGeneratingBlueprint: StateFlow<Boolean> = _isGeneratingBlueprint.asStateFlow()

    private val _moneyAdvice = MutableStateFlow<String?>(null)
    val moneyAdvice: StateFlow<String?> = _moneyAdvice.asStateFlow()

    private val _isAnalyzingMoney = MutableStateFlow(false)
    val isAnalyzingMoney: StateFlow<Boolean> = _isAnalyzingMoney.asStateFlow()

    private val _speakEvents = MutableSharedFlow<Pair<String, String>>(extraBufferCapacity = 4)
    val speakEvents: SharedFlow<Pair<String, String>> = _speakEvents.asSharedFlow()

    private val _deviceActionEvents = MutableSharedFlow<PendingDeviceAction>(extraBufferCapacity = 4)
    val deviceActionEvents: SharedFlow<PendingDeviceAction> = _deviceActionEvents.asSharedFlow()

    private var checkInTriggeredForSession = false

    init {
        initializeSessionAndProactiveCheckIn()
    }

    fun toggleTts() {
        _ttsEnabled.value = !_ttsEnabled.value
    }

    fun dismissError() {
        _aiError.value = null
    }

    fun dismissBanner() {
        _statusBanner.value = null
    }

    fun updateLanguage(language: PreferredLanguage) {
        viewModelScope.launch {
            repository.updateProfilePreferences(currentUserId, language = language)
                .onFailure { _aiError.value = it.localizedMessage ?: "Failed to update language." }
        }
    }

    fun updateMentorTone(tone: MentorTone) {
        viewModelScope.launch {
            repository.updateProfilePreferences(currentUserId, mentorTone = tone)
                .onFailure { _aiError.value = it.localizedMessage ?: "Failed to update mentor tone." }
        }
    }

    private fun initializeSessionAndProactiveCheckIn() {
        if (checkInTriggeredForSession) return
        checkInTriggeredForSession = true
        viewModelScope.launch {
            val profileResult = repository.getOrInitProfile(currentUserId, userDisplayName)
            val profile = profileResult.getOrNull() ?: return@launch

            val nowMs = System.currentTimeMillis()
            val lastActiveMs = profile.lastActiveEpochMs
            val isFirstLaunch = profile.totalCheckIns == 0L
            val elapsedMinutes = if (lastActiveMs > 0L) ((nowMs - lastActiveMs) / 60_000L).coerceAtLeast(0L) else 0L

            val shouldSpeakProactively = isFirstLaunch || elapsedMinutes >= 1L
            if (!shouldSpeakProactively) {
                repository.updateProfilePreferences(currentUserId, lastActiveEpochMs = nowMs)
                return@launch
            }

            val lang = PreferredLanguage.fromRaw(profile.preferredLanguage)
            val tone = MentorTone.fromRaw(profile.mentorTone)

            if (!isOnline()) {
                val offlineGreeting = if (isFirstLaunch) {
                    "नमस्ते ${profile.displayName}! मैं Saarthi AI हूँ। अभी आपका इंटरनेट बंद है, लेकिन ऑफलाइन में भी आप Phone Control, टॉर्च, ऐप्स, Memory और Tasks चला सकते हैं।"
                } else {
                    "आपने ${elapsedMinutes} मिनट बाद खोला — कहाँ थे और क्या कर रहे थे? अभी इंटरनेट बंद दिख रहा है, ऑनलाइन आते ही पूरी AI बातचीत शुरू हो जाएगी।"
                }
                repository.addMessage(
                    userId = currentUserId,
                    role = "MODEL",
                    text = offlineGreeting,
                    actionLabel = "OFFLINE_CHECKIN"
                )
                repository.updateProfilePreferences(
                    userId = currentUserId,
                    lastActiveEpochMs = nowMs,
                    totalCheckIns = profile.totalCheckIns + 1L
                )
                if (_ttsEnabled.value) {
                    _speakEvents.tryEmit(offlineGreeting to lang.localeTag)
                }
                return@launch
            }

            _isAiThinking.value = true
            try {
                val memories = runCatching { repository.observeMemories(currentUserId).first() }.getOrDefault(emptyList())
                val tasks = runCatching { repository.observeTasks(currentUserId).first() }.getOrDefault(emptyList())
                val messages = runCatching { repository.observeMessages(currentUserId).first() }.getOrDefault(emptyList())

                val greeting = aiEngine.generateProactiveCheckIn(
                    userName = profile.displayName,
                    elapsedMinutes = elapsedMinutes,
                    isFirstLaunch = isFirstLaunch,
                    language = lang,
                    tone = tone,
                    memories = memories,
                    tasks = tasks,
                    recentMessages = messages
                )

                if (greeting.isNotBlank()) {
                    repository.addMessage(
                        userId = currentUserId,
                        role = "MODEL",
                        text = greeting,
                        actionLabel = if (isFirstLaunch) "WELCOME_CHECKIN" else "PROACTIVE_CHECKIN"
                    )
                    repository.updateProfilePreferences(
                        userId = currentUserId,
                        lastActiveEpochMs = nowMs,
                        totalCheckIns = profile.totalCheckIns + 1L
                    )
                    if (_ttsEnabled.value) {
                        _speakEvents.tryEmit(greeting to lang.localeTag)
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Proactive check-in timed out", e)
                _aiError.value = "नेटवर्क धीमा है — Saarthi check-in समय पर पूरा नहीं हुआ। नीचे से फिर कोशिश करें।"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Proactive check-in failed", e)
                _aiError.value = e.localizedMessage ?: "Failed to connect to Saarthi AI."
            } finally {
                _isAiThinking.value = false
            }
        }
    }

    fun triggerManualCheckIn() {
        checkInTriggeredForSession = false
        initializeSessionAndProactiveCheckIn()
    }

    fun sendUserMessage(
        text: String,
        attachedBitmap: Bitmap?,
        installedAppNames: List<String>
    ) {
        val cleanText = text.trim()
        if (cleanText.isBlank() && attachedBitmap == null) return
        val promptForDisplay = if (cleanText.isNotBlank()) cleanText else "Analyze this photo."

        viewModelScope.launch {
            _aiError.value = null
            _isAiThinking.value = true
            try {
                val userSave = repository.addMessage(
                    userId = currentUserId,
                    role = "USER",
                    text = promptForDisplay,
                    actionLabel = if (attachedBitmap != null) "VISION_ATTACHED" else null
                )
                if (userSave.isFailure) {
                    _aiError.value = userSave.exceptionOrNull()?.localizedMessage ?: "Could not save message."
                    return@launch
                }

                val profile = (profileState.value as? UiState.Success)?.data
                val lang = PreferredLanguage.fromRaw(profile?.preferredLanguage)
                val tone = MentorTone.fromRaw(profile?.mentorTone)

                // Offline resilience: execute phone control locally without failing!
                if (!isOnline()) {
                    val localCmd = LocalCommandRouter.parse(promptForDisplay)
                    if (localCmd != null) {
                        repository.addMessage(
                            userId = currentUserId,
                            role = "MODEL",
                            text = localCmd.replyText,
                            actionLabel = localCmd.actionType
                        )
                        if (_ttsEnabled.value) {
                            _speakEvents.tryEmit(localCmd.replyText to lang.localeTag)
                        }
                        _deviceActionEvents.tryEmit(
                            PendingDeviceAction(localCmd.actionType, localCmd.target, localCmd.body)
                        )
                    } else {
                        val offlineNotice = "इंटरनेट कनेक्शन बंद है। ऑनलाइन चैट के लिए Wi-Fi या Mobile Data चालू करें — तब तक Control टैब और डायरेक्ट कमांड ('टॉर्च ऑन', 'YouTube खोलो', 'अलार्म 7 बजे') ऑफलाइन भी काम करेंगे।"
                        repository.addMessage(
                            userId = currentUserId,
                            role = "MODEL",
                            text = offlineNotice,
                            actionLabel = "OFFLINE_MODE"
                        )
                        if (_ttsEnabled.value) {
                            _speakEvents.tryEmit(offlineNotice to lang.localeTag)
                        }
                    }
                    return@launch
                }

                val memories = (memoriesState.value as? UiState.Success)?.data.orEmpty()
                val tasks = (tasksState.value as? UiState.Success)?.data.orEmpty()
                val messages = (messagesState.value as? UiState.Success)?.data.orEmpty()

                val turn: SaarthiTurnResult = aiEngine.sendTurn(
                    userPrompt = promptForDisplay,
                    attachedBitmap = attachedBitmap,
                    userName = profile?.displayName ?: userDisplayName,
                    language = lang,
                    tone = tone,
                    memories = memories,
                    tasks = tasks,
                    recentMessages = messages,
                    installedAppNames = installedAppNames
                )

                val actionBadge = turn.deviceActionType.takeIf { it != "NONE" && it.isNotBlank() }

                repository.addMessage(
                    userId = currentUserId,
                    role = "MODEL",
                    text = turn.reply,
                    actionLabel = actionBadge
                )

                if (turn.saveMemoryTitle.isNotBlank() && turn.saveMemoryDetail.isNotBlank()) {
                    repository.addMemory(
                        userId = currentUserId,
                        title = turn.saveMemoryTitle,
                        detail = turn.saveMemoryDetail,
                        category = turn.saveMemoryCategory,
                        importance = 4L
                    )
                    _statusBanner.value = "Saved memory: ${turn.saveMemoryTitle}"
                }

                if (turn.createTaskTitle.isNotBlank()) {
                    repository.addTask(
                        userId = currentUserId,
                        title = turn.createTaskTitle,
                        priority = turn.createTaskPriority
                    )
                }

                repository.updateProfilePreferences(
                    userId = currentUserId,
                    lastActiveEpochMs = System.currentTimeMillis()
                )

                if (_ttsEnabled.value) {
                    _speakEvents.tryEmit(turn.reply to lang.localeTag)
                }

                if (actionBadge != null) {
                    _deviceActionEvents.tryEmit(
                        PendingDeviceAction(
                            type = turn.deviceActionType,
                            target = turn.actionTarget,
                            body = turn.actionBody
                        )
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Chat turn timed out", e)
                // If user asked a device command, still run it locally on timeout!
                val localFallback = LocalCommandRouter.parse(promptForDisplay)
                if (localFallback != null) {
                    repository.addMessage(
                        userId = currentUserId,
                        role = "MODEL",
                        text = localFallback.replyText,
                        actionLabel = localFallback.actionType
                    )
                    _deviceActionEvents.tryEmit(
                        PendingDeviceAction(localFallback.actionType, localFallback.target, localFallback.body)
                    )
                } else {
                    _aiError.value = "इंटरनेट धीमा होने से जवाब समय पर नहीं आया। कृपया फिर प्रयास करें।"
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Chat turn failed", e)
                val localFallback = LocalCommandRouter.parse(promptForDisplay)
                if (localFallback != null) {
                    repository.addMessage(
                        userId = currentUserId,
                        role = "MODEL",
                        text = localFallback.replyText,
                        actionLabel = localFallback.actionType
                    )
                    _deviceActionEvents.tryEmit(
                        PendingDeviceAction(localFallback.actionType, localFallback.target, localFallback.body)
                    )
                } else {
                    _aiError.value = e.localizedMessage ?: "Saarthi AI error occurred."
                }
            } finally {
                _isAiThinking.value = false
            }
        }
    }

    fun addManualMemory(title: String, detail: String, category: MemoryCategory) {
        viewModelScope.launch {
            repository.addMemory(currentUserId, title, detail, category, importance = 4L)
                .onSuccess { _statusBanner.value = "Memory saved forever." }
                .onFailure { _aiError.value = it.localizedMessage ?: "Failed to save memory." }
        }
    }

    fun deleteMemory(memoryId: String) {
        viewModelScope.launch {
            repository.deleteMemory(currentUserId, memoryId)
                .onFailure { _aiError.value = it.localizedMessage ?: "Failed to delete memory." }
        }
    }

    fun addTask(title: String, note: String?, priority: TaskPriority) {
        viewModelScope.launch {
            repository.addTask(currentUserId, title, note, priority)
                .onFailure { _aiError.value = it.localizedMessage ?: "Failed to create task." }
        }
    }

    fun toggleTask(taskId: String, completed: Boolean) {
        viewModelScope.launch {
            repository.toggleTaskCompleted(currentUserId, taskId, completed)
                .onFailure { _aiError.value = it.localizedMessage ?: "Failed to update task." }
        }
    }

    fun deleteTask(taskId: String) {
        viewModelScope.launch {
            repository.deleteTask(currentUserId, taskId)
                .onFailure { _aiError.value = it.localizedMessage ?: "Failed to delete task." }
        }
    }

    fun addFinanceEntry(title: String, amountInr: Long, type: FinanceEntryType) {
        viewModelScope.launch {
            repository.addFinanceEntry(currentUserId, title, amountInr, type)
                .onFailure { _aiError.value = it.localizedMessage ?: "Failed to log finance entry." }
        }
    }

    fun deleteFinanceEntry(entryId: String) {
        viewModelScope.launch {
            repository.deleteFinanceEntry(currentUserId, entryId)
                .onFailure { _aiError.value = it.localizedMessage ?: "Failed to delete entry." }
        }
    }

    fun analyzeMoney(question: String) {
        if (!isOnline()) {
            _aiError.value = "पैसे का AI विश्लेषण करने के लिए इंटरनेट ऑन करें।"
            return
        }
        val cleanQ = question.trim().ifBlank { "Where can I cut expenses and earn more this month?" }
        viewModelScope.launch {
            _isAnalyzingMoney.value = true
            _aiError.value = null
            try {
                val profile = (profileState.value as? UiState.Success)?.data
                val lang = PreferredLanguage.fromRaw(profile?.preferredLanguage)
                val tone = MentorTone.fromRaw(profile?.mentorTone)
                val entries = (financeState.value as? UiState.Success)?.data.orEmpty()

                val advice = aiEngine.generateMoneyCoaching(entries, cleanQ, lang, tone)
                _moneyAdvice.value = advice
            } catch (e: TimeoutCancellationException) {
                _aiError.value = "Money analysis timed out. Please try again."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Money coaching failed", e)
                _aiError.value = e.localizedMessage ?: "Failed to analyze finances."
            } finally {
                _isAnalyzingMoney.value = false
            }
        }
    }

    fun generateAndSaveBlueprint(ideaPrompt: String) {
        if (!isOnline()) {
            _aiError.value = "नया ऐप ब्लूप्रिंट बनाने के लिए इंटरनेट ऑन करें।"
            return
        }
        val cleanIdea = ideaPrompt.trim()
        if (cleanIdea.isBlank()) return
        viewModelScope.launch {
            _isGeneratingBlueprint.value = true
            _aiError.value = null
            try {
                val profile = (profileState.value as? UiState.Success)?.data
                val lang = PreferredLanguage.fromRaw(profile?.preferredLanguage)
                val bp = aiEngine.generateAppBlueprint(cleanIdea, lang)
                repository.addBlueprint(
                    userId = currentUserId,
                    appName = bp.appName,
                    summary = bp.summary,
                    featuresText = bp.featuresText,
                    techPlan = bp.techPlan
                ).onSuccess {
                    _statusBanner.value = "Created blueprint: ${bp.appName}"
                }.onFailure {
                    _aiError.value = it.localizedMessage ?: "Failed to save blueprint."
                }
            } catch (e: TimeoutCancellationException) {
                _aiError.value = "Blueprint generation timed out. Please try again."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Blueprint generation failed", e)
                _aiError.value = e.localizedMessage ?: "Failed to build app blueprint."
            } finally {
                _isGeneratingBlueprint.value = false
            }
        }
    }

    fun deleteBlueprint(blueprintId: String) {
        viewModelScope.launch {
            repository.deleteBlueprint(currentUserId, blueprintId)
                .onFailure { _aiError.value = it.localizedMessage ?: "Failed to delete blueprint." }
        }
    }
}
