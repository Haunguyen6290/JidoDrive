package com.jido.drive.voice.settings

data class DeviceProfile(
    val device: String = "Jido Drive Box",
    val androidApi: Int = 34,
    val defaultLanguage: String = "vi-VN",
    val voiceAssistantMode: String = "VOICE_INTERACTION_SERVICE"
)
