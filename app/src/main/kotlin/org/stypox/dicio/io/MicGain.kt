package org.stypox.dicio.io

import android.content.Context

/** Software microphone boost (1x to 8x) applied to audio before wake word and speech recognition. */
object MicGain {
    const val MIN = 1
    const val MAX = 8

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences("dicio_mic", Context.MODE_PRIVATE)

    fun get(context: Context): Int = prefs(context).getInt("gain", 1).coerceIn(MIN, MAX)
    fun set(context: Context, value: Int) {
        prefs(context).edit().putInt("gain", value.coerceIn(MIN, MAX)).apply()
    }

    /** Multiplies samples in place by [gain], clipping instead of overflowing. */
    fun apply(buffer: ShortArray, length: Int, gain: Int) {
        if (gain <= 1) return
        for (i in 0 until length) {
            buffer[i] = (buffer[i] * gain).coerceIn(-32768, 32767).toShort()
        }
    }
}
