package org.stypox.dicio.skills.gemini

import android.util.Log
import org.dicio.skill.context.SkillContext

/** Shared by [GeminiSkill] and the text fallback skill. */
object GeminiAsk {
    private val TAG = GeminiAsk::class.simpleName

    /** Whether a Gemini API key has been saved in the skill settings. */
    fun isConfigured(ctx: SkillContext): Boolean =
        GeminiSettings.getApiKey(ctx.android).isNotBlank()

    suspend fun ask(ctx: SkillContext, question: String): GeminiOutput {
        val apiKey = GeminiSettings.getApiKey(ctx.android)
        if (apiKey.isBlank()) {
            return GeminiOutput.NoApiKey
        }
        return try {
            GeminiOutput.Success(
                GeminiClient.ask(
                    apiKey = apiKey,
                    model = GeminiSettings.getModel(ctx.android)
                        .ifEmpty { GeminiSettings.getLastWorkingModel(ctx.android) }
                        .ifEmpty { GeminiClient.DEFAULT_MODEL },
                    question = question,
                    onModelWorked = { GeminiSettings.setLastWorkingModel(ctx.android, it) },
                )
            )
        } catch (e: Exception) {
            Log.e(TAG, "Gemini request failed", e)
            GeminiOutput.Failed(e.message ?: e.javaClass.simpleName)
        }
    }
}
