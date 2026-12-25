package org.stypox.dicio.skills.gemini

import android.util.Log
import org.dicio.skill.context.SkillContext
import org.dicio.skill.skill.SkillOutput
import org.stypox.dicio.skills.turbosuite.HookRegistry
import org.stypox.dicio.skills.turbosuite.TurboSuiteOutput

/** Shared by [GeminiSkill] and the text fallback skill. */
object GeminiAsk {
    private val TAG = GeminiAsk::class.simpleName

    /** Whether a Gemini API key has been saved in the skill settings. */
    fun isConfigured(ctx: SkillContext): Boolean =
        GeminiSettings.getApiKey(ctx.android).isNotBlank()

    suspend fun ask(ctx: SkillContext, question: String): SkillOutput {
        val apiKey = GeminiSettings.getApiKey(ctx.android)
        if (apiKey.isBlank()) {
            return GeminiOutput.NoApiKey
        }
        HookRegistry.ensureFresh(ctx.android)
        // only commands that act (add, play, pause), never ones that read personal content aloud; and Gemini is only told their
        // names and example sentences: what a command answers goes straight to the speaker, not back to Gemini
        val commands = if (GeminiSettings.getAppCommands(ctx.android)) HookRegistry.commands.filter { !it.private } else emptyList()
        val tools = commands.map { GeminiClient.Tool("${it.appName}/${it.id}", it.sentences) }
        // data from apps the user allowed one by one in the TurboSuite apps settings (nothing otherwise)
        val shared = StringBuilder()
        for (app in HookRegistry.commands.distinctBy { it.component.packageName }) {
            if (!GeminiSettings.getShare(ctx.android, app.component.packageName)) continue
            HookRegistry.shareContext(ctx.android, app.component)?.let {
                shared.append("Data from the user's ${app.appName} app (use it to choose or answer, do not read it all out):\n").append(it).append("\n\n")
            }
        }
        return try {
            val reply = GeminiClient.ask(
                    apiKey = apiKey,
                    model = GeminiSettings.getModel(ctx.android)
                        .ifEmpty { GeminiSettings.getLastWorkingModel(ctx.android) }
                        .ifEmpty { GeminiClient.DEFAULT_MODEL },
                    question = question,
                    tools = tools,
                    extraContext = shared.toString(),
                    onModelWorked = { GeminiSettings.setLastWorkingModel(ctx.android, it) },
                )
            when (reply) {
                is GeminiClient.Reply.Text -> GeminiOutput.Success(reply.text)
                is GeminiClient.Reply.AppCall -> runCommand(ctx, commands, reply)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Gemini request failed", e)
            GeminiOutput.Failed(e.message ?: e.javaClass.simpleName)
        }
    }

    /** Gemini chose an app command: run it through the same hook the local matcher uses. */
    private suspend fun runCommand(
        ctx: SkillContext,
        commands: List<HookRegistry.Command>,
        call: GeminiClient.Reply.AppCall,
    ): SkillOutput {
        val command = commands.firstOrNull { "${it.appName}/${it.id}" == call.command }
            ?: return GeminiOutput.Failed("unknown command ${call.command}")
        val result = HookRegistry.invoke(ctx.android, command, call.args, ctx.sentencesLanguage)
        return when {
            result == null -> TurboSuiteOutput("${command.appName} did not answer")
            result.second.isBlank() -> TurboSuiteOutput(if (result.first) "Done" else "That did not work")
            else -> TurboSuiteOutput(result.second)
        }
    }
}
