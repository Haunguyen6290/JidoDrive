package com.jido.drive.voice.action

sealed class ActionResult {
    object Success : ActionResult()
    data class Failure(val reason: String) : ActionResult()
}

interface ActionRouter {
    suspend fun execute(intent: com.jido.drive.voice.intent.VoiceIntent): ActionResult
}
