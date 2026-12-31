/**
 * BeatWave Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.beatwave.music.ui.screens.settings

import android.widget.Toast
import androidx.compose.foundation.background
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.beatwave.music.data.BeatWaveFirestore
import com.beatwave.music.ui.component.SymbolIcon
import com.beatwave.music.ui.component.sf
import com.beatwave.music.ui.component.shapes.ContinuousRoundedRectangle
import com.beatwave.music.ui.ios.compat.HorizontalDivider
import com.beatwave.music.ui.ios.compat.Text
import com.beatwave.music.ui.ios.foundation.IosMetrics
import com.beatwave.music.ui.ios.foundation.IosTheme
import kotlinx.coroutines.launch

/**
 * iOS-themed Feedback form.
 * Collects the user's name and feedback and stores it in Firestore `pending_feedbacks`
 * for review in the Admin Panel.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SuggestionScreen(navController: NavController) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var name by remember { mutableStateOf("") }
    var feedback by remember { mutableStateOf("") }
    var submitting by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf<String?>(null) }
    var statusIsError by remember { mutableStateOf(false) }

    val colors = IosTheme.colors
    val groupShape = ContinuousRoundedRectangle(IosMetrics.GroupedCornerRadius)
    val canSubmit = !submitting && name.isNotBlank() && feedback.isNotBlank()

    SettingsPage(
        navController = navController,
        title = "Feedback",
        pageColor = colors.systemGroupedBackground,
        horizontalPadding = 16.dp,
    ) {
        Text(
            text = "Share your ideas, suggestions, or issues with the BeatWave team. Your submission will appear for admin review.",
            style = IosTheme.typography.footnote,
            color = colors.secondaryLabel,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
        )

        Spacer(Modifier.height(14.dp))

        Text(
            text = "YOUR DETAILS",
            style = IosTheme.typography.footnote,
            fontWeight = FontWeight.SemiBold,
            color = colors.secondaryLabel,
            modifier = Modifier.padding(start = 16.dp, bottom = 6.dp),
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(groupShape)
                .background(colors.secondarySystemGroupedBackground),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Name",
                    style = IosTheme.typography.body,
                    color = colors.label,
                )
                BasicTextField(
                    value = name,
                    onValueChange = {
                        if (it.length <= 80) {
                            name = it
                            statusText = null
                        }
                    },
                    singleLine = true,
                    textStyle = IosTheme.typography.body.copy(color = colors.label),
                    cursorBrush = SolidColor(colors.systemBlue),
                    decorationBox = { inner ->
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                            if (name.isEmpty()) {
                                Text(
                                    text = "Enter your name",
                                    style = IosTheme.typography.body,
                                    color = colors.tertiaryLabel,
                                )
                            }
                            inner()
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
            }

            HorizontalDivider(
                modifier = Modifier.padding(start = 16.dp),
                color = colors.separator,
                thickness = IosMetrics.SeparatorThickness,
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Feedback",
                        style = IosTheme.typography.body,
                        color = colors.label,
                    )
                    Text(
                        text = "${feedback.length}/1500",
                        style = IosTheme.typography.caption,
                        color = colors.tertiaryLabel,
                    )
                }

                BasicTextField(
                    value = feedback,
                    onValueChange = {
                        if (it.length <= 1500) {
                            feedback = it
                            statusText = null
                        }
                    },
                    textStyle = IosTheme.typography.body.copy(color = colors.label),
                    cursorBrush = SolidColor(colors.systemBlue),
                    decorationBox = { inner ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 120.dp),
                        ) {
                            if (feedback.isEmpty()) {
                                Text(
                                    text = "Tell us what you love, what needs fixing, or what feature you want next…",
                                    style = IosTheme.typography.body,
                                    color = colors.tertiaryLabel,
                                )
                            }
                            inner()
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        statusText?.let { msg ->
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(groupShape)
                    .background(
                        if (statusIsError) colors.systemRed.copy(alpha = 0.14f)
                        else colors.systemGreen.copy(alpha = 0.14f),
                    )
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SymbolIcon(
                    symbol = sf(if (statusIsError) "exclamationmark.triangle" else "checkmark.circle"),
                    contentDescription = null,
                    size = 18.dp,
                    tint = if (statusIsError) colors.systemRed else colors.systemGreen,
                )
                Text(
                    text = msg,
                    style = IosTheme.typography.subheadline,
                    color = if (statusIsError) colors.systemRed else colors.systemGreen,
                )
            }
        }

        Spacer(Modifier.height(22.dp))

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .clip(groupShape)
                .background(if (canSubmit) colors.systemBlue else colors.systemBlue.copy(alpha = 0.35f))
                .clickable(enabled = !submitting) {
                    val cleanName = name.trim()
                    val cleanFeedback = feedback.trim()
                    if (cleanName.isBlank() || cleanFeedback.isBlank()) {
                        Toast.makeText(context, "Please enter your name and feedback", Toast.LENGTH_SHORT).show()
                        return@clickable
                    }
                    submitting = true
                    statusText = null
                    statusIsError = false
                    scope.launch {
                        val result = BeatWaveFirestore.submitFeedback(cleanName, cleanFeedback)
                        submitting = false
                        result.onSuccess {
                            name = ""
                            feedback = ""
                            statusIsError = false
                            statusText = "Thanks! Your feedback was submitted for review."
                        }.onFailure { err ->
                            statusIsError = true
                            statusText = err.message?.take(120) ?: "Could not submit feedback. Please try again."
                        }
                    }
                },
        ) {
            Text(
                text = if (submitting) "Sending…" else "Submit Feedback",
                style = IosTheme.typography.headline,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
            )
        }

        Spacer(Modifier.height(24.dp))
    }
}
