package com.example.ui.chat

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.database.ChatMessageEntity
import com.example.data.database.ChatSessionEntity
import com.example.data.network.Content
import com.example.data.network.GeminiApiClient
import com.example.data.network.GenerateContentRequest
import com.example.data.network.GenerateContentResponse
import com.example.data.network.GenerationConfig
import com.example.data.network.InlineData
import com.example.data.network.Part
import com.example.data.network.SearchResult
import com.example.data.network.WebSearchEngine
import com.example.data.repository.ChatRepository
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.UUID

class ChatViewModel(private val repository: ChatRepository) : ViewModel() {

    val sessions: StateFlow<List<ChatSessionEntity>> = repository.allSessions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _currentSessionId = MutableStateFlow<String?>(null)
    val currentSessionId: StateFlow<String?> = _currentSessionId.asStateFlow()

    val messages: StateFlow<List<ChatMessageEntity>> = _currentSessionId
        .flatMapLatest { sessionId ->
            if (sessionId != null) {
                repository.getMessagesForSession(sessionId)
            } else {
                flowOf(emptyList())
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _isGenerating = MutableStateFlow(false)
    val isGenerating: StateFlow<Boolean> = _isGenerating.asStateFlow()

    private val _isWebSearchEnabled = MutableStateFlow(false)
    val isWebSearchEnabled: StateFlow<Boolean> = _isWebSearchEnabled.asStateFlow()

    // Current selected attachment details
    private val _selectedFileUri = MutableStateFlow<Uri?>(null)
    val selectedFileUri: StateFlow<Uri?> = _selectedFileUri.asStateFlow()

    private val _selectedFileName = MutableStateFlow<String?>(null)
    val selectedFileName: StateFlow<String?> = _selectedFileName.asStateFlow()

    private val _selectedFileMimeType = MutableStateFlow<String?>(null)
    val selectedFileMimeType: StateFlow<String?> = _selectedFileMimeType.asStateFlow()

    // Helper to extract file metadata
    fun setAttachment(context: Context, uri: Uri?) {
        if (uri == null) {
            _selectedFileUri.value = null
            _selectedFileName.value = null
            _selectedFileMimeType.value = null
            return
        }

        val contentResolver = context.contentResolver
        var name = "Attached File"
        val mimeType = contentResolver.getType(uri) ?: "application/octet-stream"

        val cursor = contentResolver.query(uri, null, null, null, null)
        cursor?.use {
            if (it.moveToFirst()) {
                val nameIndex = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameIndex != -1) {
                    name = it.getString(nameIndex)
                }
            }
        }

        _selectedFileUri.value = uri
        _selectedFileName.value = name
        _selectedFileMimeType.value = mimeType
    }

    fun clearAttachment() {
        _selectedFileUri.value = null
        _selectedFileName.value = null
        _selectedFileMimeType.value = null
    }

    fun toggleWebSearch() {
        _isWebSearchEnabled.value = !_isWebSearchEnabled.value
    }

    fun selectSession(sessionId: String?) {
        _currentSessionId.value = sessionId
    }

    fun createNewSession() {
        val newId = UUID.randomUUID().toString()
        viewModelScope.launch {
            repository.createSession(newId, "New Conversation")
            _currentSessionId.value = newId
        }
    }

    fun deleteSession(sessionId: String) {
        viewModelScope.launch {
            repository.deleteSession(sessionId)
            if (_currentSessionId.value == sessionId) {
                _currentSessionId.value = null
            }
        }
    }

    fun sendMessage(context: Context, text: String) {
        if (text.trim().isEmpty() && _selectedFileUri.value == null) return

        val userText = text.trim()
        _isGenerating.value = true

        val attachmentUri = _selectedFileUri.value
        val attachmentName = _selectedFileName.value
        val attachmentMime = _selectedFileMimeType.value

        clearAttachment()

        viewModelScope.launch {
            // 1. Ensure active session
            var sessionId = _currentSessionId.value
            if (sessionId == null) {
                sessionId = UUID.randomUUID().toString()
                val shortTitle = if (userText.length > 30) userText.take(27) + "..." else userText
                repository.createSession(sessionId, shortTitle.ifEmpty { "New Attachment" })
                _currentSessionId.value = sessionId
            } else {
                // If the session was default-named, update its name with the first real message
                val activeSession = sessions.value.find { it.id == sessionId }
                if (activeSession != null && activeSession.title == "New Conversation") {
                    val shortTitle = if (userText.length > 30) userText.take(27) + "..." else userText
                    repository.updateSessionTitle(sessionId, shortTitle.ifEmpty { "New Attachment" })
                }
            }

            // Save user message locally
            val userMsgId = UUID.randomUUID().toString()
            val userMessage = ChatMessageEntity(
                id = userMsgId,
                sessionId = sessionId,
                role = "user",
                text = userText,
                imagePath = if (attachmentMime?.startsWith("image/") == true) attachmentUri?.toString() else null,
                docPath = if (attachmentMime?.startsWith("image/") == false) attachmentUri?.toString() else null,
                docName = attachmentName,
                timestamp = System.currentTimeMillis()
            )
            repository.saveMessage(userMessage)

            // 2. Prepare request contents (including chat history)
            val historyList = messages.value.filter { !it.text.startsWith("System:") }
            val requestContents = mutableListOf<Content>()

            // Add previous history turns
            historyList.forEach { msg ->
                val parts = mutableListOf<Part>()
                if (msg.text.isNotEmpty()) {
                    parts.add(Part(text = msg.text))
                }
                requestContents.add(Content(role = msg.role, parts = parts))
            }

            // Prepare active input part
            val activeParts = mutableListOf<Part>()
            if (userText.isNotEmpty()) {
                activeParts.add(Part(text = userText))
            }

            // Load attached file inline data if exists
            var attachedBase64: String? = null
            if (attachmentUri != null && attachmentMime != null) {
                attachedBase64 = getUriBase64(context, attachmentUri)
                if (attachedBase64 != null) {
                    activeParts.add(Part(inlineData = InlineData(mimeType = attachmentMime, data = attachedBase64)))
                }
            }

            // Add current turn
            requestContents.add(Content(role = "user", parts = activeParts))

            // 3. Web Search integration
            var searchSourcesFormatted: String? = null
            var systemPrompt = """
                You are a premium AI Chatbot designed to provide complete, production-grade, helpful responses.
                Always write detailed explanations and complete code blocks. Never truncate or write incomplete summaries.
                When answering equations or science, format inline equations inside single dollar signs like $ e = mc^2 $ and block equations inside double dollar signs like $$ e = mc^2 $$. Ensure LaTeX equations are rendered correctly and placed on new lines when appropriate.
            """.trimIndent()

            if (_isWebSearchEnabled.value) {
                val query = userText.ifEmpty { "Attached content" }
                val results = withContext(Dispatchers.IO) {
                    WebSearchEngine.search(query)
                }
                if (results.isNotEmpty()) {
                    val searchContext = results.mapIndexed { idx, res ->
                        "Source [${idx + 1}]:\nTitle: ${res.title}\nURL: ${res.url}\nSnippet: ${res.snippet}"
                    }.joinToString("\n\n")

                    systemPrompt += "\n\nUse the following real-time Web Search results to help answer the query accurately:\n\n$searchContext\n\nProvide clean inline citations like [1], [2], etc."
                    
                    searchSourcesFormatted = results.joinToString("\n") { "${it.title}|${it.url}" }
                }
            }

            // Create temporary response placeholder
            val responseMsgId = UUID.randomUUID().toString()
            val initialResponse = ChatMessageEntity(
                id = responseMsgId,
                sessionId = sessionId,
                role = "model",
                text = "",
                timestamp = System.currentTimeMillis(),
                searchSources = searchSourcesFormatted
            )
            repository.saveMessage(initialResponse)

            // 4. Call streaming API
            try {
                val apiKey = GeminiApiClient.getApiKey()
                val request = GenerateContentRequest(
                    contents = requestContents,
                    generationConfig = GenerationConfig(temperature = 0.4f),
                    systemInstruction = Content(parts = listOf(Part(text = systemPrompt)))
                )

                var accumulatedText = ""
                withContext(Dispatchers.IO) {
                    val responseBody = GeminiApiClient.service.generateContentStream(apiKey, request)
                    val reader = BufferedReader(InputStreamReader(responseBody.byteStream()))
                    var line: String?
                    val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
                    val adapter = moshi.adapter(GenerateContentResponse::class.java)

                    while (reader.readLine().also { line = it } != null) {
                        val trimmed = line!!.trim()
                        if (trimmed.isEmpty() || trimmed == "[" || trimmed == "]") continue
                        
                        var cleanJson = trimmed
                        if (cleanJson.startsWith(",")) {
                            cleanJson = cleanJson.substring(1).trim()
                        }

                        // Try standard parsing
                        var chunkText: String? = null
                        try {
                            val responseObj = adapter.fromJson(cleanJson)
                            chunkText = responseObj?.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text
                        } catch (e: Exception) {
                            // Fallback Regex
                            val regex = "\"text\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"".toRegex()
                            val match = regex.find(cleanJson)
                            val matchedText = match?.groupValues?.getOrNull(1)
                            if (matchedText != null) {
                                chunkText = matchedText
                                    .replace("\\n", "\n")
                                    .replace("\\t", "\t")
                                    .replace("\\\"", "\"")
                                    .replace("\\\\", "\\")
                            }
                        }

                        if (chunkText != null && chunkText.isNotEmpty()) {
                            accumulatedText += chunkText
                            // Update local message in database
                            repository.saveMessage(
                                initialResponse.copy(text = accumulatedText)
                            )
                        }
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
                repository.saveMessage(
                    initialResponse.copy(text = "An error occurred during communication: ${e.localizedMessage ?: "Unknown error"}")
                )
            } finally {
                _isGenerating.value = false
            }
        }
    }

    // Helper to read File Uri and convert to Base64
    private suspend fun getUriBase64(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
        try {
            val inputStream = context.contentResolver.openInputStream(uri)
            val bytes = inputStream?.readBytes()
            inputStream?.close()
            if (bytes != null) {
                Base64.encodeToString(bytes, Base64.NO_WRAP)
            } else {
                null
            }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }
}

class ChatViewModelFactory(private val repository: ChatRepository) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(ChatViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return ChatViewModel(repository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
