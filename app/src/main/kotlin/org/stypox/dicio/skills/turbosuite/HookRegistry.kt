package org.stypox.dicio.skills.turbosuite

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume

/**
 * Client side of the TurboSuite voice hook contract (docs/turbosuite-hooks.md): finds apps that
 * offer the `turbonzl.droidauto.HOOK` service, asks them for their commands, and runs them.
 */
object HookRegistry {
    const val ACTION = "turbonzl.droidauto.HOOK"
    private const val WHAT_DESCRIBE = 1
    private const val WHAT_INVOKE = 2
    private const val WHAT_CONTEXT = 3
    private const val TAG = "HookRegistry"
    private val TRUSTED_PACKAGES = setOf("app.turbokeep.android", "app.turbomusic.android")

    class Command(
        val appName: String,
        val component: ComponentName,
        val id: String,
        val patterns: List<SentencePattern>,
        val sentences: List<String> = emptyList(),
        /** reads personal content aloud (the user's notes, tasks, ...): only the local matcher may run it, never Gemini */
        val private: Boolean = false,
    )

    @Volatile
    var commands: List<Command> = emptyList()
        private set

    @Volatile
    private var lastRefresh = 0L
    private val refreshing = AtomicBoolean(false)
    private val scope = CoroutineScope(Dispatchers.Default)

    /** Refreshes in the background at most once a minute; scoring keeps using the cached list. */
    fun ensureFresh(context: Context) {
        if (System.currentTimeMillis() - lastRefresh < 60_000) return
        if (!refreshing.compareAndSet(false, true)) return
        val app = context.applicationContext
        scope.launch {
            try {
                refresh(app)
            } catch (e: Exception) {
                Log.w(TAG, "refresh failed", e)
            } finally {
                lastRefresh = System.currentTimeMillis()
                refreshing.set(false)
            }
        }
    }

    private suspend fun refresh(context: Context) {
        val services = context.packageManager.queryIntentServices(Intent(ACTION), 0)
        val found = mutableListOf<Command>()
        for (info in services) {
            val si = info.serviceInfo ?: continue
            // only talk to TurboSuite apps: signed like this app, or one of the known apps
            // (TurboSuite apps are not all signed with the same key yet)
            val trusted = si.packageName in TRUSTED_PACKAGES ||
                context.packageManager.checkSignatures(context.packageName, si.packageName) ==
                PackageManager.SIGNATURE_MATCH
            if (!trusted) continue
            val component = ComponentName(si.packageName, si.name)
            val reply = call(context, component, WHAT_DESCRIBE, "{\"v\":1}") ?: continue
            try {
                val json = JSONObject(reply)
                val appName = json.optString("name", si.packageName)
                val arr = json.getJSONArray("commands")
                for (i in 0 until arr.length()) {
                    val c = arr.getJSONObject(i)
                    val sentences = c.getJSONArray("sentences")
                    val patterns = (0 until sentences.length())
                        .mapNotNull { SentencePattern.compile(sentences.getString(it)) }
                    if (patterns.isNotEmpty()) {
                        found.add(Command(appName, component, c.getString("id"), patterns,
                            (0 until sentences.length()).map { sentences.getString(it) },
                            c.optBoolean("private", c.getString("id").startsWith("read"))))
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "bad describe reply from ${si.packageName}", e)
            }
        }
        commands = found
    }

    private val contextCache = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, String>>()

    /** What an app offers to share about the user's data (its song list, ...), cached for 5 minutes. Only call it for apps the user opted in. */
    suspend fun shareContext(context: Context, component: ComponentName): String? {
        val key = component.packageName
        contextCache[key]?.let { if (System.currentTimeMillis() - it.first < 300_000) return it.second.ifEmpty { null } }
        val reply = call(context.applicationContext, component, WHAT_CONTEXT, "{\"v\":1}", 8000) ?: return null
        val text = try { JSONObject(reply).optString("text", "") } catch (_: Exception) { "" }
        // an empty answer is usually "not loaded yet": ask again next time
        if (text.isNotEmpty()) contextCache[key] = Pair(System.currentTimeMillis(), text)
        return text.ifEmpty { null }
    }

    /** @return the app's `speech` text, or null if the app could not be reached */
    suspend fun invoke(
        context: Context,
        command: Command,
        captures: Map<String, String>,
        lang: String,
    ): Pair<Boolean, String>? {
        val request = JSONObject()
            .put("v", 1)
            .put("command", command.id)
            .put("captures", JSONObject(captures))
            .put("lang", lang)
        val reply = call(context.applicationContext, command.component, WHAT_INVOKE, request.toString())
            ?: return null
        return try {
            val json = JSONObject(reply)
            Pair(json.optBoolean("ok", true), json.optString("speech", ""))
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun call(
        context: Context,
        component: ComponentName,
        what: Int,
        json: String,
        timeoutMs: Long = 5000,
    ): String? = withTimeoutOrNull(timeoutMs) {
        suspendCancellableCoroutine { cont ->
            var connection: ServiceConnection? = null
            fun finish(result: String?) {
                if (cont.isActive) cont.resume(result)
                connection?.let { try { context.unbindService(it) } catch (_: Exception) {} }
            }
            val replyTo = Messenger(Handler(Looper.getMainLooper()) { msg ->
                finish(msg.data?.getString("json"))
                true
            })
            connection = object : ServiceConnection {
                override fun onServiceConnected(name: ComponentName, binder: IBinder) {
                    val message = Message.obtain(null, what).apply {
                        data = Bundle().apply { putString("json", json) }
                        this.replyTo = replyTo
                    }
                    try {
                        Messenger(binder).send(message)
                    } catch (e: Exception) {
                        finish(null)
                    }
                }

                override fun onServiceDisconnected(name: ComponentName) {}
            }
            val ok = try {
                context.bindService(
                    Intent(ACTION).setComponent(component),
                    connection,
                    Context.BIND_AUTO_CREATE,
                )
            } catch (_: SecurityException) {
                false
            }
            if (!ok) finish(null)
            cont.invokeOnCancellation {
                try { context.unbindService(connection) } catch (_: Exception) {}
            }
        }
    }
}
