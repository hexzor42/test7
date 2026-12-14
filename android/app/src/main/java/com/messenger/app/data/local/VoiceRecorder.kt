package com.messenger.app.data.local

import android.content.Context
import android.media.MediaRecorder
import java.io.File

class VoiceRecorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var outFile: File? = null

    fun start(): File {
        outFile = File(context.cacheDir, "voice_${System.currentTimeMillis()}.m4a")
        recorder = (if (android.os.Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else MediaRecorder()).apply {
            setAudioSource(MediaRecorder.AudioSource.MIC)
            setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            setAudioEncodingBitRate(96_000)
            setAudioSamplingRate(44_100)
            setOutputRChannelsCompat()
            setOutputFile(outFile!!.absolutePath)
            prepare()
            start()
        }
        return outFile!!
    }

    private fun MediaRecorder.setOutputRChannelsCompat() {
        try { setAudioChannels(1) } catch (_: Exception) {}
    }

    /** @return durationSec */
    fun stop(cancel: Boolean = false): Pair<File?, Int> {
        val f = outFile
        try { recorder?.apply { stop(); release() } } catch (_: Exception) {}
        recorder = null; outFile = null
        if (cancel) { f?.delete(); return null to 0 }
        if (f == null || !f.exists() || f.length() < 1024) return null to 0
        // длительность через MediaPlayer корректно с release после получения duration
        var durSec = 0
        durSec = try {
            val mp = android.media.MediaPlayer()
            mp.setDataSource(f.absolutePath)
            mp.prepare()
            val ms = mp.duration
            mp.release()
            (ms / 1000).coerceAtLeast(1)
        } catch (_: Exception) {
            // fallback по размеру: 96kbps
            (f.length() * 8 / 96_000).toInt().coerceAtLeast(1)
        }
        return f to durSec
    }

    fun isRecording() = recorder != null
}
