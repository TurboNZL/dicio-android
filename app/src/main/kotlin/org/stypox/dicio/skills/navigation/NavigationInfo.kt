package org.stypox.dicio.skills.navigation

import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.stypox.dicio.settings.ui.SettingsItem
import org.stypox.dicio.settings.ui.StringSetting
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.fragment.app.Fragment
import org.dicio.skill.skill.Skill
import org.dicio.skill.context.SkillContext
import org.dicio.skill.skill.SkillInfo
import org.stypox.dicio.R
import org.stypox.dicio.sentences.Sentences

object NavigationInfo : SkillInfo("navigation") {
    override fun name(context: Context) =
        context.getString(R.string.skill_name_navigation)

    override fun sentenceExample(context: Context) =
        context.getString(R.string.skill_sentence_example_navigation)

    @Composable
    override fun icon() =
        rememberVectorPainter(Icons.Default.Directions)

    override fun build(ctx: SkillContext): Skill<*>? {
        val data = Sentences.Navigation[ctx.sentencesLanguage] ?: return null
        return NavigationSkill(NavigationInfo, data)
    }

    override val renderSettings: @Composable () -> Unit get() = @Composable {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        var text by remember { mutableStateOf(NavigationHome.getText(context)) }
        var resolved by remember { mutableStateOf(NavigationHome.getLabel(context)) }

        Column {
            StringSetting(
                title = "Home address",
                descriptionWhenEmpty = "Type your full address, then say \"navigate home\"",
            ).Render(
                value = text,
                onValueChange = { new ->
                    text = new.trim()
                    scope.launch {
                        resolved = if (text.isEmpty()) "" else "Looking up..."
                        val place = withContext(Dispatchers.IO) {
                            if (text.isEmpty()) {
                                NavigationHome.clear(context)
                                null
                            } else {
                                NavigationHome.save(context, text)
                            }
                        }
                        resolved = when {
                            text.isEmpty() -> ""
                            place != null -> place.label
                            else -> "Could not find that address. Try adding the town and country."
                        }
                    }
                },
            )
            if (resolved.isNotEmpty()) {
                SettingsItem(title = "Home resolved to", description = resolved)
            }
        }
    }
}
