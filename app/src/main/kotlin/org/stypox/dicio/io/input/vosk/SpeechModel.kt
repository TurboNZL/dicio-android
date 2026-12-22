package org.stypox.dicio.io.input.vosk

import android.content.Context

/** Lets the user choose Vosk's large English model instead of the small one. */
object SpeechModel {
    const val LARGE_EN_URL = "https://alphacephei.com/vosk/models/vosk-model-en-us-0.22-lgraph.zip"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences("dicio_mic", Context.MODE_PRIVATE)

    fun isLarge(context: Context): Boolean = prefs(context).getBoolean("large_model", false)
    fun setLarge(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean("large_model", value).apply()
    }
}
