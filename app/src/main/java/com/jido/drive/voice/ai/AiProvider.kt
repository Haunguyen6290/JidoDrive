package com.jido.drive.voice.ai

import com.jido.drive.voice.intent.IntentResult
import com.jido.drive.voice.intent.VoiceContext

interface AiProvider {
    suspend fun understand(text: String, context: VoiceContext): IntentResult
}
