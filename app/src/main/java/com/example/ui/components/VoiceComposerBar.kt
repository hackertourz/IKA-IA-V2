package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AppLanguage
import com.example.ui.VoiceDraftState
import com.example.ui.theme.GoldBright
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.GoldHairline
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.InputDockSurface
import com.example.ui.theme.IvoryText
import com.example.ui.theme.MetallicGoldBrush
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.SubtleGoldBorderBrush
import com.example.ui.theme.SubtleHintText
import com.example.ui.theme.TerracottaContainer
import com.example.ui.theme.TerracottaError
import com.example.ui.theme.WarmMutedText

private enum class ComposerMode {
    IDLE, RECORDING, DRAFT
}

@Composable
fun VoiceComposerBar(
    inputText: String,
    language: AppLanguage,
    isBusy: Boolean,
    isRecording: Boolean,
    amplitude: Float,
    elapsedMs: Long,
    voiceDraft: VoiceDraftState,
    isPlayingDraftAudio: Boolean,
    onInputChange: (String) -> Unit,
    onSendClick: () -> Unit,
    onMicClick: () -> Unit,
    onCancelRecording: () -> Unit,
    onStopRecording: () -> Unit,
    onTogglePlayDraft: () -> Unit,
    onDraftTextChange: (String) -> Unit,
    onSendDraft: () -> Unit,
    onDiscardDraft: () -> Unit,
    onRetryRecord: () -> Unit,
    onResendAudio: () -> Unit,
    onSwitchToText: () -> Unit,
    focusRequester: FocusRequester,
    modifier: Modifier = Modifier
) {
    val mode = when {
        isRecording -> ComposerMode.RECORDING
        voiceDraft !is VoiceDraftState.None -> ComposerMode.DRAFT
        else -> ComposerMode.IDLE
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .imePadding()
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            AnimatedContent(
                targetState = mode,
                transitionSpec = {
                    fadeIn(tween(180)) togetherWith fadeOut(tween(140))
                },
                label = "composerMode"
            ) { current ->
                when (current) {
                    ComposerMode.RECORDING -> RecordingActiveBar(
                        language = language,
                        amplitude = amplitude,
                        elapsedMs = elapsedMs,
                        onCancel = onCancelRecording,
                        onStop = onStopRecording
                    )
                    ComposerMode.DRAFT -> VoiceDraftReviewBar(
                        draft = voiceDraft,
                        language = language,
                        isPlaying = isPlayingDraftAudio,
                        onTogglePlay = onTogglePlayDraft,
                        onTextChange = onDraftTextChange,
                        onSend = onSendDraft,
                        onDiscard = onDiscardDraft,
                        onRetryRecord = onRetryRecord,
                        onResendAudio = onResendAudio,
                        onSwitchToText = onSwitchToText
                    )
                    ComposerMode.IDLE -> GlowingPillInputBar(
                        inputText = inputText,
                        language = language,
                        isBusy = isBusy,
                        focusRequester = focusRequester,
                        onInputChange = onInputChange,
                        onSendClick = onSendClick,
                        onMicClick = onMicClick
                    )
                }
            }
        }
    }
}

@Composable
private fun GlowingPillInputBar(
    inputText: String,
    language: AppLanguage,
    isBusy: Boolean,
    focusRequester: FocusRequester,
    onInputChange: (String) -> Unit,
    onSendClick: () -> Unit,
    onMicClick: () -> Unit
) {
    val canSend = inputText.isNotBlank() && !isBusy
    val placeholder = if (language == AppLanguage.BAMBARA) {
        "Sɛbɛn yan..."
    } else {
        "Écrivez ici..."
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(36.dp),
        color = InputDockSurface,
        border = BorderStroke(1.2.dp, SubtleGoldBorderBrush)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .testTag("mic_button")
                    .clip(CircleShape)
                    .background(MetallicGoldBrush)
                    .clickable(enabled = !isBusy, onClick = onMicClick),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Mic,
                    contentDescription = stringResource(R.string.cd_mic_button),
                    tint = ObsidianBlack,
                    modifier = Modifier.size(28.dp)
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (inputText.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Normal,
                        color = SubtleHintText
                    )
                }
                BasicTextField(
                    value = inputText,
                    onValueChange = onInputChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .testTag("message_input_field"),
                    textStyle = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Normal,
                        color = IvoryText
                    ),
                    maxLines = 4,
                    cursorBrush = SolidColor(GoldPrimary),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Send
                    ),
                    keyboardActions = KeyboardActions(
                        onSend = { if (canSend) onSendClick() }
                    )
                )
            }

            Box(
                modifier = Modifier
                    .size(54.dp)
                    .testTag("send_message_button")
                    .clip(CircleShape)
                    .background(
                        if (canSend) MetallicGoldBrush
                        else SolidColor(ObsidianBlack.copy(alpha = 0.25f))
                    )
                    .border(
                        width = 1.2.dp,
                        color = if (canSend) GoldBright else GoldPrimary.copy(alpha = 0.55f),
                        shape = CircleShape
                    )
                    .clickable(enabled = canSend, onClick = onSendClick),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = stringResource(R.string.cd_send_message),
                    tint = if (canSend) ObsidianBlack else GoldBright,
                    modifier = Modifier.size(26.dp)
                )
            }
        }
    }
}

