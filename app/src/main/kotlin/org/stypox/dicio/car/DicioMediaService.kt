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
    private lateinit var music: TurboMusicLink
    private var busy = false

    override fun onCreate() {
        super.onCreate()
        session = MediaSession(this, "Dicio")
        session.setCallback(object : MediaSession.Callback() {
            // with TurboMusic linked the transport buttons drive its player; "Tap to talk" and the talk button start listening
            override fun onPlay() { if (music.connected) music.controls?.play() else listen() }
            override fun onPause() { if (music.connected) music.controls?.pause() else listen() }
            override fun onSkipToNext() { music.controls?.skipToNext() }
            override fun onSkipToPrevious() { music.controls?.skipToPrevious() }
            override fun onSeekTo(pos: Long) { music.controls?.seekTo(pos) }
            override fun onStop() { music.controls?.stop() }
            override fun onCustomAction(action: String, extras: Bundle?) { if (action == ACTION_TALK) listen() }
            override fun onPlayFromMediaId(mediaId: String?, extras: Bundle?) {
                if (mediaId != null && mediaId.startsWith(MUSIC_PREFIX) && music.connected) {
                    music.controls?.playFromMediaId(mediaId.removePrefix(MUSIC_PREFIX), extras)
                } else {
                    listen()
                }
            }

            // voice search (an assistant asking us to play something) is deliberately not used:
            // Dicio listens through its own microphone paths only
            override fun onPlayFromSearch(query: String?, extras: Bundle?) {}
        })
        setState(PlaybackState.STATE_PAUSED)
        session.isActive = true
        sessionToken = session.sessionToken
        music = TurboMusicLink(this) { handler.post { mirror() } }
        music.connect()
    }

    /** Shows TurboMusic's title, cover and state in this session (when it is linked and nothing of ours is happening). */
    private fun mirror() {
        if (busy) return
        val state = music.state
        val meta = music.metadata
        if (!music.connected || state == null) {
            setState(PlaybackState.STATE_PAUSED)
            return
        }
        session.setMetadata(meta)
        session.setPlaybackState(
            PlaybackState.Builder(state)
                .setActions(
                    state.actions or PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or
                        PlaybackState.ACTION_PLAY_FROM_MEDIA_ID
                )
                .addCustomAction(talkAction())
                .build()
        )
    }

    private fun talkAction() = PlaybackState.CustomAction.Builder(
        ACTION_TALK, "Talk", org.stypox.dicio.R.drawable.ic_talk
    ).build()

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
        busy = true
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed({ busy = false; mirror() }, 15000)
    }

    private fun setState(state: Int) {
        session.setPlaybackState(
            PlaybackState.Builder()
                .setActions(
                    PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or
                        PlaybackState.ACTION_PLAY_FROM_MEDIA_ID
                )
                .setState(state, 0, 1f)
                .addCustomAction(talkAction())
                .build()
        )
    }

    override fun onDestroy() {
        music.disconnect()
        session.release()
        super.onDestroy()
    }

    override fun onGetRoot(clientPackageName: String, clientUid: Int, rootHints: Bundle?) =
        BrowserRoot("root", null)

    override fun onLoadChildren(parentId: String, result: Result<MutableList<MediaItem>>) {
        if (parentId.startsWith(MUSIC_PREFIX)) {
            // a folder of TurboMusic's browse tree (albums, artists, playlists, ...): fetched from it and handed on
            result.detach()
            val theirs = parentId.removePrefix(MUSIC_PREFIX).ifEmpty { music.rootId ?: "" }
            music.children(theirs) { items ->
                result.sendResult(items.orEmpty().map { it.withPrefix() }.toMutableList())
            }
            return
        }
        val talk = MediaItem(
            MediaDescription.Builder()
                .setMediaId("listen")
                .setTitle("Tap to talk")
                .setSubtitle("Ask Dicio (uses the phone microphone)")
                .build(),
            MediaItem.FLAG_PLAYABLE,
        )
        val list = mutableListOf(talk)
        if (music.connected) {
            list.add(
                MediaItem(
                    MediaDescription.Builder().setMediaId(MUSIC_PREFIX)
                        .setTitle("Music").setSubtitle("TurboMusic").build(),
                    MediaItem.FLAG_BROWSABLE,
                )
            )
        }
        result.sendResult(list)
    }

    private fun MediaItem.withPrefix(): MediaItem {
        val d = description
        val nd = MediaDescription.Builder()
            .setMediaId(MUSIC_PREFIX + d.mediaId)
            .setTitle(d.title).setSubtitle(d.subtitle).setDescription(d.description)
            .setIconUri(d.iconUri).setIconBitmap(d.iconBitmap).setExtras(d.extras)
            .build()
        return MediaItem(nd, flags)
    }

    companion object {
        const val ACTION_TALK = "org.stypox.dicio.TALK"
        /** our ids for things that belong to TurboMusic's browse tree: this prefix plus its id ("tm:" alone is its root) */
        const val MUSIC_PREFIX = "tm:"
    }
}
