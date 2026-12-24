package com.hushroom.app.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material.icons.filled.Report
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.hushroom.app.HushroomApp
import com.hushroom.app.data.model.CommonGroupDto
import com.hushroom.app.data.model.Contact
import com.hushroom.app.data.model.FriendPublicProfile
import com.hushroom.app.data.model.MutualFriendDto
import com.hushroom.app.data.model.RemoveFriendRequest
import com.hushroom.app.data.model.SetConnectionFlagRequest
import com.hushroom.app.data.model.parseUserSearchResponse
import com.hushroom.app.ui.dialogs.ProfileQrCodeDialog
import com.hushroom.app.ui.theme.HushroomPresence
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FriendProfileScreen(
    userId: String,
    onBack: () -> Unit,
    onNavigateToChat: (momentId: String, title: String, isGroup: Boolean) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val app = HushroomApp.instance
    val apiService = app.apiClient.apiService
    val contactRepo = app.contactRepository
    val socketService = app.socketService
    val onlineUserIds by socketService.onlineUserIds.collectAsState()

    var profile by remember { mutableStateOf<FriendPublicProfile?>(null) }
    var commonGroups by remember { mutableStateOf<List<CommonGroupDto>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }

    var isInCloseCircle by remember { mutableStateOf(false) }
    var isMuted by remember { mutableStateOf(false) }
    var isBlocked by remember { mutableStateOf(false) }

    var isTogglingCircle by remember { mutableStateOf(false) }
    var isTogglingMute by remember { mutableStateOf(false) }
    var isTogglingBlock by remember { mutableStateOf(false) }

    var showShareMenu by remember { mutableStateOf(false) }
    var showQrCodeDialog by remember { mutableStateOf(false) }
    var showBlockConfirmDialog by remember { mutableStateOf(false) }
    var showRemoveConfirmDialog by remember { mutableStateOf(false) }
    var showReportConfirmDialog by remember { mutableStateOf(false) }

    val friendIdentifier = (profile?.userId ?: userId).ifBlank { userId }
    val friendProfileUrl = "https://hushroom.app/@$friendIdentifier"

    val isUserOnline = remember(userId, onlineUserIds, profile) {
        onlineUserIds.contains(userId) || (profile?.isOnline == true)
    }

    val copyProfileUrl = {
        try {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val clip = ClipData.newPlainText("Profile URL", friendProfileUrl)
            clipboard.setPrimaryClip(clip)
            Toast.makeText(context, "Profile URL copied to clipboard", Toast.LENGTH_SHORT).show()
        } catch (_: Exception) {
            Toast.makeText(context, "Failed to copy URL", Toast.LENGTH_SHORT).show()
        }
    }

    val shareProfile = {
        try {
            val displayName = profile?.name ?: profile?.username ?: "Friend"
            val sendIntent = Intent().apply {
                action = Intent.ACTION_SEND
                putExtra(Intent.EXTRA_TEXT, "Connect with $displayName on Hushroom: $friendProfileUrl")
                type = "text/plain"
            }
            context.startActivity(Intent.createChooser(sendIntent, "Share Profile"))
        } catch (_: Exception) {
            Toast.makeText(context, "Cannot share profile", Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(userId) {
        isLoading = true
        var targetId = userId
        try {
            var res = apiService.getFriendProfile(targetId)
            if (!res.isSuccessful || res.body()?.data == null) {
                val searchRes = apiService.searchUsers(query = targetId)
                if (searchRes.isSuccessful && searchRes.body() != null) {
                    val parsed = parseUserSearchResponse(searchRes.body())
                    val match = (parsed.friends + parsed.nonFriends).firstOrNull {
                        it.username.equals(targetId, ignoreCase = true) ||
                        it.user_id.equals(targetId, ignoreCase = true)
                    } ?: (parsed.friends + parsed.nonFriends).firstOrNull()

                    if (match != null && match.user_id.isNotBlank()) {
                        targetId = match.user_id
                        res = apiService.getFriendProfile(targetId)
                    }
                }
            }

            if (res.isSuccessful && res.body()?.data != null) {
                val p = res.body()!!.data!!
                profile = p
                isInCloseCircle = p.isInCloseCircle
                isMuted = p.isMuted
                isBlocked = p.isBlocked
            }
        } catch (_: Exception) {
        }

        try {
            val grpRes = apiService.getCommonGroups(targetId)
            if (grpRes.isSuccessful && grpRes.body()?.data != null) {
                commonGroups = grpRes.body()!!.data!!
            }
        } catch (_: Exception) {
        } finally {
            isLoading = false
        }
    }

    var pendingIsVideoCall by remember { mutableStateOf(false) }

    val callPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val audioGranted = permissions[Manifest.permission.RECORD_AUDIO] == true
        val cameraGranted = permissions[Manifest.permission.CAMERA] == true
        val titleName = profile?.name ?: profile?.username ?: "Friend"

        if (pendingIsVideoCall) {
            if (audioGranted && cameraGranted) {
                app.audioCallManager.startCall(
                    targetId = userId,
                    title = titleName,
                    isGroup = false,
                    isVideoCall = true
                )
            } else {
                Toast.makeText(context, "Microphone and Camera permissions required for video call", Toast.LENGTH_SHORT).show()
            }
        } else {
            if (audioGranted) {
                app.audioCallManager.startCall(
                    targetId = userId,
                    title = titleName,
                    isGroup = false,
                    isVideoCall = false
                )
            } else {
                Toast.makeText(context, "Microphone permission required for call", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val handleToggleCircle = {
        if (!isTogglingCircle) {
            isTogglingCircle = true
            val next = !isInCloseCircle
            scope.launch {
                try {
                    val res = apiService.setCloseCircle(userId, SetConnectionFlagRequest(next))
                    if (res.isSuccessful) {
                        isInCloseCircle = next
                        Toast.makeText(context, if (next) "Added to Close Friends" else "Removed from Close Friends", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, "Could not update close circle", Toast.LENGTH_SHORT).show()
                    }
                } catch (_: Exception) {
                    Toast.makeText(context, "Error updating close friends", Toast.LENGTH_SHORT).show()
                } finally {
                    isTogglingCircle = false
                }
            }
        }
    }

    val handleToggleMute = {
        if (!isTogglingMute) {
            isTogglingMute = true
            val next = !isMuted
            scope.launch {
                try {
                    val res = apiService.setFriendMuted(userId, SetConnectionFlagRequest(next))
                    if (res.isSuccessful) {
                        isMuted = next
                        Toast.makeText(context, if (next) "Notifications muted" else "Notifications unmuted", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, "Could not update mute status", Toast.LENGTH_SHORT).show()
                    }
                } catch (_: Exception) {
                    Toast.makeText(context, "Error updating mute status", Toast.LENGTH_SHORT).show()
                } finally {
                    isTogglingMute = false
                }
            }
        }
    }

    val handleToggleBlock = {
        if (!isTogglingBlock) {
            isTogglingBlock = true
            val next = !isBlocked
            scope.launch {
                try {
                    val res = apiService.setFriendBlocked(userId, SetConnectionFlagRequest(next))
                    if (res.isSuccessful) {
                        isBlocked = next
                        Toast.makeText(context, if (next) "User blocked" else "User unblocked", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, "Could not update block status", Toast.LENGTH_SHORT).show()
                    }
                } catch (_: Exception) {
                    Toast.makeText(context, "Error updating block status", Toast.LENGTH_SHORT).show()
                } finally {
                    isTogglingBlock = false
                }
            }
        }
    }

    val handleRemoveFriend = {
        scope.launch {
            try {
                val res = apiService.removeFriend(RemoveFriendRequest(userId))
                if (res.isSuccessful) {
                    Toast.makeText(context, "Friend removed", Toast.LENGTH_SHORT).show()
                    onBack()
                } else {
                    Toast.makeText(context, "Failed to remove friend", Toast.LENGTH_SHORT).show()
                }
            } catch (_: Exception) {
                Toast.makeText(context, "Error removing friend", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val handleOpenDirectChat = {
        scope.launch {
            val contactName = profile?.name ?: profile?.username ?: "Friend"
            val dummyContact = Contact(
                id = userId,
                name = contactName,
                phone = "",
                userId = userId,
                username = profile?.username,
                isRegistered = true
            )
            val momentId = contactRepo.resolveDirectMoment(dummyContact)
            onNavigateToChat(momentId, contactName, false)
        }
    }

    if (showQrCodeDialog) {
        ProfileQrCodeDialog(
            name = profile?.name ?: "Friend",
            username = profile?.username ?: "username",
            profileUrl = friendProfileUrl,
            avatarUrl = profile?.profilePicUrl,
            onDismissRequest = { showQrCodeDialog = false }
        )
    }

    if (showBlockConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showBlockConfirmDialog = false },
            title = { Text(if (isBlocked) "Unblock User?" else "Block User?", fontWeight = FontWeight.Bold) },
            text = { Text(if (isBlocked) "Unblocking will allow them to message you again." else "They will not be able to call or message you on Hushroom.") },
            confirmButton = {
                TextButton(onClick = {
                    showBlockConfirmDialog = false
                    handleToggleBlock()
                }) {
                    Text(if (isBlocked) "Unblock" else "Block", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showBlockConfirmDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showRemoveConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showRemoveConfirmDialog = false },
            title = { Text("Remove Friend?", fontWeight = FontWeight.Bold) },
            text = { Text("Are you sure you want to remove ${profile?.name ?: "this friend"} from your friends list?") },
            confirmButton = {
                TextButton(onClick = {
                    showRemoveConfirmDialog = false
                    handleRemoveFriend()
                }) {
                    Text("Remove", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRemoveConfirmDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showReportConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showReportConfirmDialog = false },
            title = { Text("Report User", fontWeight = FontWeight.Bold) },
            text = { Text("We will review this account for violations of community guidelines.") },
            confirmButton = {
                TextButton(onClick = {
                    showReportConfirmDialog = false
                    Toast.makeText(context, "Report submitted. Thank you.", Toast.LENGTH_SHORT).show()
                }) {
                    Text("Report", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showReportConfirmDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            TopAppBar(
                title = { },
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
                    Box {
                        IconButton(
                            onClick = { showShareMenu = true },
                            modifier = Modifier
                                .size(40.dp)
                                .background(MaterialTheme.colorScheme.surfaceContainerLow, CircleShape)
                        ) {
                            Icon(
                                Icons.Default.MoreHoriz,
                                contentDescription = "More",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        DropdownMenu(
                            expanded = showShareMenu,
                            onDismissRequest = { showShareMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Share Profile") },
                                onClick = {
                                    showShareMenu = false
                                    shareProfile()
                                },
                                leadingIcon = { Icon(Icons.Default.Share, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                            )
                            DropdownMenuItem(
                                text = { Text("Copy Profile Link") },
                                onClick = {
                                    showShareMenu = false
                                    copyProfileUrl()
                                },
                                leadingIcon = { Icon(Icons.Default.Link, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                            )
                            DropdownMenuItem(
                                text = { Text("QR Code") },
                                onClick = {
                                    showShareMenu = false
                                    showQrCodeDialog = true
                                },
                                leadingIcon = { Icon(Icons.Default.GroupAdd, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        }
    ) { paddingValues ->
        if (isLoading) {
            Box(modifier = Modifier.fillMaxSize().padding(paddingValues), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Identity & Quick Action Card
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(20.dp)
                    ) {
                        // Avatar & Presence
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Box(
                                    modifier = Modifier
                                        .size(112.dp)
                                        .clip(CircleShape)
                                        .background(
                                            Brush.sweepGradient(
                                                listOf(
                                                    MaterialTheme.colorScheme.primary,
                                                    MaterialTheme.colorScheme.tertiaryContainer,
                                                    MaterialTheme.colorScheme.secondaryContainer,
                                                    MaterialTheme.colorScheme.primary
                                                )
                                            )
                                        )
                                        .padding(4.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    val initial = (profile?.name ?: profile?.username ?: "F").firstOrNull()?.uppercase() ?: "F"
                                    if (!profile?.profilePicUrl.isNullOrBlank()) {
                                        SubcomposeAsyncImage(
                                            model = ImageRequest.Builder(context)
                                                .data(profile!!.profilePicUrl)
                                                .crossfade(true)
                                                .build(),
                                            contentDescription = profile?.name,
                                            modifier = Modifier.fillMaxSize().clip(CircleShape),
                                            contentScale = ContentScale.Crop
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant, CircleShape),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = initial,
                                                style = MaterialTheme.typography.headlineMedium,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                        }
                                    }
                                }

                                if (isUserOnline) {
                                    Box(
                                        modifier = Modifier
                                            .size(16.dp)
                                            .background(HushroomPresence, CircleShape)
                                            .border(2.dp, MaterialTheme.colorScheme.surfaceContainerLow, CircleShape)
                                            .align(Alignment.BottomEnd)
                                    )
                                }
                            }

                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = profile?.name ?: "Friend",
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "@${profile?.username ?: "username"}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.tertiary
                                )
                            }
                        }

                        // 4 Quick Action Buttons
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            QuickActionButton(
                                icon = Icons.Default.ChatBubble,
                                label = "Message",
                                onClick = { handleOpenDirectChat() }
                            )

                            QuickActionButton(
                                icon = Icons.Default.Videocam,
                                label = "Video",
                                onClick = {
                                    val hasAudio = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                                    val hasCamera = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                                    if (hasAudio && hasCamera) {
                                        app.audioCallManager.startCall(targetId = userId, title = profile?.name ?: "Friend", isGroup = false, isVideoCall = true)
                                    } else {
                                        pendingIsVideoCall = true
                                        callPermissionLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA))
                                    }
                                }
                            )

                            QuickActionButton(
                                icon = Icons.Default.Call,
                                label = "Call",
                                onClick = {
                                    val hasAudio = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                                    if (hasAudio) {
                                        app.audioCallManager.startCall(targetId = userId, title = profile?.name ?: "Friend", isGroup = false, isVideoCall = false)
                                    } else {
                                        pendingIsVideoCall = false
                                        callPermissionLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
                                    }
                                }
                            )

                            QuickActionButton(
                                icon = Icons.Default.Star,
                                label = "Close Friend",
                                isActive = isInCloseCircle,
                                onClick = { handleToggleCircle() }
                            )
                        }
                    }
                }

                // Friendship Details Card
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(10.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Handshake, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(18.dp))
                            }
                            Text(text = "Friends on Hushroom", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                        }

                        if ((profile?.mutualFriendsCount ?: 0) > 0) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(10.dp)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Default.Group, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(18.dp))
                                    }
                                    Text(text = "${profile?.mutualFriendsCount} mutual friends", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                                }
                                Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }

                // Common Groups Section
                if (commonGroups.isNotEmpty()) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Common Groups", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                            Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = CircleShape) {
                                Text("${commonGroups.size}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
                            }
                        }

                        commonGroups.forEach { grp ->
                            Surface(
                                onClick = { onNavigateToChat(grp.id, grp.title ?: "Group", true) },
                                modifier = Modifier.fillMaxWidth(),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        Box(
                                            modifier = Modifier.size(40.dp).background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f), CircleShape),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Default.Forum, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(20.dp))
                                        }
                                        Column {
                                            Text(grp.title ?: "Group", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                                            Text("${grp.memberCount} members", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                    Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                                }
                            }
                        }
                    }
                }

                // Safety Controls Card
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        ProfileOptionRow(
                            icon = Icons.Default.NotificationsOff,
                            iconBg = MaterialTheme.colorScheme.surfaceVariant,
                            iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
                            title = if (isMuted) "Unmute Notifications" else "Mute Notifications",
                            onClick = { handleToggleMute() }
                        )

                        ProfileOptionRow(
                            icon = Icons.Default.Block,
                            iconBg = MaterialTheme.colorScheme.errorContainer,
                            iconTint = MaterialTheme.colorScheme.onErrorContainer,
                            title = if (isBlocked) "Unblock User" else "Block User",
                            onClick = { showBlockConfirmDialog = true }
                        )

                        ProfileOptionRow(
                            icon = Icons.Default.Report,
                            iconBg = MaterialTheme.colorScheme.errorContainer,
                            iconTint = MaterialTheme.colorScheme.onErrorContainer,
                            title = "Report User",
                            onClick = { showReportConfirmDialog = true }
                        )

                        ProfileOptionRow(
                            icon = Icons.Default.PersonRemove,
                            iconBg = MaterialTheme.colorScheme.errorContainer,
                            iconTint = MaterialTheme.colorScheme.onErrorContainer,
                            title = "Remove Friend",
                            onClick = { showRemoveConfirmDialog = true }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
fun QuickActionButton(
    icon: ImageVector,
    label: String,
    isActive: Boolean = false,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.clickable { onClick() }
    ) {
        Surface(
            shape = CircleShape,
            color = if (isActive) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLowest,
            contentColor = if (isActive) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.primary,
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
            modifier = Modifier.size(48.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(imageVector = icon, contentDescription = label, modifier = Modifier.size(20.dp))
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

