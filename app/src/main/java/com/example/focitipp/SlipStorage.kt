package com.example.focitipp

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

object SlipStorage {
    private const val PREF = "slip_prefs"
    private const val KEY = "saved_slip"

    private val gson = Gson()

    fun save(context: Context, bets: List<UserBet>) {
        val json = gson.toJson(bets)
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY, json)
            .apply()
    }

    fun load(context: Context): List<UserBet> {
        val json = context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .getString(KEY, null) ?: return emptyList()
        return try {
            val type = object : TypeToken<List<UserBet>>() {}.type
            gson.fromJson(json, type) ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY)
            .apply()
    }
}
