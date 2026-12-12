package com.atharok.btremote.data.repositories

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import com.atharok.btremote.domain.entities.remoteInput.keyboard.KeyboardKey
import com.atharok.btremote.domain.entities.remoteInput.keyboard.KeyboardMacro
import com.atharok.btremote.domain.entities.remoteInput.keyboard.MacroEvent
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileNotFoundException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal class KeyboardMacroStore(context: Context) {
    private val file = AtomicFile(File(context.noBackupFilesDir, "keyboard_macros"))

    fun read(): List<KeyboardMacro> {
        val bytes = try {
            file.readFully()
        } catch (error: FileNotFoundException) {
            if (file.baseFile.exists()) throw error
            return emptyList()
        }
        require(bytes.size >= IV_BYTES + TAG_BYTES)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(
            Cipher.DECRYPT_MODE,
            checkNotNull(keyStore().getKey(KEY_ALIAS, null) as? SecretKey),
            GCMParameterSpec(TAG_BYTES * 8, bytes.copyOfRange(0, IV_BYTES))
        )
        val json = JSONArray(cipher.doFinal(bytes, IV_BYTES, bytes.size - IV_BYTES).decodeToString())
        return List(json.length()) { index ->
            val macro = json.getJSONObject(index)
            val events = macro.getJSONArray("events")
            KeyboardMacro(macro.getString("id"), List(events.length()) { eventIndex ->
                val event = events.getJSONObject(eventIndex)
                when (event.getString("type")) {
                    "text" -> MacroEvent.Text(event.getString("value"))
                    "key" -> MacroEvent.Key(
                        if (event.isNull("key")) null else KeyboardKey.valueOf(event.getString("key")),
                        event.getInt("modifiers")
                    )
                    else -> error("Unknown keyboard macro event")
                }
            })
        }
    }

    fun write(macros: List<KeyboardMacro>) {
        val json = JSONArray()
        for (macro in macros) {
            val events = JSONArray()
            for (event in macro.events) {
                val encoded = JSONObject()
                when (event) {
                    is MacroEvent.Text -> encoded.put("type", "text").put("value", event.value)
                    is MacroEvent.Key -> encoded.put("type", "key")
                        .put("key", event.key?.name ?: JSONObject.NULL)
                        .put("modifiers", event.modifiers)
                }
                events.put(encoded)
            }
            json.put(JSONObject().put("id", macro.id).put("events", events))
        }

        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        check(cipher.iv.size == IV_BYTES)
        val encrypted = cipher.iv + cipher.doFinal(json.toString().encodeToByteArray())
        val output = file.startWrite()
        try {
            output.write(encrypted)
            file.finishWrite(output)
        } catch (error: Exception) {
            file.failWrite(output)
            throw error
        }
    }

    private fun keyStore(): KeyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    private fun getOrCreateKey(): SecretKey {
        (keyStore().getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(
                KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()
            )
            generateKey()
        }
    }

    private companion object {
        const val KEY_ALIAS = "keyboard_macros_v1"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
        const val TAG_BYTES = 16
    }
}
