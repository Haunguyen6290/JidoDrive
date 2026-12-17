package com.jido.drive.voice.intent

interface AiEngine {
    suspend fun understand(text: String, context: VoiceContext): IntentResult
}
