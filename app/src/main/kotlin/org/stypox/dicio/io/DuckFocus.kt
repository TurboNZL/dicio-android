package org.stypox.dicio.io

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper

/**
 * Asks for transient "may duck" audio focus while Dicio listens and speaks, so music from other
 * apps (e.g. TurboMusic) gets quieter instead of talking over the answer. Released when the answer
 * has been spoken, on error, or after 30 seconds at the latest.
 */
object DuckFocus {
    private val handler = Handler(Looper.getMainLooper())
    private var audioManager: AudioManager? = null
    private var request: AudioFocusRequest? = null
    private val releaseRunnable = Runnable { release() }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences("dicio_mic", Context.MODE_PRIVATE)

    fun isEnabled(context: Context): Boolean = prefs(context).getBoolean("duck", true)
    fun setEnabled(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean("duck", value).apply()
    }

    @Synchronized
    fun acquire(context: Context) {
        if (!isEnabled(context)) return
        val am = audioManager
            ?: (context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager)
                .also { audioManager = it }
        if (request == null) {
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setOnAudioFocusChangeListener { }
                .build()
            if (am.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
                request = req
            }
        }
        handler.removeCallbacks(releaseRunnable)
        handler.postDelayed(releaseRunnable, 30_000)
    }

    @Synchronized
    fun release() {
        handler.removeCallbacks(releaseRunnable)
        val req = request ?: return
        audioManager?.abandonAudioFocusRequest(req)
        request = null
    }
}
