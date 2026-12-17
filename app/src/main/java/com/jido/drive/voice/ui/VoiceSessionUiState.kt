package com.jido.drive.voice.ui

sealed class VoiceSessionUiState {
    object Idle : VoiceSessionUiState()
    data class Listening(val partialText: String = "", val statusHint: String = "") : VoiceSessionUiState()
    data class Processing(val partialText: String = "") : VoiceSessionUiState()
    data class Error(val message: String, val heardText: String = "") : VoiceSessionUiState()
    object Success : VoiceSessionUiState()
}
