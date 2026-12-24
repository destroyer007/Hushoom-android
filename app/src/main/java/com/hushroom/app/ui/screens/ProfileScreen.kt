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
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.Star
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.hushroom.app.HushroomApp
import com.hushroom.app.data.model.UpdateProfileRequest
import com.hushroom.app.ui.dialogs.ProfileQrCodeDialog
import com.hushroom.app.ui.theme.HushroomOnPresenceContainer
import com.hushroom.app.ui.theme.HushroomPresenceContainer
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
    var activeStatusEnabled by remember { mutableStateOf(true) }

    var friendCount by remember { mutableIntStateOf(0) }
    var pendingRequestCount by remember { mutableIntStateOf(0) }
    var closeFriendCount by remember { mutableIntStateOf(0) }

    var profileThumbnailUrl by remember { mutableStateOf<String?>(null) }
    var profileOriginalUrl by remember { mutableStateOf<String?>(null) }
    var isUploadingAvatar by remember { mutableStateOf(false) }
    var showPhotoSourceDialog by remember { mutableStateOf(false) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    var isLoading by remember { mutableStateOf(true) }

    // Privacy settings expansion
    var privacyExpanded by remember { mutableStateOf(false) }
    var frPrivacy by remember { mutableStateOf("everyone") }
    var asPrivacy by remember { mutableStateOf("everyone") }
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
    var showAvatarViewer by remember { mutableStateOf(false) }

    val profileIdentifier = (currentUser?.id ?: profileUsername.trim().removePrefix("@")).ifBlank { "user" }
    val profileUrl = "https://hushroom.app/@$profileIdentifier"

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
                putExtra(Intent.EXTRA_TEXT, "Connect with $profileName on Hushroom: $profileUrl")
                type = "text/plain"
            }
            context.startActivity(Intent.createChooser(sendIntent, "Share Profile"))
        } catch (_: Exception) {
            Toast.makeText(context, "Cannot share profile", Toast.LENGTH_SHORT).show()
        }
    }

    val uploadAvatar: (Uri) -> Unit = { uri ->
        scope.launch {
            isUploadingAvatar = true
            try {
                val part = ImageUtils.uriToMultipartBodyPart(context, uri, "file")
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
                        }
                    } else {
                        Toast.makeText(context, "Upload failed", Toast.LENGTH_SHORT).show()
                    }
                } else {
                    Toast.makeText(context, "Could not process image", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                Toast.makeText(context, "Upload error", Toast.LENGTH_SHORT).show()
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

    val refreshProfileData = {
        scope.launch {
            try {
                val profRes = apiService.getProfile()
                if (profRes.isSuccessful && profRes.body()?.data != null) {
                    val d = profRes.body()!!.data!!
                    profileName = d.name ?: profileName
                    profileUsername = d.username ?: profileUsername
                    profileBio = d.bio ?: ""
                    profileEmail = d.email ?: profileEmail
                    profilePhone = d.phone ?: profilePhone
                    activeStatusEnabled = d.active_status_enabled ?: true
                    if (!d.profile_pic_url.isNullOrBlank()) {
                        profileThumbnailUrl = ImageUtils.sanitizeImageUrl(d.profile_pic_url, sessionManager.baseUrl)
                    }
                }

                val fRes = apiService.getFriends()
                if (fRes.isSuccessful && fRes.body()?.friends != null) {
                    friendCount = fRes.body()!!.friends!!.size
                }

                val reqRes = apiService.getPendingFriendRequests()
                if (reqRes.isSuccessful && reqRes.body()?.data != null) {
                    pendingRequestCount = reqRes.body()!!.data!!.size
                }

                val cfRes = apiService.getCloseFriends()
                if (cfRes.isSuccessful && cfRes.body()?.friends != null) {
                    closeFriendCount = cfRes.body()!!.friends!!.size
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
            } catch (_: Exception) {
            } finally {
                isLoading = false
            }
        }
    }

    LaunchedEffect(Unit) {
        refreshProfileData()
    }

    val toggleActiveStatus: (Boolean) -> Unit = { newVal ->
        activeStatusEnabled = newVal
        scope.launch {
            try {
                apiService.updateProfile(UpdateProfileRequest(active_status_enabled = newVal))
            } catch (_: Exception) {
                activeStatusEnabled = !newVal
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
            } catch (_: Exception) {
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
                } catch (_: Exception) {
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
        } catch (_: Exception) {
            Toast.makeText(context, "Cannot open URL", Toast.LENGTH_SHORT).show()
        }
    }

    val shareApp = {
        val sendIntent: Intent = Intent().apply {
            action = Intent.ACTION_SEND
            putExtra(Intent.EXTRA_TEXT, "Join me on Hushroom — where presence matters: https://hushroom.app")
            type = "text/plain"
        }
        context.startActivity(Intent.createChooser(sendIntent, null))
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

    val handleCameraClick = {
        val hasPermission = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (hasPermission) {
            val uri = ImageUtils.createTempImageUri(context)
            if (uri != null) {
                pendingCameraUri = uri
                cameraLauncher.launch(uri)
            }
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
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

    if (showLogoutDialog) {
        AlertDialog(
            onDismissRequest = { showLogoutDialog = false },
            title = { Text("Log Out", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface) },
            text = { Text("Are you sure you want to log out of Hushroom?", color = MaterialTheme.colorScheme.onSurfaceVariant) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showLogoutDialog = false
                        handleLogout()
                    }
                ) {
                    Text("Log Out", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutDialog = false }) {
                    Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            containerColor = MaterialTheme.colorScheme.surface
        )
    }

    if (showPauseDialog) {
        AlertDialog(
            onDismissRequest = { showPauseDialog = false },
            title = { Text("Pause Account?", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface) },
            text = {
                Text(
                    "Your profile will be hidden and status set to inactive. You can log back in anytime to reactivate.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showPauseDialog = false
                        handlePauseAccount()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
                ) {
                    Text("Pause Account", color = MaterialTheme.colorScheme.onSecondary, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showPauseDialog = false }) {
                    Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            containerColor = MaterialTheme.colorScheme.surface
        )
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Delete Account", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "This action is permanent and cannot be undone. Type DELETE below to confirm:",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = deleteInputText,
                        onValueChange = { deleteInputText = it },
                        placeholder = { Text("DELETE") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { handleDeleteAccount() },
                    enabled = deleteInputText == "DELETE" && !isDeleting,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    if (isDeleting) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = MaterialTheme.colorScheme.onError)
                    } else {
                        Text("Delete permanently", fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            containerColor = MaterialTheme.colorScheme.surface
        )
    }

    if (showPhotoSourceDialog) {
        AlertDialog(
            onDismissRequest = { showPhotoSourceDialog = false },
            title = { Text("Profile Photo", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        onClick = {
                            showPhotoSourceDialog = false
                            galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(Icons.Default.PhotoLibrary, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text("From Gallery", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }

                    Surface(
                        onClick = {
                            showPhotoSourceDialog = false
                            handleCameraClick()
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(Icons.Default.CameraAlt, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                            Text("Open Camera", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }

                    if (!profileThumbnailUrl.isNullOrBlank() || !profileOriginalUrl.isNullOrBlank()) {
                        Surface(
                            onClick = {
                                showPhotoSourceDialog = false
                                deleteAvatar()
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer)
                                Text("Remove Photo", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onErrorContainer)
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showPhotoSourceDialog = false }) {
                    Text("Cancel")
                }
            },
            containerColor = MaterialTheme.colorScheme.surface
        )
    }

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
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { showAvatarViewer = false }) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                        }
                        Text(
                            text = "PROFILE PICTURE",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.size(48.dp))
                    }

                    Box(
                        modifier = Modifier
                            .size(280.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant),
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
                                modifier = Modifier.fillMaxSize().clip(CircleShape)
                            )
                        } else {
                            Text(
                                text = profileName.take(1).uppercase(),
                                style = MaterialTheme.typography.displayLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                fontSize = 80.sp
                            )
                        }
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(bottom = 24.dp)
                    ) {
                        Text(text = profileName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Color.White)
                        if (profileUsername.isNotBlank()) {
                            Text(text = "@$profileUsername", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.secondary)
                        }
                    }
                }
            }
        }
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
                                text = { Text("Copy profile URL") },
                                onClick = {
                                    showShareMenu = false
                                    copyProfileUrl()
                                },
                                leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                            )
                            DropdownMenuItem(
                                text = { Text("QR code") },
                                onClick = {
                                    showShareMenu = false
                                    showQrCodeDialog = true
                                },
                                leadingIcon = { Icon(Icons.Default.QrCode, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                            )
                            DropdownMenuItem(
                                text = { Text("Share profile") },
                                onClick = {
                                    showShareMenu = false
                                    shareProfile()
                                },
                                leadingIcon = { Icon(Icons.Default.Share, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Identity Block
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Box(
                        modifier = Modifier
                            .size(128.dp)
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
                            .padding(4.dp)
                            .clickable { showAvatarViewer = true },
                        contentAlignment = Alignment.Center
                    ) {
                        val activeAvatar = profileThumbnailUrl ?: profileOriginalUrl
                        val initial = profileName.firstOrNull()?.uppercase() ?: "A"
                        if (!activeAvatar.isNullOrBlank()) {
                            SubcomposeAsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(activeAvatar)
                                    .crossfade(true)
                                    .build(),
                                contentDescription = profileName,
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
                                    style = TextStyle(
                                        fontFamily = FontFamily.Serif,
                                        fontSize = 40.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                )
                            }
                        }

                        if (isUploadingAvatar) {
                            Box(
                                modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(24.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
                            }
                        }
                    }

                    IconButton(
                        onClick = { showPhotoSourceDialog = true },
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(36.dp)
                            .background(MaterialTheme.colorScheme.primary, CircleShape)
                            .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape)
                    ) {
                        Icon(
                            Icons.Default.CameraAlt,
                            contentDescription = "Change photo",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = profileName,
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (profileUsername.isNotBlank()) {
                        Text(
                            text = "@$profileUsername",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    }
                    if (profileBio.isNotBlank()) {
                        Text(
                            text = profileBio,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // PROFILE Section
            ProfileSectionContainer(title = "Profile") {
                ProfileOptionRow(
                    icon = Icons.Default.Edit,
                    iconBg = MaterialTheme.colorScheme.surfaceVariant,
                    iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
                    title = "Edit Profile",
                    subtitle = "Name, photo & bio",
                    onClick = onNavigateToEditProfile
                )

                ProfileSwitchRow(
                    icon = Icons.Default.ShowChart,
                    iconBg = HushroomPresenceContainer,
                    iconTint = HushroomOnPresenceContainer,
                    title = "Active Status",
                    subtitle = "Show when you're around",
                    checked = activeStatusEnabled,
                    onCheckedChange = { toggleActiveStatus(it) }
                )
            }

            // SOCIAL Section
            ProfileSectionContainer(title = "Social") {
                ProfileOptionRow(
                    icon = Icons.Default.Group,
                    iconBg = MaterialTheme.colorScheme.surfaceVariant,
                    iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
                    title = "Friends",
                    count = friendCount,
                    onClick = onNavigateToFriends
                )

                ProfileOptionRow(
                    icon = Icons.Default.PersonAdd,
                    iconBg = MaterialTheme.colorScheme.secondaryContainer,
                    iconTint = MaterialTheme.colorScheme.onSecondaryContainer,
                    title = "Friend Requests",
                    count = pendingRequestCount,
                    onClick = onNavigateToFriendRequests
                )

                ProfileOptionRow(
                    icon = Icons.Default.Star,
                    iconBg = MaterialTheme.colorScheme.tertiaryContainer,
                    iconTint = MaterialTheme.colorScheme.onTertiaryContainer,
                    title = "Close Friends",
                    count = closeFriendCount,
                    onClick = onNavigateToCloseFriends
                )

                ProfileOptionRow(
                    icon = Icons.Default.PersonSearch,
                    iconBg = HushroomPresenceContainer,
                    iconTint = HushroomOnPresenceContainer,
                    title = "Add Friends",
                    onClick = onNavigateToAddFriends
                )

                ProfileOptionRow(
                    icon = Icons.Default.Block,
                    iconBg = MaterialTheme.colorScheme.surfaceContainerHighest,
                    iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                    title = "Blocked Users",
                    onClick = onNavigateToBlockedUsers
                )
            }

            // SETTINGS Section
            ProfileSectionContainer(title = "Settings") {
                // Privacy & Safety Card Accordion
                ProfileOptionRow(
                    icon = Icons.Default.Shield,
                    iconBg = MaterialTheme.colorScheme.surfaceVariant,
                    iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
                    title = "Privacy & Safety",
                    showChevron = false,
                    rightContent = {
                        Icon(
                            if (privacyExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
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
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column {
                            Text("Who can send me friend requests", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                            listOf("everyone" to "Everyone", "fof" to "Friends of friends", "nobody" to "Nobody").forEach { (key, label) ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().clickable { frPrivacy = key }.padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(selected = frPrivacy == key, onClick = { frPrivacy = key }, colors = RadioButtonDefaults.colors(selectedColor = MaterialTheme.colorScheme.primary))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                                }
                            }
                        }

                        Column {
                            Text("Who can see my active status", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                            listOf("everyone" to "Everyone", "friends" to "Friends", "nobody" to "Nobody").forEach { (key, label) ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().clickable { asPrivacy = key }.padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(selected = asPrivacy == key, onClick = { asPrivacy = key }, colors = RadioButtonDefaults.colors(selectedColor = MaterialTheme.colorScheme.primary))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Read receipts", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                                Text("Others see when you've read their message", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(checked = readReceipts, onCheckedChange = { readReceipts = it })
                        }
                    }
                }

                // Account & Security Accordion
                ProfileOptionRow(
                    icon = Icons.Default.Lock,
                    iconBg = MaterialTheme.colorScheme.secondaryContainer,
                    iconTint = MaterialTheme.colorScheme.onSecondaryContainer,
                    title = "Account & Security",
                    showChevron = false,
                    rightContent = {
                        Icon(
                            if (securityExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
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
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Email", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(maskEmail(profileEmail), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Phone", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(maskPhone(profilePhone), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                        }

                        ProfileOptionRow(
                            icon = Icons.Default.Lock,
                            iconBg = MaterialTheme.colorScheme.surfaceVariant,
                            iconTint = MaterialTheme.colorScheme.primary,
                            title = "Change password",
                            onClick = { Toast.makeText(context, "A password reset link will be sent to your email", Toast.LENGTH_SHORT).show() }
                        )

                        ProfileOptionRow(
                            icon = Icons.Default.Edit,
                            iconBg = MaterialTheme.colorScheme.surfaceVariant,
                            iconTint = MaterialTheme.colorScheme.primary,
                            title = "Change email",
                            onClick = { Toast.makeText(context, "Email change coming soon", Toast.LENGTH_SHORT).show() }
                        )
                    }
                }

                ProfileOptionRow(
                    icon = Icons.Default.Notifications,
                    iconBg = MaterialTheme.colorScheme.surfaceContainerHighest,
                    iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                    title = "Notifications",
                    subtitle = "coming soon",
                    onClick = { }
                )
            }

            // SUPPORT Section
            ProfileSectionContainer(title = "Support") {
                ProfileOptionRow(
                    icon = Icons.AutoMirrored.Filled.Help,
                    iconBg = MaterialTheme.colorScheme.surfaceVariant,
                    iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
                    title = "Help & FAQ",
                    onClick = { openWebLink("https://hushroom.app/help") }
                )

                ProfileOptionRow(
                    icon = Icons.Default.ReportProblem,
                    iconBg = MaterialTheme.colorScheme.secondaryContainer,
                    iconTint = MaterialTheme.colorScheme.onSecondaryContainer,
                    title = "Report a Problem",
                    onClick = {
                        try {
                            val intent = Intent(Intent.ACTION_SENDTO).apply {
                                data = Uri.parse("mailto:support@hushroom.app")
                                putExtra(Intent.EXTRA_SUBJECT, "Problem Report")
                            }
                            context.startActivity(intent)
                        } catch (_: Exception) {
                            Toast.makeText(context, "Contact support@hushroom.app", Toast.LENGTH_SHORT).show()
                        }
                    }
                )

                ProfileOptionRow(
                    icon = Icons.Default.Share,
                    iconBg = MaterialTheme.colorScheme.tertiaryContainer,
                    iconTint = MaterialTheme.colorScheme.onTertiaryContainer,
                    title = "Share Hushroom",
                    onClick = shareApp
                )

                ProfileOptionRow(
                    icon = Icons.Default.Description,
                    iconBg = MaterialTheme.colorScheme.surfaceContainerHighest,
                    iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                    title = "Terms of Service",
                    onClick = { openWebLink("https://hushroom.app/terms") }
                )

                ProfileOptionRow(
                    icon = Icons.Default.Shield,
                    iconBg = MaterialTheme.colorScheme.surfaceContainerHighest,
                    iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                    title = "Privacy Policy",
                    onClick = { openWebLink("https://hushroom.app/privacy") }
                )
            }

            // ACCOUNT ACTIONS Section
            ProfileSectionContainer(title = "Account Actions") {
                ProfileOptionRow(
                    icon = Icons.Default.PauseCircle,
                    iconBg = MaterialTheme.colorScheme.secondaryContainer,
                    iconTint = MaterialTheme.colorScheme.onSecondaryContainer,
                    title = "Pause Account",
                    onClick = { showPauseDialog = true }
                )

                ProfileOptionRow(
                    icon = Icons.Default.Delete,
                    iconBg = MaterialTheme.colorScheme.errorContainer,
                    iconTint = MaterialTheme.colorScheme.onErrorContainer,
                    title = "Delete Account",
                    onClick = { showDeleteDialog = true }
                )

                ProfileOptionRow(
                    icon = Icons.AutoMirrored.Filled.ExitToApp,
                    iconBg = MaterialTheme.colorScheme.errorContainer,
                    iconTint = MaterialTheme.colorScheme.onErrorContainer,
                    title = "Log Out",
                    showChevron = false,
                    onClick = { showLogoutDialog = true }
                )
            }

            // Footer
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Hushroom v1.0.0",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                )
                Text(
                    text = "Made with care for private spaces",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                    fontSize = 10.sp
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
fun ProfileSectionContainer(
    title: String,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(start = 4.dp)
        )

        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(20.dp)
        ) {
            Column(
                modifier = Modifier.padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                content()
            }
        }
    }
}

@Composable
fun ProfileOptionRow(
    icon: ImageVector,
    iconBg: Color,
    iconTint: Color,
    title: String,
    subtitle: String? = null,
    count: Int? = null,
    showChevron: Boolean = true,
    rightContent: (@Composable () -> Unit)? = null,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = Color.Transparent
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .background(iconBg, RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(imageVector = icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(18.dp))
                }

                Column {
                    Text(text = title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    if (!subtitle.isNullOrBlank()) {
                        Text(text = subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            if (rightContent != null) {
                rightContent()
            } else {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (count != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = CircleShape
                        ) {
                            Text(
                                text = "$count",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                    if (showChevron) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ProfileSwitchRow(
    icon: ImageVector,
    iconBg: Color,
    iconTint: Color,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color.Transparent
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .background(iconBg, RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(imageVector = icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(18.dp))
                }

                Column {
                    Text(text = title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    Text(text = subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                    checkedTrackColor = MaterialTheme.colorScheme.primary,
                    uncheckedThumbColor = MaterialTheme.colorScheme.outline,
                    uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                )
            )
        }
    }
}
