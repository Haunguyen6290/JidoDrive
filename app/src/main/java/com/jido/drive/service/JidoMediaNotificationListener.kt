package com.jido.drive.service

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.service.notification.NotificationListenerService
import androidx.core.app.NotificationManagerCompat

data class ExternalMediaState(
    val title: String = "Chưa có nhạc đang phát",
    val artist: String = "Mở MVtube, YouTube, Spotify hoặc Zing MP3",
    val packageName: String = "",
    val artwork: Bitmap? = null,
    val isPlaying: Boolean = false
)

class JidoMediaNotificationListener : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        instance = this
    }

    override fun onListenerDisconnected() {
        if (instance === this) instance = null
        super.onListenerDisconnected()
    }

    companion object {
        @Volatile
        var instance: JidoMediaNotificationListener? = null
            private set

        fun isPermissionGranted(context: Context): Boolean {
            return NotificationManagerCompat.getEnabledListenerPackages(context)
                .contains(context.packageName)
        }

        private fun getActiveController(context: Context): MediaController? {
            if (!isPermissionGranted(context)) return null
            return try {
                val mgr = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
                val component = ComponentName(context, JidoMediaNotificationListener::class.java)
                val controllers = mgr.getActiveSessions(component)
                controllers.firstOrNull {
                    it.playbackState?.state == PlaybackState.STATE_PLAYING
                } ?: controllers.firstOrNull()
            } catch (_: Exception) {
                null
            }
        }

        fun getCurrentState(context: Context): ExternalMediaState {
            val ctrl = getActiveController(context) ?: return ExternalMediaState()
            val meta = ctrl.metadata
            val title = meta?.getString(MediaMetadata.METADATA_KEY_TITLE)
                ?.takeIf { it.isNotBlank() } ?: "Đang phát nhạc"
            val artist = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST)
                ?.takeIf { it.isNotBlank() } ?: ctrl.packageName
            val art = meta?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_ART)
            val playing = ctrl.playbackState?.state == PlaybackState.STATE_PLAYING
            return ExternalMediaState(title, artist, ctrl.packageName, art, playing)
        }

        fun togglePlayPause(context: Context): Boolean {
            val ctrl = getActiveController(context) ?: return false
            val playing = ctrl.playbackState?.state == PlaybackState.STATE_PLAYING
            if (playing) ctrl.transportControls.pause() else ctrl.transportControls.play()
            return true
        }

        fun next(context: Context): Boolean {
            val ctrl = getActiveController(context) ?: return false
            ctrl.transportControls.skipToNext()
            return true
        }

        fun previous(context: Context): Boolean {
            val ctrl = getActiveController(context) ?: return false
            ctrl.transportControls.skipToPrevious()
            return true
        }
    }
}
