/**
 * BeatWave Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.beatwave.music.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.beatwave.music.data.BeatWaveFirestore
import com.beatwave.music.ui.component.SymbolIcon
import com.beatwave.music.ui.component.sf
import com.beatwave.music.ui.component.shapes.ContinuousRoundedRectangle
import com.beatwave.music.ui.ios.compat.AlertDialog
import com.beatwave.music.ui.ios.compat.HorizontalDivider
import com.beatwave.music.ui.ios.compat.Switch
import com.beatwave.music.ui.ios.compat.Text
import com.beatwave.music.ui.ios.compat.TextButton
import com.beatwave.music.ui.ios.foundation.IosMetrics
import com.beatwave.music.ui.ios.foundation.IosTheme
import com.beatwave.music.ui.screens.settings.SettingsPage
import com.google.firebase.Timestamp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private const val MAX_FAILED_ATTEMPTS = 5
private const val LOCKOUT_DURATION_MS = 30_000L

private val FeedbackTimeFormatter = DateTimeFormatter.ofPattern("MMM d, yyyy • HH:mm")
    .withZone(ZoneId.systemDefault())

private fun formatTimestamp(ts: Timestamp?): String =
    ts?.toDate()?.toInstant()?.let { FeedbackTimeFormatter.format(it) }.orEmpty()

private enum class FeedbackTab(val label: String) {
    PENDING("Pending"),
    ACCEPTED("Accepted"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminPanelScreen(navController: NavController) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = IosTheme.colors
    val groupShape = ContinuousRoundedRectangle(IosMetrics.GroupedCornerRadius)

    // Session-only unlock verified directly against Firestore `config/admin.password`.
    var unlocked by remember { mutableStateOf(false) }
    var passwordInput by remember { mutableStateOf("") }
    var checkingAuth by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf<String?>(null) }
    var failedAttempts by remember { mutableIntStateOf(0) }
    var lockoutUntilMs by remember { mutableLongStateOf(0L) }
    var remainingLockSeconds by remember { mutableIntStateOf(0) }

    // Ensure Firestore documents/fields exist as soon as the admin screen opens.
    LaunchedEffect(Unit) {
        BeatWaveFirestore.ensureInitialized()
    }

    LaunchedEffect(lockoutUntilMs) {
        while (lockoutUntilMs > System.currentTimeMillis()) {
            remainingLockSeconds = ((lockoutUntilMs - System.currentTimeMillis()) / 1000L).toInt().coerceAtLeast(1)
            delay(500L)
        }
        remainingLockSeconds = 0
    }

    if (!unlocked) {
        SettingsPage(
            navController = navController,
            title = "Admin Panel",
            pageColor = colors.systemGroupedBackground,
            horizontalPadding = 16.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(groupShape)
                    .background(colors.secondarySystemGroupedBackground)
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    SymbolIcon(
                        symbol = sf("lock"),
                        contentDescription = null,
                        size = 22.dp,
                        tint = colors.systemBlue,
                    )
                    Text(
                        text = "Admin Verification",
                        style = IosTheme.typography.headline,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.label,
                    )
                }

                Text(
                    text = "Enter the admin password stored in Firestore to manage announcements and user feedbacks.",
                    style = IosTheme.typography.subheadline,
                    color = colors.secondaryLabel,
                )

                BasicTextField(
                    value = passwordInput,
                    onValueChange = {
                        passwordInput = it
                        authError = null
                    },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    textStyle = IosTheme.typography.body.copy(
                        color = colors.label,
                        fontFamily = FontFamily.Monospace,
                    ),
                    cursorBrush = SolidColor(colors.systemBlue),
                    decorationBox = { inner ->
                        Box {
                            if (passwordInput.isEmpty()) {
                                Text(
                                    text = "Admin password",
                                    style = IosTheme.typography.body.copy(fontFamily = FontFamily.Monospace),
                                    color = colors.tertiaryLabel,
                                )
                            }
                            inner()
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.tertiarySystemGroupedBackground)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                )

                authError?.let { msg ->
                    Text(msg, style = IosTheme.typography.footnote, color = colors.systemRed)
                }

                if (remainingLockSeconds > 0) {
                    Text(
                        text = "Locked for ${remainingLockSeconds}s due to failed attempts",
                        style = IosTheme.typography.footnote,
                        color = colors.systemOrange,
                    )
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (remainingLockSeconds > 0 || checkingAuth) colors.systemBlue.copy(alpha = 0.45f)
                            else colors.systemBlue,
                        )
                        .clickable(enabled = remainingLockSeconds == 0 && !checkingAuth) {
                            val candidate = passwordInput
                            if (candidate.isBlank()) {
                                authError = "Enter the password"
                                return@clickable
                            }
                            checkingAuth = true
                            authError = null
                            scope.launch {
                                val result = BeatWaveFirestore.verifyAdminPassword(candidate)
                                checkingAuth = false
                                passwordInput = ""
                                result.onSuccess { matches ->
                                    if (matches) {
                                        failedAttempts = 0
                                        unlocked = true
                                    } else {
                                        failedAttempts++
                                        if (failedAttempts >= MAX_FAILED_ATTEMPTS) {
                                            lockoutUntilMs = System.currentTimeMillis() + LOCKOUT_DURATION_MS
                                            failedAttempts = 0
                                            authError = "Too many failed attempts"
                                        } else {
                                            val left = MAX_FAILED_ATTEMPTS - failedAttempts
                                            authError = "Invalid password ($left attempt${if (left == 1) "" else "s"} left)"
                                        }
                                    }
                                }.onFailure { err ->
                                    authError = err.message?.take(120) ?: "Failed to reach Firestore"
                                }
                            }
                        },
                ) {
                    Text(
                        text = when {
                            checkingAuth -> "Checking…"
                            remainingLockSeconds > 0 -> "Locked (${remainingLockSeconds}s)"
                            else -> "Unlock"
                        },
                        style = IosTheme.typography.headline,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                    )
                }
            }
        }
        return
    }

    // Unlocked state: 2 sections — Announcement & Feedbacks (Pending / Accepted).
    var announcementEnabled by remember { mutableStateOf(false) }
    var announcementTitle by remember { mutableStateOf("") }
    var announcementMessage by remember { mutableStateOf("") }
    var announcementVersion by remember { mutableLongStateOf(0L) }
    var savingAnnouncement by remember { mutableStateOf(false) }

    var activeTab by remember { mutableStateOf(FeedbackTab.PENDING) }
    var pendingFeedbacks by remember { mutableStateOf<List<BeatWaveFirestore.PendingFeedback>>(emptyList()) }
    var acceptedFeedbacks by remember { mutableStateOf<List<BeatWaveFirestore.AcceptedFeedback>>(emptyList()) }
    var loadingFeedbacks by remember { mutableStateOf(false) }
    var feedbacksError by remember { mutableStateOf<String?>(null) }
    var busyId by remember { mutableStateOf<String?>(null) }
    var confirmDeleteItem by remember { mutableStateOf<BeatWaveFirestore.AcceptedFeedback?>(null) }

    fun refreshAll() {
        loadingFeedbacks = true
        feedbacksError = null
        scope.launch {
            BeatWaveFirestore.getAnnouncement().onSuccess { a ->
                announcementEnabled = a.enabled
                announcementTitle = a.title
                announcementMessage = a.message
                announcementVersion = a.version
            }
            val pendingRes = BeatWaveFirestore.getPendingFeedbacks()
            val acceptedRes = BeatWaveFirestore.getAcceptedFeedbacks()
            loadingFeedbacks = false
            pendingRes.onSuccess { pendingFeedbacks = it }
                .onFailure { feedbacksError = it.message ?: "Failed to load pending feedbacks" }
            acceptedRes.onSuccess { acceptedFeedbacks = it }
                .onFailure { err ->
                    if (feedbacksError == null) {
                        feedbacksError = err.message ?: "Failed to load accepted feedbacks"
                    }
                }
        }
    }

    LaunchedEffect(unlocked) {
        if (unlocked) refreshAll()
    }

    confirmDeleteItem?.let { item ->
        AlertDialog(
            onDismissRequest = { confirmDeleteItem = null },
            title = { Text("Delete Feedback?") },
            text = {
                Text("Permanently delete the completed feedback from \"${item.name}\"? This cannot be undone.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDeleteItem = null
                        busyId = item.id
                        scope.launch {
                            BeatWaveFirestore.deleteAcceptedFeedback(item.id)
                                .onSuccess {
                                    acceptedFeedbacks = acceptedFeedbacks.filterNot { it.id == item.id }
                                    Toast.makeText(context, "Feedback deleted", Toast.LENGTH_SHORT).show()
                                }
                                .onFailure { err ->
                                    Toast.makeText(
                                        context,
                                        "Delete failed: ${err.message?.take(80) ?: "unknown error"}",
                                        Toast.LENGTH_LONG,
                                    ).show()
                                }
                            busyId = null
                        }
                    },
                ) {
                    Text("Delete", color = colors.systemRed)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteItem = null }) {
                    Text("Cancel")
                }
            },
        )
    }

    SettingsPage(
        navController = navController,
        title = "Admin Panel",
        pageColor = colors.systemGroupedBackground,
        horizontalPadding = 16.dp,
    ) {
        // Section 1: Announcement
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 4.dp, bottom = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "ANNOUNCEMENT",
                style = IosTheme.typography.footnote,
                fontWeight = FontWeight.SemiBold,
                color = colors.secondaryLabel,
            )
            Text(
                text = "Lock",
                style = IosTheme.typography.footnote,
                fontWeight = FontWeight.SemiBold,
                color = colors.systemBlue,
                modifier = Modifier.clickable {
                    pendingFeedbacks = emptyList()
                    acceptedFeedbacks = emptyList()
                    confirmDeleteItem = null
                    unlocked = false
                },
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(groupShape)
                .background(colors.secondarySystemGroupedBackground)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "Show on App Open",
                        style = IosTheme.typography.body,
                        color = colors.label,
                    )
                    Text(
                        text = if (announcementVersion > 0) "Version $announcementVersion" else "Not published yet",
                        style = IosTheme.typography.caption,
                        color = colors.secondaryLabel,
                    )
                }
                Switch(
                    checked = announcementEnabled,
                    onCheckedChange = { announcementEnabled = it },
                )
            }

            HorizontalDivider(color = colors.separator, thickness = IosMetrics.SeparatorThickness)

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Title",
                    style = IosTheme.typography.footnote,
                    color = colors.secondaryLabel,
                )
                BasicTextField(
                    value = announcementTitle,
                    onValueChange = { if (it.length <= 100) announcementTitle = it },
                    singleLine = true,
                    textStyle = IosTheme.typography.body.copy(color = colors.label),
                    cursorBrush = SolidColor(colors.systemBlue),
                    decorationBox = { inner ->
                        Box {
                            if (announcementTitle.isEmpty()) {
                                Text(
                                    text = "e.g. New Update Available",
                                    style = IosTheme.typography.body,
                                    color = colors.tertiaryLabel,
                                )
                            }
                            inner()
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.tertiarySystemGroupedBackground)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Message",
                    style = IosTheme.typography.footnote,
                    color = colors.secondaryLabel,
                )
                BasicTextField(
                    value = announcementMessage,
                    onValueChange = { if (it.length <= 800) announcementMessage = it },
                    textStyle = IosTheme.typography.body.copy(color = colors.label),
                    cursorBrush = SolidColor(colors.systemBlue),
                    decorationBox = { inner ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 84.dp),
                        ) {
                            if (announcementMessage.isEmpty()) {
                                Text(
                                    text = "Announcement shown as a popup when users open BeatWave…",
                                    style = IosTheme.typography.body,
                                    color = colors.tertiaryLabel,
                                )
                            }
                            inner()
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.tertiarySystemGroupedBackground)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                )
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(if (savingAnnouncement) colors.systemBlue.copy(alpha = 0.5f) else colors.systemBlue)
                    .clickable(enabled = !savingAnnouncement) {
                        if (announcementEnabled && announcementMessage.isBlank()) {
                            Toast.makeText(context, "Enter an announcement message first", Toast.LENGTH_SHORT).show()
                            return@clickable
                        }
                        savingAnnouncement = true
                        scope.launch {
                            BeatWaveFirestore.saveAnnouncement(
                                enabled = announcementEnabled,
                                title = announcementTitle,
                                message = announcementMessage,
                            ).onSuccess { saved ->
                                announcementVersion = saved.version
                                Toast.makeText(
                                    context,
                                    if (saved.enabled) "Announcement published (v${saved.version})" else "Announcement disabled",
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }.onFailure { err ->
                                Toast.makeText(
                                    context,
                                    "Save failed: ${err.message?.take(80) ?: "unknown error"}",
                                    Toast.LENGTH_LONG,
                                ).show()
                            }
                            savingAnnouncement = false
                        }
                    },
            ) {
                Text(
                    text = if (savingAnnouncement) "Saving…" else "Save Announcement",
                    style = IosTheme.typography.subheadline,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                )
            }
        }

        Spacer(Modifier.height(26.dp))

        // Section 2: User Feedbacks (Pending & Accepted)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 4.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "USER FEEDBACKS",
                style = IosTheme.typography.footnote,
                fontWeight = FontWeight.SemiBold,
                color = colors.secondaryLabel,
            )
            Text(
                text = if (loadingFeedbacks) "Refreshing…" else "Refresh",
                style = IosTheme.typography.footnote,
                fontWeight = FontWeight.SemiBold,
                color = if (loadingFeedbacks) colors.secondaryLabel else colors.systemBlue,
                modifier = Modifier.clickable(enabled = !loadingFeedbacks) { refreshAll() },
            )
        }

        // iOS segmented tab bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(colors.systemFill)
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            FeedbackTab.entries.forEach { tab ->
                val selected = activeTab == tab
                val count = if (tab == FeedbackTab.PENDING) pendingFeedbacks.size else acceptedFeedbacks.size
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected) colors.secondarySystemGroupedBackground else Color.Transparent)
                        .clickable { activeTab = tab },
                ) {
                    Text(
                        text = "${tab.label} ($count)",
                        style = IosTheme.typography.footnote,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (selected) colors.label else colors.secondaryLabel,
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        if (feedbacksError != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(groupShape)
                    .background(colors.secondarySystemGroupedBackground)
                    .padding(16.dp),
            ) {
                Text(
                    text = feedbacksError.orEmpty(),
                    style = IosTheme.typography.footnote,
                    color = colors.systemRed,
                )
            }
            Spacer(Modifier.height(12.dp))
        }

        when (activeTab) {
            FeedbackTab.PENDING -> {
                if (pendingFeedbacks.isEmpty()) {
                    EmptyFeedbackCard(
                        text = if (loadingFeedbacks) "Loading pending feedbacks…" else "No pending feedbacks.",
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        pendingFeedbacks.forEach { item ->
                            val isBusy = busyId == item.id
                            PendingFeedbackCard(
                                item = item,
                                busy = isBusy,
                                onAccept = {
                                    busyId = item.id
                                    scope.launch {
                                        BeatWaveFirestore.acceptFeedback(item)
                                            .onSuccess {
                                                pendingFeedbacks = pendingFeedbacks.filterNot { it.id == item.id }
                                                acceptedFeedbacks = listOf(
                                                    BeatWaveFirestore.AcceptedFeedback(
                                                        id = item.id,
                                                        name = item.name,
                                                        feedback = item.feedback,
                                                        appVersion = item.appVersion,
                                                        createdAt = item.createdAt,
                                                        acceptedAt = Timestamp.now(),
                                                        completed = false,
                                                        completedAt = null,
                                                    ),
                                                ) + acceptedFeedbacks
                                                Toast.makeText(context, "Moved to Accepted Feedbacks", Toast.LENGTH_SHORT).show()
                                            }
                                            .onFailure { err ->
                                                Toast.makeText(
                                                    context,
                                                    "Accept failed: ${err.message?.take(80) ?: "unknown error"}",
                                                    Toast.LENGTH_LONG,
                                                ).show()
                                            }
                                        busyId = null
                                    }
                                },
                                onDecline = {
                                    busyId = item.id
                                    scope.launch {
                                        BeatWaveFirestore.declineFeedback(item.id)
                                            .onSuccess {
                                                pendingFeedbacks = pendingFeedbacks.filterNot { it.id == item.id }
                                                Toast.makeText(context, "Feedback declined and deleted", Toast.LENGTH_SHORT).show()
                                            }
                                            .onFailure { err ->
                                                Toast.makeText(
                                                    context,
                                                    "Decline failed: ${err.message?.take(80) ?: "unknown error"}",
                                                    Toast.LENGTH_LONG,
                                                ).show()
                                            }
                                        busyId = null
                                    }
                                },
                            )
                        }
                    }
                }
            }

            FeedbackTab.ACCEPTED -> {
                if (acceptedFeedbacks.isEmpty()) {
                    EmptyFeedbackCard(
                        text = if (loadingFeedbacks) "Loading accepted feedbacks…" else "No accepted feedbacks yet.",
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        acceptedFeedbacks.forEach { item ->
                            val isBusy = busyId == item.id
                            AcceptedFeedbackCard(
                                item = item,
                                busy = isBusy,
                                onToggleCompleted = { nextCompleted ->
                                    busyId = item.id
                                    scope.launch {
                                        BeatWaveFirestore.setAcceptedFeedbackCompleted(item.id, nextCompleted)
                                            .onSuccess {
                                                acceptedFeedbacks = acceptedFeedbacks.map {
                                                    if (it.id == item.id) {
                                                        it.copy(
                                                            completed = nextCompleted,
                                                            completedAt = if (nextCompleted) Timestamp.now() else null,
                                                        )
                                                    } else {
                                                        it
                                                    }
                                                }
                                            }
                                            .onFailure { err ->
                                                Toast.makeText(
                                                    context,
                                                    "Update failed: ${err.message?.take(80) ?: "unknown error"}",
                                                    Toast.LENGTH_LONG,
                                                ).show()
                                            }
                                        busyId = null
                                    }
                                },
                                onDeleteClick = { confirmDeleteItem = item },
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(28.dp))
    }
}

@Composable
private fun EmptyFeedbackCard(text: String) {
    val colors = IosTheme.colors
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(ContinuousRoundedRectangle(IosMetrics.GroupedCornerRadius))
            .background(colors.secondarySystemGroupedBackground)
            .padding(20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = text, style = IosTheme.typography.subheadline, color = colors.secondaryLabel)
    }
}

@Composable
private fun PendingFeedbackCard(
    item: BeatWaveFirestore.PendingFeedback,
    busy: Boolean,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
) {
    val colors = IosTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(ContinuousRoundedRectangle(IosMetrics.GroupedCornerRadius))
            .background(colors.secondarySystemGroupedBackground)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = item.name,
                style = IosTheme.typography.headline,
                fontWeight = FontWeight.SemiBold,
                color = colors.label,
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(colors.systemOrange.copy(alpha = 0.16f))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            ) {
                Text(
                    text = "Pending",
                    style = IosTheme.typography.caption2,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.systemOrange,
                )
            }
        }

        Text(
            text = item.feedback,
            style = IosTheme.typography.body,
            color = colors.label,
        )

        val meta = buildList {
            if (item.appVersion.isNotBlank()) add("v${item.appVersion}")
            formatTimestamp(item.createdAt).takeIf { it.isNotBlank() }?.let(::add)
        }
        if (meta.isNotEmpty()) {
            Text(
                text = meta.joinToString(" • "),
                style = IosTheme.typography.caption,
                color = colors.secondaryLabel,
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .height(38.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(colors.systemRed.copy(alpha = 0.14f))
                    .clickable(enabled = !busy, onClick = onDecline),
            ) {
                Text(
                    text = "Decline",
                    style = IosTheme.typography.subheadline,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.systemRed,
                )
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .height(38.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(colors.systemGreen.copy(alpha = 0.16f))
                    .clickable(enabled = !busy, onClick = onAccept),
            ) {
                Text(
                    text = "Accept",
                    style = IosTheme.typography.subheadline,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.systemGreen,
                )
            }
        }
    }
}

@Composable
private fun AcceptedFeedbackCard(
    item: BeatWaveFirestore.AcceptedFeedback,
    busy: Boolean,
    onToggleCompleted: (Boolean) -> Unit,
    onDeleteClick: () -> Unit,
) {
    val colors = IosTheme.colors
    val statusColor = if (item.completed) colors.systemGreen else colors.systemBlue

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(ContinuousRoundedRectangle(IosMetrics.GroupedCornerRadius))
            .background(colors.secondarySystemGroupedBackground)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = item.name,
                style = IosTheme.typography.headline,
                fontWeight = FontWeight.SemiBold,
                color = colors.label,
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(statusColor.copy(alpha = 0.16f))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            ) {
                Text(
                    text = if (item.completed) "Completed" else "Accepted",
                    style = IosTheme.typography.caption2,
                    fontWeight = FontWeight.SemiBold,
                    color = statusColor,
                )
            }
        }

        Text(
            text = item.feedback,
            style = IosTheme.typography.body,
            color = colors.label,
        )

        val meta = buildList {
            if (item.appVersion.isNotBlank()) add("v${item.appVersion}")
            formatTimestamp(item.acceptedAt ?: item.createdAt).takeIf { it.isNotBlank() }?.let(::add)
        }
        if (meta.isNotEmpty()) {
            Text(
                text = meta.joinToString(" • "),
                style = IosTheme.typography.caption,
                color = colors.secondaryLabel,
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Check/uncheck completed toggle
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(38.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(
                        if (item.completed) colors.systemGreen.copy(alpha = 0.16f)
                        else colors.tertiarySystemGroupedBackground,
                    )
                    .border(
                        0.75.dp,
                        if (item.completed) colors.systemGreen.copy(alpha = 0.5f) else colors.separator,
                        RoundedCornerShape(9.dp),
                    )
                    .clickable(enabled = !busy) { onToggleCompleted(!item.completed) }
                    .padding(horizontal = 12.dp),
            ) {
                SymbolIcon(
                    symbol = sf(if (item.completed) "checkmark.circle.fill" else "circle"),
                    contentDescription = null,
                    size = 18.dp,
                    tint = if (item.completed) colors.systemGreen else colors.secondaryLabel,
                )
                Text(
                    text = if (item.completed) "Completed" else "Mark Completed",
                    style = IosTheme.typography.subheadline,
                    fontWeight = FontWeight.Medium,
                    color = if (item.completed) colors.systemGreen else colors.label,
                )
            }

            // Delete button appears once checked as completed (opens confirmation dialog).
            if (item.completed) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .height(38.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(colors.systemRed.copy(alpha = 0.14f))
                        .clickable(enabled = !busy, onClick = onDeleteClick)
                        .padding(horizontal = 16.dp),
                ) {
                    Text(
                        text = "Delete",
                        style = IosTheme.typography.subheadline,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.systemRed,
                    )
                }
            }
        }
    }
}
