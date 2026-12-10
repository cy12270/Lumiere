package com.example.lumiere.chat

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class ChatTurn(val question: String, val answer: String)

class ChatError(message: String) : IOException(message)

enum class ChatModel(val label: String) {
    QWEN("Qwen3"), GEMINI("Gemini")
}

object ChatClient {
    private const val SERVER = "http://10.0.2.2:8080"
    private const val GEMINI_URL = "https://generativelanguage.googleapis.com/v1beta/openai/chat/completions"
    private const val CONTEXT_TOKENS = 2048
    private const val RESPONSE_TOKENS = 256

    suspend fun reply(
        history: List<ChatTurn>,
        question: String,
        mood: String,
        model: ChatModel,
        settings: ModelSettings
    ): String =
        withContext(Dispatchers.IO) {
            val instruction = when (mood) {
                "Ideas" -> "Brainstorm concrete, creative options."
                "Languages" -> "Help with language learning, translations and natural phrasing."
                "Reflect" -> "Help the user reflect with one thoughtful question when useful."
                else -> "Use a calm, supportive tone."
            }
            val system = "You are Lumière, an empathetic conversational companion. " +
                "Answer the user's actual request directly and briefly, in their language. " +
                "Use plain text. $instruction"

            val turns = history.takeLast(6)
            val result = when (model) {
                ChatModel.QWEN -> localReply(system, turns, question)
                ChatModel.GEMINI -> {
                    val request = chatRequest(system, turns, question)
                        .put("model", "gemini-3.5-flash-lite")
                    post(GEMINI_URL, request, settings.readKey())
                }
            }
            val message = result.getJSONArray("choices").getJSONObject(0).getJSONObject("message")
            val answer = (message.opt("content") as? String)?.trim()
            if (answer.isNullOrEmpty()) throw ChatError("The model returned an empty reply. Try again.")
            answer
        }

    private fun localReply(system: String, history: List<ChatTurn>, question: String): JSONObject {
        var turns = history
        while (true) {
            val request = chatRequest(system, turns, question)
                .put("chat_template_kwargs", JSONObject().put("enable_thinking", false))
                .put("max_tokens", RESPONSE_TOKENS)
            if (promptTokens(request) <= CONTEXT_TOKENS - RESPONSE_TOKENS) {
                return post("$SERVER/v1/chat/completions", request)
            }
            if (turns.isEmpty()) throw ChatError("This message is too long. Shorten it and send again.")
            turns = turns.drop(1)
        }
    }

    private fun chatRequest(system: String, history: List<ChatTurn>, question: String): JSONObject {
        val messages = JSONArray()
        fun add(role: String, text: String) {
            messages.put(JSONObject().put("role", role).put("content", text))
        }
        add("system", system)
        for (turn in history) {
            add("user", turn.question)
            add("assistant", turn.answer)
        }
        add("user", question)
        return JSONObject()
            .put("messages", messages)
            .put("stream", false)
    }

    private fun promptTokens(request: JSONObject): Int {
        val prompt = post("$SERVER/apply-template", request).getString("prompt")
        val input = JSONObject().put("content", prompt).put("parse_special", true)
        return post("$SERVER/tokenize", input).getJSONArray("tokens").length()
    }

    private fun post(url: String, body: JSONObject, key: String? = null): JSONObject {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 5_000
            connection.readTimeout = 120_000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            if (key != null) {
                require(url == GEMINI_URL)
                connection.setRequestProperty("Authorization", "Bearer $key")
            }
            connection.outputStream.use { it.write(body.toString().toByteArray()) }
            val status = connection.responseCode
            if (key != null) {
                when (status) {
                    400, 401, 403 -> throw ChatError("Gemini rejected the request. Check your API key and model access.")
                    429 -> throw ChatError("Gemini’s usage limit was reached. Check your quota or try later.")
                    in 500..599 -> throw ChatError("Gemini is temporarily unavailable. Try again later.")
                }
            } else if (status == 503) {
                throw ChatError("The model is loading. Try again in a moment.")
            }
            if (status !in 200..299) throw ChatError("The model server returned HTTP $status. Try again.")
            return connection.inputStream.bufferedReader().use { JSONObject(it.readText()) }
        } finally {
            connection.disconnect()
        }
    }
}
