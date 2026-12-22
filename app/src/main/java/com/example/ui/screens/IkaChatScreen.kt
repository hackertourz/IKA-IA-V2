package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.AppLanguage
import com.example.ui.AiGenerationState
import com.example.ui.ChatViewModel
import com.example.ui.components.AssistantMessageBlock
import com.example.ui.components.GoldThinkingIndicator
import com.example.ui.components.HistoryDrawerContent
import com.example.ui.components.IkaTopBar
import com.example.ui.components.StreamingAssistantBubble
import com.example.ui.components.UserMessageBubble
import com.example.ui.components.VoiceComposerBar
import com.example.ui.theme.GoldBright
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.GoldHairline
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.TerracottaContainer
import com.example.ui.theme.TerracottaError
import kotlinx.coroutines.launch

@Composable
fun IkaChatScreen(
    viewModel: ChatViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val inputFocusRequester = remember { FocusRequester() }
    val scope = rememberCoroutineScope()

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val conversations by viewModel.conversations.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val isRecording by viewModel.isRecording.collectAsStateWithLifecycle()
    val amplitude by viewModel.recordingAmplitude.collectAsStateWithLifecycle()
    val elapsedMs by viewModel.recordingElapsedMs.collectAsStateWithLifecycle()
    val isPlayingDraftAudio by viewModel.isPlayingDraftAudio.collectAsStateWithLifecycle()
    val speakingMessageId by viewModel.speakingMessageId.collectAsStateWithLifecycle()
    val voiceHint by viewModel.voiceHint.collectAsStateWithLifecycle()

    // Defers focus request until the text input field is mounted back in the Compose tree.
    var pendingFocusTextInput by remember { mutableStateOf(false) }
    val composerIsIdle = !isRecording && uiState.voiceDraft is com.example.ui.VoiceDraftState.None
    LaunchedEffect(pendingFocusTextInput, composerIsIdle) {
        if (pendingFocusTextInput && composerIsIdle) {
            delay(220L)
            runCatching {
                inputFocusRequester.requestFocus()
                keyboardController?.show()
            }
            pendingFocusTextInput = false
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            viewModel.startVoiceRecording()
        } else {
            val activity = context as? android.app.Activity
            val permanentlyDenied = activity != null &&
                !androidx.core.app.ActivityCompat.shouldShowRequestPermissionRationale(
                    activity,
                    Manifest.permission.RECORD_AUDIO
                )
            val notice = if (permanentlyDenied) {
                if (uiState.language == AppLanguage.BAMBARA) {
                    "Mikro sira datugulen don. Aw ye telefɔni Labɛn > Applications > IKA IA > Autorisations > Microphone da."
                } else {
                    "Microphone bloqué. Ouvrez Paramètres > Applications > IKA IA > Autorisations > Microphone pour l'activer."
                }
            } else if (uiState.language == AppLanguage.BAMBARA) {
                "Aw ye mikro sira di IKA IA ma ka se ka kuma."
            } else {
                "Autorisez le microphone pour parler directement avec IKA IA."
            }
            viewModel.showNotice(notice)
        }
    }

    val startVoiceWithPermission: () -> Unit = {
        val hasPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (hasPerm) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            viewModel.startVoiceRecording()
        } else {
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val copyToClipboard: (String) -> Unit = { text ->
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("IKA IA", text))
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        viewModel.showNotice(
            if (uiState.language == AppLanguage.BAMBARA) "A sɛbɛnni lajɛra (copié)." else "Message copié."
        )
    }

    val isBusy = uiState.generationState is AiGenerationState.Loading ||
        uiState.generationState is AiGenerationState.Streaming

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isExpanded = maxWidth >= 840.dp
        val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)

        BackHandler(enabled = !isExpanded && drawerState.isOpen) {
            scope.launch { drawerState.close() }
        }

        val chatBody: @Composable (showMenuButton: Boolean) -> Unit = { showMenuButton ->
            val listState = rememberLazyListState()

            LaunchedEffect(messages.size, uiState.generationState) {
                val targetIndex = messages.size +
                    if (uiState.generationState !is AiGenerationState.Idle) 1 else 0
                if (targetIndex > 0) {
                    listState.animateScrollToItem(targetIndex - 1)
                }
            }

            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                topBar = {
                    IkaTopBar(
                        language = uiState.language,
                        showMenuButton = showMenuButton,
                        conversationCount = conversations.size,
                        onMenuClick = { scope.launch { drawerState.open() } },
                        onNewChatClick = {
                            viewModel.startNewConversation()
                            if (!isExpanded) scope.launch { drawerState.close() }
                        },
                        onToggleLanguage = viewModel::toggleLanguage,
                        modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars)
                    )
                },
                bottomBar = {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        AnimatedVisibility(
                            visible = uiState.voiceStatusBanner != null,
                            enter = fadeIn(),
                            exit = fadeOut()
                        ) {
                            uiState.voiceStatusBanner?.let { statusText ->
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(GoldContainer)
                                        .padding(horizontal = 16.dp, vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = statusText,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = GoldBright
                                    )
                                }
                            }
                        }

                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            VoiceComposerBar(
                                inputText = uiState.inputText,
                                language = uiState.language,
                                isBusy = isBusy,
                                isRecording = isRecording,
                                amplitude = amplitude,
                                elapsedMs = elapsedMs,
                                voiceDraft = uiState.voiceDraft,
                                isPlayingDraftAudio = isPlayingDraftAudio,
                                onInputChange = viewModel::onInputChanged,
                                onSendClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    viewModel.sendTextMessage()
                                },
                                onMicClick = startVoiceWithPermission,
                                onCancelRecording = viewModel::cancelVoiceRecording,
                                onStopRecording = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    viewModel.stopAndTranscribeRecording()
                                },
                                onTogglePlayDraft = viewModel::togglePlayDraftAudio,
                                onDraftTextChange = viewModel::updateDraftTranscript,
                                onSendDraft = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    viewModel.confirmAndSendVoiceDraft()
                                },
                                onDiscardDraft = viewModel::discardVoiceDraft,
                                onRetryRecord = startVoiceWithPermission,
                                onResendAudio = viewModel::resendCurrentDraftAudio,
                                onSwitchToText = {
                                    viewModel.discardVoiceDraft()
                                    pendingFocusTextInput = true
                                },
                                focusRequester = inputFocusRequester,
                                modifier = Modifier.widthIn(max = 760.dp)
                            )
                        }
                    }
                }
            ) { innerPadding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Contextual voice or permission notice banner
                    val activeNotice = uiState.userNotice ?: voiceHint
                    AnimatedVisibility(visible = activeNotice != null) {
                        activeNotice?.let { noticeText ->
                            NoticeBanner(
                                text = noticeText,
                                onDismiss = {
                                    viewModel.dismissNotice()
                                    viewModel.dismissVoiceHint()
                                },
                                modifier = Modifier
                                    .widthIn(max = 760.dp)
                                    .padding(horizontal = 16.dp, vertical = 8.dp)
                            )
                        }
                    }

                    if (messages.isEmpty() && uiState.generationState is AiGenerationState.Idle) {
                        WelcomeView(
                            language = uiState.language,
                            onVoiceStartClick = startVoiceWithPermission,
                            onTypeStartClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                inputFocusRequester.requestFocus()
                                keyboardController?.show()
                            },
                            onTopicClick = { topic ->
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.sendQuickTopic(topic)
                            },
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .widthIn(max = 760.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(18.dp)
                        ) {
                            items(messages, key = { it.id }) { msg ->
                                if (msg.role == "user") {
                                    UserMessageBubble(message = msg)
                                } else {
                                    AssistantMessageBlock(
                                        message = msg,
                                        isSpeaking = speakingMessageId == msg.id,
                                        onPlayClick = { viewModel.toggleSpeakMessage(msg) },
                                        onCopyClick = { copyToClipboard(msg.content) },
                                        onTranslateClick = { viewModel.translateMessage(msg) }
                                    )
                                }
                            }

                            when (val gen = uiState.generationState) {
                                AiGenerationState.Loading -> {
                                    item(key = "loading_indicator") {
                                        GoldThinkingIndicator(language = uiState.language)
                                    }
                                }
                                is AiGenerationState.Streaming -> {
                                    item(key = "streaming_bubble") {
                                        StreamingAssistantBubble(
                                            partialText = gen.partialText,
                                            language = uiState.language
                                        )
                                    }
                                }
                                is AiGenerationState.Error -> {
                                    item(key = "error_card") {
                                        ErrorMessageCard(
                                            message = gen.message,
                                            language = uiState.language,
                                            canRetry = gen.canRetry,
                                            suggestTextInput = gen.suggestTextInput,
                                            onRetry = viewModel::retryLastPrompt,
                                            onWriteText = {
                                                viewModel.dismissError()
                                                pendingFocusTextInput = true
                                            },
                                            onDismiss = viewModel::dismissError
                                        )
                                    }
                                }
                                AiGenerationState.Idle -> Unit
                            }
                        }
                    }
                }
            }
        }

        if (isExpanded) {
            Row(modifier = Modifier.fillMaxSize()) {
                HistoryDrawerContent(
                    conversations = conversations,
                    activeConversationId = uiState.activeConversationId,
                    language = uiState.language,
                    largeText = uiState.largeText,
                    autoSpeak = uiState.autoSpeak,
                    showCloseButton = false,
                    onCloseClick = {},
                    onNewChatClick = viewModel::startNewConversation,
                    onSelectConversation = viewModel::selectConversation,
                    onDeleteConversation = viewModel::deleteConversation,
                    onToggleLanguage = viewModel::toggleLanguage,
                    onToggleLargeText = viewModel::toggleLargeText,
                    onToggleAutoSpeak = viewModel::toggleAutoSpeak
                )
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.outlineVariant)
                )
                Box(modifier = Modifier.weight(1f)) {
                    chatBody(false)
                }
            }
        } else {
            ModalNavigationDrawer(
                drawerState = drawerState,
                scrimColor = ObsidianBlack.copy(alpha = 0.72f),
                drawerContent = {
                    HistoryDrawerContent(
                        conversations = conversations,
                        activeConversationId = uiState.activeConversationId,
                        language = uiState.language,
                        largeText = uiState.largeText,
                        autoSpeak = uiState.autoSpeak,
                        showCloseButton = true,
                        onCloseClick = { scope.launch { drawerState.close() } },
                        onNewChatClick = {
                            viewModel.startNewConversation()
                            scope.launch { drawerState.close() }
                        },
                        onSelectConversation = { id ->
                            viewModel.selectConversation(id)
                            scope.launch { drawerState.close() }
                        },
                        onDeleteConversation = viewModel::deleteConversation,
                        onToggleLanguage = viewModel::toggleLanguage,
                        onToggleLargeText = viewModel::toggleLargeText,
                        onToggleAutoSpeak = viewModel::toggleAutoSpeak
                    )
                }
            ) {
                chatBody(true)
            }
        }
    }
}