@Composable
private fun RecordingActiveBar(
    language: AppLanguage,
    amplitude: Float,
    elapsedMs: Long,
    onCancel: () -> Unit,
    onStop: () -> Unit
) {
    val totalSec = (elapsedMs / 1000L).toInt()
    val formattedTime = "%d:%02d".format(totalSec / 60, totalSec % 60)
    val smoothAmp by animateFloatAsState(
        targetValue = amplitude.coerceIn(0.12f, 1f),
        animationSpec = tween(100),
        label = "amp"
    )

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(36.dp),
        color = InputDockSurface,
        border = BorderStroke(1.5.dp, GoldPrimary)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            IconButton(
                onClick = onCancel,
                modifier = Modifier
                    .size(50.dp)
                    .testTag("cancel_recording_button")
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .border(1.2.dp, TerracottaError.copy(alpha = 0.75f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.cd_cancel_recording),
                        tint = TerracottaError,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(TerracottaError)
                )
                Spacer(modifier = Modifier.width(2.dp))
                Text(
                    text = formattedTime,
                    style = MaterialTheme.typography.titleSmall,
                    color = GoldBright,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.width(6.dp))
                val weights = listOf(0.45f, 0.75f, 1f, 0.85f, 0.6f, 0.9f, 0.5f, 0.7f)
                weights.forEach { factor ->
                    val heightDp = (8 + (24 * smoothAmp * factor)).dp
                    Box(
                        modifier = Modifier
                            .width(4.dp)
                            .height(heightDp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(MetallicGoldBrush)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .height(50.dp)
                    .testTag("send_recording_button")
                    .clip(RoundedCornerShape(25.dp))
                    .background(MetallicGoldBrush)
                    .clickable(onClick = onStop)
                    .padding(horizontal = 18.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Stop,
                        contentDescription = stringResource(R.string.cd_stop_recording),
                        tint = ObsidianBlack,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = if (language == AppLanguage.BAMBARA) "A jɔ" else "Stop",
                        style = MaterialTheme.typography.labelLarge,
                        color = ObsidianBlack,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VoiceDraftReviewBar(
    draft: VoiceDraftState,
    language: AppLanguage,
    isPlaying: Boolean,
    onTogglePlay: () -> Unit,
    onTextChange: (String) -> Unit,
    onSend: () -> Unit,
    onDiscard: () -> Unit,
    onRetryRecord: () -> Unit,
    onResendAudio: () -> Unit,
    onSwitchToText: () -> Unit
) {
    val borderColor = if (draft is VoiceDraftState.FailedToUnderstand) {
        TerracottaError.copy(alpha = 0.75f)
    } else {
        GoldPrimary
    }
    val containerColor = if (draft is VoiceDraftState.FailedToUnderstand) {
        TerracottaContainer
    } else {
        InputDockSurface
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("voice_draft_review_bar"),
        shape = RoundedCornerShape(26.dp),
        color = containerColor,
        border = BorderStroke(1.2.dp, borderColor)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (draft) {
                is VoiceDraftState.Transcribing -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            color = GoldBright,
                            strokeWidth = 2.5.dp
                        )
                        Text(
                            text = if (language == AppLanguage.BAMBARA) {
                                "Kumakan bɛ ka sɛbɛn…"
                            } else {
                                "Transcription de votre voix…"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = IvoryText,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = onDiscard) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.cd_cancel_recording),
                                tint = WarmMutedText
                            )
                        }
                    }
                }

                is VoiceDraftState.ReadyForReview -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (language == AppLanguage.BAMBARA) {
                                "A lajɛ ka sɔrɔ k'a ci :"
                            } else {
                                "Vérifiez avant d'envoyer :"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = GoldBright,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = onDiscard,
                            modifier = Modifier.testTag("discard_draft_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.cd_cancel_recording),
                                tint = WarmMutedText,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    if (draft.isLowConfidence) {
                        Text(
                            text = if (language == AppLanguage.BAMBARA) {
                                "Hakɛ ka dɔgɔ : aw k'a lamɛn ka sɛbɛnni lajɛ ka ɲɛ."
                            } else {
                                "Confiance faible : écoutez et vérifiez le texte avant d'envoyer."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = WarmMutedText
                        )
                    }

                    // Editable reviewed transcript so user can correct any Bambara word before sending
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = ObsidianBlack.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, GoldHairline)
                    ) {
                        BasicTextField(
                            value = draft.transcript,
                            onValueChange = onTextChange,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp)
                                .testTag("draft_transcript_input"),
                            textStyle = MaterialTheme.typography.bodyLarge.copy(color = IvoryText),
                            maxLines = 4,
                            cursorBrush = SolidColor(GoldPrimary)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Replay recorded audio button
                        Surface(
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("play_draft_audio_button")
                                .clip(RoundedCornerShape(24.dp))
                                .clickable(onClick = onTogglePlay),
                            shape = RoundedCornerShape(24.dp),
                            color = GoldContainer,
                            border = BorderStroke(1.dp, GoldHairline)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Rounded.Stop else Icons.AutoMirrored.Rounded.VolumeUp,
                                    contentDescription = null,
                                    tint = GoldBright,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = if (isPlaying) {
                                        if (language == AppLanguage.BAMBARA) "A jɔ" else "Stop"
                                    } else {
                                        if (language == AppLanguage.BAMBARA) "Lamɛn" else "Écouter"
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    color = GoldBright
                                )
                            }
                        }

                        // Re-record icon button
                        IconButton(
                            onClick = onRetryRecord,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("rerecord_draft_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = stringResource(R.string.cd_mic_button),
                                tint = WarmMutedText,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        Spacer(modifier = Modifier.weight(1f))

                        // Confirm & Send button
                        val canSend = draft.transcript.isNotBlank()
                        Box(
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("confirm_send_draft_button")
                                .clip(RoundedCornerShape(24.dp))
                                .background(
                                    if (canSend) MetallicGoldBrush
                                    else SolidColor(GoldContainer)
                                )
                                .clickable(enabled = canSend, onClick = onSend)
                                .padding(horizontal = 20.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = if (language == AppLanguage.BAMBARA) "Ci" else "Envoyer",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (canSend) ObsidianBlack else WarmMutedText,
                                    fontWeight = FontWeight.Bold
                                )
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                    contentDescription = null,
                                    tint = if (canSend) ObsidianBlack else WarmMutedText,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                is VoiceDraftState.FailedToUnderstand -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = draft.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = IvoryText
                            )
                            if (!draft.diagnosticSummary.isNullOrBlank()) {
                                Text(
                                    text = draft.diagnosticSummary,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = WarmMutedText,
                                    modifier = Modifier.testTag("voice_diagnostic_summary")
                                )
                            }
                        }
                        IconButton(onClick = onDiscard) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.cd_cancel_recording),
                                tint = WarmMutedText,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Lamɛn: Replay the original recorded audio
                        Surface(
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("play_draft_audio_button")
                                .clip(RoundedCornerShape(24.dp))
                                .clickable(onClick = onTogglePlay),
                            shape = RoundedCornerShape(24.dp),
                            color = ObsidianBlack.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, GoldHairline)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Rounded.Stop else Icons.AutoMirrored.Rounded.VolumeUp,
                                    contentDescription = null,
                                    tint = GoldBright,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = if (isPlaying) {
                                        if (language == AppLanguage.BAMBARA) "A jɔ" else "Stop"
                                    } else {
                                        if (language == AppLanguage.BAMBARA) "Lamɛn" else "Écouter"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = GoldBright
                                )
                            }
                        }

                        // Seginkanni: Start a new recording
                        Box(
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("retry_record_button")
                                .clip(RoundedCornerShape(24.dp))
                                .background(MetallicGoldBrush)
                                .clickable(onClick = onRetryRecord)
                                .padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Mic,
                                    contentDescription = null,
                                    tint = ObsidianBlack,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = if (language == AppLanguage.BAMBARA) "Seginkanni" else "Réenregistrer",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = ObsidianBlack,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        // Ci kokura: Send the EXACT same recording again
                        Surface(
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("resend_draft_audio_button")
                                .clip(RoundedCornerShape(24.dp))
                                .clickable(onClick = onResendAudio),
                            shape = RoundedCornerShape(24.dp),
                            color = GoldContainer,
                            border = BorderStroke(1.dp, GoldPrimary.copy(alpha = 0.65f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    tint = GoldBright,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = if (language == AppLanguage.BAMBARA) "Ci kokura" else "Renvoyer",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = GoldBright
                                )
                            }
                        }

                        // Sɛbɛn: Open text input safely
                        Surface(
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("draft_fallback_text_button")
                                .clip(RoundedCornerShape(24.dp))
                                .clickable(onClick = onSwitchToText),
                            shape = RoundedCornerShape(24.dp),
                            color = ObsidianBlack.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, GoldHairline)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = null,
                                    tint = IvoryText,
                                    modifier = Modifier.size(17.dp)
                                )
                                Text(
                                    text = if (language == AppLanguage.BAMBARA) "Sɛbɛn" else "Écrire",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = IvoryText
                                )
                            }
                        }
                    }
                }

                VoiceDraftState.None -> Unit
            }
        }
    }
}
