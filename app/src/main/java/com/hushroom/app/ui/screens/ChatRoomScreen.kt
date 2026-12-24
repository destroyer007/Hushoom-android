package com.hushroom.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.hushroom.app.HushroomApp
import com.hushroom.app.data.local.entity.MessageStatus
import com.hushroom.app.data.model.ChatMessage
import com.hushroom.app.data.model.SelectedMediaItem
import com.hushroom.app.ui.components.CustomGalleryPickerBottomSheet
import com.hushroom.app.ui.components.MediaViewerDialog
import com.hushroom.app.ui.theme.HushroomOnPresenceContainer
import com.hushroom.app.ui.theme.HushroomPresence
import com.hushroom.app.utils.ImageUtils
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
    val mediaRepository = app.mediaRepository
    val socketService = app.socketService
    val messages by socketService.messages.collectAsState()
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    var inputText by remember { mutableStateOf("") }
    var targetFriendId by remember { mutableStateOf<String?>(null) }
    var isTargetOnline by remember { mutableStateOf(false) }

    var selectedMediaItems by remember { mutableStateOf<List<SelectedMediaItem>>(emptyList()) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var showGalleryPicker by remember { mutableStateOf(false) }
    var isUploading by remember { mutableStateOf(false) }
    var uploadProgress by remember { mutableFloatStateOf(0f) }

    var viewerMediaUrl by remember { mutableStateOf<String?>(null) }
    var viewerIsVideo by remember { mutableStateOf(false) }
    var viewerThumbUrl by remember { mutableStateOf<String?>(null) }

    DisposableEffect(momentId) {
        app.mediaDownloadManager.setActiveGroup(momentId)
        onDispose {
            app.mediaDownloadManager.setActiveGroup(null)
        }
    }

    LaunchedEffect(messages, momentId) {
        messages.forEach { msg ->
            if (!msg.mediaId.isNullOrEmpty()) {
                app.mediaDownloadManager.enqueueDownload(
                    mediaId = msg.mediaId,
                    groupId = momentId,
                    priority = com.hushroom.app.data.manager.DownloadPriority.P0_ACTIVE_CHAT
                )
            }
        }
    }

    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress && viewerMediaUrl != null) {
            viewerMediaUrl = null
            viewerThumbUrl = null
        }
    }

    val context = LocalContext.current

    val mediaPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val inspected = mediaRepository.inspectMediaItem(uri)
                if (inspected != null) {
                    selectedMediaItems = selectedMediaItems + inspected
                } else {
                    Toast.makeText(context, "Unable to load media file", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    var pendingIsVideoCall by remember { mutableStateOf(false) }

    val callPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val audioGranted = permissions[Manifest.permission.RECORD_AUDIO] == true
        val cameraGranted = permissions[Manifest.permission.CAMERA] == true
        val target = if (!isGroup && targetFriendId != null) targetFriendId!! else momentId

        if (pendingIsVideoCall) {
            if (audioGranted && cameraGranted) {
                app.audioCallManager.startCall(
                    targetId = target,
                    title = title,
                    isGroup = isGroup,
                    isVideoCall = true
                )
            } else {
                Toast.makeText(context, "Microphone and Camera permissions required for video call", Toast.LENGTH_SHORT).show()
            }
        } else {
            if (audioGranted) {
                app.audioCallManager.startCall(
                    targetId = target,
                    title = title,
                    isGroup = isGroup,
                    isVideoCall = false
                )
            } else {
                Toast.makeText(context, "Microphone permission required for call", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        if (success && pendingCameraUri != null) {
            val uri = pendingCameraUri!!
            scope.launch {
                val inspected = mediaRepository.inspectMediaItem(uri)
                if (inspected != null) {
                    selectedMediaItems = selectedMediaItems + inspected
                } else {
                    Toast.makeText(context, "Unable to load camera photo", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            val uri = ImageUtils.createTempImageUri(context)
            if (uri != null) {
                pendingCameraUri = uri
                cameraLauncher.launch(uri)
            } else {
                Toast.makeText(context, "Cannot open camera", Toast.LENGTH_SHORT).show()
            }
        } else {
            Toast.makeText(context, "Camera permission required to take photos", Toast.LENGTH_SHORT).show()
        }
    }

    val handleCameraClick = {
        if (!isUploading) {
            val hasPermission = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED

            if (hasPermission) {
                val uri = ImageUtils.createTempImageUri(context)
                if (uri != null) {
                    pendingCameraUri = uri
                    cameraLauncher.launch(uri)
                } else {
                    Toast.makeText(context, "Cannot open camera", Toast.LENGTH_SHORT).show()
                }
            } else {
                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
            }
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
                        isTargetOnline = otherMember.isOnline
                    }
                }
            } catch (_: Exception) {}
        }
    }

    DisposableEffect(momentId) {
        socketService.joinGroup(momentId)
        onDispose {
            socketService.leaveCurrentGroup()
        }
    }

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
        val mediaList = selectedMediaItems

        if (mediaList.isNotEmpty()) {
            selectedMediaItems = emptyList()
            inputText = ""
            scope.launch {
                isUploading = true
                uploadProgress = 0.1f
                val uploadedMediaIds = mediaRepository.uploadMediaBatch(
                    momentId = momentId,
                    mediaItems = mediaList,
                    onProgress = { p -> uploadProgress = p }
                )
                isUploading = false

                var sentAny = false
                for (i in mediaList.indices) {
                    val media = mediaList[i]
                    val uploadedMediaId = uploadedMediaIds.getOrNull(i)
                    if (uploadedMediaId != null) {
                        sentAny = true
                        val msgType = if (media.isVideo) "VIDEO" else "IMAGE"
                        val caption = if (i == 0 && text.isNotEmpty()) text else if (media.isVideo) "📹 Video" else "📷 Photo"
                        socketService.sendMessage(
                            content = caption,
                            groupId = momentId,
                            type = msgType,
                            mediaId = uploadedMediaId
                        )
                    }
                }

                if (!sentAny) {
                    Toast.makeText(context, "Media upload failed. Please try again.", Toast.LENGTH_SHORT).show()
                }
            }
        } else if (text.isNotEmpty()) {
            inputText = ""
            socketService.sendMessage(content = text, groupId = momentId)
        }
    }

    if (viewerMediaUrl != null) {
        MediaViewerDialog(
            mediaUrl = viewerMediaUrl!!,
            thumbnailUrl = viewerThumbUrl,
            isVideo = viewerIsVideo,
            onDismiss = {
                viewerMediaUrl = null
                viewerThumbUrl = null
            }
        )
    }

    if (showGalleryPicker) {
        CustomGalleryPickerBottomSheet(
            onDismiss = { showGalleryPicker = false },
            onMediaSelected = { uris ->
                scope.launch {
                    val inspectedList = uris.mapNotNull { uri ->
                        mediaRepository.inspectMediaItem(uri)
                    }
                    if (inspectedList.isNotEmpty()) {
                        selectedMediaItems = selectedMediaItems + inspectedList
                    } else {
                        Toast.makeText(context, "Unable to load media file(s)", Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onOpenSystemPicker = {
                if (!isUploading) mediaPickerLauncher.launch("*/*")
            }
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        modifier = Modifier.clickable { handleHeaderClick() },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box {
                            val initial = title.firstOrNull()?.uppercase() ?: "?"
                            if (isGroup) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Default.Group,
                                        contentDescription = "Group",
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = initial,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                                if (isTargetOnline) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .background(HushroomPresence, CircleShape)
                                            .border(1.5.dp, MaterialTheme.colorScheme.surface, CircleShape)
                                            .align(Alignment.BottomEnd)
                                    )
                                }
                            }
                        }

                        Column {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (isTargetOnline) "Active now" else "Ephemeral room",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isTargetOnline) HushroomOnPresenceContainer else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(40.dp)
                            .background(MaterialTheme.colorScheme.surfaceContainerLow, CircleShape)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            val hasAudio = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            val target = if (!isGroup && targetFriendId != null) targetFriendId!! else momentId

                            if (hasAudio) {
                                app.audioCallManager.startCall(
                                    targetId = target,
                                    title = title,
                                    isGroup = isGroup,
                                    isVideoCall = false
                                )
                            } else {
                                pendingIsVideoCall = false
                                callPermissionLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
                            }
                        },
                        modifier = Modifier
                            .size(40.dp)
                            .background(MaterialTheme.colorScheme.surfaceContainerLow, CircleShape)
                    ) {
                        Icon(
                            Icons.Default.Call,
                            contentDescription = "Audio Call",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    IconButton(
                        onClick = {
                            val hasAudio = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            val hasCamera = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.CAMERA
                            ) == PackageManager.PERMISSION_GRANTED
                            val target = if (!isGroup && targetFriendId != null) targetFriendId!! else momentId

                            if (hasAudio && hasCamera) {
                                app.audioCallManager.startCall(
                                    targetId = target,
                                    title = title,
                                    isGroup = isGroup,
                                    isVideoCall = true
                                )
                            } else {
                                pendingIsVideoCall = true
                                callPermissionLauncher.launch(
                                    arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)
                                )
                            }
                        },
                        modifier = Modifier
                            .size(40.dp)
                            .background(MaterialTheme.colorScheme.surfaceContainerLow, CircleShape)
                    ) {
                        Icon(
                            Icons.Default.Videocam,
                            contentDescription = "Video Call",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        bottomBar = {
            Column(modifier = Modifier.navigationBarsPadding().imePadding()) {
                if (selectedMediaItems.isNotEmpty()) {
                    SelectedMediaPreviewBar(
                        mediaItems = selectedMediaItems,
                        isUploading = isUploading,
                        uploadProgress = uploadProgress,
                        onRemoveItem = { item ->
                            if (!isUploading) {
                                selectedMediaItems = selectedMediaItems.filter { it != item }
                            }
                        },
                        onClearAll = { if (!isUploading) selectedMediaItems = emptyList() }
                    )
                }

                ChatInputBar(
                    text = inputText,
                    onTextChange = { inputText = it },
                    onAttachClick = {
                        if (!isUploading) showGalleryPicker = true
                    },
                    onCameraClick = handleCameraClick,
                    onSend = { handleSend() },
                    isUploading = isUploading,
                    hasSelectedMedia = selectedMediaItems.isNotEmpty()
                )
            }
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            // Ephemeral Room Banner
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(16.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Ephemeral room — messages and shared photos quietly fade after they're seen.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (messages.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No messages yet. Send a message to start disappearing conversation!",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .weight(1f),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    itemsIndexed(
                        items = messages,
                        key = { index, message ->
                            val idKey = if (message.id.isNotBlank()) message.id else "temp_${message.mediaId}_$index"
                            "msg_${idKey}_$index"
                        }
                    ) { index, message ->
                        val showSenderName = isGroup && shouldShowSenderName(messages, index)
                        AnimatedVisibility(
                            visible = !message.isDeleted,
                            enter = fadeIn(),
                            exit = fadeOut() + shrinkVertically()
                        ) {
                            MessageBubble(
                                message = message,
                                showSenderName = showSenderName,
                                onMediaClick = { url, isVideo, thumbUrl ->
                                    viewerMediaUrl = url
                                    viewerIsVideo = isVideo
                                    viewerThumbUrl = thumbUrl
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

fun shouldShowSenderName(messages: List<ChatMessage>, index: Int): Boolean {
    if (index == 0) return true
    val current = messages[index]
    val previous = messages[index - 1]
    if (current.isOwn) return false
    return current.senderId != previous.senderId
}

@Composable
fun MessageBubble(
    message: ChatMessage,
    showSenderName: Boolean,
    onMediaClick: (url: String, isVideo: Boolean, thumbUrl: String?) -> Unit
) {
    val app = HushroomApp.instance
    val cachedFiles by app.mediaDownloadManager.cachedFiles.collectAsState()

    val isMediaMsg = !message.mediaId.isNullOrEmpty() || message.type == "IMAGE" || message.type == "VIDEO"
    val isVideo = message.type == "VIDEO"
    val alignment = if (message.isOwn) Alignment.End else Alignment.Start

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = alignment
    ) {
        if (showSenderName && !message.senderName.isNullOrBlank()) {
            Text(
                text = message.senderName,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 4.dp, bottom = 2.dp)
            )
        }

        Surface(
            shape = if (message.isOwn) RoundedCornerShape(18.dp, 18.dp, 4.dp, 18.dp) else RoundedCornerShape(18.dp, 18.dp, 18.dp, 4.dp),
            color = if (message.isOwn) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = if (message.isOwn) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.widthIn(max = 280.dp)
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                if (isMediaMsg) {
                    val mediaFile = message.mediaId?.let { cachedFiles[it] }
                    val displayUrl = mediaFile?.absolutePath ?: message.mediaUrl ?: message.thumbUrl

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .clickable {
                                displayUrl?.let { url ->
                                    onMediaClick(url, isVideo, message.thumbUrl)
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (!displayUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = displayUrl,
                                contentDescription = "Shared media",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                        }

                        if (isVideo) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .background(Color.Black.copy(alpha = 0.5f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PlayArrow,
                                    contentDescription = "Play Video",
                                    tint = Color.White,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                    }

                    if (message.content.isNotBlank() && message.content != "📷 Photo" && message.content != "📹 Video") {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = message.content,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                } else {
                    Text(
                        text = message.content,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    modifier = Modifier.align(Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val timeStr = remember(message.createdAt) {
                        message.createdAt ?: "Now"
                    }
                    Text(
                        text = timeStr,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (message.isOwn) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f) else MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (message.isOwn) {
                        when (message.status) {
                            MessageStatus.SENDING, MessageStatus.PENDING, MessageStatus.WAITING_FOR_NETWORK, MessageStatus.RETRY_SCHEDULED ->
                                CircularProgressIndicator(modifier = Modifier.size(10.dp), strokeWidth = 1.dp)
                            MessageStatus.SENT -> Icon(Icons.Default.Done, contentDescription = "Sent", modifier = Modifier.size(12.dp))
                            MessageStatus.DELIVERED -> Icon(Icons.Default.DoneAll, contentDescription = "Delivered", modifier = Modifier.size(12.dp))
                            MessageStatus.READ -> Icon(Icons.Default.DoneAll, contentDescription = "Read", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(12.dp))
                            MessageStatus.FAILED -> Icon(Icons.Default.Error, contentDescription = "Failed", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(12.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SelectedMediaPreviewBar(
    mediaItems: List<SelectedMediaItem>,
    isUploading: Boolean,
    uploadProgress: Float,
    onRemoveItem: (SelectedMediaItem) -> Unit,
    onClearAll: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Attached Media (${mediaItems.size})",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                if (!isUploading) {
                    IconButton(onClick = onClearAll, modifier = Modifier.size(24.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Clear all", modifier = Modifier.size(16.dp))
                    }
                }
            }

            if (isUploading) {
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { uploadProgress },
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(mediaItems) { item ->
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        AsyncImage(
                            model = item.uri,
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                        if (!isUploading) {
                            IconButton(
                                onClick = { onRemoveItem(item) },
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .size(20.dp)
                                    .background(Color.Black.copy(alpha = 0.6f), CircleShape)
                            ) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = "Remove",
                                    tint = Color.White,
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                        }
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
    onAttachClick: () -> Unit,
    onCameraClick: () -> Unit,
    onSend: () -> Unit,
    isUploading: Boolean,
    hasSelectedMedia: Boolean
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(
                onClick = onAttachClick,
                enabled = !isUploading,
                modifier = Modifier
                    .size(40.dp)
                    .background(MaterialTheme.colorScheme.surfaceContainerLow, CircleShape)
            ) {
                Icon(
                    imageVector = Icons.Default.AddPhotoAlternate,
                    contentDescription = "Attach media",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }

            Row(
                modifier = Modifier
                    .weight(1f)
                    .background(MaterialTheme.colorScheme.surfaceContainerLow, CircleShape)
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = text,
                    onValueChange = onTextChange,
                    modifier = Modifier.weight(1f),
                    placeholder = {
                        Text(
                            "Message...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        focusedBorderColor = Color.Transparent,
                        unfocusedBorderColor = Color.Transparent,
                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                    )
                )
            }

            IconButton(
                onClick = onCameraClick,
                enabled = !isUploading,
                modifier = Modifier
                    .size(40.dp)
                    .background(MaterialTheme.colorScheme.surfaceContainerLow, CircleShape)
            ) {
                Icon(
                    imageVector = Icons.Default.CameraAlt,
                    contentDescription = "Take photo",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }

            IconButton(
                onClick = onSend,
                enabled = !isUploading && (text.isNotBlank() || hasSelectedMedia),
                modifier = Modifier
                    .size(40.dp)
                    .background(
                        if (text.isNotBlank() || hasSelectedMedia) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerLow,
                        CircleShape
                    )
            ) {
                Icon(
                    imageVector = Icons.Default.ArrowUpward,
                    contentDescription = "Send",
                    tint = if (text.isNotBlank() || hasSelectedMedia) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
