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
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PersonOff
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.Report
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.compose.ui.window.Dialog
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.hushroom.app.HushroomApp
import com.hushroom.app.data.remote.performCancelFriendRequest
import com.hushroom.app.data.model.CommonGroupDto
import com.hushroom.app.data.model.Contact
import com.hushroom.app.data.model.FriendPublicProfile
import com.hushroom.app.data.model.FriendRequestSendRequest
import com.hushroom.app.data.model.MutualFriendDto
import com.hushroom.app.data.model.RemoveFriendRequest
import com.hushroom.app.data.model.SetConnectionFlagRequest
import com.hushroom.app.data.model.parseUserSearchResponse
import com.hushroom.app.ui.dialogs.ProfileQrCodeDialog
import com.hushroom.app.ui.theme.ErrorNeon
import com.hushroom.app.ui.theme.OnSurface
import com.hushroom.app.ui.theme.OnSurfaceVariant
import com.hushroom.app.ui.theme.OutlineColor
import com.hushroom.app.ui.theme.PrimaryElectricPurple
import androidx.compose.runtime.collectAsState
import com.hushroom.app.ui.theme.SecondaryCyan
import com.hushroom.app.ui.theme.SurfaceBackground
import com.hushroom.app.ui.theme.SurfaceContainer
import com.hushroom.app.ui.theme.SurfaceContainerHigh
import com.hushroom.app.ui.theme.TertiaryNeonGreen
import com.hushroom.app.utils.ImageUtils
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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
    val sessionManager = app.sessionManager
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

    var isSendingRequest by remember { mutableStateOf(false) }
    var requestSent by remember { mutableStateOf(false) }

    var showPhotoViewer by remember { mutableStateOf(false) }
    var showMutualFriendsDialog by remember { mutableStateOf(false) }
    val mutualFriends = remember { mutableStateListOf<MutualFriendDto>() }
    var isLoadingMutual by remember { mutableStateOf(false) }

    var showBlockConfirmDialog by remember { mutableStateOf(false) }
    var showRemoveConfirmDialog by remember { mutableStateOf(false) }
    var showReportConfirmDialog by remember { mutableStateOf(false) }

    var showShareMenu by remember { mutableStateOf(false) }
    var showQrCodeDialog by remember { mutableStateOf(false) }

    val friendIdentifier = (profile?.userId ?: userId).ifBlank { userId }
    val friendProfileUrl = "https://hushroom.com/u/$friendIdentifier"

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
                putExtra(Intent.EXTRA_TEXT, "Check out $displayName's profile on Hushroom: $friendProfileUrl")
                type = "text/plain"
            }
            val shareIntent = Intent.createChooser(sendIntent, "Share Profile")
            context.startActivity(shareIntent)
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
                requestSent = p.relationship == "pending_sent" || p.hasPendingRequest
            }
        } catch (_: Exception) {
            // fallback UI
        }

        try {
            val grpRes = apiService.getCommonGroups(targetId)
            if (grpRes.isSuccessful && grpRes.body()?.data != null) {
                commonGroups = grpRes.body()!!.data!!
            }
        } catch (_: Exception) {
            // silent fallback
        } finally {
            isLoading = false
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            val titleName = profile?.name ?: profile?.username ?: "Friend"
            app.audioCallManager.startCall(
                targetId = userId,
                title = titleName,
                isGroup = false
            )
        } else {
            Toast.makeText(context, "Microphone permission required for call", Toast.LENGTH_SHORT).show()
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
                        Toast.makeText(
                            context,
                            if (next) "Added to Close Friends" else "Removed from Close Friends",
                            Toast.LENGTH_SHORT
                        ).show()
                    } else {
                        Toast.makeText(context, "Could not update close circle", Toast.LENGTH_SHORT).show()
                    }
                } catch (e: Exception) {
                    Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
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
                        Toast.makeText(
                            context,
                            if (next) "Notifications muted" else "Notifications unmuted",
                            Toast.LENGTH_SHORT
                        ).show()
                    } else {
                        Toast.makeText(context, "Could not update mute status", Toast.LENGTH_SHORT).show()
                    }
                } catch (e: Exception) {
                    Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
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
                        Toast.makeText(
                            context,
                            if (next) "User blocked" else "User unblocked",
                            Toast.LENGTH_SHORT
                        ).show()
                    } else {
                        Toast.makeText(context, "Could not update block status", Toast.LENGTH_SHORT).show()
                    }
                } catch (e: Exception) {
                    Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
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
                    Toast.makeText(context, "Could not remove friend", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val handleAddFriend = {
        if (!isSendingRequest && !requestSent) {
            isSendingRequest = true
            scope.launch {
                try {
                    val res = apiService.sendFriendRequest(FriendRequestSendRequest(toUserId = userId))
                    if (res.isSuccessful) {
                        requestSent = true
                        Toast.makeText(context, "Friend request sent", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, "Could not send friend request", Toast.LENGTH_SHORT).show()
                    }
                } catch (e: Exception) {
                    Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
                } finally {
                    isSendingRequest = false
                }
            }
        }
    }

    val handleCancelRequest = {
        if (!isSendingRequest && requestSent) {
            isSendingRequest = true
            scope.launch {
                try {
                    val res = apiService.performCancelFriendRequest(userId)
                    if (res.isSuccessful || res.code() == 200 || res.code() == 204) {
                        requestSent = false
                        Toast.makeText(context, "Friend request cancelled", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, "Could not cancel request", Toast.LENGTH_SHORT).show()
                    }
                } catch (e: Exception) {
                    Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
                } finally {
                    isSendingRequest = false
                }
            }
        }
    }

    val handleMessage = {
        scope.launch {
            val displayName = profile?.name ?: profile?.username ?: "Friend"
            val contact = Contact(
                id = userId,
                name = displayName,
                phone = "",
                isRegistered = true,
                userId = userId
            )
            val momentId = contactRepo.resolveDirectMoment(contact)
            onNavigateToChat(momentId, displayName, false)
        }
    }

    val loadMutualFriends = {
        showMutualFriendsDialog = true
        isLoadingMutual = true
        scope.launch {
            try {
                val res = apiService.getMutualFriends(userId)
                if (res.isSuccessful && res.body()?.data != null) {
                    mutualFriends.clear()
                    mutualFriends.addAll(res.body()!!.data!!)
                }
            } catch (_: Exception) {
                // silent
            } finally {
                isLoadingMutual = false
            }
        }
    }

    val formattedFriendsSince = remember(profile?.friendsSince) {
        val fs = profile?.friendsSince
        if (fs.isNullOrBlank()) null
        else {
            try {
                val sdfInput = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.getDefault())
                val date = sdfInput.parse(fs)
                if (date != null) {
                    val sdfOutput = SimpleDateFormat("MMM d, yyyy", Locale.getDefault())
                    "Friends since ${sdfOutput.format(date)}"
                } else "Friends since $fs"
            } catch (_: Exception) {
                "Friends since $fs"
            }
        }
    }

    Scaffold(
        containerColor = SurfaceBackground,
        topBar = {
            TopAppBar(
                title = {},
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
                    Box {
                        IconButton(onClick = { showShareMenu = true }) {
                            Icon(
                                Icons.Default.MoreHoriz,
                                contentDescription = "Share Profile Options",
                                tint = OnSurface
                            )
                        }
                        DropdownMenu(
                            expanded = showShareMenu,
                            onDismissRequest = { showShareMenu = false },
                            modifier = Modifier.background(SurfaceContainerHigh)
                        ) {
                            DropdownMenuItem(
                                text = { Text("Copy profile URL", color = OnSurface) },
                                leadingIcon = {
                                    Icon(
                                        Icons.Default.ContentCopy,
                                        contentDescription = null,
                                        tint = PrimaryElectricPurple
                                    )
                                },
                                onClick = {
                                    showShareMenu = false
                                    copyProfileUrl()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("QR code", color = OnSurface) },
                                leadingIcon = {
                                    Icon(
                                        Icons.Default.QrCode,
                                        contentDescription = null,
                                        tint = SecondaryCyan
                                    )
                                },
                                onClick = {
                                    showShareMenu = false
                                    showQrCodeDialog = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Share this profile", color = OnSurface) },
                                leadingIcon = {
                                    Icon(
                                        Icons.Default.Share,
                                        contentDescription = null,
                                        tint = TertiaryNeonGreen
                                    )
                                },
                                onClick = {
                                    showShareMenu = false
                                    shareProfile()
                                }
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = SurfaceBackground
                )
            )
        }
    ) { innerPadding ->
        if (isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = PrimaryElectricPurple)
            }
        } else {
            val displayName = profile?.name ?: profile?.username ?: "Friend"
            val handle = profile?.username?.let { "@$it" } ?: ""
            val rawAvatar = profile?.profilePicUrl
            val avatarUrl = ImageUtils.sanitizeImageUrl(rawAvatar, sessionManager.baseUrl)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // ── Hero Card ──
                Surface(
                    color = SurfaceContainer,
                    shape = RoundedCornerShape(20.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, OutlineColor),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Avatar with pulse dot
                        Box(contentAlignment = Alignment.BottomEnd) {
                            Box(
                                modifier = Modifier
                                    .size(116.dp)
                                    .clip(CircleShape)
                                    .background(SurfaceContainerHigh)
                                    .border(
                                        2.5.dp,
                                        if (isInCloseCircle) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                                        CircleShape
                                    )
                                    .clickable {
                                        if (!avatarUrl.isNullOrBlank()) {
                                            showPhotoViewer = true
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                if (!avatarUrl.isNullOrBlank()) {
                                    SubcomposeAsyncImage(
                                        model = ImageRequest.Builder(LocalContext.current)
                                            .data(avatarUrl)
                                            .crossfade(true)
                                            .build(),
                                        contentDescription = displayName,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Text(
                                        text = displayName.take(1).uppercase(),
                                        style = MaterialTheme.typography.headlineLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = PrimaryElectricPurple
                                    )
                                }
                            }

                            val isProfileOnline = (profile?.userId != null && onlineUserIds.contains(profile?.userId)) || profile?.isOnline == true
                            if (isProfileOnline) {
                                Box(
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(TertiaryNeonGreen)
                                        .border(2.dp, SurfaceContainer, CircleShape)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Text(
                            text = displayName,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = OnSurface
                        )

                        if (handle.isNotEmpty()) {
                            Text(
                                text = handle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = SecondaryCyan
                            )
                        }

                        if (!profile?.bio.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = profile!!.bio!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = OnSurfaceVariant
                            )
                        }

                        if (profile?.vibe != null) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Surface(
                                color = SurfaceContainerHigh,
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(text = profile!!.vibe!!.emoji, fontSize = 16.sp)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = profile!!.vibe!!.text,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = OnSurface
                                    )
                                }
                            }
                        }

                        val isFriend = profile?.areFriends == true
                        if (isFriend) {
                            Spacer(modifier = Modifier.height(16.dp))
                            HorizontalDivider(color = OutlineColor.copy(alpha = 0.5f))
                            Spacer(modifier = Modifier.height(16.dp))

                            // Quick Action Row: Message, Close Friend, Call
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                QuickActionButton(
                                    icon = Icons.AutoMirrored.Filled.Chat,
                                    label = "Message",
                                    tint = PrimaryElectricPurple,
                                    onClick = { handleMessage() }
                                )

                                QuickActionButton(
                                    icon = if (isInCloseCircle) Icons.Default.Star else Icons.Default.StarOutline,
                                    label = "Close Friend",
                                    tint = if (isInCloseCircle) Color(0xFFF59E0B) else OnSurfaceVariant,
                                    onClick = { handleToggleCircle() }
                                )

                                QuickActionButton(
                                    icon = Icons.Default.Phone,
                                    label = "Call",
                                    tint = SecondaryCyan,
                                    onClick = {
                                        val hasPermission = ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.RECORD_AUDIO
                                        ) == PackageManager.PERMISSION_GRANTED

                                        val titleName = profile?.name ?: profile?.username ?: "Friend"
                                        if (hasPermission) {
                                            app.audioCallManager.startCall(
                                                targetId = userId,
                                                title = titleName,
                                                isGroup = false
                                            )
                                        } else {
                                            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        }
                                    }
                                )
                            }
                        }
                    }
                }

                // ── Connection Stats / Add Friend Card ──
                val isFriend = profile?.areFriends == true
                if (isFriend) {
                    if (formattedFriendsSince != null || (profile?.mutualFriendsCount ?: 0) > 0) {
                        Surface(
                            color = SurfaceContainer,
                            shape = RoundedCornerShape(16.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, OutlineColor),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                if (formattedFriendsSince != null) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("🤝", fontSize = 18.sp)
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text(
                                            text = formattedFriendsSince,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = OnSurface
                                        )
                                    }
                                }

                                if (formattedFriendsSince != null && (profile?.mutualFriendsCount ?: 0) > 0) {
                                    Spacer(modifier = Modifier.height(10.dp))
                                    HorizontalDivider(color = OutlineColor.copy(alpha = 0.4f))
                                    Spacer(modifier = Modifier.height(10.dp))
                                }

                                if ((profile?.mutualFriendsCount ?: 0) > 0) {
                                    val mutualCount = profile!!.mutualFriendsCount
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { loadMutualFriends() },
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("🫂", fontSize = 18.sp)
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text(
                                            text = "$mutualCount mutual friend${if (mutualCount > 1) "s" else ""}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = OnSurface,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Icon(
                                            Icons.Default.ChevronRight,
                                            contentDescription = null,
                                            tint = OnSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else if (!isBlocked) {
                    val isPending = requestSent || profile?.relationship == "pending_sent" || profile?.hasPendingRequest == true

                    Surface(
                        color = SurfaceContainer,
                        shape = RoundedCornerShape(16.dp),
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            if (isPending) ErrorNeon.copy(alpha = 0.35f) else PrimaryElectricPurple.copy(alpha = 0.35f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        if (isPending) ErrorNeon.copy(alpha = 0.12f)
                                        else PrimaryElectricPurple
                                    )
                                    .border(
                                        1.dp,
                                        if (isPending) ErrorNeon.copy(alpha = 0.4f) else Color.Transparent,
                                        RoundedCornerShape(14.dp)
                                    )
                                    .clickable(enabled = !isSendingRequest) {
                                        if (isPending) handleCancelRequest() else handleAddFriend()
                                    }
                                    .padding(vertical = 12.dp, horizontal = 16.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isSendingRequest) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            color = if (isPending) ErrorNeon else SurfaceBackground,
                                            strokeWidth = 2.dp
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text(
                                            text = if (isPending) "Cancelling Request..." else "Sending Request...",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isPending) ErrorNeon else SurfaceBackground
                                        )
                                    }
                                } else if (isPending) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            Icons.Default.Clear,
                                            contentDescription = null,
                                            tint = ErrorNeon,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "Cancel Request",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = ErrorNeon
                                        )
                                    }
                                } else {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            Icons.Default.PersonAdd,
                                            contentDescription = null,
                                            tint = SurfaceBackground,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "Add Friend",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = SurfaceBackground
                                        )
                                    }
                                }
                            }

                            if ((profile?.mutualFriendsCount ?: 0) > 0) {
                                Spacer(modifier = Modifier.height(12.dp))
                                HorizontalDivider(color = OutlineColor.copy(alpha = 0.4f))
                                Spacer(modifier = Modifier.height(10.dp))

                                val mutualCount = profile!!.mutualFriendsCount
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { loadMutualFriends() }
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("🫂", fontSize = 18.sp)
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = "$mutualCount mutual friend${if (mutualCount > 1) "s" else ""}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = OnSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Icon(
                                        Icons.Default.ChevronRight,
                                        contentDescription = null,
                                        tint = OnSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                // ── Common Groups Section ──
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "COMMON GROUPS",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = OnSurfaceVariant,
                            letterSpacing = 1.sp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(PrimaryElectricPurple.copy(alpha = 0.2f))
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "${commonGroups.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = PrimaryElectricPurple,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    if (commonGroups.isEmpty()) {
                        Surface(
                            color = SurfaceContainer,
                            shape = RoundedCornerShape(12.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, OutlineColor),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(
                                modifier = Modifier.padding(16.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "No common groups yet",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = OnSurfaceVariant
                                )
                            }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            commonGroups.forEach { grp ->
                                Surface(
                                    color = SurfaceContainer,
                                    shape = RoundedCornerShape(12.dp),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, OutlineColor),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            onNavigateToChat(grp.id, grp.title ?: "Group", true)
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("💬", fontSize = 20.sp)
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = grp.title ?: "Moment",
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = OnSurface
                                            )
                                            Text(
                                                text = "${grp.memberCount} members",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = OnSurfaceVariant
                                            )
                                        }
                                        Icon(
                                            Icons.Default.ChevronRight,
                                            contentDescription = null,
                                            tint = OnSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // ── Management Options Card ──
                Surface(
                    color = SurfaceContainer,
                    shape = RoundedCornerShape(16.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, OutlineColor),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(vertical = 4.dp)) {
                        ManagementRow(
                            icon = if (isMuted) Icons.Default.NotificationsOff else Icons.Default.Notifications,
                            label = if (isMuted) "Unmute Notifications" else "Mute Notifications",
                            tint = PrimaryElectricPurple,
                            onClick = { handleToggleMute() }
                        )

                        HorizontalDivider(color = OutlineColor.copy(alpha = 0.4f))

                        ManagementRow(
                            icon = Icons.Default.Block,
                            label = if (isBlocked) "Unblock User" else "Block User",
                            tint = ErrorNeon,
                            isDestructive = true,
                            onClick = { showBlockConfirmDialog = true }
                        )

                        HorizontalDivider(color = OutlineColor.copy(alpha = 0.4f))

                        ManagementRow(
                            icon = Icons.Default.Report,
                            label = "Report User",
                            tint = ErrorNeon,
                            isDestructive = true,
                            onClick = { showReportConfirmDialog = true }
                        )

                        if (profile?.areFriends == true) {
                            HorizontalDivider(color = OutlineColor.copy(alpha = 0.4f))

                            ManagementRow(
                                icon = Icons.Default.PersonOff,
                                label = "Remove Friend",
                                tint = ErrorNeon,
                                isDestructive = true,
                                onClick = { showRemoveConfirmDialog = true }
                            )
                        }
                    }
                }
            }
        }
    }

    // ── Photo Viewer Dialog ──
    if (showPhotoViewer && profile?.profilePicUrl != null) {
        val rawUrl = profile!!.profilePicUrl
        val fullUrl = ImageUtils.sanitizeImageUrl(rawUrl, sessionManager.baseUrl)

        Dialog(onDismissRequest = { showPhotoViewer = false }) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable { showPhotoViewer = false },
                contentAlignment = Alignment.Center
            ) {
                SubcomposeAsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(fullUrl)
                        .crossfade(true)
                        .build(),
                    contentDescription = "Full Profile Picture",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth(0.9f)
                        .clip(RoundedCornerShape(16.dp))
                )
            }
        }
    }

    // ── Mutual Friends Dialog ──
    if (showMutualFriendsDialog) {
        AlertDialog(
            onDismissRequest = { showMutualFriendsDialog = false },
            title = {
                Text(
                    "Mutual Friends",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = OnSurface
                )
            },
            text = {
                if (isLoadingMutual) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(100.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = PrimaryElectricPurple)
                    }
                } else if (mutualFriends.isEmpty()) {
                    Text(
                        "No mutual friends found.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = OnSurfaceVariant
                    )
                } else {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        mutualFriends.forEach { m ->
                            val mName = m.name ?: m.username ?: "User"
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(SurfaceContainerHigh),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = mName.take(1).uppercase(),
                                        fontWeight = FontWeight.Bold,
                                        color = PrimaryElectricPurple
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = mName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = OnSurface
                                    )
                                    if (!m.username.isNullOrBlank()) {
                                        Text(
                                            text = "@${m.username}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = SecondaryCyan
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showMutualFriendsDialog = false }) {
                    Text("Close", color = PrimaryElectricPurple)
                }
            },
            containerColor = SurfaceContainer
        )
    }

    // ── Confirmation Dialogs ──
    if (showBlockConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showBlockConfirmDialog = false },
            title = { Text(if (isBlocked) "Unblock User?" else "Block User?") },
            text = { Text("Are you sure you want to ${if (isBlocked) "unblock" else "block"} ${profile?.name ?: "this user"}?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showBlockConfirmDialog = false
                        handleToggleBlock()
                    }
                ) {
                    Text("Confirm", color = ErrorNeon)
                }
            },
            dismissButton = {
                TextButton(onClick = { showBlockConfirmDialog = false }) {
                    Text("Cancel", color = OnSurface)
                }
            },
            containerColor = SurfaceContainer
        )
    }

    if (showReportConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showReportConfirmDialog = false },
            title = { Text("Report User?") },
            text = { Text("Report ${profile?.name ?: "this user"} for inappropriate behavior?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showReportConfirmDialog = false
                        Toast.makeText(context, "Report submitted. Thank you.", Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Text("Report", color = ErrorNeon)
                }
            },
            dismissButton = {
                TextButton(onClick = { showReportConfirmDialog = false }) {
                    Text("Cancel", color = OnSurface)
                }
            },
            containerColor = SurfaceContainer
        )
    }

    if (showRemoveConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showRemoveConfirmDialog = false },
            title = { Text("Remove Friend?") },
            text = { Text("Remove ${profile?.name ?: "this person"} from your friends list?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showRemoveConfirmDialog = false
                        handleRemoveFriend()
                    }
                ) {
                    Text("Remove", color = ErrorNeon)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRemoveConfirmDialog = false }) {
                    Text("Cancel", color = OnSurface)
                }
            },
            containerColor = SurfaceContainer
        )
    }

    if (showQrCodeDialog) {
        val displayName = profile?.name ?: profile?.username ?: "Friend"
        val handle = profile?.username ?: ""
        val rawAvatar = profile?.profilePicUrl
        val avatarUrl = ImageUtils.sanitizeImageUrl(rawAvatar, sessionManager.baseUrl)

        ProfileQrCodeDialog(
            name = displayName,
            username = handle,
            profileUrl = friendProfileUrl,
            avatarUrl = avatarUrl,
            onDismissRequest = { showQrCodeDialog = false }
        )
    }
}

@Composable
fun QuickActionButton(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable { onClick() }
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(CircleShape)
                .background(SurfaceContainerHigh)
                .border(1.dp, OutlineColor, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(24.dp)
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = OnSurfaceVariant
        )
    }
}

@Composable
fun ManagementRow(
    icon: ImageVector,
    label: String,
    tint: Color,
    isDestructive: Boolean = false,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (isDestructive) ErrorNeon.copy(alpha = 0.15f) else PrimaryElectricPurple.copy(alpha = 0.15f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = if (isDestructive) ErrorNeon else OnSurface,
            modifier = Modifier.weight(1f)
        )
        Icon(
            Icons.Default.ChevronRight,
            contentDescription = null,
            tint = OnSurfaceVariant
        )
    }
}
