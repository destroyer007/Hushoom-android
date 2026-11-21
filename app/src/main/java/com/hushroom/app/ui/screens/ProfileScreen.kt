package com.hushroom.app.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.Help
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.ReportProblem
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarRate
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.hushroom.app.HushroomApp
import com.hushroom.app.data.model.AuthUser
import com.hushroom.app.data.model.UpdateProfileRequest
import com.hushroom.app.ui.dialogs.ProfileQrCodeDialog
import com.hushroom.app.ui.theme.ErrorNeon
import com.hushroom.app.ui.theme.OnSurface
import com.hushroom.app.ui.theme.OnSurfaceVariant
import com.hushroom.app.ui.theme.OutlineColor
import com.hushroom.app.ui.theme.PrimaryElectricPurple
import com.hushroom.app.ui.theme.SecondaryCyan
import com.hushroom.app.ui.theme.SurfaceBackground
import com.hushroom.app.ui.theme.SurfaceContainer
import com.hushroom.app.ui.theme.SurfaceContainerHigh
import com.hushroom.app.ui.theme.TertiaryNeonGreen
import com.hushroom.app.utils.ImageUtils
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    onBack: () -> Unit,
    onLogout: () -> Unit = {},
    onNavigateToEditProfile: () -> Unit = {},
    onNavigateToFriends: () -> Unit = {},
    onNavigateToFriendRequests: () -> Unit = {},
    onNavigateToCloseFriends: () -> Unit = {},
    onNavigateToAddFriends: () -> Unit = {},
    onNavigateToBlockedUsers: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val app = HushroomApp.instance
    val sessionManager = app.sessionManager
    val apiService = app.apiClient.apiService
    val socketService = app.socketService

    val currentUser = sessionManager.currentUser

    var profileName by remember { mutableStateOf(currentUser?.name ?: "Hushroom User") }
    var profileUsername by remember { mutableStateOf(currentUser?.username ?: "") }
    var profileBio by remember { mutableStateOf("") }
    var profileEmail by remember { mutableStateOf(currentUser?.email ?: "") }
    var profilePhone by remember { mutableStateOf(currentUser?.phone ?: "") }
    var activeStatus by remember { mutableStateOf(true) }
    var pendingRequestCount by remember { mutableIntStateOf(0) }

    var profileThumbnailUrl by remember { mutableStateOf<String?>(null) }
    var profileOriginalUrl by remember { mutableStateOf<String?>(null) }
    var isUploadingAvatar by remember { mutableStateOf(false) }
    var showPhotoSourceDialog by remember { mutableStateOf(false) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    var isLoading by remember { mutableStateOf(true) }

    // Privacy settings expansion
    var privacyExpanded by remember { mutableStateOf(false) }
    var frPrivacy by remember { mutableStateOf("everyone") } // everyone, fof, nobody
    var asPrivacy by remember { mutableStateOf("everyone") } // everyone, friends, nobody
    var readReceipts by remember { mutableStateOf(true) }

    // Security settings expansion
    var securityExpanded by remember { mutableStateOf(false) }

    // Dialog states
    var showLogoutDialog by remember { mutableStateOf(false) }
    var showPauseDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var deleteInputText by remember { mutableStateOf("") }
    var isDeleting by remember { mutableStateOf(false) }

    // Share Profile & QR Code states
    var showShareMenu by remember { mutableStateOf(false) }
    var showQrCodeDialog by remember { mutableStateOf(false) }

    val profileIdentifier = (currentUser?.id ?: profileUsername.trim().removePrefix("@")).ifBlank { "user" }
    val profileUrl = "https://hushroom.com/u/$profileIdentifier"

    val copyProfileUrl = {
        try {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val clip = ClipData.newPlainText("Profile URL", profileUrl)
            clipboard.setPrimaryClip(clip)
            Toast.makeText(context, "Profile URL copied to clipboard", Toast.LENGTH_SHORT).show()
        } catch (_: Exception) {
            Toast.makeText(context, "Failed to copy URL", Toast.LENGTH_SHORT).show()
        }
    }

    val shareProfile = {
        try {
            val sendIntent = Intent().apply {
                action = Intent.ACTION_SEND
                putExtra(Intent.EXTRA_TEXT, "Check out $profileName's profile on Hushroom: $profileUrl")
                type = "text/plain"
            }
            val shareIntent = Intent.createChooser(sendIntent, "Share Profile")
            context.startActivity(shareIntent)
        } catch (_: Exception) {
            Toast.makeText(context, "Cannot share profile", Toast.LENGTH_SHORT).show()
        }
    }

    // Avatar preview viewer
    var showAvatarViewer by remember { mutableStateOf(false) }

    val uploadAvatar: (Uri) -> Unit = { uri ->
        scope.launch {
            isUploadingAvatar = true
            try {
                val part = ImageUtils.uriToMultipartBodyPart(context, uri)
                if (part != null) {
                    val res = apiService.uploadProfilePicture(part)
                    if (res.isSuccessful) {
                        Toast.makeText(context, "Profile picture updated", Toast.LENGTH_SHORT).show()
                        val userId = currentUser?.id ?: ""
                        if (userId.isNotBlank()) {
                            val origRes = apiService.getProfileOriginal(userId)
                            if (origRes.isSuccessful && origRes.body()?.data?.hasProfilePicture == true) {
                                profileOriginalUrl = ImageUtils.sanitizeImageUrl(origRes.body()?.data?.originalUrl, sessionManager.baseUrl)
                            }
                            val thumbRes = apiService.getProfileThumbnail(userId)
                            if (thumbRes.isSuccessful && thumbRes.body()?.data?.hasProfilePicture == true) {
                                val url = thumbRes.body()?.data?.thumbnailUrl
                                if (!url.isNullOrBlank()) {
                                    profileThumbnailUrl = ImageUtils.sanitizeImageUrl(url, sessionManager.baseUrl)
                                }
                            }
                            delay(1500)
                            val retryThumb = apiService.getProfileThumbnail(userId)
                            if (retryThumb.isSuccessful && retryThumb.body()?.data?.hasProfilePicture == true) {
                                val url = retryThumb.body()?.data?.thumbnailUrl
                                if (!url.isNullOrBlank()) {
                                    profileThumbnailUrl = ImageUtils.sanitizeImageUrl(url, sessionManager.baseUrl)
                                }
                            }
                        }
                    } else {
                        Toast.makeText(context, "Upload failed: ${res.message()}", Toast.LENGTH_SHORT).show()
                    }
                } else {
                    Toast.makeText(context, "Could not process image", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                Toast.makeText(context, "Upload error: ${e.message}", Toast.LENGTH_SHORT).show()
            } finally {
                isUploadingAvatar = false
            }
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let { uploadAvatar(it) }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        if (success && pendingCameraUri != null) {
            uploadAvatar(pendingCameraUri!!)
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

    val deleteAvatar: () -> Unit = {
        scope.launch {
            isUploadingAvatar = true
            try {
                val res = apiService.deleteProfilePicture()
                if (res.isSuccessful) {
                    profileThumbnailUrl = null
                    profileOriginalUrl = null
                    Toast.makeText(context, "Profile picture removed", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "Failed to remove photo", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
            } finally {
                isUploadingAvatar = false
            }
        }
    }

    LaunchedEffect(Unit) {
        try {
            val profRes = apiService.getProfile()
            if (profRes.isSuccessful && profRes.body()?.data != null) {
                val d = profRes.body()!!.data!!
                profileName = d.name ?: profileName
                profileUsername = d.username ?: profileUsername
                profileBio = d.bio ?: ""
                profileEmail = d.email ?: profileEmail
                profilePhone = d.phone ?: profilePhone
                activeStatus = d.active_status_enabled ?: true
                if (!d.profile_pic_url.isNullOrBlank()) {
                    profileThumbnailUrl = ImageUtils.sanitizeImageUrl(d.profile_pic_url, sessionManager.baseUrl)
                }
            }

            val reqRes = apiService.getPendingFriendRequests()
            if (reqRes.isSuccessful && reqRes.body()?.data != null) {
                pendingRequestCount = reqRes.body()!!.data!!.size
            }

            val userId = currentUser?.id ?: ""
            if (userId.isNotBlank()) {
                val thumbRes = apiService.getProfileThumbnail(userId)
                if (thumbRes.isSuccessful && thumbRes.body()?.data?.hasProfilePicture == true) {
                    val url = thumbRes.body()?.data?.thumbnailUrl
                    if (!url.isNullOrBlank()) {
                        profileThumbnailUrl = ImageUtils.sanitizeImageUrl(url, sessionManager.baseUrl)
                    }
                }
                val origRes = apiService.getProfileOriginal(userId)
                if (origRes.isSuccessful && origRes.body()?.data?.hasProfilePicture == true) {
                    val url = origRes.body()?.data?.originalUrl
                    if (!url.isNullOrBlank()) {
                        profileOriginalUrl = ImageUtils.sanitizeImageUrl(url, sessionManager.baseUrl)
                    }
                }
            }
        } catch (e: Exception) {
            // silent catch
        } finally {
            isLoading = false
        }
    }

    val toggleActiveStatus: (Boolean) -> Unit = { newVal ->
        activeStatus = newVal
        scope.launch {
            try {
                apiService.updateProfile(UpdateProfileRequest(active_status_enabled = newVal))
            } catch (e: Exception) {
                activeStatus = !newVal
            }
        }
    }

    val handleLogout = {
        sessionManager.logout()
        socketService.disconnect()
        onLogout()
    }

    val handlePauseAccount = {
        scope.launch {
            try {
                apiService.pauseAccount()
                Toast.makeText(context, "Account paused", Toast.LENGTH_SHORT).show()
                handleLogout()
            } catch (e: Exception) {
                Toast.makeText(context, "Failed to pause account", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val handleDeleteAccount = {
        if (deleteInputText == "DELETE") {
            scope.launch {
                isDeleting = true
                try {
                    apiService.deleteAccount()
                    Toast.makeText(context, "Account permanently deleted", Toast.LENGTH_SHORT).show()
                    showDeleteDialog = false
                    handleLogout()
                } catch (e: Exception) {
                    Toast.makeText(context, "Failed to delete account", Toast.LENGTH_SHORT).show()
                } finally {
                    isDeleting = false
                }
            }
        }
    }

    val openWebLink: (String) -> Unit = { url ->
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            context.startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(context, "Cannot open URL", Toast.LENGTH_SHORT).show()
        }
    }

    val shareApp = {
        val sendIntent: Intent = Intent().apply {
            action = Intent.ACTION_SEND
            putExtra(Intent.EXTRA_TEXT, "Join me on Hushroom — where presence matters. https://hushroom.com/invite")
            type = "text/plain"
        }
        val shareIntent = Intent.createChooser(sendIntent, null)
        context.startActivity(shareIntent)
    }

    val maskEmail: (String) -> String = { email ->
        if (email.isBlank() || !email.contains("@")) "—"
        else {
            val parts = email.split("@")
            val user = parts[0]
            val domain = parts[1]
            if (user.length > 2) "${user.take(1)}***@$domain" else "***@$domain"
        }
    }

    val maskPhone: (String) -> String = { phone ->
        if (phone.isBlank()) "—"
        else if (phone.length > 5) "${phone.take(3)} ··· ${phone.takeLast(2)}"
        else phone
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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(12.dp))

            // ── Section 1: Profile Header ──
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        contentAlignment = Alignment.BottomEnd,
                        modifier = Modifier.padding(bottom = 6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(116.dp)
                                .border(
                                    width = 2.5.dp,
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f),
                                    shape = CircleShape
                                )
                                .padding(5.dp)
                                .clip(CircleShape)
                                .background(SurfaceContainerHigh)
                                .clickable { showAvatarViewer = true },
                            contentAlignment = Alignment.Center
                        ) {
                            val activeAvatar = profileThumbnailUrl ?: profileOriginalUrl
                            if (!activeAvatar.isNullOrBlank()) {
                                SubcomposeAsyncImage(
                                    model = ImageRequest.Builder(context)
                                        .data(activeAvatar)
                                        .crossfade(true)
                                        .build(),
                                    contentDescription = profileName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize().clip(CircleShape),
                                    loading = {
                                        Box(
                                            modifier = Modifier.fillMaxSize().background(SurfaceContainerHigh),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            CircularProgressIndicator(
                                                color = PrimaryElectricPurple,
                                                modifier = Modifier.size(24.dp),
                                                strokeWidth = 2.dp
                                            )
                                        }
                                    },
                                    error = {
                                        Box(
                                            modifier = Modifier.fillMaxSize().background(SurfaceContainerHigh),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = profileName.take(1).uppercase(),
                                                style = MaterialTheme.typography.displayMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = PrimaryElectricPurple,
                                                fontSize = 46.sp
                                            )
                                        }
                                    }
                                )
                            } else {
                                Text(
                                    text = profileName.take(1).uppercase(),
                                    style = MaterialTheme.typography.displayMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = PrimaryElectricPurple,
                                    fontSize = 46.sp
                                )
                            }

                            if (isUploadingAvatar) {
                                Box(
                                    modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(
                                        color = PrimaryElectricPurple,
                                        modifier = Modifier.size(24.dp),
                                        strokeWidth = 2.dp
                                    )
                                }
                            }
                        }

                        // Camera Edit Badge
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                                .clickable { showPhotoSourceDialog = true }
                                .padding(6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.CameraAlt,
                                contentDescription = "Change Photo",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = profileName,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = OnSurface
                    )

                    if (profileUsername.isNotBlank()) {
                        Text(
                            text = "@$profileUsername",
                            style = MaterialTheme.typography.labelMedium,
                            color = SecondaryCyan
                        )
                    }

                    if (profileBio.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = profileBio,
                            style = MaterialTheme.typography.bodySmall,
                            color = OnSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // ── Section 2: Profile Options ──
            SectionHeaderTitle("PROFILE")
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(com.hushroom.app.ui.theme.GlassSurfaceFill)
                    .border(1.dp, com.hushroom.app.ui.theme.GlassBorderStroke, RoundedCornerShape(20.dp))
            ) {
                AccountOptionRow(
                    icon = Icons.Default.Edit,
                    iconBg = PrimaryElectricPurple.copy(alpha = 0.12f),
                    iconColor = PrimaryElectricPurple,
                    title = "Edit Profile",
                    onClick = onNavigateToEditProfile
                )

                AccountOptionRow(
                    icon = Icons.Default.Timeline,
                    iconBg = Color(0xFF10B981).copy(alpha = 0.12f),
                    iconColor = Color(0xFF10B981),
                    title = "Active Status",
                    showChevron = false,
                    rightContent = {
                        Switch(
                            checked = activeStatus,
                            onCheckedChange = { toggleActiveStatus(it) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = PrimaryElectricPurple,
                                checkedTrackColor = PrimaryElectricPurple.copy(alpha = 0.3f),
                                uncheckedThumbColor = OnSurfaceVariant,
                                uncheckedTrackColor = SurfaceContainerHigh
                            )
                        )
                    }
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            // ── Section 3: Social ──
            SectionHeaderTitle("SOCIAL")
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(com.hushroom.app.ui.theme.GlassSurfaceFill)
                    .border(1.dp, com.hushroom.app.ui.theme.GlassBorderStroke, RoundedCornerShape(20.dp))
            ) {
                AccountOptionRow(
                    icon = Icons.Default.Group,
                    iconBg = PrimaryElectricPurple.copy(alpha = 0.12f),
                    iconColor = PrimaryElectricPurple,
                    title = "Friends",
                    onClick = onNavigateToFriends
                )

                AccountOptionRow(
                    icon = Icons.Default.PersonAdd,
                    iconBg = Color(0xFF8B5CF6).copy(alpha = 0.12f),
                    iconColor = Color(0xFF8B5CF6),
                    title = "Friend Requests",
                    badgeText = if (pendingRequestCount > 0) "$pendingRequestCount new" else null,
                    onClick = onNavigateToFriendRequests
                )

                AccountOptionRow(
                    icon = Icons.Default.Star,
                    iconBg = Color(0xFFEC4899).copy(alpha = 0.12f),
                    iconColor = Color(0xFFEC4899),
                    title = "Close Friends",
                    onClick = onNavigateToCloseFriends
                )

                AccountOptionRow(
                    icon = Icons.Default.PersonSearch,
                    iconBg = Color(0xFF10B981).copy(alpha = 0.12f),
                    iconColor = Color(0xFF10B981),
                    title = "Add Friends",
                    onClick = onNavigateToAddFriends
                )

                AccountOptionRow(
                    icon = Icons.Default.Block,
                    iconBg = Color(0xFFEF4444).copy(alpha = 0.12f),
                    iconColor = Color(0xFFEF4444),
                    title = "Blocked Users",
                    onClick = onNavigateToBlockedUsers
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            // ── Section 4: Settings ──
            SectionHeaderTitle("SETTINGS")

            // Privacy & Safety Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(com.hushroom.app.ui.theme.GlassSurfaceFill)
                    .border(1.dp, com.hushroom.app.ui.theme.GlassBorderStroke, RoundedCornerShape(20.dp))
            ) {
                AccountOptionRow(
                    icon = Icons.Default.Shield,
                    iconBg = PrimaryElectricPurple.copy(alpha = 0.12f),
                    iconColor = PrimaryElectricPurple,
                    title = "Privacy & Safety",
                    showChevron = false,
                    rightContent = {
                        Icon(
                            if (privacyExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = null,
                            tint = OnSurfaceVariant
                        )
                    },
                    onClick = { privacyExpanded = !privacyExpanded }
                )

                AnimatedVisibility(
                    visible = privacyExpanded,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Who can send me friend requests
                        Column {
                            Text(
                                "Who can send me friend requests",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = PrimaryElectricPurple
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            listOf(
                                "everyone" to "Everyone",
                                "fof" to "Friends of friends",
                                "nobody" to "Nobody"
                            ).forEach { (key, label) ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { frPrivacy = key }
                                        .padding(vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(
                                        selected = frPrivacy == key,
                                        onClick = { frPrivacy = key },
                                        colors = RadioButtonDefaults.colors(selectedColor = PrimaryElectricPurple)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(label, style = MaterialTheme.typography.bodyMedium, color = OnSurface)
                                }
                            }
                        }

                        // Who can see my active status
                        Column {
                            Text(
                                "Who can see my active status",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = PrimaryElectricPurple
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            listOf(
                                "everyone" to "Everyone",
                                "friends" to "Friends",
                                "nobody" to "Nobody"
                            ).forEach { (key, label) ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { asPrivacy = key }
                                        .padding(vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(
                                        selected = asPrivacy == key,
                                        onClick = { asPrivacy = key },
                                        colors = RadioButtonDefaults.colors(selectedColor = PrimaryElectricPurple)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(label, style = MaterialTheme.typography.bodyMedium, color = OnSurface)
                                }
                            }
                        }

                        // Read receipts
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Read receipts", style = MaterialTheme.typography.bodyMedium, color = OnSurface)
                                Text(
                                    "Others see when you've read their message",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = OnSurfaceVariant
                                )
                            }
                            Switch(
                                checked = readReceipts,
                                onCheckedChange = { readReceipts = it },
                                colors = SwitchDefaults.colors(checkedThumbColor = PrimaryElectricPurple)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Account & Security Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(com.hushroom.app.ui.theme.GlassSurfaceFill)
                    .border(1.dp, com.hushroom.app.ui.theme.GlassBorderStroke, RoundedCornerShape(20.dp))
            ) {
                AccountOptionRow(
                    icon = Icons.Default.Lock,
                    iconBg = Color(0xFFF59E0B).copy(alpha = 0.12f),
                    iconColor = Color(0xFFF59E0B),
                    title = "Account & Security",
                    showChevron = false,
                    rightContent = {
                        Icon(
                            if (securityExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = null,
                            tint = OnSurfaceVariant
                        )
                    },
                    onClick = { securityExpanded = !securityExpanded }
                )

                AnimatedVisibility(
                    visible = securityExpanded,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Email", style = MaterialTheme.typography.bodyMedium, color = OnSurfaceVariant)
                            Text(maskEmail(profileEmail), style = MaterialTheme.typography.bodyMedium, color = OnSurface)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Phone", style = MaterialTheme.typography.bodyMedium, color = OnSurfaceVariant)
                            Text(maskPhone(profilePhone), style = MaterialTheme.typography.bodyMedium, color = OnSurface)
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        AccountOptionRow(
                            icon = Icons.Default.Lock,
                            iconBg = PrimaryElectricPurple.copy(alpha = 0.12f),
                            iconColor = PrimaryElectricPurple,
                            title = "Change password",
                            onClick = { Toast.makeText(context, "A password reset link will be sent to your email", Toast.LENGTH_SHORT).show() }
                        )
                        AccountOptionRow(
                            icon = Icons.Default.Edit,
                            iconBg = PrimaryElectricPurple.copy(alpha = 0.12f),
                            iconColor = PrimaryElectricPurple,
                            title = "Change email",
                            onClick = { Toast.makeText(context, "Email change coming soon", Toast.LENGTH_SHORT).show() }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Notifications placeholder
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(com.hushroom.app.ui.theme.GlassSurfaceFill)
                    .border(1.dp, com.hushroom.app.ui.theme.GlassBorderStroke, RoundedCornerShape(20.dp))
            ) {
                AccountOptionRow(
                    icon = Icons.Default.Notifications,
                    iconBg = Color(0xFF6B7280).copy(alpha = 0.12f),
                    iconColor = Color(0xFF6B7280),
                    title = "Notifications",
                    subTitle = "coming soon"
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            // ── Section 5: Support ──
            SectionHeaderTitle("SUPPORT")
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(com.hushroom.app.ui.theme.GlassSurfaceFill)
                    .border(1.dp, com.hushroom.app.ui.theme.GlassBorderStroke, RoundedCornerShape(20.dp))
            ) {
                AccountOptionRow(
                    icon = Icons.AutoMirrored.Filled.Help,
                    iconBg = PrimaryElectricPurple.copy(alpha = 0.12f),
                    iconColor = PrimaryElectricPurple,
                    title = "Help & FAQ",
                    onClick = { openWebLink("https://hushroom.com/help") }
                )

                AccountOptionRow(
                    icon = Icons.Default.ReportProblem,
                    iconBg = Color(0xFFF59E0B).copy(alpha = 0.12f),
                    iconColor = Color(0xFFF59E0B),
                    title = "Report a Problem",
                    onClick = {
                        try {
                            val intent = Intent(Intent.ACTION_SENDTO).apply {
                                data = Uri.parse("mailto:support@hushroom.com")
                                putExtra(Intent.EXTRA_SUBJECT, "Problem Report")
                            }
                            context.startActivity(intent)
                        } catch (e: Exception) {
                            Toast.makeText(context, "Contact support@hushroom.com", Toast.LENGTH_SHORT).show()
                        }
                    }
                )

                AccountOptionRow(
                    icon = Icons.Default.Share,
                    iconBg = Color(0xFF10B981).copy(alpha = 0.12f),
                    iconColor = Color(0xFF10B981),
                    title = "Share Hushroom",
                    onClick = shareApp
                )

                AccountOptionRow(
                    icon = Icons.Default.Description,
                    iconBg = Color(0xFF6B7280).copy(alpha = 0.12f),
                    iconColor = Color(0xFF6B7280),
                    title = "Terms of Service",
                    onClick = { openWebLink("https://hushroom.com/terms") }
                )

                AccountOptionRow(
                    icon = Icons.Default.Shield,
                    iconBg = Color(0xFF6B7280).copy(alpha = 0.12f),
                    iconColor = Color(0xFF6B7280),
                    title = "Privacy Policy",
                    onClick = { openWebLink("https://hushroom.com/privacy") }
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            // ── Section 6: Account Actions ──
            SectionHeaderTitle("ACCOUNT ACTIONS")
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(com.hushroom.app.ui.theme.GlassSurfaceFill)
                    .border(1.dp, com.hushroom.app.ui.theme.GlassBorderStroke, RoundedCornerShape(20.dp))
            ) {
                AccountOptionRow(
                    icon = Icons.Default.PauseCircle,
                    iconBg = Color(0xFFF59E0B).copy(alpha = 0.12f),
                    iconColor = Color(0xFFF59E0B),
                    title = "Pause Account",
                    textColor = Color(0xFFF59E0B),
                    onClick = { showPauseDialog = true }
                )

                AccountOptionRow(
                    icon = Icons.Default.Delete,
                    iconBg = Color(0xFFEF4444).copy(alpha = 0.12f),
                    iconColor = Color(0xFFEF4444),
                    title = "Delete Account",
                    textColor = Color(0xFFEF4444),
                    onClick = { showDeleteDialog = true }
                )

                AccountOptionRow(
                    icon = Icons.AutoMirrored.Filled.ExitToApp,
                    iconBg = Color(0xFFEF4444).copy(alpha = 0.12f),
                    iconColor = Color(0xFFEF4444),
                    title = "Log Out",
                    textColor = Color(0xFFEF4444),
                    showChevron = false,
                    onClick = { showLogoutDialog = true }
                )
            }

            Spacer(modifier = Modifier.height(32.dp))

            // Footer
            Text(
                text = "Hushroom v1.0.0",
                style = MaterialTheme.typography.labelSmall,
                color = OnSurfaceVariant.copy(alpha = 0.5f)
            )
            Text(
                text = "Made with care for private spaces",
                style = MaterialTheme.typography.labelSmall,
                color = OnSurfaceVariant.copy(alpha = 0.3f),
                fontSize = 10.sp
            )

            Spacer(modifier = Modifier.height(32.dp))
        }
    }

    // Photo Source Options Dialog
    if (showPhotoSourceDialog) {
        AlertDialog(
            onDismissRequest = { showPhotoSourceDialog = false },
            title = {
                Text(
                    "Profile Photo",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = OnSurface
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Gallery option
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(SurfaceContainerHigh)
                            .clickable {
                                showPhotoSourceDialog = false
                                galleryLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.PhotoLibrary,
                            contentDescription = "Gallery",
                            tint = PrimaryElectricPurple,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Text("From Gallery", style = MaterialTheme.typography.bodyMedium, color = OnSurface)
                    }

                    // Camera option
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(SurfaceContainerHigh)
                            .clickable {
                                showPhotoSourceDialog = false
                                val hasCameraPermission = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.CAMERA
                                ) == PackageManager.PERMISSION_GRANTED

                                if (hasCameraPermission) {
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
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.CameraAlt,
                            contentDescription = "Camera",
                            tint = SecondaryCyan,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Text("Open Camera", style = MaterialTheme.typography.bodyMedium, color = OnSurface)
                    }

                    // Remove option if picture exists
                    if (!profileThumbnailUrl.isNullOrBlank() || !profileOriginalUrl.isNullOrBlank()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(SurfaceContainerHigh)
                                .clickable {
                                    showPhotoSourceDialog = false
                                    deleteAvatar()
                                }
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = "Remove",
                                tint = ErrorNeon,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Text("Remove Photo", style = MaterialTheme.typography.bodyMedium, color = ErrorNeon)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showPhotoSourceDialog = false }) {
                    Text("Cancel", color = OnSurfaceVariant)
                }
            },
            containerColor = SurfaceContainer
        )
    }

    // Logout Dialog
    if (showLogoutDialog) {
        AlertDialog(
            onDismissRequest = { showLogoutDialog = false },
            title = { Text("Log Out?", fontWeight = FontWeight.Bold, color = OnSurface) },
            text = { Text("Are you sure you want to log out of Hushroom?", color = OnSurfaceVariant) },
            confirmButton = {
                Button(
                    onClick = {
                        showLogoutDialog = false
                        handleLogout()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ErrorNeon)
                ) {
                    Text("Log Out", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutDialog = false }) {
                    Text("Cancel", color = OnSurface)
                }
            },
            containerColor = SurfaceContainer
        )
    }

    // Pause Dialog
    if (showPauseDialog) {
        AlertDialog(
            onDismissRequest = { showPauseDialog = false },
            title = { Text("Pause Account?", fontWeight = FontWeight.Bold, color = OnSurface) },
            text = {
                Text(
                    "Your profile will be hidden and status set to inactive. You can log back in anytime to reactivate.",
                    color = OnSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showPauseDialog = false
                        handlePauseAccount()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706))
                ) {
                    Text("Pause Account", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showPauseDialog = false }) {
                    Text("Cancel", color = OnSurface)
                }
            },
            containerColor = SurfaceContainer
        )
    }

    // Delete Dialog
    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Delete Account", fontWeight = FontWeight.Bold, color = ErrorNeon) },
            text = {
                Column {
                    Text(
                        "This action is permanent and cannot be undone. Type DELETE below to confirm:",
                        color = OnSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = deleteInputText,
                        onValueChange = { deleteInputText = it },
                        placeholder = { Text("DELETE", color = OnSurfaceVariant) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ErrorNeon,
                            unfocusedBorderColor = OutlineColor,
                            focusedTextColor = OnSurface,
                            unfocusedTextColor = OnSurface
                        ),
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { handleDeleteAccount() },
                    enabled = deleteInputText == "DELETE" && !isDeleting,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ErrorNeon,
                        disabledContainerColor = ErrorNeon.copy(alpha = 0.3f)
                    )
                ) {
                    if (isDeleting) {
                        CircularProgressIndicator(color = Color.White, modifier = Modifier.size(16.dp))
                    } else {
                        Text("Delete permanently", fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text("Cancel", color = OnSurface)
                }
            },
            containerColor = SurfaceContainer
        )
    }

    if (showQrCodeDialog) {
        ProfileQrCodeDialog(
            name = profileName,
            username = profileUsername,
            profileUrl = profileUrl,
            avatarUrl = profileThumbnailUrl ?: profileOriginalUrl,
            onDismissRequest = { showQrCodeDialog = false }
        )
    }

    // Avatar Full Screen Dialog (Circular Shape)
    if (showAvatarViewer) {
        Dialog(
            onDismissRequest = { showAvatarViewer = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.92f))
                    .clickable { showAvatarViewer = false },
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp, vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    // Header Bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { showAvatarViewer = false }) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "Close",
                                tint = Color.White
                            )
                        }

                        Text(
                            text = "PROFILE PICTURE",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            letterSpacing = 1.sp
                        )

                        Spacer(modifier = Modifier.size(48.dp))
                    }

                    // Centered Circular Photo Preview
                    Box(
                        modifier = Modifier
                            .size(300.dp)
                            .border(
                                width = 4.dp,
                                brush = Brush.sweepGradient(
                                    listOf(PrimaryElectricPurple, SecondaryCyan, TertiaryNeonGreen, PrimaryElectricPurple)
                                ),
                                shape = CircleShape
                            )
                            .padding(6.dp)
                            .clip(CircleShape)
                            .background(SurfaceContainerHigh)
                            .clickable(enabled = false) {}, // Prevent dismiss when tapping image
                        contentAlignment = Alignment.Center
                    ) {
                        val activeFullUrl = profileOriginalUrl ?: profileThumbnailUrl
                        if (!activeFullUrl.isNullOrBlank()) {
                            SubcomposeAsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(activeFullUrl)
                                    .crossfade(true)
                                    .build(),
                                contentDescription = profileName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape),
                                loading = {
                                    Box(
                                        modifier = Modifier.fillMaxSize().background(SurfaceContainerHigh),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        CircularProgressIndicator(
                                            color = PrimaryElectricPurple,
                                            modifier = Modifier.size(36.dp),
                                            strokeWidth = 3.dp
                                        )
                                    }
                                },
                                error = {
                                    Box(
                                        modifier = Modifier.fillMaxSize().background(SurfaceContainerHigh),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = profileName.take(1).uppercase(),
                                            style = MaterialTheme.typography.displayLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = PrimaryElectricPurple,
                                            fontSize = 96.sp
                                        )
                                    }
                                }
                            )
                        } else {
                            Text(
                                text = profileName.take(1).uppercase(),
                                style = MaterialTheme.typography.displayLarge,
                                fontWeight = FontWeight.Bold,
                                color = PrimaryElectricPurple,
                                fontSize = 96.sp
                            )
                        }
                    }

                    // Subtitle / User Name
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(bottom = 24.dp)
                    ) {
                        Text(
                            text = profileName,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        if (profileUsername.isNotBlank()) {
                            Text(
                                text = "@$profileUsername",
                                style = MaterialTheme.typography.bodyMedium,
                                color = SecondaryCyan
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SectionHeaderTitle(title: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 6.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = OnSurfaceVariant,
            letterSpacing = 1.2.sp,
            fontSize = 11.sp
        )
    }
}

@Composable
fun AccountOptionRow(
    icon: ImageVector,
    iconBg: Color,
    iconColor: Color,
    title: String,
    subTitle: String? = null,
    badgeText: String? = null,
    textColor: Color = OnSurface,
    showChevron: Boolean = true,
    rightContent: (@Composable () -> Unit)? = null,
    onClick: () -> Unit = {}
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(iconBg)
                    .border(1.dp, com.hushroom.app.ui.theme.GlassBorderStroke, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = title, tint = iconColor, modifier = Modifier.size(20.dp))
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = textColor
                )
                if (subTitle != null) {
                    Text(
                        text = subTitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = OnSurfaceVariant,
                        fontSize = 11.sp
                    )
                }
            }
        }

        if (rightContent != null) {
            rightContent()
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (badgeText != null) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(PrimaryElectricPurple.copy(alpha = 0.15f))
                            .border(1.dp, com.hushroom.app.ui.theme.GlassBorderStroke, CircleShape)
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall,
                            color = PrimaryElectricPurple,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                }

                if (showChevron) {
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = OnSurfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
