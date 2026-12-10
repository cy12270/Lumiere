package com.example.lumiere.chat

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.io.IOException
import java.net.SocketTimeoutException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONException

class ChatViewModel(application: Application) : AndroidViewModel(application) {
    private val settings = ModelSettings(application)
    private val histories = mutableMapOf<ChatModel, List<ChatTurn>>()
    private val drafts = mutableMapOf<ChatModel, String>()
    var model by mutableStateOf(settings.model)
        private set
    var hasKey by mutableStateOf(settings.hasKey)
        private set
    var saving by mutableStateOf(false)
        private set
    var settingsError by mutableStateOf<String?>(null)
        private set
    var showModels by mutableStateOf(false)
        private set
    var history by mutableStateOf(emptyList<ChatTurn>())
        private set
    var mood by mutableStateOf("Calm")
    var draft by mutableStateOf("")
        private set
    var pending by mutableStateOf<String?>(null)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    fun edit(text: String) {
        draft = text
        error = null
    }

    fun openModels() {
        if (pending == null) {
            settingsError = null
            showModels = true
        }
    }

    fun closeModels() {
        if (!saving) showModels = false
    }

    fun selectModel(selected: ChatModel, newKey: String = "", removeKey: Boolean = false) {
        if (pending != null || saving) return
        if (selected == ChatModel.GEMINI && newKey.isEmpty() && !hasKey) {
            settingsError = "Enter a Gemini API key first."
            return
        }
        saving = true
        settingsError = null
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    if (removeKey) settings.removeKey()
                    else if (newKey.isNotEmpty()) settings.saveKey(newKey)
                    settings.model = selected
                }
                histories[model] = history
                drafts[model] = draft
                if (removeKey) {
                    histories.remove(ChatModel.GEMINI)
                    drafts.remove(ChatModel.GEMINI)
                }
                hasKey = settings.hasKey
                model = selected
                history = histories[selected].orEmpty()
                edit(drafts[selected].orEmpty())
                showModels = false
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                settingsError = "Couldn’t update the saved key on this device. Try again."
            } finally {
                saving = false
            }
        }
    }

    fun send() {
        val question = draft.trim()
        if (question.isEmpty() || pending != null || showModels) return
        val selectedMood = mood
        pending = question
        edit("")
        viewModelScope.launch {
            try {
                val answer = ChatClient.reply(history, question, selectedMood, model, settings)
                history = history + ChatTurn(question, answer)
            } catch (e: ChatError) {
                error = e.message
            } catch (_: SocketTimeoutException) {
                error = "The model took too long to reply. Try again."
            } catch (_: IOException) {
                error = when (model) {
                    ChatModel.QWEN -> "Couldn’t reach Lumière. Check that llama-server is running on port 8080."
                    ChatModel.GEMINI -> "Couldn’t reach Gemini. Check your internet connection and try again."
                }
            } catch (_: JSONException) {
                error = "The model server sent an unreadable reply. Try again."
            } finally {
                if (error != null) draft = question
                pending = null
            }
        }
    }
}
