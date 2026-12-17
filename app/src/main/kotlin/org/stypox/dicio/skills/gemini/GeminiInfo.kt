package org.stypox.dicio.skills.gemini

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.dataStore
import kotlinx.coroutines.launch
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

    internal val Context.geminiDataStore by dataStore(
        fileName = "skill_settings_gemini.pb",
        serializer = SkillSettingsGeminiSerializer,
        corruptionHandler = ReplaceFileCorruptionHandler {
            SkillSettingsGeminiSerializer.defaultValue
        },
    )

    override val renderSettings: @Composable () -> Unit get() = @Composable {
        val dataStore = LocalContext.current.geminiDataStore
        val data by dataStore.data.collectAsState(SkillSettingsGeminiSerializer.defaultValue)
        val scope = rememberCoroutineScope()

        Column {
            StringSetting(
                title = stringResource(R.string.pref_gemini_api_key),
                descriptionWhenEmpty = stringResource(R.string.pref_gemini_api_key_empty),
            ).Render(
                value = data.apiKey,
                onValueChange = { apiKey ->
                    scope.launch {
                        dataStore.updateData { it.toBuilder().setApiKey(apiKey.trim()).build() }
                    }
                },
            )

            StringSetting(
                title = stringResource(R.string.pref_gemini_model),
                descriptionWhenEmpty = GeminiClient.DEFAULT_MODEL,
            ).Render(
                value = data.model,
                onValueChange = { model ->
                    scope.launch {
                        dataStore.updateData { it.toBuilder().setModel(model.trim()).build() }
                    }
                },
            )
        }
    }
}
