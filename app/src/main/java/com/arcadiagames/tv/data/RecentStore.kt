package com.arcadiagames.tv.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Guarda os últimos jogos abertos, para a fileira "Continuar jogando". */
class RecentStore(context: Context) {
    private val prefs = context.getSharedPreferences("arcadia_recent", Context.MODE_PRIVATE)

    fun ids(): List<String> {
        val raw = prefs.getString(KEY, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).map { array.getJSONObject(it).getString("id") }
        }.getOrDefault(emptyList())
    }

    fun add(gameId: String) {
        val list = ids().filter { it != gameId }.toMutableList()
        list.add(0, gameId)
        val array = JSONArray()
        list.take(MAX).forEach { id ->
            array.put(JSONObject().put("id", id).put("t", System.currentTimeMillis()))
        }
        prefs.edit().putString(KEY, array.toString()).apply()
    }

    companion object {
        private const val KEY = "recent"
        private const val MAX = 20
    }
}
