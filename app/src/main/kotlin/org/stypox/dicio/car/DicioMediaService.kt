package org.stypox.dicio.car

import android.media.MediaDescription
import android.media.browse.MediaBrowser.MediaItem
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.service.media.MediaBrowserService
import dagger.hilt.android.AndroidEntryPoint
import org.stypox.dicio.di.SttInputDeviceWrapper
import org.stypox.dicio.eval.SkillEvaluator
import org.stypox.dicio.io.input.InputEvent
import javax.inject.Inject

/**
 * Makes Dicio show up in Android Auto as a media app (like any music player). Voice works through
 * the car's own assistant: say "Hey Google, play <what you want to ask> on Dicio" and the text is
 * handed to Dicio's skills; or open Dicio in the car and tap "Tap to talk" (uses the phone mic).
 * Answers are spoken through Dicio's normal speech output.
 */
@AndroidEntryPoint
class DicioMediaService : MediaBrowserService() {
    @Inject
    lateinit var skillEvaluator: SkillEvaluator
    @Inject
    lateinit var sttInputDevice: SttInputDeviceWrapper

    private lateinit var session: MediaSession
    private val handler = Handler(Looper.getMainLooper())

    override fun onCreate() {
        super.onCreate()
        session = MediaSession(this, "Dicio")
        session.setCallback(object : MediaSession.Callback() {
            override fun onPlay() = listen()
            override fun onPlayFromMediaId(mediaId: String?, extras: Bundle?) = listen()
            override fun onPlayFromSearch(query: String?, extras: Bundle?) {
                if (query.isNullOrBlank()) {
                    listen()
                } else {
                    markBusy()
                    skillEvaluator.processInputEvent(
                        InputEvent.Final(listOf(Pair(query.trim(), 1.0f)))
                    )
                }
            }
        })
        setState(PlaybackState.STATE_PAUSED)
        session.isActive = true
        sessionToken = session.sessionToken
    }

    private fun listen() {
        markBusy()
        sttInputDevice.tryLoad(skillEvaluator::processInputEvent)
    }

    /** Shows "playing" for a few seconds so the car UI treats the request as accepted. */
    private fun markBusy() {
        setState(PlaybackState.STATE_PLAYING)
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed({ setState(PlaybackState.STATE_PAUSED) }, 6000)
    }

    private fun setState(state: Int) {
        session.setPlaybackState(
            PlaybackState.Builder()
                .setActions(
                    PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PLAY_FROM_SEARCH or
                        PlaybackState.ACTION_PLAY_FROM_MEDIA_ID
                )
                .setState(state, 0, 1f)
                .build()
        )
    }

    override fun onDestroy() {
        session.release()
        super.onDestroy()
    }

    override fun onGetRoot(clientPackageName: String, clientUid: Int, rootHints: Bundle?) =
        BrowserRoot("root", null)

    override fun onLoadChildren(parentId: String, result: Result<MutableList<MediaItem>>) {
        val talk = MediaItem(
            MediaDescription.Builder()
                .setMediaId("listen")
                .setTitle("Tap to talk")
                .setSubtitle("Ask Dicio (or say: Hey Google, play ... on Dicio)")
                .build(),
            MediaItem.FLAG_PLAYABLE,
        )
        result.sendResult(mutableListOf(talk))
    }
}
