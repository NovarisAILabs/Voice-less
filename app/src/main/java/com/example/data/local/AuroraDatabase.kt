package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.domain.model.ConversationSummary
import com.example.domain.model.PluginItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Entity(tableName = "conversations")
data class ConversationEntity(
    @PrimaryKey val id: String,
    val title: String,
    val groupLabel: String,
    val iconKey: String,
    val seedPrompt: String,
    val pinned: Boolean,
    val updatedAt: Long
)

@Entity(tableName = "plugins")
data class PluginEntity(
    @PrimaryKey val id: String,
    val name: String,
    val category: String,
    val iconKey: String,
    val description: String,
    val enabled: Boolean,
    val endpointUrl: String? = null,
    val sortOrder: Int = 0
)

@Entity(tableName = "memories")
data class MemoryEntity(
    @PrimaryKey val id: String,
    val text: String,
    val createdAt: Long
)

@Dao
interface ConversationDao {
    @Query("SELECT * FROM conversations ORDER BY pinned DESC, updatedAt DESC")
    fun observeAll(): Flow<List<ConversationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ConversationEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(entities: List<ConversationEntity>)

    @Query("UPDATE conversations SET pinned = :pinned WHERE id = :id")
    suspend fun setPinned(id: String, pinned: Boolean)

    @Query("DELETE FROM conversations WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM conversations")
    suspend fun clearAll()

    @Query("SELECT COUNT(*) FROM conversations")
    suspend fun count(): Int
}

@Dao
interface PluginDao {
    @Query("SELECT * FROM plugins ORDER BY sortOrder ASC")
    fun observeAll(): Flow<List<PluginEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: PluginEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(entities: List<PluginEntity>)

