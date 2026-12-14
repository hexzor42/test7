package com.messenger.app.data.local

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import com.messenger.app.R

/**
 * Фирменные звуки Caducei — мягкие, тёплые, НЕ как WhatsApp (резкий тик 1200Гц)
 * и НЕ как Telegram (сухой pop). Два своих:
 *  • msg_sent — лёгкий стеклянный пузырь A5 880Гц + глисс, 0.28с
 *  • msg_received — тёплый двойной перезвон E5+G#5, 0.42с
 */
class SoundManager(context: Context) {
    private val soundPool: SoundPool
    private var sentId: Int = 0
    private var recvId: Int = 0
    private var loadedSent = false
    private var loadedRecv = false
    private var volume = 1f

    init {
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        soundPool = SoundPool.Builder()
            .setMaxStreams(3)
            .setAudioAttributes(attrs)
            .build()
        soundPool.setOnLoadCompleteListener { _, sampleId, status ->
            if (status == 0) {
                if (sampleId == sentId) loadedSent = true
                if (sampleId == recvId) loadedRecv = true
            }
        }
        // оба wav в res/raw — короткие, грузятся мгновенно
        sentId = soundPool.load(context, R.raw.msg_sent, 1)
        recvId = soundPool.load(context, R.raw.msg_received, 1)
    }

    fun playSent() {
        if (loadedSent) {
            // слегка тише и выше — ощущение «улетело»
            soundPool.play(sentId, volume * 0.95f, volume * 0.95f, 1, 0, 1.02f)
        } else {
            // fallback: пробуем всё равно — иногда load ещё не успел
            soundPool.play(sentId, volume, volume, 1, 0, 1.02f)
        }
    }

    fun playReceived() {
        if (loadedRecv) {
            soundPool.play(recvId, volume, volume, 1, 0, 1f)
        } else {
            soundPool.play(recvId, volume, volume, 1, 0, 1f)
        }
    }

    fun setVolume(v: Float) { volume = v.coerceIn(0f, 1f) }

    fun release() {
        try { soundPool.release() } catch (_: Exception) {}
    }
}
