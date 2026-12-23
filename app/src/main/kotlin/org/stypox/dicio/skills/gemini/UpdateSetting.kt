package org.stypox.dicio.skills.gemini

import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch
import org.stypox.dicio.BuildConfig
import org.stypox.dicio.settings.ui.SettingsItem

/** The in-app updater row, shown in the main settings under Language. */
@Composable
fun UpdateSetting() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var updateStatus by remember {
        mutableStateOf("Installed: ${BuildConfig.BUILD_COMMIT.take(7)}. Tap to check for updates")
    }
    SettingsItem(
        modifier = Modifier.clickable {
            scope.launch {
                try {
                    updateStatus = "Checking..."
                    val latest = GeminiUpdater.fetchLatest()
                    if (latest.commit.isNotEmpty() && latest.commit == BuildConfig.BUILD_COMMIT) {
                        updateStatus = "Up to date (${latest.commit.take(7)})"
                        return@launch
                    }
                    updateStatus = "Downloading ${latest.commit.take(7)}..."
                    val apk = GeminiUpdater.download(context, latest.apkUrl)
                    updateStatus = if (GeminiUpdater.install(context, apk)) {
                        "Installing ${latest.commit.take(7)}..."
                    } else {
                        "Allow installs from Dicio, then tap again"
                    }
                } catch (e: Exception) {
                    updateStatus = "Update failed: ${e.message ?: e.javaClass.simpleName}"
                }
            }
        },
        title = "Check for updates",
        icon = Icons.Default.SystemUpdate,
        description = updateStatus,
    )
}
