package com.jido.drive.voice.intent

object IntentParser {
    fun normalize(text: String): String =
        text.lowercase().trim().replace(Regex("\\s+"), " ")
}
