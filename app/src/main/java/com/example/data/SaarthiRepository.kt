package com.example.data

import android.content.Context
import com.example.R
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
import com.example.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

private const val WRITE_ACK_TIMEOUT_MS = 3_000L

class SaarthiRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun userDoc(uid: String) = db.collection("users").document(uid)

    fun observeProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val path = "users/$uid"
        emitAll(
            userDoc(uid).snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .catch { error ->
                    logStreamError(error, OperationType.GET, path, uid)
                    throw error
                }
        )
    }

    fun observeMemories(userId: String): Flow<List<MemoryItem>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val path = "users/$uid/memories"
        emitAll(
            userDoc(uid).collection("memories")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(MemoryItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeMessages(userId: String): Flow<List<ChatMessage>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val path = "users/$uid/messages"
        emitAll(
            userDoc(uid).collection("messages")
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeTasks(userId: String): Flow<List<TaskItem>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val path = "users/$uid/tasks"
        emitAll(
            userDoc(uid).collection("tasks")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(TaskItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeFinanceEntries(userId: String): Flow<List<FinanceEntry>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val path = "users/$uid/finance_entries"
        emitAll(
            userDoc(uid).collection("finance_entries")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(FinanceEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeBlueprints(userId: String): Flow<List<AppBlueprint>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val path = "users/$uid/blueprints"
        emitAll(
            userDoc(uid).collection("blueprints")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(AppBlueprint::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    suspend fun getOrInitProfile(userId: String, defaultName: String): Result<UserProfile> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            // Try cache first for instant startup, then bounded server read
            val cached = runCatching { userDoc(uid).get(Source.CACHE).await() }.getOrNull()
            if (cached != null && cached.exists()) {
                val existing = cached.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                if (existing != null) return Result.success(existing)
            }

            val serverSnap = withTimeoutOrNull(4_000L) {
                runCatching { userDoc(uid).get(Source.SERVER).await() }.getOrNull()
            }
            if (serverSnap != null && serverSnap.exists()) {
                val existing = serverSnap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                if (existing != null) return Result.success(existing)
            }

            val cleanName = defaultName.trim().ifBlank { "Friend" }.take(60)
            val nowMs = System.currentTimeMillis()
            val payload = mapOf(
                "userId" to uid,
                "displayName" to cleanName,
                "preferredLanguage" to PreferredLanguage.HINGLISH.name,
                "mentorTone" to MentorTone.BALANCED.name,
                "lastActiveEpochMs" to nowMs,
                "totalCheckIns" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            // Bounded wait so offline/slow network still persists locally and returns immediately
            withTimeoutOrNull(WRITE_ACK_TIMEOUT_MS) {
                userDoc(uid).set(payload).await()
            }
            Result.success(
                UserProfile(
                    id = uid,
                    userId = uid,
                    displayName = cleanName,
                    preferredLanguage = PreferredLanguage.HINGLISH.name,
                    mentorTone = MentorTone.BALANCED.name,
                    lastActiveEpochMs = nowMs,
                    totalCheckIns = 0L
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateProfilePreferences(
        userId: String,
        language: PreferredLanguage? = null,
        mentorTone: MentorTone? = null,
        lastActiveEpochMs: Long? = null,
        totalCheckIns: Long? = null
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            val updates = mutableMapOf<String, Any>(
                "updatedAt" to FieldValue.serverTimestamp()
            )
            language?.let { updates["preferredLanguage"] = it.name }
            mentorTone?.let { updates["mentorTone"] = it.name }
            lastActiveEpochMs?.let { updates["lastActiveEpochMs"] = it.coerceAtLeast(0L) }
            totalCheckIns?.let { updates["totalCheckIns"] = it.coerceAtLeast(0L) }
            withTimeoutOrNull(WRITE_ACK_TIMEOUT_MS) {
                userDoc(uid).update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun addMessage(
        userId: String,
        role: String,
        text: String,
        actionLabel: String? = null
    ): Result<Unit> {
        var path = "users/$userId/messages"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            val cleanText = text.trim().take(8000)
            require(cleanText.isNotBlank()) { "Message text cannot be empty." }
            val cleanRole = if (role == "USER") "USER" else "MODEL"
            val docRef = userDoc(uid).collection("messages").document()
            path = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "role" to cleanRole,
                "text" to cleanText,
                "actionLabel" to actionLabel?.trim()?.takeIf { it.isNotBlank() }?.take(120),
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>
            // Local cache triggers UI instantly; server ack bounded so slow networks never hang chat
            withTimeoutOrNull(WRITE_ACK_TIMEOUT_MS) {
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteMessage(userId: String, messageId: String): Result<Unit> {
        val path = "users/$userId/messages/$messageId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            require(messageId.isNotBlank())
            withTimeoutOrNull(WRITE_ACK_TIMEOUT_MS) {
                userDoc(uid).collection("messages").document(messageId).delete().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun addMemory(
        userId: String,
        title: String,
        detail: String,
        category: MemoryCategory,
        importance: Long = 3L
    ): Result<Unit> {
        var path = "users/$userId/memories"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            val cleanTitle = title.trim().take(120)
            val cleanDetail = detail.trim().take(1500)
            require(cleanTitle.isNotBlank() && cleanDetail.isNotBlank()) { "Memory title and detail required." }
            val docRef = userDoc(uid).collection("memories").document()
            path = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "title" to cleanTitle,
                "detail" to cleanDetail,
                "category" to category.name,
                "importance" to importance.coerceIn(1L, 5L),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            withTimeoutOrNull(WRITE_ACK_TIMEOUT_MS) {
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteMemory(userId: String, memoryId: String): Result<Unit> {
        val path = "users/$userId/memories/$memoryId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            require(memoryId.isNotBlank())
            withTimeoutOrNull(WRITE_ACK_TIMEOUT_MS) {
                userDoc(uid).collection("memories").document(memoryId).delete().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun addTask(
        userId: String,
        title: String,
        note: String? = null,
        priority: TaskPriority = TaskPriority.MEDIUM
    ): Result<Unit> {
        var path = "users/$userId/tasks"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            val cleanTitle = title.trim().take(160)
            require(cleanTitle.isNotBlank()) { "Task title required." }
            val docRef = userDoc(uid).collection("tasks").document()
            path = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "title" to cleanTitle,
                "note" to note?.trim()?.takeIf { it.isNotBlank() }?.take(500),
                "completed" to false,
                "priority" to priority.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>
            withTimeoutOrNull(WRITE_ACK_TIMEOUT_MS) {
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleTaskCompleted(userId: String, taskId: String, completed: Boolean): Result<Unit> {
        val path = "users/$userId/tasks/$taskId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            require(taskId.isNotBlank())
            withTimeoutOrNull(WRITE_ACK_TIMEOUT_MS) {
                userDoc(uid).collection("tasks").document(taskId)
                    .update(
                        mapOf(
                            "completed" to completed,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteTask(userId: String, taskId: String): Result<Unit> {
        val path = "users/$userId/tasks/$taskId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            require(taskId.isNotBlank())
            withTimeoutOrNull(WRITE_ACK_TIMEOUT_MS) {
                userDoc(uid).collection("tasks").document(taskId).delete().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun addFinanceEntry(
        userId: String,
        title: String,
        amountInr: Long,
        entryType: FinanceEntryType
    ): Result<Unit> {
        var path = "users/$userId/finance_entries"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            val cleanTitle = title.trim().take(120)
            require(cleanTitle.isNotBlank()) { "Entry title required." }
            val safeAmount = amountInr.coerceIn(0L, 1_000_000_000L)
            val docRef = userDoc(uid).collection("finance_entries").document()
            path = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "title" to cleanTitle,
                "amountInr" to safeAmount,
                "entryType" to entryType.name,
                "createdAt" to FieldValue.serverTimestamp()
            )
            withTimeoutOrNull(WRITE_ACK_TIMEOUT_MS) {
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteFinanceEntry(userId: String, entryId: String): Result<Unit> {
        val path = "users/$userId/finance_entries/$entryId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            require(entryId.isNotBlank())
            withTimeoutOrNull(WRITE_ACK_TIMEOUT_MS) {
                userDoc(uid).collection("finance_entries").document(entryId).delete().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun addBlueprint(
        userId: String,
        appName: String,
        summary: String,
        featuresText: String,
        techPlan: String
    ): Result<Unit> {
        var path = "users/$userId/blueprints"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            val cleanName = appName.trim().take(100).ifBlank { "Custom App" }
            val cleanSummary = summary.trim().take(2000).ifBlank { "App blueprint" }
            val cleanFeatures = featuresText.trim().take(4000).ifBlank { "Core features" }
            val cleanTech = techPlan.trim().take(4000).ifBlank { "Kotlin + Compose + Firebase" }
            val docRef = userDoc(uid).collection("blueprints").document()
            path = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "appName" to cleanName,
                "summary" to cleanSummary,
                "featuresText" to cleanFeatures,
                "techPlan" to cleanTech,
                "createdAt" to FieldValue.serverTimestamp()
            )
            withTimeoutOrNull(WRITE_ACK_TIMEOUT_MS) {
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteBlueprint(userId: String, blueprintId: String): Result<Unit> {
        val path = "users/$userId/blueprints/$blueprintId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            require(blueprintId.isNotBlank())
            withTimeoutOrNull(WRITE_ACK_TIMEOUT_MS) {
                userDoc(uid).collection("blueprints").document(blueprintId).delete().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private fun logStreamError(error: Throwable, op: OperationType, path: String, uid: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
    }
}
