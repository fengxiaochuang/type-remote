package com.atharok.btremote.ui.screens

import android.content.Context
import org.json.JSONArray
import org.json.JSONException

internal class PhoneClipboardHistory(context: Context) {
    private val preferences = context.getSharedPreferences("phone_clipboard", Context.MODE_PRIVATE)

    fun read(): List<String> {
        val stored = preferences.getString("history", null) ?: return emptyList()
        val entries = try {
            JSONArray(stored)
        } catch (_: JSONException) {
            return emptyList()
        }
        return List(minOf(entries.length(), 20)) { index -> entries.optString(index) }
            .filter(String::isNotEmpty)
    }

    fun record(text: String): List<String> {
        if (text.isBlank() || text.length > 4096) return read()
        val updated = (listOf(text) + read().filterNot { it == text }).take(20)
        return write(updated)
    }

    fun delete(text: String): List<String> = write(read().filterNot { it == text })

    fun restore(text: String, index: Int): List<String> {
        val entries = read()
        if (text in entries) return entries
        return write(entries.toMutableList().apply {
            add(index.coerceIn(0, size), text)
        }.take(20))
    }

    fun clear() {
        preferences.edit().remove("history").apply()
    }

    private fun write(entries: List<String>): List<String> {
        preferences.edit().putString("history", JSONArray(entries).toString()).apply()
        return entries
    }
}
