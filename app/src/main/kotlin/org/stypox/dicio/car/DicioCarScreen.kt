package org.stypox.dicio.car

import android.Manifest.permission.RECORD_AUDIO
import android.content.pm.PackageManager.PERMISSION_GRANTED
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.media.CarAudioRecord
import androidx.car.app.model.Action
import androidx.car.app.model.Pane
import androidx.car.app.model.PaneTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import androidx.core.content.ContextCompat
import org.stypox.dicio.di.SttInputDeviceWrapper
import org.stypox.dicio.eval.SkillEvaluator
import org.stypox.dicio.io.input.vosk.CarAudio

class DicioCarScreen(
    carContext: CarContext,
    private val sttInputDevice: SttInputDeviceWrapper,
    private val skillEvaluator: SkillEvaluator,
) : Screen(carContext) {
    private var status = "Tap Listen, then speak. The answer is read aloud."

    override fun onGetTemplate(): Template {
        val listen = Action.Builder()
            .setTitle("Listen")
            .setOnClickListener { startListening() }
            .build()
        return PaneTemplate.Builder(
            Pane.Builder()
                .addRow(Row.Builder().setTitle("Dicio").addText(status).build())
                .addAction(listen)
                .build()
        )
            .setTitle("Dicio")
            .setHeaderAction(Action.APP_ICON)
            .build()
    }

    private fun setStatus(text: String) {
        status = text
        ContextCompat.getMainExecutor(carContext).execute { invalidate() }
    }

    private fun startListening() {
        if (ContextCompat.checkSelfPermission(carContext, RECORD_AUDIO) != PERMISSION_GRANTED) {
            carContext.requestPermissions(listOf(RECORD_AUDIO)) { granted, _ ->
                if (granted.contains(RECORD_AUDIO)) {
                    startListening()
                } else {
                    setStatus("Microphone permission denied")
                }
            }
            return
        }
        try {
            CarAudio.record = CarAudioRecord.create(carContext)
        } catch (e: Exception) {
            setStatus("Car microphone unavailable: ${e.message ?: e.javaClass.simpleName}")
            return
        }
        CarAudio.onFinished = { setStatus("Tap Listen, then speak. The answer is read aloud.") }
        setStatus("Listening...")
        sttInputDevice.tryLoad(skillEvaluator::processInputEvent)
    }
}
