package org.stypox.dicio.skills.gemini

import org.dicio.skill.context.SkillContext
import org.stypox.dicio.R
import org.stypox.dicio.io.graphical.HeadlineSpeechSkillOutput
import org.stypox.dicio.util.getString

sealed interface GeminiOutput : HeadlineSpeechSkillOutput {
    data class Success(val answer: String) : GeminiOutput {
        override fun getSpeechOutput(ctx: SkillContext): String = answer
    }

    object NoApiKey : GeminiOutput {
        override fun getSpeechOutput(ctx: SkillContext): String =
            ctx.getString(R.string.skill_gemini_no_api_key)
    }

    data class Failed(val reason: String = "") : GeminiOutput {
        override fun getSpeechOutput(ctx: SkillContext): String =
            ctx.getString(R.string.skill_gemini_failed) +
                if (reason.isBlank()) "" else ": " + reason.take(200)
    }
}
