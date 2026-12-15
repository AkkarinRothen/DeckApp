package com.deckapp.feature.draw.components.playmat

import android.content.Context

/** Stored on this installation, independently of the session's shared board memory. */
internal class PlaymatDevicePreferences(context: Context, private val key: String) {
    private val preferences = context.getSharedPreferences("playmat_device_views", Context.MODE_PRIVATE)
    data class Camera(val centerX: Float, val centerY: Float, val zoom: Float)
    fun camera(): Camera? = if (!preferences.contains("$key.zoom")) null else Camera(
        preferences.getFloat("$key.x", 0f), preferences.getFloat("$key.y", 0f),
        preferences.getFloat("$key.zoom", 1f).coerceIn(0.1f, 2.5f))
    fun saveCamera(centerX: Float, centerY: Float, zoom: Float) {
        preferences.edit().putFloat("$key.x", centerX).putFloat("$key.y", centerY).putFloat("$key.zoom", zoom).apply()
    }
    fun handVisible(default: Boolean) = preferences.getBoolean("$key.hand", default)
    fun drawerVisible(default: Boolean) = preferences.getBoolean("$key.drawer", default)
    fun drawerTab(default: Int) = preferences.getInt("$key.tab", default).coerceIn(0, 1)
    fun savePanels(hand: Boolean, drawer: Boolean, tab: Int = 0) {
        preferences.edit().putBoolean("$key.hand", hand).putBoolean("$key.drawer", drawer).putInt("$key.tab", tab).apply()
    }
}
