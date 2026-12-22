package com.example.data.remote

import android.content.Context
import android.util.Log
import androidx.annotation.Keep
import com.example.R
import com.example.data.agents.AgencyAgentSyncService
import com.example.domain.model.AgencyAgent
import com.example.domain.model.ConversationSummary
import com.example.domain.model.PluginItem
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write"),
}

fun handleFirestoreError(
    exception: Throwable,
    operationType: OperationType,
    path: String?,
    auth: FirebaseAuth? = null
): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    val currentUser = (auth ?: runCatching { FirebaseAuth.getInstance() }.getOrNull())?.currentUser

    val providerInfoList = currentUser?.providerData?.map { provider ->
        JSONObject().apply {
            put("providerId", provider.providerId)
            put("email", provider.email)
        }
    } ?: emptyList()

    val authInfoJson = JSONObject().apply {
        put("userId", currentUser?.uid)
        put("email", currentUser?.email)
        put("emailVerified", currentUser?.isEmailVerified)
        put("tenantId", currentUser?.tenantId)
        put("providerInfo", JSONArray(providerInfoList))
    }

    val errorInfoJson = JSONObject().apply {
        put("error", rootError.message ?: rootError.toString())
        put("operationType", operationType.value)
        put("path", path)
        put("authInfo", authInfoJson)
    }

    val jsonString = errorInfoJson.toString()
    Log.e("FirestoreError", "Firestore Error: $jsonString")
    return jsonString
}

