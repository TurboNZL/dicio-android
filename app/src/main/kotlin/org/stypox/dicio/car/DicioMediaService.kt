package org.stypox.dicio.car

import android.media.MediaDescription
import android.media.MediaMetadata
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
import javax.inject.Inject

/**
 * Makes Dicio show up in Android Auto as a media app (like any music player). Open Dicio in the
 * car and tap "Tap to talk": Dicio listens through the phone microphone and speaks the answer
 * through its normal speech output. No Google assistant is involved.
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
            override fun onPause() = listen()
            override fun onPlayFromMediaId(mediaId: String?, extras: Bundle?) = listen()

            // voice search (an assistant asking us to play something) is deliberately not used:
            // Dicio listens through its own microphone paths only
            override fun onPlayFromSearch(query: String?, extras: Bundle?) {}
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
        // the car UI waits for a "now playing" item; without metadata it times out with
        // "Getting your selection" and then shows an error
        session.setMetadata(
            MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_MEDIA_ID, "listen")
                .putString(MediaMetadata.METADATA_KEY_TITLE, "Dicio")
                .putString(MediaMetadata.METADATA_KEY_ARTIST, "Listening...")
                .build()
        )
        setState(PlaybackState.STATE_PLAYING)
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed({ setState(PlaybackState.STATE_PAUSED) }, 15000)
    }

    private fun setState(state: Int) {
        session.setPlaybackState(
            PlaybackState.Builder()
                .setActions(
                    PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or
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
                .setSubtitle("Ask Dicio (uses the phone microphone)")
                .build(),
            MediaItem.FLAG_PLAYABLE,
        )
        result.sendResult(mutableListOf(talk))
    }
}
