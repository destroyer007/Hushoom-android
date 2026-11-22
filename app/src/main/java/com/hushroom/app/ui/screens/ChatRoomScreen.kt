package com.hushroom.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.hushroom.app.HushroomApp
import com.hushroom.app.data.local.entity.MessageStatus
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
    onBack: () -> Unit,
    onNavigateToFriendProfile: (userId: String) -> Unit = {},
    onNavigateToGroupDetails: (momentId: String) -> Unit = {}
) {
    val app = HushroomApp.instance
    val apiService = app.apiClient.apiService
    val socketService = app.socketService
    val messages by socketService.messages.collectAsState()
    val listState = rememberLazyListState()

    var inputText by remember { mutableStateOf("") }
    var targetFriendId by remember { mutableStateOf<String?>(null) }

    val context = LocalContext.current
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            val target = if (!isGroup && targetFriendId != null) targetFriendId!! else momentId
            app.audioCallManager.startCall(
                targetId = target,
                title = title,
                isGroup = isGroup
            )
        } else {
            Toast.makeText(context, "Microphone permission required for call", Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(momentId) {
        if (!isGroup) {
            try {
                val res = apiService.getMomentDetails(momentId)
                if (res.isSuccessful && res.body()?.moment?.members != null) {
                    val otherMember = res.body()!!.moment!!.members.firstOrNull { !it.isMe }
                    if (otherMember != null) {
                        targetFriendId = otherMember.id
                    }
                }
            } catch (_: Exception) {}
        }
    }

    // Join room on launch, leave on exit
    DisposableEffect(momentId) {
        socketService.joinGroup(momentId)
        onDispose {
            socketService.leaveCurrentGroup()
        }
    }

    // Auto-scroll to latest message & emit read receipts for incoming messages
    LaunchedEffect(messages.size, messages) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
            val unreadMsgIds = messages.filter { !it.isOwn && it.id.isNotEmpty() && !it.id.startsWith("msg_") }.map { it.id }
            if (unreadMsgIds.isNotEmpty()) {
                socketService.emitMessageRead(unreadMsgIds)
                socketService.markRead(messages.lastOrNull()?.seqNo ?: 0L)
            }
        }
    }

    val handleHeaderClick = {
        if (isGroup) {
            onNavigateToGroupDetails(momentId)
        } else {
            targetFriendId?.let { id ->
                onNavigateToFriendProfile(id)
            }
        }
    }

    val handleSend = {
        val text = inputText.trim()
        if (text.isNotEmpty()) {
            socketService.sendMessage(content = text)
            inputText = ""
        }
    }

    Scaffold(
        containerColor = SurfaceBackground,
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        modifier = Modifier.clickable { handleHeaderClick() },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (isGroup) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                Icons.Default.Group,
                                contentDescription = "Group",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            val hasPermission = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED

                            if (hasPermission) {
                                val target = if (!isGroup && targetFriendId != null) targetFriendId!! else momentId
                                app.audioCallManager.startCall(
                                    targetId = target,
                                    title = title,
                                    isGroup = isGroup
                                )
                            } else {
                                permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        modifier = Modifier.padding(end = 8.dp)
                    ) {
                        Icon(
                            Icons.Default.Phone,
                            contentDescription = "Audio Call",
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        bottomBar = {
            ChatInputBar(
                text = inputText,
                onTextChange = { inputText = it },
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
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(10.dp)
            ) {
                Text(
                    text = "🔒 Ephemeral Room: Messages automatically blur & fade before being deleted.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            "No messages yet",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 14.sp
                        )
                        Text(
                            "Send a message to start disappearing conversation",
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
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
                    ) { index, message ->
                        val showSenderName = isGroup && shouldShowSenderName(messages, index)
                        AnimatedVisibility(
                            visible = !message.isDeleted,
                            enter = fadeIn(),
                            exit = fadeOut() + shrinkVertically()
                        ) {
                            MessageBubble(
                                message = message,
                                showSenderName = showSenderName
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun shouldShowSenderName(messages: List<ChatMessage>, index: Int): Boolean {
    val message = messages.getOrNull(index) ?: return false
    if (message.isOwn) return false

    for (i in index - 1 downTo 0) {
        val prev = messages[i]
        if (!prev.isDeleted) {
            if (prev.isOwn) return true
            val isSameSender = if (message.senderId != null && prev.senderId != null) {
                message.senderId == prev.senderId
            } else {
                message.senderName == prev.senderName && message.isAnonymous == prev.isAnonymous
            }
            return !isSameSender
        }
    }
    return true
}

@Composable
fun MessageBubble(
    message: ChatMessage,
    showSenderName: Boolean = false
) {
    val isOwn = message.isOwn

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

    // Smooth translucency effect: original message becomes increasingly translucent in its final 15 seconds
    val fadeProgress = if (message.remainingSeconds <= 15) {
        (message.remainingSeconds.toFloat() / 15f).coerceIn(0.1f, 1.0f)
    } else {
        1.0f
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { alpha = fadeProgress },
        horizontalAlignment = if (isOwn) Alignment.End else Alignment.Start
    ) {
        // Sender Name if received message in group chat
        if (!isOwn && showSenderName) {
            Text(
                text = if (message.isAnonymous) "Someone" else message.senderName,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 8.dp, bottom = 2.dp)
            )
        }

        Box(
            modifier = Modifier
                .widthIn(min = 90.dp, max = 290.dp)
                .clip(
                    RoundedCornerShape(
                        topStart = 18.dp,
                        topEnd = 18.dp,
                        bottomStart = if (isOwn) 18.dp else 4.dp,
                        bottomEnd = if (isOwn) 4.dp else 18.dp
                    )
                )
                .background(
                    if (isOwn) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        com.hushroom.app.ui.theme.GlassSurfaceFill
                    }
                )
                .border(
                    1.dp,
                    if (message.remainingSeconds <= 15) MaterialTheme.colorScheme.error.copy(alpha = fadingAlpha)
                    else if (isOwn) MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                    else com.hushroom.app.ui.theme.GlassBorderStroke,
                    RoundedCornerShape(
                        topStart = 18.dp,
                        topEnd = 18.dp,
                        bottomStart = if (isOwn) 18.dp else 4.dp,
                        bottomEnd = if (isOwn) 4.dp else 18.dp
                    )
                )
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Column {
                Text(
                    text = message.content,
                    color = if (isOwn) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                    fontSize = 15.sp,
                    lineHeight = 21.sp
                )
                if (isOwn) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.align(Alignment.End),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val isRead = message.status == MessageStatus.READ || 
                            (message.recipientCount > 0 && message.readCount >= message.recipientCount) ||
                            (message.recipientCount == 0 && message.readCount > 0)
                        val isDelivered = message.status == MessageStatus.DELIVERED || 
                            message.deliveredCount > 0 ||
                            isRead
                        val isSent = message.status == MessageStatus.SENT || isDelivered

                        val icon = when {
                            isRead || isDelivered -> Icons.Default.DoneAll // Double tick for Delivered or Read
                            isSent -> Icons.Default.Done                   // Single tick for Sent
                            message.status == MessageStatus.FAILED -> Icons.Default.Error
                            else -> Icons.Default.Timer                    // Sending / Pending
                        }

                        val tint = when {
                            isRead -> Color(0xFF34B7F1) // Bright blue double tick for Read
                            isDelivered -> MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f) // Grey double tick for Delivered
                            isSent -> MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.65f) // Grey single tick for Sent
                            message.status == MessageStatus.FAILED -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.5f)
                        }

                        val description = when {
                            isRead -> "Read"
                            isDelivered -> "Delivered"
                            isSent -> "Sent"
                            message.status == MessageStatus.FAILED -> "Failed"
                            else -> "Sending"
                        }

                        Icon(
                            imageVector = icon,
                            contentDescription = description,
                            tint = tint,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ChatInputBar(
    text: String,
    onTextChange: (String) -> Unit,
    onSend: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = com.hushroom.app.ui.theme.GlassSurfaceFill,
        border = androidx.compose.foundation.BorderStroke(1.dp, com.hushroom.app.ui.theme.GlassBorderStroke)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Input Box
            OutlinedTextField(
                value = text,
                onValueChange = onTextChange,
                modifier = Modifier.weight(1f),
                placeholder = {
                    Text(
                        "Type an ephemeral message...",
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        fontSize = 14.sp
                    )
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = com.hushroom.app.ui.theme.GlassBorderStroke,
                    focusedTextColor = MaterialTheme.colorScheme.onSurface,
                    unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                ),
                shape = RoundedCornerShape(22.dp),
                maxLines = 4
            )

            Spacer(modifier = Modifier.width(10.dp))

            // Send Button
            IconButton(
                onClick = onSend,
                enabled = text.trim().isNotEmpty(),
                colors = IconButtonDefaults.iconButtonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant
                ),
                modifier = Modifier.size(46.dp)
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.Send,
                    contentDescription = "Send",
                    tint = if (text.trim().isNotEmpty()) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
