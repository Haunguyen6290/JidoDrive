package com.jido.drive.voice.places

import android.content.Context
import com.jido.drive.voice.settings.SmartVoiceSettings
import kotlinx.coroutines.flow.first

suspend fun loadPlaceCategoriesIfCustomized(context: Context) {
    try {
        val json = SmartVoiceSettings(context).placeCategoriesJson.first()
        if (!json.isNullOrBlank()) PlaceCategories.loadFromJson(json)
    } catch (_: Exception) {}
}

fun loadPlaceCategoriesIfCustomizedBlocking(context: Context) {
    try {
        val json = SmartVoiceSettings(context).placeCategoriesJsonBlocking()
        if (!json.isNullOrBlank()) PlaceCategories.loadFromJson(json)
    } catch (_: Exception) {}
}
