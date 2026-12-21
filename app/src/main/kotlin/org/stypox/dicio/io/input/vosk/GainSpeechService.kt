package org.stypox.dicio.io.input.vosk

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import org.stypox.dicio.io.MicGain
import org.vosk.Recognizer
import org.vosk.android.RecognitionListener
import java.io.IOException

/**
 * Replacement for Vosk's `SpeechService` that has the same behavior, but multiplies the audio by
 * [gain] before giving it to the recognizer (software microphone boost).
 */
class GainSpeechService(
    private val recognizer: Recognizer,
    sampleRate: Float,
    private val gain: () -> Int,
) {
    private val bufferSize = Math.round(sampleRate * 0.4f)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val recorder: AudioRecord
    private var thread: Thread? = null
    private var listener: RecognitionListener? = null

    init {
        @SuppressLint("MissingPermission")
        recorder = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            sampleRate.toInt(),
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            bufferSize * 2,
        )
        if (recorder.state == AudioRecord.STATE_UNINITIALIZED) {
            recorder.release()
            throw IOException("Failed to initialize recorder. Microphone might be already in use.")
        }
    }

    @Synchronized
    fun startListening(listener: RecognitionListener): Boolean {
        if (thread != null) return false
        this.listener = listener
        recognizer.reset()
        recorder.startRecording()
        if (recorder.recordingState == AudioRecord.RECORDSTATE_STOPPED) {
            recorder.stop()
            mainHandler.post { listener.onError(IOException("Failed to start recording. Microphone might be already in use.")) }
            return false
        }
        thread = Thread {
            val buffer = ShortArray(bufferSize)
            while (!Thread.currentThread().isInterrupted) {
                val read = recorder.read(buffer, 0, buffer.size)
                if (read < 0) {
                    mainHandler.post { listener.onError(RuntimeException("error reading audio buffer")) }
                    break
                }
                MicGain.apply(buffer, read, gain())
                if (recognizer.acceptWaveForm(buffer, read)) {
                    val result = recognizer.result
                    mainHandler.post { listener.onResult(result) }
                } else {
                    val partial = recognizer.partialResult
                    mainHandler.post { listener.onPartialResult(partial) }
                }
            }
            recorder.stop()
        }.also { it.start() }
        return true
    }

    @Synchronized
    fun stop(): Boolean {
        val t = thread ?: return false
        t.interrupt()
        t.join()
        thread = null
        val l = listener
        if (l != null) {
            val final = recognizer.finalResult
            mainHandler.post { l.onFinalResult(final) }
        }
        return true
    }

    fun shutdown() {
        recorder.release()
    }
}
