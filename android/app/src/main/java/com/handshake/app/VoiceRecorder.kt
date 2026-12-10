package com.handshake.app

import android.content.Context
import android.media.MediaRecorder
import java.io.File

/** Records a short AAC voice note into cacheDir. */
class VoiceRecorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var output: File? = null
    private var startedAt = 0L

    val isRecording: Boolean get() = recorder != null

    fun start(): Boolean {
        if (recorder != null) return false
        return try {
            val file = File(context.cacheDir, "voice_${System.currentTimeMillis()}.m4a")
            @Suppress("DEPRECATION")
            val media = MediaRecorder()
            media.setAudioSource(MediaRecorder.AudioSource.MIC)
            media.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            media.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            media.setAudioChannels(1)
            media.setAudioSamplingRate(44100)
            media.setAudioEncodingBitRate(64_000)
            media.setOutputFile(file.absolutePath)
            media.prepare()
            media.start()
            recorder = media
            output = file
            startedAt = System.currentTimeMillis()
            true
        } catch (e: Exception) {
            release()
            false
        }
    }

    /** @return file + duration in ms, or null if nothing was recorded. */
    fun stop(): Pair<File, Long>? {
        val media = recorder ?: return null
        val file = output
        val duration = System.currentTimeMillis() - startedAt
        return try {
            media.stop()
            media.release()
            recorder = null
            if (file != null && file.exists() && file.length() > 0) file to duration else null
        } catch (e: Exception) {
            release()
            null
        }
    }

    fun cancel() {
        release()
    }

    private fun release() {
        runCatching { recorder?.stop() }
        runCatching { recorder?.release() }
        recorder = null
        output?.delete()
        output = null
    }
}