@Composable
private fun NoticeBanner(
    text: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = GoldContainer,
        border = BorderStroke(1.dp, GoldHairline)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.Info,
                contentDescription = null,
                tint = GoldPrimary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = GoldBright,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onDismiss) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.cd_clear_error),
                    tint = GoldBright,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun ErrorMessageCard(
    message: String,
    language: AppLanguage,
    canRetry: Boolean,
    suggestTextInput: Boolean,
    onRetry: () -> Unit,
    onWriteText: () -> Unit,
    onDismiss: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("error_card"),
        shape = RoundedCornerShape(20.dp),
        color = TerracottaContainer,
        border = BorderStroke(1.dp, TerracottaError.copy(alpha = 0.65f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.Top) {
                Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = TerracottaError,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(22.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (canRetry) {
                    Button(
                        onClick = onRetry,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = GoldPrimary,
                            contentColor = ObsidianBlack
                        ),
                        modifier = Modifier.testTag("retry_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (language == AppLanguage.BAMBARA) "Seginkanni" else "Réessayer",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                if (suggestTextInput) {
                    Button(
                        onClick = onWriteText,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = GoldPrimary,
                            contentColor = ObsidianBlack
                        ),
                        modifier = Modifier.testTag("fallback_text_button")
                    ) {
                        Text(
                            text = if (language == AppLanguage.BAMBARA) "Sɛbɛnni kɛ" else "Écrire en texte",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.cd_clear_error),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
