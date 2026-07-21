package com.example.data.database

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "chat_sessions")
data class ChatSessionEntity(
    @PrimaryKey val id: String,
    val title: String,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "chat_messages")
data class ChatMessageEntity(
    @PrimaryKey val id: String,
    val sessionId: String,
    val role: String, // "user" or "model"
    val text: String,
    val timestamp: Long = System.currentTimeMillis(),
    val imagePath: String? = null, // Base64 or local cached file URI if image was attached
    val docPath: String? = null,   // Document URI/Path
    val docName: String? = null,   // Document display name (e.g., pdf name)
    val searchSources: String? = null // Clickable sources as a comma/newline separated string or JSON
)
