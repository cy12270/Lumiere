package com.example.lumiere.ui.screens

import android.content.ContentResolver
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import com.example.lumiere.chat.ChatModel
import com.example.lumiere.chat.ChatViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun readKeyFile(resolver: ContentResolver, uri: Uri): String {
    val reader = requireNotNull(resolver.openInputStream(uri)).bufferedReader()
    return reader.use {
        val text = StringBuilder()
        while (text.length <= 1024) {
            val char = it.read()
            if (char == -1) break
            text.append(char.toChar())
        }
        text.toString().removePrefix("\uFEFF").trim()
    }
}

internal fun validKey(key: String) = key.length in 16..512 && key.all { it in '!'..'~' }

@Composable
internal fun ModelPicker(chat: ChatViewModel) {
    var selected by remember { mutableStateOf(chat.model) }
    var key by remember { mutableStateOf("") }
    var importError by remember { mutableStateOf<String?>(null) }
    var importing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val resolver = LocalContext.current.contentResolver
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            importing = true
            try {
                val value = withContext(Dispatchers.IO) { readKeyFile(resolver, uri) }
                require(validKey(value))
                key = value
                importError = null
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                importError = "Choose a text file containing only your Gemini API key."
            } finally {
                importing = false
            }
        }
    }
    val busy = importing || chat.saving
    val gemini = selected == ChatModel.GEMINI
    val canUseKey = if (key.isEmpty()) chat.hasKey else validKey(key)
    AlertDialog(
        onDismissRequest = chat::closeModels,
        properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
        title = { Text("Chat model") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                ChatModel.entries.forEach { model ->
                    Row(
                        modifier = Modifier.fillMaxWidth().selectable(
                            selected = selected == model,
                            enabled = !busy,
                            role = Role.RadioButton,
                            onClick = { selected = model }
                        ).heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected == model, onClick = null)
                        Spacer(Modifier.width(12.dp))
                        Text(if (model == ChatModel.QWEN) "Qwen3 · Local" else "Gemini 3.5 Flash-Lite")
                    }
                }
                if (gemini) {
                    Text(
                        "Gemini messages go to Google. Your Qwen chat stays local.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = key,
                        onValueChange = {
                            key = it.trim()
                            importError = null
                        },
                        label = { Text(if (chat.hasKey) "Replace API key" else "Gemini API key") },
                        singleLine = true,
                        enabled = !busy,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        isError = key.isNotEmpty() && !canUseKey,
                        supportingText = {
                            Text(when {
                                key.isNotEmpty() && !canUseKey -> "Paste the complete key without spaces."
                                key.isEmpty() && chat.hasKey -> "Using the saved key on this device."
                                else -> "Saved encrypted on this device."
                            })
                        }
                    )
                    TextButton(
                        onClick = { picker.launch(arrayOf("text/*", "application/octet-stream")) },
                        enabled = !busy
                    ) { Text(if (importing) "Importing…" else "Import from file") }
                    if (chat.hasKey) {
                        TextButton(
                            onClick = { chat.selectModel(ChatModel.QWEN, removeKey = true) },
                            enabled = !busy
                        ) { Text("Remove saved key", color = MaterialTheme.colorScheme.error) }
                    }
                }
                val message = chat.settingsError ?: importError?.takeIf { gemini }
                if (message != null) Text(message, color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            Button(
                enabled = !busy && (!gemini || canUseKey && importError == null),
                onClick = { chat.selectModel(selected, if (gemini) key else "") }
            ) { Text("Use ${selected.label}") }
        },
        dismissButton = {
            TextButton(onClick = chat::closeModels, enabled = !chat.saving) { Text("Cancel") }
        }
    )
}
