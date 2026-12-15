package com.deckapp.feature.session

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

/** Remembers actual visits, including sessions opened by a home-screen widget. */
object SessionLaunchHistory {
    private const val KEY = "last_opened_session"
    private fun preferences(context: Context) = context.applicationContext.getSharedPreferences("session_navigation", Context.MODE_PRIVATE)

    fun record(context: Context, sessionId: Long) {
        preferences(context).edit().putLong(KEY, sessionId).apply()
    }

    fun observe(context: Context): Flow<Long?> = callbackFlow {
        val prefs = preferences(context)
        fun publish() { trySend(prefs.getLong(KEY, -1L).takeIf { it > 0L }) }
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key -> if (key == KEY) publish() }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        publish()
        awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }.distinctUntilChanged()
}
