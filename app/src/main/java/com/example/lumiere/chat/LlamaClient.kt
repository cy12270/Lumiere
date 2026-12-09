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

object LlamaClient {
    private const val SERVER = "http://10.0.2.2:8080"
    private const val CONTEXT_TOKENS = 2048
    private const val RESPONSE_TOKENS = 256

    suspend fun reply(history: List<ChatTurn>, question: String, mood: String): String =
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

            var turns = history.takeLast(6)
            var request = chatRequest(system, turns, question)
            // Count the rendered Qwen chat template, including role markers and special tokens.
            while (promptTokens(request) > CONTEXT_TOKENS - RESPONSE_TOKENS) {
                if (turns.isEmpty()) throw ChatError("This message is too long. Shorten it and send again.")
                turns = turns.drop(1)
                request = chatRequest(system, turns, question)
            }
            val result = post("/v1/chat/completions", request)
            val message = result.getJSONArray("choices").getJSONObject(0).getJSONObject("message")
            val answer = (message.opt("content") as? String)?.trim()
            if (answer.isNullOrEmpty()) throw ChatError("The model returned an empty reply. Try again.")
            answer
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
            .put("chat_template_kwargs", JSONObject().put("enable_thinking", false))
            .put("max_tokens", RESPONSE_TOKENS)
            .put("stream", false)
    }

    private fun promptTokens(request: JSONObject): Int {
        val prompt = post("/apply-template", request).getString("prompt")
        val input = JSONObject().put("content", prompt).put("parse_special", true)
        return post("/tokenize", input).getJSONArray("tokens").length()
    }

    private fun post(path: String, body: JSONObject): JSONObject {
        val connection = URL(SERVER + path).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 5_000
            connection.readTimeout = 120_000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.outputStream.use { it.write(body.toString().toByteArray()) }
            val status = connection.responseCode
            if (status == 503) throw ChatError("The model is loading. Try again in a moment.")
            if (status !in 200..299) throw ChatError("The model server returned HTTP $status. Try again.")
            return connection.inputStream.bufferedReader().use { JSONObject(it.readText()) }
        } finally {
            connection.disconnect()
        }
    }
}
