package org.stypox.dicio.io.input.vosk

import androidx.car.app.media.CarAudioRecord

/** Set by the Android Auto screen: when [record] is set, the next listening uses the car mic. */
object CarAudio {
    @Volatile
    var record: CarAudioRecord? = null

    @Volatile
    var onFinished: (() -> Unit)? = null
}
