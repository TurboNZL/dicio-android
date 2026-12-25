package org.stypox.dicio.car

import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.browse.MediaBrowser
import android.media.session.MediaController
import android.media.session.PlaybackState
import android.util.Log

/**
 * The connection to TurboMusic's own player session, so the car (Android Auto) sees one player: this app's, mirroring what TurboMusic
 * plays. TurboMusic keeps making the sound; this only reads its session and forwards the buttons. Only the installed
 * `app.turbomusic.android` is used (a package name is unique on a device, so nothing else can stand in for it).
 * The contract is in docs/turbosuite-hooks.md.
 */
class TurboMusicLink(
    private val context: Context,
    private val onChange: () -> Unit,
) {
    companion object {
        const val PACKAGE = "app.turbomusic.android"
        private const val SERVICE = "app.turbomusic.android.PlaybackService"
        private const val TAG = "TurboMusicLink"
        fun installed(context: Context): Boolean = try {
            context.packageManager.getPackageInfo(PACKAGE, 0); true
        } catch (_: Exception) { false }
    }

    private var browser: MediaBrowser? = null
    private var controller: MediaController? = null
    @Volatile var rootId: String? = null
        private set

    val connected: Boolean get() = controller != null && rootId != null
    val metadata: MediaMetadata? get() = controller?.metadata
    val state: PlaybackState? get() = controller?.playbackState
    val controls: MediaController.TransportControls? get() = controller?.transportControls

    private val callback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = onChange()
        override fun onPlaybackStateChanged(state: PlaybackState?) = onChange()
        override fun onSessionDestroyed() { disconnect(); onChange() }
    }

    fun connect() {
        if (browser != null || !installed(context)) return
        browser = MediaBrowser(
            context, ComponentName(PACKAGE, SERVICE),
            object : MediaBrowser.ConnectionCallback() {
                override fun onConnected() {
                    val b = browser ?: return
                    rootId = b.root
                    controller = MediaController(context, b.sessionToken).also { it.registerCallback(callback) }
                    onChange()
                }
                override fun onConnectionFailed() { Log.w(TAG, "connection failed"); disconnect(); onChange() }
                override fun onConnectionSuspended() { disconnect(); onChange() }
            },
            null,
        ).also { it.connect() }
    }

    fun disconnect() {
        controller?.unregisterCallback(callback)
        controller = null
        rootId = null
        browser?.disconnect()
        browser = null
    }

    /** the children of one of TurboMusic's browse ids (null: not connected) */
    fun children(parentId: String, done: (List<MediaBrowser.MediaItem>?) -> Unit) {
        val b = browser
        if (b == null || !b.isConnected) { done(null); return }
        b.subscribe(parentId, object : MediaBrowser.SubscriptionCallback() {
            override fun onChildrenLoaded(parentId: String, children: MutableList<MediaBrowser.MediaItem>) {
                b.unsubscribe(parentId); done(children)
            }
            override fun onError(parentId: String) { b.unsubscribe(parentId); done(null) }
        })
    }
}
