package org.stypox.dicio.skills.gemini

import androidx.datastore.core.CorruptionException
import androidx.datastore.core.Serializer
import com.google.protobuf.InvalidProtocolBufferException
import java.io.InputStream
import java.io.OutputStream

object SkillSettingsGeminiSerializer : Serializer<SkillSettingsGemini> {
    override val defaultValue: SkillSettingsGemini = SkillSettingsGemini.getDefaultInstance()

    override suspend fun readFrom(input: InputStream): SkillSettingsGemini {
        try {
            return SkillSettingsGemini.parseFrom(input)
        } catch (exception: InvalidProtocolBufferException) {
            throw CorruptionException("Cannot read proto", exception)
        }
    }

    override suspend fun writeTo(t: SkillSettingsGemini, output: OutputStream) {
        t.writeTo(output)
    }
}
