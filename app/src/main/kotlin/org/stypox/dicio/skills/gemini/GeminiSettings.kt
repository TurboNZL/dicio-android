package org.stypox.dicio.skills.gemini

import android.content.Context

/** Gemini settings, stored in plain SharedPreferences (written synchronously with commit()). */
object GeminiSettings {
    private const val FILE = "skill_settings_gemini"
    private const val KEY_API_KEY = "api_key"
    private const val KEY_MODEL = "model"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun getApiKey(context: Context): String = prefs(context).getString(KEY_API_KEY, "")?.trim() ?: ""
    fun setApiKey(context: Context, value: String) {
        prefs(context).edit().putString(KEY_API_KEY, value.trim()).commit()
    }

    fun getModel(context: Context): String = prefs(context).getString(KEY_MODEL, "")?.trim() ?: ""
    fun setModel(context: Context, value: String) {
        prefs(context).edit().putString(KEY_MODEL, value.trim()).commit()
    }

    /** The last model that actually answered, tried first so we do not probe every time. */
    fun getLastWorkingModel(context: Context): String =
        prefs(context).getString("last_working_model", "") ?: ""
    fun setLastWorkingModel(context: Context, value: String) {
        prefs(context).edit().putString("last_working_model", value).apply()
    }

    /** Whether Gemini may run commands in the user's apps (add a task, play a song). It never gets private ones, and is only told whether a command worked unless the app's data is shared (getShare). */
    fun getAppCommands(context: Context): Boolean = prefs(context).getBoolean("app_commands", true)
    fun setAppCommands(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean("app_commands", value).commit()
    }

    /** Per app, off by default: whether Gemini may be sent what that app offers to share (e.g. the song list). */
    fun getShare(context: Context, pkg: String): Boolean = prefs(context).getBoolean("share_$pkg", false)
    fun setShare(context: Context, pkg: String, value: Boolean) {
        prefs(context).edit().putBoolean("share_$pkg", value).commit()
    }
}