@Keep
@IgnoreExtraProperties
data class FirestoreConversation(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val groupLabel: String = "Today",
    val iconKey: String = "chat",
    val seedPrompt: String = "",
    val pinned: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FirestorePlugin(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val category: String = "",
    val iconKey: String = "",
    val description: String = "",
    val enabled: Boolean = true,
    val endpointUrl: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FirestoreMemory(
    @DocumentId val id: String = "",
    val userId: String = "",
    val text: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FirestoreMcpConnection(
    @DocumentId val id: String = "",
    val userId: String = "",
    val provider: String = "",
    val displayName: String = "",
    val endpointUrl: String = "",
    val clientInfoJson: String? = null,
    val hasTokens: Boolean = false,
    val expiresAtMillis: Long? = null,
    val skillPack: String = "CORE_DOCS",
    val loadingMode: String = "ON_DEMAND",
    val status: String = "IDLE",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

class FirestoreAuroraRepository(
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

    fun observeConversations(userId: String): Flow<List<ConversationSummary>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val path = "users/$uid/conversations"
        emitAll(
            db.collection("users").document(uid).collection("conversations")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FirestoreConversation::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { (it.updatedAt ?: it.createdAt ?: Timestamp(0, 0)).seconds }
                        .map { doc ->
                            ConversationSummary(
                                id = doc.id,
                                title = doc.title,
                                groupLabel = doc.groupLabel,
                                iconKey = doc.iconKey,
                                seedPrompt = doc.seedPrompt,
                                pinned = doc.pinned,
                                updatedAt = (doc.updatedAt ?: doc.createdAt ?: Timestamp.now()).toDate().time
                            )
                        }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path, auth)
                    }
                    throw error
                }
        )
    }

    fun observePlugins(userId: String): Flow<List<PluginItem>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val path = "users/$uid/plugins"
        emitAll(
            db.collection("users").document(uid).collection("plugins")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FirestorePlugin::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).map { doc ->
                        PluginItem(
                            id = doc.id,
                            name = doc.name,
                            category = doc.category,
                            iconKey = doc.iconKey,
                            description = doc.description,
                            enabled = doc.enabled,
                            endpointUrl = doc.endpointUrl
                        )
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path, auth)
                    }
                    throw error
                }
        )
    }

    fun observeMemories(userId: String): Flow<List<FirestoreMemory>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val path = "users/$uid/memories"
        emitAll(
            db.collection("users").document(uid).collection("memories")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FirestoreMemory::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path, auth)
                    }
                    throw error
                }
        )
    }

    suspend fun saveMemory(userId: String, memoryId: String?, text: String): Result<Unit> {
        val cleanText = text.trim().take(2_000)
        if (cleanText.isBlank()) return Result.failure(IllegalArgumentException("Memory cannot be empty."))
        val id = memoryId?.takeIf { it.matches(Regex("[A-Za-z0-9_-]{1,128}")) }
            ?: "mem_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "users/$userId/memories/$id"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            val ref = db.collection("users").document(uid).collection("memories").document(id)
            val exists = ref.get().await().exists()
            val payload = mutableMapOf<String, Any>(
                "userId" to uid,
                "text" to cleanText,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!exists) payload["createdAt"] = FieldValue.serverTimestamp()
            ref.set(payload, com.google.firebase.firestore.SetOptions.merge()).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun deleteMemory(userId: String, memoryId: String): Result<Unit> {
        val safeId = memoryId.takeIf { it.matches(Regex("[A-Za-z0-9_-]{1,128}")) }
            ?: return Result.failure(IllegalArgumentException("Invalid memory ID."))
        val path = "users/$userId/memories/$safeId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            db.collection("users").document(uid).collection("memories").document(safeId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path, auth)
            Result.failure(e)
        }
    }

    fun observeMcpConnections(userId: String): Flow<List<FirestoreMcpConnection>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val path = "users/$uid/mcpConnections"
        emitAll(
            db.collection("users").document(uid).collection("mcpConnections")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FirestoreMcpConnection::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path, auth)
                    }
                    throw error
                }
        )
    }

    suspend fun seedInitialDataIfNeeded(userId: String): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            val userDoc = db.collection("users").document(uid)

            val existingConvs = userDoc.collection("conversations").limit(1).get().await()
            if (existingConvs.isEmpty) {
                val seedConversations = listOf(
                    "conv_1" to mapOf(
                        "userId" to uid,
                        "title" to "Quantum Flashcards Deck",
                        "groupLabel" to "Pinned",
                        "iconKey" to "layers",
                        "seedPrompt" to "Quiz me with flashcards on quantum mechanics",
                        "pinned" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    "conv_2" to mapOf(
                        "userId" to uid,
                        "title" to "Q1–Q4 Revenue Trend Analysis",
                        "groupLabel" to "Today",
                        "iconKey" to "bar_chart",
                        "seedPrompt" to "Compare Q1–Q4 revenue trends with a chart",
                        "pinned" to false,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    "conv_3" to mapOf(
                        "userId" to uid,
                        "title" to "Benin City to Lagos Route",
                        "groupLabel" to "Today",
                        "iconKey" to "navigation",
                        "seedPrompt" to "Navigate from Benin City to Lagos",
                        "pinned" to false,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    "conv_4" to mapOf(
                        "userId" to uid,
                        "title" to "Series A Pitch Deck Outline",
                        "groupLabel" to "Yesterday",
                        "iconKey" to "presentation",
                        "seedPrompt" to "Draft a 5-slide pitch deck outline",
                        "pinned" to false,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    "conv_5" to mapOf(
                        "userId" to uid,
                        "title" to "Architectural Pavilion Concepts",
                        "groupLabel" to "Previous 7 days",
                        "iconKey" to "image",
                        "seedPrompt" to "/imagine Architectural pavilion concepts",
                        "pinned" to false,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                seedConversations.forEach { (id, payload) ->
                    userDoc.collection("conversations").document(id).set(payload).await()
                }
            }

            val existingPlugins = userDoc.collection("plugins").limit(1).get().await()
            if (existingPlugins.isEmpty) {
                val seedPlugins = listOf(
                    "web_search" to mapOf(
                        "userId" to uid,
                        "name" to "Live Web Search",
                        "category" to "Research & Web",
                        "iconKey" to "globe",
                        "description" to "Real-time search synthesis with cited sources via DuckDuckGo & Wikipedia.",
                        "enabled" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    "google_maps" to mapOf(
                        "userId" to uid,
                        "name" to "Google Maps & Routing",
                        "category" to "Productivity",
                        "iconKey" to "globe",
                        "description" to "Interactive Google Maps viewport with live Nominatim & OSRM route telemetry.",
                        "enabled" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    "code_sandbox" to mapOf(
                        "userId" to uid,
                        "name" to "Code Interpreter",
                        "category" to "Developer",
                        "iconKey" to "terminal",
                        "description" to "Execute data transforms and chart synthesis in an isolated runtime.",
                        "enabled" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    "android_actions" to mapOf(
                        "userId" to uid,
                        "name" to "Android System Assist",
                        "category" to "Productivity",
                        "iconKey" to "smartphone",
                        "description" to "Voice command parsing, ambient overlay widgets, and TTS feedback.",
                        "enabled" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                seedPlugins.forEach { (id, payload) ->
                    userDoc.collection("plugins").document(id).set(payload).await()
                }
            }

            val existingMemories = userDoc.collection("memories").limit(1).get().await()
            if (existingMemories.isEmpty) {
                val seedMemories = listOf(
                    "mem_1" to "Prefers concise structured explanations with actionable takeaways.",
                    "mem_2" to "Primary comparison focus: Benin City / Lagos routing & flagship audio hardware.",
                    "mem_3" to "Uses interactive Canvas artifacts for pitch decks and revenue models."
                )
                seedMemories.forEach { (id, text) ->
                    userDoc.collection("memories").document(id).set(
                        mapOf(
                            "userId" to uid,
                            "text" to text,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun recordConversation(userId: String, prompt: String): Result<Unit> =
        createConversationThread(userId, prompt).map { Unit }

    suspend fun createConversationThread(userId: String, prompt: String): Result<String> {
        val docId = "conv_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "users/$userId/conversations/$docId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            val cleanPrompt = prompt.trim().take(500).ifBlank { return Result.success(docId) }
            val cleanTitle = cleanPrompt.take(56).ifBlank { "Untitled Thread" }
            val lower = cleanPrompt.lowercase()
            val iconKey = when {
                lower.contains("navigate") || lower.contains("map") || lower.contains("lagos") -> "navigation"
                lower.contains("flashcard") || lower.contains("quiz") -> "layers"
                lower.contains("revenue") || lower.contains("chart") -> "bar_chart"
                lower.contains("slide") || lower.contains("pitch") -> "presentation"
                lower.contains("imagine") || lower.contains("visual") -> "image"
                else -> "chat"
            }

            val payload = mapOf(
                "userId" to uid,
                "title" to cleanTitle,
                "groupLabel" to "Today",
                "iconKey" to iconKey,
                "seedPrompt" to cleanPrompt,
                "pinned" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("users").document(uid).collection("conversations").document(docId)
                .set(payload).await()
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun touchConversation(userId: String, conversationId: String): Result<Unit> {
        val path = "users/$userId/conversations/$conversationId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            if (conversationId.isBlank()) return Result.success(Unit)
            db.collection("users").document(uid).collection("conversations").document(conversationId)
                .update(mapOf("updatedAt" to FieldValue.serverTimestamp()))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun togglePin(userId: String, conversationId: String, currentPinned: Boolean): Result<Unit> {
        val path = "users/$userId/conversations/$conversationId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            require(conversationId.isNotBlank()) { "Conversation ID cannot be blank" }
            db.collection("users").document(uid).collection("conversations").document(conversationId)
                .update(
                    mapOf(
                        "pinned" to !currentPinned,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun deleteConversation(userId: String, conversationId: String): Result<Unit> {
        val path = "users/$userId/conversations/$conversationId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            require(conversationId.isNotBlank()) { "Conversation ID cannot be blank" }
            db.collection("users").document(uid).collection("conversations").document(conversationId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun clearHistory(userId: String): Result<Unit> {
        val path = "users/$userId/conversations"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            val snap = db.collection("users").document(uid).collection("conversations").get().await()
            snap.documents.chunked(450).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { doc -> batch.delete(doc.reference) }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun togglePlugin(userId: String, pluginId: String, currentEnabled: Boolean): Result<Unit> {
        val path = "users/$userId/plugins/$pluginId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            require(pluginId.isNotBlank()) { "Plugin ID cannot be blank" }
            db.collection("users").document(uid).collection("plugins").document(pluginId)
                .update(
                    mapOf(
                        "enabled" to !currentEnabled,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun addCustomMcpPlugin(userId: String, name: String, endpointUrl: String): Result<Unit> {
        val pluginId = "mcp_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val path = "users/$userId/plugins/$pluginId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            val cleanName = name.trim().take(100)
            val cleanUrl = endpointUrl.trim().take(300).takeIf { it.isNotBlank() }
            require(cleanName.isNotEmpty()) { "Plugin name is required" }

            val payload = mapOf(
                "userId" to uid,
                "name" to cleanName,
                "category" to "Developer",
                "iconKey" to "plug",
                "description" to "Custom MCP server connected at ${cleanUrl ?: "endpoint"}",
                "enabled" to true,
                "endpointUrl" to cleanUrl,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            db.collection("users").document(uid).collection("plugins").document(pluginId)
                .set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun upsertMcpConnection(
        userId: String,
        provider: String,
        displayName: String,
        endpointUrl: String,
        clientInfoJson: String?,
        hasTokens: Boolean,
        expiresAtMillis: Long?,
        skillPack: String,
        loadingMode: String,
        status: String
    ): Result<Unit> {
        val safeProvider = provider.trim().replace(Regex("[^a-zA-Z0-9_-]"), "_").take(128)
        if (safeProvider.isEmpty()) return Result.failure(IllegalArgumentException("Invalid provider ID"))
        val path = "users/$userId/mcpConnections/$safeProvider"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            val cleanName = displayName.trim().take(100).ifBlank { safeProvider }
            val cleanUrl = endpointUrl.trim().take(300).ifBlank { return Result.failure(IllegalArgumentException("Endpoint URL required")) }
            val cleanClientInfo = clientInfoJson?.trim()?.takeIf { it.isNotEmpty() && it.length <= 4096 }
            val safeExpiry = expiresAtMillis?.takeIf { it >= 0L }
            val docRef = db.collection("users").document(uid).collection("mcpConnections").document(safeProvider)
            val existing = docRef.get().await()

            if (existing.exists()) {
                val updates = mutableMapOf<String, Any>(
                    "displayName" to cleanName,
                    "endpointUrl" to cleanUrl,
                    "hasTokens" to hasTokens,
                    "skillPack" to skillPack,
                    "loadingMode" to loadingMode,
                    "status" to status,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (cleanClientInfo != null) {
                    updates["clientInfoJson"] = cleanClientInfo
                }
                if (safeExpiry != null) {
                    updates["expiresAtMillis"] = safeExpiry
                }
                docRef.update(updates).await()
            } else {
                val payload = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "provider" to safeProvider,
                    "displayName" to cleanName,
                    "endpointUrl" to cleanUrl,
                    "hasTokens" to hasTokens,
                    "skillPack" to skillPack,
                    "loadingMode" to loadingMode,
                    "status" to status,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (cleanClientInfo != null) {
                    payload["clientInfoJson"] = cleanClientInfo
                }
                if (safeExpiry != null) {
                    payload["expiresAtMillis"] = safeExpiry
                }
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun updateMcpConnectionLoadingMode(
        userId: String,
        provider: String,
        loadingMode: String
    ): Result<Unit> {
        val safeProvider = provider.trim().replace(Regex("[^a-zA-Z0-9_-]"), "_").take(128)
        if (safeProvider.isEmpty()) return Result.success(Unit)
        val path = "users/$userId/mcpConnections/$safeProvider"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            val docRef = db.collection("users").document(uid).collection("mcpConnections").document(safeProvider)
            if (docRef.get().await().exists()) {
                docRef.update(
                    mapOf(
                        "loadingMode" to loadingMode,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun deleteMcpConnection(userId: String, provider: String): Result<Unit> {
        val safeProvider = provider.trim().replace(Regex("[^a-zA-Z0-9_-]"), "_").take(128)
        if (safeProvider.isEmpty()) return Result.success(Unit)
        val path = "users/$userId/mcpConnections/$safeProvider"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            db.collection("users").document(uid).collection("mcpConnections").document(safeProvider)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path, auth)
            Result.failure(e)
        }
    }

    fun observeAgents(): Flow<List<AgencyAgent>> = flow {
        val uid = requireUserId()
        val path = "agents"
        emitAll(
            db.collection("agents")
                .snapshots()
                .map { snapshot ->
                    snapshot.documents.mapNotNull { doc ->
                        val name = doc.getString("name")?.trim().orEmpty()
                        val department = doc.getString("department")?.trim().orEmpty()
                        val summary = doc.getString("summary")?.trim().orEmpty()
                        val prompt = doc.getString("prompt")?.trim().orEmpty()
                        if (name.isEmpty() || prompt.isEmpty()) {
                            return@mapNotNull null
                        }
                        val updatedTs = doc.getTimestamp(
                            "updatedAt",
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        ) ?: doc.getTimestamp(
                            "createdAt",
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                        AgencyAgent(
                            id = doc.id,
                            name = name,
                            department = department.ifBlank { "General" },
                            summary = summary.ifBlank { prompt.take(AgencyAgentSyncService.MAX_SUMMARY_CHARS) },
                            prompt = prompt,
                            isSystemAgent = doc.getBoolean("isSystemAgent") ?: false,
                            createdBy = doc.getString("createdBy").orEmpty(),
                            sourcePath = doc.getString("sourcePath"),
                            updatedAtMillis = updatedTs?.toDate()?.time ?: 0L
                        )
                    }.sortedWith(
                        compareBy<AgencyAgent> { it.department.lowercase() }
                            .thenBy { it.isSystemAgent }
                            .thenBy { it.name.lowercase() }
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path, auth)
                    }
                    throw error
                }
        )
    }

    suspend fun batchUpsertSystemAgents(
        userId: String,
        agents: List<AgencyAgent>
    ): Result<Int> {
        val path = "agents"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            if (agents.isEmpty()) return Result.success(0)

            val agentsCollection = db.collection("agents")
            val existingSystemIds = agentsCollection
                .whereEqualTo("isSystemAgent", true)
                .get()
                .await()
                .documents
                .map { it.id }
                .toSet()

            // Skip any doc ID that already exists as a user-owned custom agent so rules stay clean.
            val existingCustomIds = agentsCollection
                .whereEqualTo("isSystemAgent", false)
                .get()
                .await()
                .documents
                .map { it.id }
                .toSet()

            val writableAgents = agents.mapNotNull { agent ->
                val safeId = AgencyAgentSyncService.sanitizeAgentDocId(agent.id)
                if (safeId in existingCustomIds) return@mapNotNull null
                val cleanName = agent.name.trim().take(AgencyAgentSyncService.MAX_NAME_CHARS)
                val cleanDept = agent.department.trim().take(AgencyAgentSyncService.MAX_DEPARTMENT_CHARS).ifBlank { "General" }
                val cleanPrompt = agent.prompt.trim().take(AgencyAgentSyncService.MAX_PROMPT_CHARS)
                val cleanSummary = agent.summary.trim().take(300).ifBlank { cleanPrompt.take(250) }
                if (cleanName.isEmpty() || cleanPrompt.isEmpty() || cleanSummary.isEmpty()) return@mapNotNull null
                safeId to agent.copy(
                    id = safeId,
                    name = cleanName,
                    department = cleanDept,
                    summary = cleanSummary,
                    prompt = cleanPrompt,
                    isSystemAgent = true,
                    createdBy = uid,
                    sourcePath = agent.sourcePath?.trim()?.take(300)
                )
            }.distinctBy { it.first }

            var writtenCount = 0
            writableAgents.chunked(350).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { (docId, item) ->
                    val docRef = agentsCollection.document(docId)
                    if (docId in existingSystemIds) {
                        val updates = mutableMapOf<String, Any>(
                            "name" to item.name,
                            "department" to item.department,
                            "summary" to item.summary,
                            "prompt" to item.prompt,
                            "createdBy" to uid,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                        item.sourcePath?.let { updates["sourcePath"] = it }
                        batch.update(docRef, updates)
                    } else {
                        val payload = mutableMapOf<String, Any>(
                            "name" to item.name,
                            "department" to item.department,
                            "summary" to item.summary,
                            "prompt" to item.prompt,
                            "isSystemAgent" to true,
                            "createdBy" to uid,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                        item.sourcePath?.let { payload["sourcePath"] = it }
                        batch.set(docRef, payload)
                    }
                    writtenCount++
                }
                batch.commit().await()
            }
            Result.success(writtenCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun createCustomAgent(
        userId: String,
        name: String,
        department: String,
        summary: String,
        prompt: String
    ): Result<AgencyAgent> {
        val safeName = name.trim().take(AgencyAgentSyncService.MAX_NAME_CHARS)
        val safeDept = department.trim().take(AgencyAgentSyncService.MAX_DEPARTMENT_CHARS).ifBlank { "Custom" }
        val safePrompt = prompt.trim().take(AgencyAgentSyncService.MAX_PROMPT_CHARS)
        val safeSummary = summary.trim().take(300).ifBlank {
            safePrompt.replace(Regex("\\s+"), " ").take(AgencyAgentSyncService.MAX_SUMMARY_CHARS)
        }
        if (safeName.isEmpty() || safePrompt.isEmpty() || safeSummary.isEmpty()) {
            return Result.failure(IllegalArgumentException("Agent name and system prompt are required."))
        }
        val shortSlug = AgencyAgentSyncService.sanitizeAgentDocId(safeName).take(48)
        val agentId = "custom_${shortSlug}_${UUID.randomUUID().toString().replace("-", "").take(8)}"
        val path = "agents/$agentId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            val payload = mapOf(
                "name" to safeName,
                "department" to safeDept,
                "summary" to safeSummary,
                "prompt" to safePrompt,
                "isSystemAgent" to false,
                "createdBy" to uid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("agents").document(agentId).set(payload).await()
            Result.success(
                AgencyAgent(
                    id = agentId,
                    name = safeName,
                    department = safeDept,
                    summary = safeSummary,
                    prompt = safePrompt,
                    isSystemAgent = false,
                    createdBy = uid,
                    updatedAtMillis = System.currentTimeMillis()
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path, auth)
            Result.failure(e)
        }
    }

    suspend fun deleteCustomAgent(userId: String, agentId: String): Result<Unit> {
        val safeId = agentId.trim()
        val path = "agents/$safeId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            require(safeId.isNotEmpty()) { "Agent ID cannot be blank" }
            db.collection("agents").document(safeId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path, auth)
            Result.failure(e)
        }
    }
}
