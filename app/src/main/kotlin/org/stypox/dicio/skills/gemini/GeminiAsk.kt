package org.stypox.dicio.skills.gemini

import android.util.Log
import org.dicio.skill.context.SkillContext
import org.dicio.skill.skill.SkillOutput
import org.json.JSONObject
import org.stypox.dicio.skills.turbosuite.HookRegistry
import org.stypox.dicio.skills.turbosuite.TurboSuiteOutput

/** Shared by [GeminiSkill] and the text fallback skill. */
object GeminiAsk {
    private val TAG = GeminiAsk::class.simpleName
    private const val MAX_EXCHANGES = 8
    private const val FORGET_AFTER_MS = 10 * 60_000L

    /**
     * The conversation so far, only in memory: what was asked of Gemini and what it answered. Requests this phone handled by itself
     * (such as reading the tasks aloud) never pass through here, so they are not in it.
     */
    private val exchanges = ArrayDeque<List<JSONObject>>()
    private var lastAt = 0L

    @Synchronized
    private fun history(): List<JSONObject> {
        if (System.currentTimeMillis() - lastAt > FORGET_AFTER_MS) exchanges.clear()
        return exchanges.flatten()
    }

    @Synchronized
    private fun remember(vararg turns: JSONObject) {
        exchanges.addLast(turns.toList())
        while (exchanges.size > MAX_EXCHANGES) exchanges.removeFirst()
        lastAt = System.currentTimeMillis()
    }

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
        // names and example sentences
        val commands = if (GeminiSettings.getAppCommands(ctx.android)) HookRegistry.commands.filter { !it.private } else emptyList()
        val tools = commands.map { GeminiClient.Tool("${it.appName}/${it.id}", it.sentences) }
        // data from apps the user allowed one by one in the TurboSuite apps settings; for the others Gemini is told it cannot see any,
        // or it recommends songs the user does not have
        val shared = StringBuilder()
        for (app in HookRegistry.commands.distinctBy { it.component.packageName }) {
            val data = if (GeminiSettings.getShare(ctx.android, app.component.packageName)) {
                HookRegistry.shareContext(ctx.android, app.component)
            } else {
                null
            }
            if (data != null) {
                shared.append("What the user has in their ${app.appName} app. When they ask for a recommendation or for something to play, choose only from this list. Do not read the list out:\n")
                    .append(data).append("\n\n")
            } else {
                shared.append("You cannot see what the user has in their ${app.appName} app. Say so instead of guessing what is in it.\n\n")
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
                    history = history(),
                    onModelWorked = { GeminiSettings.setLastWorkingModel(ctx.android, it) },
                )
            when (reply) {
                is GeminiClient.Reply.Text -> {
                    remember(GeminiClient.userTurn(question), reply.content)
                    GeminiOutput.Success(reply.text)
                }
                is GeminiClient.Reply.AppCall -> runCommand(ctx, commands, reply, question)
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
        question: String,
    ): SkillOutput {
        val command = commands.firstOrNull { "${it.appName}/${it.id}" == call.command }
            ?: return GeminiOutput.Failed("unknown command ${call.command}")
        val result = HookRegistry.invoke(ctx.android, command, call.args, ctx.sentencesLanguage)
        // so a follow-up ("another one") makes sense. The app's own words only go along when the user shares that app's data
        val outcome = when {
            result == null -> "the app did not answer"
            result.second.isNotBlank() && GeminiSettings.getShare(ctx.android, command.component.packageName) -> result.second
            result.first -> "done"
            else -> "it did not work"
        }
        remember(GeminiClient.userTurn(question), call.content, GeminiClient.resultTurn(outcome), GeminiClient.modelTurn("OK."))
        return when {
            result == null -> TurboSuiteOutput("${command.appName} did not answer")
            result.second.isBlank() -> TurboSuiteOutput(if (result.first) "Done" else "That did not work")
            else -> TurboSuiteOutput(result.second)
        }
    }
}
