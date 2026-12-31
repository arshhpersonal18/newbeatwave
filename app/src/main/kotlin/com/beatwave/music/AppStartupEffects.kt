/**
 * BeatWave Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.beatwave.music

import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.font.FontWeight
import com.beatwave.music.constants.EnableHighRefreshRateKey
import com.beatwave.music.constants.LastSeenAnnouncementVersionKey
import com.beatwave.music.data.BeatWaveFirestore
import com.beatwave.music.playback.PlayerConnection
import com.beatwave.music.ui.ios.compat.AlertDialog
import com.beatwave.music.ui.ios.compat.Text
import com.beatwave.music.ui.ios.compat.TextButton
import com.beatwave.music.ui.ios.foundation.IosTheme
import com.beatwave.music.utils.rememberPreference

/** One-shot app effects: refresh-rate request, owner-room toast, Firestore init, and announcement popup. */
@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalLayoutApi::class,
    ExperimentalFoundationApi::class,
)
@Composable
fun AppStartupEffects(activity: android.app.Activity, playerConnection: PlayerConnection?) {
    val enableHighRefreshRate by rememberPreference(EnableHighRefreshRateKey, defaultValue = true)
    var lastSeenAnnouncementVersion by rememberPreference(LastSeenAnnouncementVersionKey, defaultValue = 0L)
    var activeAnnouncement by remember { mutableStateOf<BeatWaveFirestore.Announcement?>(null) }

    LaunchedEffect(Unit) {
        // Auto-create all Firestore config documents/fields if they don't exist yet.
        BeatWaveFirestore.ensureInitialized()
        BeatWaveFirestore.getAnnouncement().onSuccess { announcement ->
            if (
                announcement.enabled &&
                announcement.message.isNotBlank() &&
                announcement.version > lastSeenAnnouncementVersion
            ) {
                activeAnnouncement = announcement
            }
        }
    }

    activeAnnouncement?.let { announcement ->
        AlertDialog(
            onDismissRequest = {
                lastSeenAnnouncementVersion = announcement.version
                activeAnnouncement = null
            },
            title = {
                Text(
                    text = announcement.title.ifBlank { "Announcement" },
                    fontWeight = FontWeight.SemiBold,
                )
            },
            text = {
                Text(text = announcement.message)
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        lastSeenAnnouncementVersion = announcement.version
                        activeAnnouncement = null
                    },
                ) {
                    Text(
                        text = "Got it",
                        color = IosTheme.colors.systemBlue,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            },
        )
    }

    LaunchedEffect(enableHighRefreshRate) {
        val window = activity.window
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val layoutParams = window.attributes
            val modes = window.windowManager.defaultDisplay.supportedModes
            val currentMode = window.windowManager.defaultDisplay.mode
            if (enableHighRefreshRate) {
                // Zero means no preference. Choose the fastest mode at the current
                // resolution so refresh rate changes do not reflow the UI.
                val fastest = modes
                    .filter {
                        it.physicalWidth == currentMode.physicalWidth &&
                            it.physicalHeight == currentMode.physicalHeight
                    }
                    .maxByOrNull { it.refreshRate }
                layoutParams.preferredDisplayModeId = fastest?.modeId ?: 0
            } else {
                val mode60 = modes.firstOrNull { kotlin.math.abs(it.refreshRate - 60f) < 1f }
                    ?: modes.minByOrNull { kotlin.math.abs(it.refreshRate - 60f) }

                if (mode60 != null) {
                    layoutParams.preferredDisplayModeId = mode60.modeId
                }
            }
            window.attributes = layoutParams
        } else {
            val params = window.attributes
            params.preferredRefreshRate = if (enableHighRefreshRate) {
                // Zero means no preference, so request the fastest supported rate.
                window.windowManager.defaultDisplay.supportedRefreshRates
                    .maxOrNull()
                    ?: 0f
            } else {
                60f
            }
            window.attributes = params
        }
    }

    LaunchedEffect(playerConnection) {
        val connection = playerConnection ?: return@LaunchedEffect
        connection.playbackBlockedByRoom.collect { blocked ->
            if (!blocked) return@collect
            Toast.makeText(
                activity,
                activity.getString(R.string.listen_together_host_controls),
                Toast.LENGTH_SHORT,
            ).show()
            connection.playbackBlockedByRoom.value = false
        }
    }
}
