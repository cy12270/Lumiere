package com.example.lumiere.chat

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.io.IOException
import java.net.SocketTimeoutException
import kotlinx.coroutines.launch
import org.json.JSONException

class ChatViewModel : ViewModel() {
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

    fun send() {
        val question = draft.trim()
        if (question.isEmpty() || pending != null) return
        val selectedMood = mood
        pending = question
        edit("")
        viewModelScope.launch {
            try {
                val answer = LlamaClient.reply(history, question, selectedMood)
                history = history + ChatTurn(question, answer)
            } catch (e: ChatError) {
                error = e.message
            } catch (_: SocketTimeoutException) {
                error = "The model took too long to reply. Try again."
            } catch (_: IOException) {
                error = "Couldn’t reach Lumière. Check that llama-server is running on port 8080."
            } catch (_: JSONException) {
                error = "The model server sent an unreadable reply. Try again."
            } finally {
                if (error != null) draft = question
                pending = null
            }
        }
    }
}
