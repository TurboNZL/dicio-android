package org.stypox.dicio.io.input.vosk

import android.annotation.SuppressLint
import androidx.car.app.media.CarAudioRecord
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
    private val outRate = sampleRate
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
        val car = CarAudio.record
        if (car == null) {
            recorder.startRecording()
            if (recorder.recordingState == AudioRecord.RECORDSTATE_STOPPED) {
                recorder.stop()
                mainHandler.post { listener.onError(IOException("Failed to start recording. Microphone might be already in use.")) }
                return false
            }
        }
        thread = Thread {
            try {
                if (car != null) carLoop(car, listener) else micLoop(listener)
            } finally {
                if (car != null) {
                    try { car.stopRecording() } catch (_: Exception) {}
                    CarAudio.record = null
                    CarAudio.onFinished?.invoke()
                } else {
                    recorder.stop()
                }
            }
        }.also { it.start() }
        return true
    }

    private fun feed(buffer: ShortArray, length: Int, listener: RecognitionListener) {
        MicGain.apply(buffer, length, gain())
        if (recognizer.acceptWaveForm(buffer, length)) {
            val result = recognizer.result
            mainHandler.post { listener.onResult(result) }
        } else {
            val partial = recognizer.partialResult
            mainHandler.post { listener.onPartialResult(partial) }
        }
    }

    private fun micLoop(listener: RecognitionListener) {
        val buffer = ShortArray(bufferSize)
        while (!Thread.currentThread().isInterrupted) {
            val read = recorder.read(buffer, 0, buffer.size)
            if (read < 0) {
                mainHandler.post { listener.onError(RuntimeException("error reading audio buffer")) }
                break
            }
            feed(buffer, read, listener)
        }
    }

    /** The car microphone gives 16 kHz mono PCM; resample linearly to the recognizer rate. */
    private fun carLoop(car: CarAudioRecord, listener: RecognitionListener) {
        val carRate = 16000f
        val ratio = outRate / carRate
        val bytes = ByteArray(6400)
        val maxOut = (bytes.size / 2 * ratio).toInt() + 2
        val out = ShortArray(maxOut)
        try {
            car.startRecording()
        } catch (e: Exception) {
            mainHandler.post { listener.onError(e) }
            return
        }
        while (!Thread.currentThread().isInterrupted) {
            val n = car.read(bytes, 0, bytes.size)
            if (n < 0) {
                mainHandler.post { listener.onError(RuntimeException("error reading car audio")) }
                break
            }
            val samples = n / 2
            if (samples < 2) continue
            val outCount = ((samples - 1) * ratio).toInt()
            for (i in 0 until outCount) {
                val pos = i / ratio
                val i0 = pos.toInt()
                val frac = pos - i0
                val s0 = (bytes[2 * i0].toInt() and 0xff) or (bytes[2 * i0 + 1].toInt() shl 8)
                val s1 = (bytes[2 * i0 + 2].toInt() and 0xff) or (bytes[2 * i0 + 3].toInt() shl 8)
                out[i] = (s0 + (s1 - s0) * frac).toInt().toShort()
            }
            feed(out, outCount, listener)
        }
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
