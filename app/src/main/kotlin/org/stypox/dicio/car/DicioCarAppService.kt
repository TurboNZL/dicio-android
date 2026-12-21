package org.stypox.dicio.car

import android.content.Intent
import androidx.car.app.CarAppService
import androidx.car.app.Screen
import androidx.car.app.Session
import androidx.car.app.validation.HostValidator
import dagger.hilt.android.AndroidEntryPoint
import org.stypox.dicio.di.SttInputDeviceWrapper
import org.stypox.dicio.eval.SkillEvaluator
import javax.inject.Inject

/**
 * Android Auto entry point. It shows a "Listen" button; the audio then comes from the car
 * microphone (CarAudioRecord) instead of the phone one, and goes through the normal Dicio
 * speech recognition and skills.
 */
@AndroidEntryPoint
class DicioCarAppService : CarAppService() {
    @Inject
    lateinit var skillEvaluator: SkillEvaluator
    @Inject
    lateinit var sttInputDevice: SttInputDeviceWrapper

    // sideloaded/personal build: accept any host (Android Auto in developer mode)
    override fun createHostValidator(): HostValidator = HostValidator.ALLOW_ALL_HOSTS_VALIDATOR

    override fun onCreateSession(): Session = object : Session() {
        override fun onCreateScreen(intent: Intent): Screen =
            DicioCarScreen(carContext, sttInputDevice, skillEvaluator)
    }
}
