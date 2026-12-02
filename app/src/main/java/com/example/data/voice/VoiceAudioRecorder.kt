package com.example.data.voice

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import com.example.core.logging.SecureLogger
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class VoiceAudioRecorder @Inject constructor(
  @param:ApplicationContext private val context: Context,
) {
  private var recorder: MediaRecorder? = null
  private var outputFile: File? = null

  fun startRecording(): Result<Unit> {
    return runCatching {
      cleanupLocked()
      val file = File(context.cacheDir, "voice_entry_${System.currentTimeMillis()}.m4a")
      val mediaRecorder =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
          MediaRecorder(context)
        } else {
          @Suppress("DEPRECATION")
          MediaRecorder()
        }
      mediaRecorder.apply {
        setAudioSource(MediaRecorder.AudioSource.MIC)
        setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
        setAudioEncodingBitRate(32_000)
        setAudioSamplingRate(16_000)
        setOutputFile(file.absolutePath)
        prepare()
        start()
      }
      recorder = mediaRecorder
      outputFile = file
    }.onFailure {
      SecureLogger.e("VoiceRecorder", "Failed starting audio recording", it)
      cleanupLocked()
    }
  }

  /**
   * Stops recording, returns the encoded M4A audio bytes (guaranteed under 20MB for Gemini inline
   * upload), and immediately deletes the temporary file from cache.
   */
  fun stopAndReadBytes(): Result<ByteArray> {
    val file = outputFile
    return try {
      recorder?.apply {
        stop()
        release()
      }
      recorder = null
      if (file == null || !file.exists()) {
        return Result.failure(IllegalStateException("No audio clip was recorded."))
      }
      val bytes = file.readBytes()
      if (bytes.isEmpty()) {
        return Result.failure(IllegalStateException("Recorded audio clip was empty."))
      }
      if (bytes.size > MAX_INLINE_AUDIO_BYTES) {
        return Result.failure(
          IllegalStateException("Recording exceeds 18MB limit. Please keep clips under 2 minutes.")
        )
      }
      Result.success(bytes)
    } catch (e: Exception) {
      SecureLogger.e("VoiceRecorder", "Failed stopping audio recording", e)
      Result.failure(e)
    } finally {
      runCatching { recorder?.release() }
      recorder = null
      runCatching { file?.delete() }
      outputFile = null
    }
  }

  fun currentAmplitude(): Int =
    runCatching { recorder?.maxAmplitude ?: 0 }.getOrDefault(0)

  fun cancelRecording() {
    cleanupLocked()
  }

  private fun cleanupLocked() {
    runCatching { recorder?.stop() }
    runCatching { recorder?.release() }
    recorder = null
    runCatching { outputFile?.delete() }
    outputFile = null
  }

  private companion object {
    const val MAX_INLINE_AUDIO_BYTES = 18 * 1024 * 1024
  }
}
