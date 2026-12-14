package com.messenger.app.data.local

import android.content.Context
import android.widget.Toast
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer

class VoicePlayer(private val context: Context) {
    private var player: ExoPlayer? = null
    var playingUrl: String? = null
        private set
    private var onDoneCb: (() -> Unit)? = null

    fun toggle(url: String, onDone: () -> Unit = {}) {
        if (playingUrl == url) { stop(); try{ onDone() } catch(_:Exception){}; return }
        stop()
        onDoneCb = onDone
        try {
            val exo = ExoPlayer.Builder(context).build().also { player = it }
            exo.addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(state: Int) {
                    if (state == Player.STATE_ENDED) { val cb = onDoneCb; stop(); try{ cb?.invoke() } catch(_:Exception){} }
                }
                override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                    // Fallback: пробуем без mimeType, с редиректом
                    val msg = error.errorCodeName ?: error.message ?: "неизвестно"
                    // только один toast, без спама
                    try { Toast.makeText(context, "⚠️ $msg", Toast.LENGTH_SHORT).show() } catch(_:Exception){}
                    val cb = onDoneCb; stop(); try{ cb?.invoke() } catch(_:Exception){}
                }
            })
            // Без жесткого mimeType - пусть ExoPlayer сам определит (M4A, MP4, OGG, MP3)
            // Важно для nginx отдающего application/octet-stream
            val item = MediaItem.fromUri(url)
            exo.setMediaItem(item)
            exo.prepare()
            exo.play()
            playingUrl = url
        } catch (e: Exception) {
            try { Toast.makeText(context, "Не удалось воспроизвести: ${e.message}", Toast.LENGTH_SHORT).show() } catch(_:Exception){}
            stop(); try{ onDone() } catch(_:Exception){}
        }
    }

    fun stop() {
        try { player?.stop(); player?.release() } catch (_: Exception) {}
        player = null; playingUrl = null; onDoneCb = null
    }
    fun isPlaying(url: String) = playingUrl == url
    fun release() { stop() }
}
