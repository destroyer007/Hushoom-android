package com.hushroom.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hushroom.app.HushroomApp
import com.hushroom.app.data.model.ChatMessage
import com.hushroom.app.ui.theme.ErrorNeon
import com.hushroom.app.ui.theme.OnPrimary
import com.hushroom.app.ui.theme.OnSurface
import com.hushroom.app.ui.theme.OnSurfaceVariant
import com.hushroom.app.ui.theme.OutlineColor
import com.hushroom.app.ui.theme.PrimaryContainer
import com.hushroom.app.ui.theme.PrimaryElectricPurple
import com.hushroom.app.ui.theme.SecondaryCyan
import com.hushroom.app.ui.theme.SurfaceBackground
import com.hushroom.app.ui.theme.SurfaceContainer
import com.hushroom.app.ui.theme.SurfaceContainerHigh
import com.hushroom.app.ui.theme.SurfaceContainerLowest
import com.hushroom.app.ui.theme.TertiaryNeonGreen
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatRoomScreen(
    momentId: String,
    title: String,
    isGroup: Boolean = false,
    onBack: () -> Unit
) {
    val app = HushroomApp.instance
    val socketService = app.socketService
    val messages by socketService.messages.collectAsState()
    val isConnected by socketService.isConnected.collectAsState()
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    var inputText by remember { mutableStateOf("") }
    var isAnonymous by remember { mutableStateOf(false) }

    // Join room on launch, leave on exit
    DisposableEffect(momentId) {
        socketService.joinGroup(momentId)
        onDispose {
            socketService.leaveCurrentGroup()
        }
    }

    // Auto-scroll to latest message
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    val handleSend = {
        val text = inputText.trim()
        if (text.isNotEmpty()) {
            socketService.sendMessage(content = text, isAnonymous = isAnonymous)
            inputText = ""
        }
    }

    Scaffold(
        containerColor = SurfaceBackground,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = OnSurface
                            )
                            if (isGroup) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    Icons.Default.Group,
                                    contentDescription = "Group",
                                    tint = PrimaryElectricPurple,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .background(
                                        if (isConnected) TertiaryNeonGreen else ErrorNeon,
                                        CircleShape
                                    )
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (isConnected) "Live Ephemeral Chat" else "Offline Preview",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isConnected) TertiaryNeonGreen else OnSurfaceVariant
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = OnSurface
                        )
                    }
                },
                actions = {
                    Surface(
                        color = SurfaceContainerHigh,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.padding(end = 12.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.Timer,
                                contentDescription = null,
                                tint = SecondaryCyan,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                "50s auto-delete",
                                fontSize = 11.sp,
                                color = SecondaryCyan,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = SurfaceContainerLowest
                )
            )
        },
        bottomBar = {
            ChatInputBar(
                text = inputText,
                onTextChange = { inputText = it },
                isAnonymous = isAnonymous,
                onToggleAnonymous = { isAnonymous = !isAnonymous },
                onSend = { handleSend() },
                modifier = Modifier.imePadding()
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            // Disappearing info hint
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                color = SurfaceContainer.copy(alpha = 0.6f),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text(
                    text = "🔒 Ephemeral Room: Messages blur after 30s and permanently vanish after 50s.",
                    color = OnSurfaceVariant,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }

            // Messages List
            if (messages.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            Icons.Default.Timer,
                            contentDescription = null,
                            tint = PrimaryElectricPurple.copy(alpha = 0.5f),
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            "No messages yet",
                            color = OnSurfaceVariant,
                            fontSize = 14.sp
                        )
                        Text(
                            "Send a whisper to start disappearing conversation",
                            color = OnSurfaceVariant.copy(alpha = 0.7f),
                            fontSize = 12.sp
                        )
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .weight(1f),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    itemsIndexed(
                        items = messages,
                        key = { index, message -> "${message.id}_$index" }
                    ) { _, message ->
                        AnimatedVisibility(
                            visible = !message.isDeleted,
                            enter = fadeIn(),
                            exit = fadeOut() + shrinkVertically()
                        ) {
                            MessageBubble(message = message)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MessageBubble(message: ChatMessage) {
    val isOwn = message.isOwn
    var isRevealed by remember { mutableStateOf(false) }

    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val fadingAlpha by infiniteTransition.animateFloat(
        initialValue = 0.4f,
        targetValue = 0.9f,
        animationSpec = infiniteRepeatable(
            animation = tween(800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "fadingAlpha"
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isOwn) Alignment.End else Alignment.Start
    ) {
        // Sender Name if received message or anonymous
        if (!isOwn) {
            Text(
                text = if (message.isAnonymous) "🎭 Someone" else message.senderName,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (message.isAnonymous) SecondaryCyan else PrimaryElectricPurple,
                modifier = Modifier.padding(start = 8.dp, bottom = 2.dp)
            )
        }

        Box(
            modifier = Modifier
                .widthIn(min = 90.dp, max = 290.dp)
                .clip(
                    RoundedCornerShape(
                        topStart = 16.dp,
                        topEnd = 16.dp,
                        bottomStart = if (isOwn) 16.dp else 4.dp,
                        bottomEnd = if (isOwn) 4.dp else 16.dp
                    )
                )
                .background(
                    if (isOwn) {
                        Brush.linearGradient(listOf(PrimaryElectricPurple, PrimaryContainer))
                    } else {
                        Brush.linearGradient(listOf(SurfaceContainerHigh, SurfaceContainer))
                    }
                )
                .border(
                    1.dp,
                    if (message.isBlurred) ErrorNeon.copy(alpha = fadingAlpha)
                    else if (isOwn) PrimaryElectricPurple.copy(alpha = 0.4f)
                    else OutlineColor.copy(alpha = 0.4f),
                    RoundedCornerShape(
                        topStart = 16.dp,
                        topEnd = 16.dp,
                        bottomStart = if (isOwn) 16.dp else 4.dp,
                        bottomEnd = if (isOwn) 4.dp else 16.dp
                    )
                )
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Column {
                if (message.isBlurred && !isRevealed) {
                    // Blurred / Fading state
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { isRevealed = !isRevealed },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.VisibilityOff,
                            contentDescription = null,
                            tint = if (isOwn) OnPrimary else ErrorNeon,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Fading whisper (Tap to view)",
                            fontSize = 13.sp,
                            fontStyle = FontStyle.Italic,
                            fontWeight = FontWeight.Medium,
                            color = if (isOwn) OnPrimary else ErrorNeon
                        )
                    }
                } else {
                    // Normal text
                    Text(
                        text = message.content,
                        color = if (isOwn) OnPrimary else OnSurface,
                        fontSize = 14.sp,
                        lineHeight = 18.sp
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                // Bottom row: Remaining countdown timer & timestamp
                Row(
                    modifier = Modifier.align(Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Ephemeral Countdown timer
                    Text(
                        text = "⏳ ${message.remainingSeconds}s",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (message.remainingSeconds <= 15) {
                            if (isOwn) OnPrimary else ErrorNeon
                        } else {
                            if (isOwn) OnPrimary.copy(alpha = 0.8f) else SecondaryCyan
                        }
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = message.createdAt ?: "",
                        fontSize = 10.sp,
                        color = if (isOwn) OnPrimary.copy(alpha = 0.7f) else OnSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
fun ChatInputBar(
    text: String,
    onTextChange: (String) -> Unit,
    isAnonymous: Boolean,
    onToggleAnonymous: () -> Unit,
    onSend: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = SurfaceContainerLowest,
        border = androidx.compose.foundation.BorderStroke(1.dp, OutlineColor.copy(alpha = 0.3f))
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            // Anonymous mode indicator
            if (isAnonymous) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "🎭 Anonymous mode active: Sender will show as 'Someone'",
                        fontSize = 11.sp,
                        color = SecondaryCyan,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Anonymous Whisper Toggle Button
                IconButton(
                    onClick = onToggleAnonymous,
                    colors = IconButtonDefaults.iconButtonColors(
                        containerColor = if (isAnonymous) SecondaryCyan.copy(alpha = 0.2f) else SurfaceContainerHigh
                    )
                ) {
                    Text(
                        text = if (isAnonymous) "🎭" else "👤",
                        fontSize = 18.sp
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                // Input Box
                OutlinedTextField(
                    value = text,
                    onValueChange = onTextChange,
                    modifier = Modifier.weight(1f),
                    placeholder = {
                        Text(
                            if (isAnonymous) "Whisper anonymously..." else "Type an ephemeral message...",
                            color = OnSurfaceVariant,
                            fontSize = 14.sp
                        )
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = SurfaceContainerHigh,
                        unfocusedContainerColor = SurfaceContainer,
                        focusedBorderColor = PrimaryElectricPurple,
                        unfocusedBorderColor = OutlineColor,
                        focusedTextColor = OnSurface,
                        unfocusedTextColor = OnSurface
                    ),
                    shape = RoundedCornerShape(22.dp),
                    maxLines = 4
                )

                Spacer(modifier = Modifier.width(8.dp))

                // Send Button
                IconButton(
                    onClick = onSend,
                    enabled = text.trim().isNotEmpty(),
                    colors = IconButtonDefaults.iconButtonColors(
                        containerColor = PrimaryElectricPurple,
                        disabledContainerColor = SurfaceContainerHigh
                    )
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Send",
                        tint = if (text.trim().isNotEmpty()) OnPrimary else OnSurfaceVariant
                    )
                }
            }
        }
    }
}
