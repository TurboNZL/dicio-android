package org.stypox.dicio.skills.gemini

import android.util.Log
import kotlinx.coroutines.flow.first
import org.dicio.skill.context.SkillContext
import org.stypox.dicio.skills.gemini.GeminiInfo.geminiDataStore

/** Shared by [GeminiSkill] and the text fallback skill. */
object GeminiAsk {
    private val TAG = GeminiAsk::class.simpleName

    /** Whether a Gemini API key has been saved in the skill settings. */
    suspend fun isConfigured(ctx: SkillContext): Boolean =
        ctx.android.geminiDataStore.data.first().apiKey.isNotBlank()

    suspend fun ask(ctx: SkillContext, question: String): GeminiOutput {
        val settings = ctx.android.geminiDataStore.data.first()
        if (settings.apiKey.isBlank()) {
            return GeminiOutput.NoApiKey
        }
        return try {
            GeminiOutput.Success(
                GeminiClient.ask(
                    apiKey = settings.apiKey.trim(),
                    model = settings.model.trim().ifEmpty { GeminiClient.DEFAULT_MODEL },
                    question = question,
                )
            )
        } catch (e: Exception) {
            Log.e(TAG, "Gemini request failed", e)
            GeminiOutput.Failed
        }
    }
}
