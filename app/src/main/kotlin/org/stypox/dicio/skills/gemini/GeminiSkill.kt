package org.stypox.dicio.skills.gemini

import org.dicio.skill.context.SkillContext
import org.dicio.skill.skill.SkillInfo
import org.dicio.skill.skill.SkillOutput
import org.dicio.skill.standard.StandardRecognizerData
import org.dicio.skill.standard.StandardRecognizerSkill
import org.stypox.dicio.sentences.Sentences.Gemini

class GeminiSkill(
    correspondingSkillInfo: SkillInfo,
    data: StandardRecognizerData<Gemini>,
) : StandardRecognizerSkill<Gemini>(correspondingSkillInfo, data) {
    override suspend fun generateOutput(ctx: SkillContext, inputData: Gemini): SkillOutput {
        val question = when (inputData) {
            is Gemini.Ask -> inputData.question
        }?.trim()
        if (question.isNullOrEmpty()) {
            return GeminiOutput.Failed("empty question")
        }
        return GeminiAsk.ask(ctx, question)
    }
}