    @Query("UPDATE plugins SET enabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: String, enabled: Boolean)

    @Query("SELECT COUNT(*) FROM plugins")
    suspend fun count(): Int
}

@Dao
interface MemoryDao {
    @Query("SELECT * FROM memories ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<MemoryEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(entities: List<MemoryEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: MemoryEntity)

    @Query("DELETE FROM memories WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("SELECT COUNT(*) FROM memories")
    suspend fun count(): Int
}

@Database(
    entities = [ConversationEntity::class, PluginEntity::class, MemoryEntity::class],
    version = 1,
    exportSchema = false
)
abstract class AuroraDatabase : RoomDatabase() {
    abstract fun conversationDao(): ConversationDao
    abstract fun pluginDao(): PluginDao
    abstract fun memoryDao(): MemoryDao

    companion object {
        @Volatile
        private var INSTANCE: AuroraDatabase? = null

        fun getInstance(context: Context): AuroraDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AuroraDatabase::class.java,
                    "aurora_workspace.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}

class AuroraLocalRepository(private val db: AuroraDatabase) {
    val conversations: Flow<List<ConversationSummary>> = db.conversationDao().observeAll().map { list ->
        list.map {
            ConversationSummary(
                id = it.id,
                title = it.title,
                groupLabel = it.groupLabel,
                iconKey = it.iconKey,
                seedPrompt = it.seedPrompt,
                pinned = it.pinned,
                updatedAt = it.updatedAt
            )
        }
    }

    val plugins: Flow<List<PluginItem>> = db.pluginDao().observeAll().map { list ->
        list.map {
            PluginItem(
                id = it.id,
                name = it.name,
                category = it.category,
                iconKey = it.iconKey,
                description = it.description,
                enabled = it.enabled,
                endpointUrl = it.endpointUrl
            )
        }
    }

    val memories: Flow<List<MemoryEntity>> = db.memoryDao().observeAll()

    suspend fun seedInitialDataIfNeeded() {
        val now = System.currentTimeMillis()
        if (db.conversationDao().count() == 0) {
            db.conversationDao().insertAllIgnore(
                listOf(
                    ConversationEntity("quantum", "Quantum mechanics deck", "Today", "layers", "Quiz me with flashcards on quantum mechanics", true, now - 1_000),
                    ConversationEntity("revenue", "Q1–Q4 revenue trends", "Today", "bar_chart", "Compare Q1–Q4 revenue trends with a chart", false, now - 2_000),
                    ConversationEntity("pitch", "5-slide pitch deck outline", "Yesterday", "presentation", "Draft a 5-slide pitch deck outline", false, now - 86_400_000),
                    ConversationEntity("neural", "Explain neural networks", "Yesterday", "chat", "Explain neural networks simply", false, now - 86_500_000),
                    ConversationEntity("studio", "Architectural pavilion concepts", "Previous 7 days", "image", "/imagine Architectural pavilion concepts", false, now - 172_800_000)
                )
            )
        }
        if (db.pluginDao().count() == 0) {
            db.pluginDao().insertAllIgnore(
                listOf(
                    PluginEntity("p1", "Web Search & Live Citations", "Research & Web", "globe", "Real-time web retrieval with inline source cards and domain citations.", true, null, 1),
                    PluginEntity("p2", "Python Code Sandbox", "Developer", "terminal", "Execute Python data analysis, charts, and numerical verification.", true, null, 2),
                    PluginEntity("p3", "Google Workspace (Docs & Drive)", "Productivity", "folder", "Search, summarize, and export directly to Docs and Sheets.", true, null, 3),
                    PluginEntity("p4", "GitHub & Code Repo", "Developer", "git_branch", "Inspect pull requests, diff files, and query repository issues.", true, null, 4),
                    PluginEntity("p5", "Browser Automation Agent", "Research & Web", "bot", "Headless page extraction and multi-step web task execution.", false, null, 5),
                    PluginEntity("p6", "Image Generation Studio", "Media", "image", "Render 4x parallel studio variations directly inside chat.", true, null, 6),
                    PluginEntity("p7", "Flashcard & Spaced Repetition", "Productivity", "layers", "Interactive Study Mode decks with mastery progress tracking.", true, null, 7),
                    PluginEntity("p8", "Android Device Actions", "Productivity", "smartphone", "Trigger alarms, navigation, and voice commands in Overlay Mode.", true, null, 8)
                )
            )
        }
        if (db.memoryDao().count() == 0) {
            db.memoryDao().insertAllIgnore(
                listOf(
                    MemoryEntity("m1", "Prefers dark obsidian workspace with pinned bottom composer", now - 3_000),
                    MemoryEntity("m2", "Uses multi-model routing across GPT, Gemini, Claude & Grok", now - 2_000),
                    MemoryEntity("m3", "Default spatial route corridor: Benin City ↔ Lagos (A121 Expy)", now - 1_000)
                )
            )
        }
    }

    suspend fun recordConversation(prompt: String) {
        val id = "thread_${System.currentTimeMillis()}"
        val cleanTitle = prompt.trim().take(38).ifEmpty { "New conversation" }
        val lower = prompt.lowercase()
        val iconKey = when {
            lower.contains("flashcard") || lower.contains("anatomy") || lower.contains("quantum") -> "layers"
            lower.contains("chart") || lower.contains("revenue") -> "bar_chart"
            lower.contains("slide") || lower.contains("pitch") -> "presentation"
            lower.contains("imagine") || lower.contains("studio") -> "image"
            lower.contains("navigate") || lower.contains("map") -> "navigation"
            else -> "chat"
        }
        db.conversationDao().upsert(
            ConversationEntity(
                id = id,
                title = cleanTitle,
                groupLabel = "Today",
                iconKey = iconKey,
                seedPrompt = prompt,
                pinned = false,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun togglePin(id: String, currentPinned: Boolean) {
        db.conversationDao().setPinned(id, !currentPinned)
    }

    suspend fun deleteConversation(id: String) {
        db.conversationDao().deleteById(id)
    }

    suspend fun clearHistory() {
        db.conversationDao().clearAll()
    }

    suspend fun togglePlugin(id: String, currentEnabled: Boolean) {
        db.pluginDao().setEnabled(id, !currentEnabled)
    }

    suspend fun addCustomMcpPlugin(name: String, url: String) {
        db.pluginDao().upsert(
            PluginEntity(
                id = "custom_${System.currentTimeMillis()}",
                name = name.trim(),
                category = "Developer",
                iconKey = "plug",
                description = "Connected custom MCP endpoint ($url)",
                enabled = true,
                endpointUrl = url.trim(),
                sortOrder = 0
            )
        )
    }

    suspend fun addMemory(text: String) {
        db.memoryDao().upsert(
            MemoryEntity(
                id = "mem_${System.currentTimeMillis()}",
                text = text,
                createdAt = System.currentTimeMillis()
            )
        )
    }
}
