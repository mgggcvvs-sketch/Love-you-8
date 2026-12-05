package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class PreferredLanguage(val label: String, val localeTag: String) {
    HINGLISH("Hinglish", "hi-IN"),
    HINDI("हिन्दी", "hi-IN"),
    ENGLISH("English", "en-IN");

    companion object {
        fun fromRaw(raw: String?): PreferredLanguage =
            entries.firstOrNull { it.name == raw } ?: HINGLISH
    }
}

enum class MentorTone(val label: String) {
    BALANCED("Balanced"),
    STRICT("Strict Mentor"),
    GENTLE("Supportive");

    companion object {
        fun fromRaw(raw: String?): MentorTone =
            entries.firstOrNull { it.name == raw } ?: BALANCED
    }
}

enum class MemoryCategory(val label: String) {
    PERSONAL("Personal"),
    GOAL("Goal"),
    HABIT("Habit"),
    MONEY("Money"),
    CORRECTION("Correction"),
    REMINDER("Reminder");

    companion object {
        fun fromRaw(raw: String?): MemoryCategory =
            entries.firstOrNull { it.name == raw } ?: PERSONAL
    }
}

enum class TaskPriority(val label: String) {
    HIGH("High"),
    MEDIUM("Medium"),
    LOW("Low");

    companion object {
        fun fromRaw(raw: String?): TaskPriority =
            entries.firstOrNull { it.name == raw } ?: MEDIUM
    }
}

enum class FinanceEntryType(val label: String) {
    INCOME("Income"),
    EXPENSE("Expense"),
    SAVING_GOAL("Saving Goal");

    companion object {
        fun fromRaw(raw: String?): FinanceEntryType =
            entries.firstOrNull { it.name == raw } ?: EXPENSE
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "Friend",
    val preferredLanguage: String = PreferredLanguage.HINGLISH.name,
    val mentorTone: String = MentorTone.BALANCED.name,
    val lastActiveEpochMs: Long = 0L,
    val totalCheckIns: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MemoryItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val detail: String = "",
    val category: String = MemoryCategory.PERSONAL.name,
    val importance: Long = 3L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val role: String = "MODEL",
    val text: String = "",
    val actionLabel: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class TaskItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val note: String? = null,
    val completed: Boolean = false,
    val priority: String = TaskPriority.MEDIUM.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FinanceEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val amountInr: Long = 0L,
    val entryType: String = FinanceEntryType.EXPENSE.name,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AppBlueprint(
    @DocumentId val id: String = "",
    val userId: String = "",
    val appName: String = "",
    val summary: String = "",
    val featuresText: String = "",
    val techPlan: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
