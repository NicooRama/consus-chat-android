package com.consus.chat.audio

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import java.io.File

class AudioRecorder(private val context: Context) {

    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null

    fun start(): File {
        val file = File(context.cacheDir, "consus_${System.currentTimeMillis()}.m4a")
        val rec = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        rec.apply {
            setAudioSource(MediaRecorder.AudioSource.MIC)
            setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            setAudioSamplingRate(16_000)
            setAudioChannels(1)
            setAudioEncodingBitRate(64_000)
            setOutputFile(file.absolutePath)
            prepare()
            start()
        }
        recorder = rec
        outputFile = file
        return file
    }

    /**
     * Peak amplitude (0..32767) since the previous call, or 0 when not recording.
     * Reading resets the peak, so poll it at a steady interval to get a usable signal.
     */
    fun maxAmplitude(): Int = try {
        recorder?.maxAmplitude ?: 0
    } catch (_: IllegalStateException) {
        0
    }

    /** Stop recording. Returns the file if recording produced any audio. */
    fun stop(): File? {
        val rec = recorder ?: return null
        return try {
            rec.stop()
            rec.reset()
            rec.release()
            outputFile
        } catch (_: RuntimeException) {
            // stop() throws if no audio was captured; treat as cancelled.
            outputFile?.delete()
            null
        } finally {
            recorder = null
            outputFile = null
        }
    }

    fun cancel() {
        try {
            recorder?.reset()
            recorder?.release()
        } catch (_: Exception) {}
        outputFile?.delete()
        recorder = null
        outputFile = null
    }
}
