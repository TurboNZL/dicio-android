package org.stypox.dicio.skills.gemini

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import kotlinx.coroutines.launch
import org.stypox.dicio.BuildConfig
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import org.dicio.skill.context.SkillContext
import org.dicio.skill.skill.Skill
import org.dicio.skill.skill.SkillInfo
import org.stypox.dicio.R
import org.stypox.dicio.sentences.Sentences
import org.stypox.dicio.settings.ui.StringSetting

object GeminiInfo : SkillInfo("gemini") {
    override fun name(context: Context) =
        context.getString(R.string.skill_name_gemini)

    override fun sentenceExample(context: Context) =
        context.getString(R.string.skill_sentence_example_gemini)

    @Composable
    override fun icon() =
        rememberVectorPainter(Icons.Default.AutoAwesome)

    override fun build(ctx: SkillContext): Skill<*>? {
        val data = Sentences.Gemini[ctx.sentencesLanguage] ?: return null
        return GeminiSkill(GeminiInfo, data)
    }

    override val renderSettings: @Composable () -> Unit get() = @Composable {
        val context = LocalContext.current
        var apiKey by remember { mutableStateOf(GeminiSettings.getApiKey(context)) }
        var model by remember { mutableStateOf(GeminiSettings.getModel(context)) }

        Column {
            StringSetting(
                title = stringResource(R.string.pref_gemini_api_key),
                descriptionWhenEmpty = stringResource(R.string.pref_gemini_api_key_empty),
            ).Render(
                value = apiKey,
                onValueChange = {
                    apiKey = it.trim()
                    GeminiSettings.setApiKey(context, apiKey)
                },
            )

            var appCommands by remember { mutableStateOf(GeminiSettings.getAppCommands(context)) }
            org.stypox.dicio.settings.ui.BooleanSetting(
                title = "Let Gemini use my apps",
                descriptionOff = "Off: Gemini only answers",
                descriptionOn = "Gemini can add a task or play a song when you ask. It cannot read your tasks aloud, and only sees an app's data if you allow that under TurboSuite apps",
            ).Render(appCommands) {
                appCommands = it
                GeminiSettings.setAppCommands(context, it)
            }

            StringSetting(
                title = stringResource(R.string.pref_gemini_model),
                descriptionWhenEmpty = GeminiClient.DEFAULT_MODEL,
            ).Render(
                value = model,
                onValueChange = {
                    model = it.trim()
                    GeminiSettings.setModel(context, model)
                },
            )
        }
    }
}
