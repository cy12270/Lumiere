package com.example.lumiere.chat

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import java.io.File
import java.io.IOException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class ModelSettings(context: Context) {
    private val preferences = context.getSharedPreferences("chat", Context.MODE_PRIVATE)
    private val keyFile = AtomicFile(File(context.noBackupFilesDir, "gemini.key"))
    val hasKey get() = keyFile.baseFile.exists()

    var model: ChatModel
        get() = if (hasKey && preferences.getBoolean("useGemini", false)) ChatModel.GEMINI else ChatModel.QWEN
        set(value) = preferences.edit().putBoolean("useGemini", value == ChatModel.GEMINI).apply()

    private fun encryptionKey(): SecretKey {
        val alias = "lumiere-gemini"
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        val spec = KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            .apply { init(spec) }.generateKey()
    }

    fun saveKey(key: String) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, encryptionKey())
        val encrypted = cipher.doFinal(key.toByteArray())
        val output = keyFile.startWrite()
        try {
            output.write(cipher.iv)
            output.write(encrypted)
            keyFile.finishWrite(output)
        } catch (e: IOException) {
            keyFile.failWrite(output)
            throw e
        }
    }

    fun readKey(): String = try {
        val bytes = keyFile.readFully()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        // Android Keystore generates a 12-byte GCM nonce followed here by ciphertext and tag.
        cipher.init(Cipher.DECRYPT_MODE, encryptionKey(), GCMParameterSpec(128, bytes, 0, 12))
        String(cipher.doFinal(bytes, 12, bytes.size - 12), Charsets.UTF_8)
    } catch (_: Exception) {
        throw ChatError("Couldn’t read the Gemini key. Import it again in the model selector.")
    }

    fun removeKey() {
        keyFile.delete()
        if (hasKey) throw IOException("Could not remove key")
    }
}
