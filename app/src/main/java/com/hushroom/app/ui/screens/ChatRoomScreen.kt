package com.hushroom.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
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
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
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
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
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
import com.hushroom.app.ui.theme.SurfaceBackground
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
                            type = msgType,
                            mediaId = uploadedMediaId
                        )
                    }
                }

                if (sentAny) {
                    selectedMediaItems = emptyList()
                    inputText = ""
                } else {
                    Toast.makeText(context, "Media upload failed. Please try again.", Toast.LENGTH_SHORT).show()
                }
            }
        } else if (text.isNotEmpty()) {
            socketService.sendMessage(content = text)
            inputText = ""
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
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(10.dp)
            ) {
                Text(
                    text = "🔒 Ephemeral Room: Messages & media automatically blur & fade before deletion.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }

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
                            "Send a message or media to start disappearing conversation",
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

@Composable
fun SelectedMediaPreviewBar(
    mediaItems: List<SelectedMediaItem>,
    isUploading: Boolean,
    uploadProgress: Float,
    onRemoveItem: (SelectedMediaItem) -> Unit,
    onClearAll: () -> Unit
) {
    if (mediaItems.isEmpty()) return

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${mediaItems.size} attached item(s)",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (!isUploading) {
                    IconButton(onClick = onClearAll, modifier = Modifier.size(24.dp)) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "Clear All",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                itemsIndexed(
                    items = mediaItems,
                    key = { index, item -> "preview_${item.uri}_$index" }
                ) { _, item ->
                    Box(
                        modifier = Modifier
                            .size(68.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color.Black.copy(alpha = 0.3f))
                    ) {
                        AsyncImage(
                            model = item.uri,
                            contentDescription = "Preview Item",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )

                        if (item.isVideo) {
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .align(Alignment.Center)
                                    .background(Color.Black.copy(alpha = 0.6f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.PlayArrow,
                                    contentDescription = "Video",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        if (!isUploading) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(2.dp)
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.7f))
                                    .clickable { onRemoveItem(item) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = "Remove Item",
                                    tint = Color.White,
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (isUploading) {
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { uploadProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                )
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
    showSenderName: Boolean = false,
    onMediaClick: (url: String, isVideo: Boolean, thumbUrl: String?) -> Unit = { _, _, _ -> }
) {
    val isOwn = message.isOwn
    val app = HushroomApp.instance

    val isMediaMessage = message.type == "IMAGE" || message.type == "VIDEO" || !message.mediaId.isNullOrEmpty()
    val isVideo = message.type == "VIDEO"
    val mediaId = message.mediaId ?: ""

    val cachedFiles by app.mediaDownloadManager.cachedFiles.collectAsState()
    val cachedThumbnails by app.mediaDownloadManager.cachedThumbnails.collectAsState()
    val downloadProgressMap by app.mediaDownloadManager.downloadProgress.collectAsState()

    val localFile = cachedFiles[mediaId]
    val localThumbFile = cachedThumbnails[mediaId] ?: app.mediaDownloadManager.getThumbnailFile(mediaId)
    val downloadProgress = downloadProgressMap[mediaId] ?: 0f
    val isDownloaded = localFile != null && localFile.exists()

    var mediaDownloadUrl by remember { mutableStateOf<String?>(null) }
    var isFetchingMedia by remember { mutableStateOf(false) }

    LaunchedEffect(message.mediaId) {
        if (!message.mediaId.isNullOrEmpty()) {
            app.mediaDownloadManager.enqueueDownload(
                mediaId = message.mediaId,
                groupId = message.groupId,
                priority = com.hushroom.app.data.manager.DownloadPriority.P0_ACTIVE_CHAT
            )
            isFetchingMedia = true
            val res = app.mediaRepository.getDownloadUrl(message.mediaId, isThumb = false)
            mediaDownloadUrl = res?.url ?: res?.thumbUrl
            isFetchingMedia = false
        }
    }

    val displayModel: Any? = when {
        isVideo && localThumbFile != null && localThumbFile.exists() -> localThumbFile
        localFile != null && localFile.exists() -> localFile
        !mediaDownloadUrl.isNullOrBlank() -> mediaDownloadUrl
        else -> null
    }

    val fullMediaUrl: String? = when {
        localFile != null && localFile.exists() -> localFile.absolutePath
        !mediaDownloadUrl.isNullOrBlank() -> mediaDownloadUrl
        else -> null
    }

    val thumbMediaUrl: String? = when {
        localThumbFile != null && localThumbFile.exists() -> localThumbFile.absolutePath
        !mediaDownloadUrl.isNullOrBlank() -> mediaDownloadUrl
        else -> null
    }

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
                if (isMediaMessage) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.Black.copy(alpha = 0.3f))
                            .clickable {
                                fullMediaUrl?.let { url ->
                                    onMediaClick(url, isVideo, thumbMediaUrl)
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (displayModel != null) {
                            AsyncImage(
                                model = displayModel,
                                contentDescription = "Media Attachment",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .then(
                                        if (message.isBlurred || (!isDownloaded && downloadProgress < 1.0f)) {
                                            Modifier.blur(16.dp)
                                        } else {
                                            Modifier
                                        }
                                    )
                            )

                            if (!isDownloaded && downloadProgress > 0f && downloadProgress < 1.0f) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .background(Color.Black.copy(alpha = 0.6f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(
                                        progress = { downloadProgress },
                                        color = Color.White,
                                        strokeWidth = 3.dp,
                                        modifier = Modifier.size(32.dp)
                                    )
                                }
                            } else if (isVideo) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .background(Color.Black.copy(alpha = 0.6f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Default.PlayArrow,
                                        contentDescription = "Play Video",
                                        tint = Color.White,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                            }
                        } else if (isFetchingMedia) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(32.dp),
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Text(
                                "Loading Media...",
                                fontSize = 12.sp,
                                color = Color.White.copy(alpha = 0.7f)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                }

                if (message.content.isNotEmpty() && (!isMediaMessage || (message.content != "📷 Photo" && message.content != "📹 Video"))) {
                    Text(
                        text = message.content,
                        color = if (isOwn) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        fontSize = 15.sp,
                        lineHeight = 21.sp
                    )
                }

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
                            isRead || isDelivered -> Icons.Default.DoneAll
                            isSent -> Icons.Default.Done
                            message.status == MessageStatus.FAILED -> Icons.Default.Error
                            else -> Icons.Default.Timer
                        }

                        val tint = when {
                            isRead -> Color(0xFF34B7F1)
                            isDelivered -> MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f)
                            isSent -> MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.65f)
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
    onAttachClick: () -> Unit,
    onCameraClick: () -> Unit,
    onSend: () -> Unit,
    isUploading: Boolean = false,
    hasSelectedMedia: Boolean = false,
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
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onAttachClick,
                enabled = !isUploading,
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    Icons.Default.AttachFile,
                    contentDescription = "Attach Media",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }

            Spacer(modifier = Modifier.width(6.dp))

            OutlinedTextField(
                value = text,
                onValueChange = onTextChange,
                modifier = Modifier.weight(1f),
                placeholder = {
                    Text(
                        if (hasSelectedMedia) "Add caption..." else "Type an ephemeral message...",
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

            Spacer(modifier = Modifier.width(6.dp))

            IconButton(
                onClick = onCameraClick,
                enabled = !isUploading,
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    Icons.Default.CameraAlt,
                    contentDescription = "Camera",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }

            Spacer(modifier = Modifier.width(6.dp))

            IconButton(
                onClick = onSend,
                enabled = !isUploading && (hasSelectedMedia || text.trim().isNotEmpty()),
                colors = IconButtonDefaults.iconButtonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant
                ),
                modifier = Modifier.size(46.dp)
            ) {
                if (isUploading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(
                        Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Send",
                        tint = if (hasSelectedMedia || text.trim().isNotEmpty()) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}
