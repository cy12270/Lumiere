package com.example.lumiere

import androidx.test.platform.app.InstrumentationRegistry
import android.net.Uri
import android.content.Context
import android.content.ContextWrapper
import java.io.File
import com.example.lumiere.chat.ChatModel
import com.example.lumiere.chat.ModelSettings
import com.example.lumiere.ui.screens.readKeyFile
import com.example.lumiere.ui.screens.validKey
import org.junit.Assert.*
import org.junit.Test

class ModelSettingsTest {
    private fun testContext(): Context {
        val target = InstrumentationRegistry.getInstrumentation().targetContext
        return object : ContextWrapper(target) {
            override fun getNoBackupFilesDir() = File(target.cacheDir, "key-storage-test").apply { mkdirs() }
            override fun getSharedPreferences(name: String, mode: Int) =
                target.getSharedPreferences("test-$name", mode)
        }
    }

    @Test
    fun importsPlainTextAndRejectsOversizedOrMalformedKeys() {
        val context = testContext()
        val file = File.createTempFile("gemini-key-test", ".txt", context.cacheDir)
        try {
            file.writeText("\uFEFF  dummy-key-for-import-test-12345\n")
            val key = readKeyFile(context.contentResolver, Uri.fromFile(file))
            assertEquals("dummy-key-for-import-test-12345", key)
            assertTrue(validKey(key))
            assertFalse(validKey(""))
            assertFalse(validKey("dummy key with spaces"))
            file.writeText("x".repeat(10_000))
            val oversized = readKeyFile(context.contentResolver, Uri.fromFile(file))
            assertTrue(oversized.length <= 1025)
            assertFalse(validKey(oversized))
        } finally {
            file.delete()
        }
    }

    @Test
    fun importedKeySurvivesReloadAndIsRemoved() {
        val context = testContext()
        val settings = ModelSettings(context)
        settings.removeKey()
        settings.model = ChatModel.QWEN
        try {
            settings.saveKey("dummy-key-for-storage-test-12345")
            settings.model = ChatModel.GEMINI
            val reloaded = ModelSettings(context)
            assertTrue(reloaded.hasKey)
            assertEquals(ChatModel.GEMINI, reloaded.model)
            assertEquals("dummy-key-for-storage-test-12345", reloaded.readKey())
            settings.saveKey("replacement-key-for-storage-test")
            assertEquals("replacement-key-for-storage-test", reloaded.readKey())
            reloaded.removeKey()
            assertFalse(settings.hasKey)
            assertEquals(ChatModel.QWEN, settings.model)
        } finally {
            settings.removeKey()
            settings.model = ChatModel.QWEN
        }
    }
}
