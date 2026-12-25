package org.stypox.dicio.skills.turbosuite

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import org.dicio.skill.context.SkillContext
import org.dicio.skill.skill.AlwaysWorstScore
import org.dicio.skill.skill.FloatScore
import org.dicio.skill.skill.Score
import org.dicio.skill.skill.Skill
import org.dicio.skill.skill.SkillInfo
import org.dicio.skill.skill.SkillOutput
import org.dicio.skill.skill.Specificity
import org.stypox.dicio.io.graphical.HeadlineSpeechSkillOutput
import org.stypox.dicio.settings.ui.SettingsItem

object TurboSuiteInfo : SkillInfo("turbosuite") {
    override fun name(context: Context) = "TurboSuite apps"
    override fun sentenceExample(context: Context) = "Add milk to my tasks"

    @Composable
    override fun icon() = androidx.compose.ui.res.painterResource(org.stypox.dicio.R.drawable.turboengine_mark)

    override fun build(ctx: SkillContext): Skill<*>? {
        HookRegistry.ensureFresh(ctx.android)
        return TurboSuiteSkill(TurboSuiteInfo)
    }

    override val renderSettings: @Composable () -> Unit get() = @Composable {
        val context = LocalContext.current
        var apps by remember { mutableStateOf(summary()) }
        Column {
            SettingsItem(
                modifier = Modifier.clickable {
                    HookRegistry.ensureFresh(context)
                    apps = summary()
                },
                title = "Connected apps",
                description = apps + "\nTap to refresh. Apps that offer voice hooks appear here.",
            )
            // per app, off by default: what the app offers to share is sent to Gemini (Google) with every question it answers
            val connected = HookRegistry.commands.distinctBy { it.component.packageName }
            for (app in connected) {
                val pkg = app.component.packageName
                var on by remember { mutableStateOf(org.stypox.dicio.skills.gemini.GeminiSettings.getShare(context, pkg)) }
                org.stypox.dicio.settings.ui.BooleanSetting(
                    title = "Let Gemini read ${app.appName} data",
                    descriptionOff = "Off. Gemini cannot see it",
                    descriptionOn = "On. What ${app.appName} offers (for music: your playlists, albums, artists and songs) is sent to Gemini with each question it answers",
                ).Render(on) {
                    on = it
                    org.stypox.dicio.skills.gemini.GeminiSettings.setShare(context, pkg, it)
                }
            }
        }
    }

    private fun summary(): String {
        val byApp = HookRegistry.commands.groupBy { it.appName }
        return if (byApp.isEmpty()) "None found" else byApp.entries.joinToString("\n") {
            "${it.key}: ${it.value.size} commands"
        }
    }
}

class TurboSuiteMatch(val command: HookRegistry.Command, val captures: Map<String, String>)

class TurboSuiteSkill(info: SkillInfo) : Skill<TurboSuiteMatch?>(info, Specificity.HIGH) {
    override fun score(ctx: SkillContext, input: String): Pair<Score, TurboSuiteMatch?> {
        HookRegistry.ensureFresh(ctx.android)
        val text = SentencePattern.normalize(input)
        var best: Pair<Float, TurboSuiteMatch>? = null
        for (command in HookRegistry.commands) {
            for (pattern in command.patterns) {
                val m = pattern.match(text) ?: continue
                if (best == null || m.score > best.first) {
                    best = Pair(m.score, TurboSuiteMatch(command, m.captures))
                }
            }
        }
        return best?.let { Pair(FloatScore(it.first), it.second) } ?: Pair(AlwaysWorstScore, null)
    }

    override suspend fun generateOutput(ctx: SkillContext, inputData: TurboSuiteMatch?): SkillOutput {
        val match = inputData ?: return TurboSuiteOutput("Nothing to do")
        val lang = ctx.sentencesLanguage
        val result = HookRegistry.invoke(ctx.android, match.command, match.captures, lang)
        return when {
            result == null -> TurboSuiteOutput("${match.command.appName} did not answer")
            result.second.isBlank() -> TurboSuiteOutput(if (result.first) "Done" else "That did not work")
            else -> TurboSuiteOutput(result.second)
        }
    }
}

class TurboSuiteOutput(private val speech: String) : HeadlineSpeechSkillOutput {
    override fun getSpeechOutput(ctx: SkillContext): String = speech
}
