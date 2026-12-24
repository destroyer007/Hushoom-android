package com.hushroom.app.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Report
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hushroom.app.HushroomApp
import com.hushroom.app.data.model.MomentDetailsDto
import com.hushroom.app.data.model.ReportMomentRequest
import com.hushroom.app.data.model.SetConnectionFlagRequest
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
import androidx.compose.runtime.collectAsState
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupDetailsScreen(
    momentId: String,
    onBack: () -> Unit,
    onNavigateToFriendProfile: (userId: String) -> Unit,
    onLeaveGroup: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val app = HushroomApp.instance
    val apiService = app.apiClient.apiService
    val socketService = app.socketService
    val onlineUserIds by socketService.onlineUserIds.collectAsState()

    var details by remember { mutableStateOf<MomentDetailsDto?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var isMuted by remember { mutableStateOf(false) }
    var isTogglingMute by remember { mutableStateOf(false) }

    var showReportConfirmDialog by remember { mutableStateOf(false) }
    var showLeaveConfirmDialog by remember { mutableStateOf(false) }

    LaunchedEffect(momentId) {
        isLoading = true
        try {
            val res = apiService.getMomentDetails(momentId)
            if (res.isSuccessful && res.body()?.moment != null) {
                details = res.body()!!.moment!!
                isMuted = details!!.isMuted
            }
        } catch (_: Exception) {
            // fallback empty
        } finally {
            val localGroup = app.sessionManager.getGroupChats().find { it.id == momentId }
            val myUserId = app.sessionManager.currentUser?.id ?: ""
            val myName = app.sessionManager.currentUser?.name ?: app.sessionManager.currentUser?.username ?: "Me"

            val fallbackMembers = if (localGroup != null && localGroup.memberNames.isNotEmpty()) {
                localGroup.memberNames.mapIndexed { idx, name ->
                    val id = localGroup.memberIds.getOrNull(idx) ?: "user_$idx"
                    val isMe = id == myUserId || name == myName
                    com.hushroom.app.data.model.MomentMemberDto(
                        id = id,
                        name = name,
                        username = null,
                        isOnline = isMe,
                        isMe = isMe
                    )
                }
            } else emptyList()

            val currentDetails = details
            if (currentDetails == null && localGroup != null) {
                details = MomentDetailsDto(
                    id = momentId,
                    title = localGroup.title,
                    type = "GROUP",
                    createdAt = null,
                    isMuted = false,
                    members = fallbackMembers
                )
            } else if (currentDetails != null && currentDetails.members.isEmpty() && fallbackMembers.isNotEmpty()) {
                details = currentDetails.copy(members = fallbackMembers)
            }
            isLoading = false
        }
    }

    val handleToggleMute = {
        if (!isTogglingMute) {
            isTogglingMute = true
            val next = !isMuted
            scope.launch {
                try {
                    val res = apiService.setMomentMuted(momentId, SetConnectionFlagRequest(next))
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

    val handleReport = {
        scope.launch {
            try {
                val res = apiService.reportMoment(momentId, ReportMomentRequest())
                if (res.isSuccessful) {
                    Toast.makeText(context, "Report submitted. Thank you.", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "Could not report group", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val handleLeave = {
        scope.launch {
            try {
                val res = apiService.leaveMoment(momentId)
                if (res.isSuccessful) {
                    Toast.makeText(context, "Left group", Toast.LENGTH_SHORT).show()
                    onLeaveGroup()
                } else {
                    Toast.makeText(context, "Could not leave group", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val formattedCreatedDate = remember(details?.createdAt) {
        val ca = details?.createdAt
        if (ca.isNullOrBlank()) ""
        else {
            try {
                val sdfInput = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.getDefault())
                val date = sdfInput.parse(ca)
                if (date != null) {
                    val sdfOutput = SimpleDateFormat("MMM d, yyyy", Locale.getDefault())
                    "Created ${sdfOutput.format(date)}"
                } else "Created $ca"
            } catch (_: Exception) {
                "Created $ca"
            }
        }
    }

    Scaffold(
        containerColor = SurfaceBackground,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        "GROUP INFO",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = OnSurface,
                        letterSpacing = 1.sp
                    )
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
            val title = details?.title ?: "Untitled Group"

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // ── Group Header Card ──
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
                        Box(
                            modifier = Modifier
                                .size(70.dp)
                                .clip(CircleShape)
                                .background(PrimaryElectricPurple.copy(alpha = 0.2f))
                                .border(1.5.dp, PrimaryElectricPurple, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("💬", fontSize = 32.sp)
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = OnSurface
                        )

                        if (formattedCreatedDate.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = formattedCreatedDate,
                                style = MaterialTheme.typography.bodySmall,
                                color = OnSurfaceVariant
                            )
                        }
                    }
                }

                // ── Members Section ──
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "MEMBERS",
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
                                text = "${details?.members?.size ?: 0}",
                                style = MaterialTheme.typography.labelSmall,
                                color = PrimaryElectricPurple,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Surface(
                        color = SurfaceContainer,
                        shape = RoundedCornerShape(16.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, OutlineColor),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(vertical = 4.dp)) {
                            details?.members?.forEachIndexed { index, member ->
                                val memberName = (member.name ?: member.username ?: "User") + if (member.isMe) " (You)" else ""
                                val handle = member.username?.let { "@$it" } ?: ""

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(
                                            enabled = !member.isMe,
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null
                                        ) {
                                            onNavigateToFriendProfile(member.id)
                                        }
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .background(SurfaceContainerHigh)
                                            .border(1.dp, PrimaryElectricPurple.copy(alpha = 0.5f), CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = memberName.take(1).uppercase(),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = PrimaryElectricPurple
                                        )
                                    }

                                    Spacer(modifier = Modifier.width(12.dp))

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = memberName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = OnSurface
                                        )
                                        if (handle.isNotEmpty()) {
                                            Text(
                                                text = handle,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = SecondaryCyan
                                            )
                                        }
                                    }

                                    val isMemberOnline = member.isMe || member.isOnline || (member.id.isNotEmpty() && onlineUserIds.contains(member.id))

                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(if (isMemberOnline) TertiaryNeonGreen else OnSurfaceVariant.copy(alpha = 0.5f))
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (isMemberOnline) "Online" else "Offline",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isMemberOnline) TertiaryNeonGreen else OnSurfaceVariant
                                        )
                                    }

                                    if (!member.isMe) {
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Icon(
                                            Icons.Default.ChevronRight,
                                            contentDescription = null,
                                            tint = OnSurfaceVariant
                                        )
                                    }
                                }

                                if (index < (details?.members?.size ?: 0) - 1) {
                                    HorizontalDivider(color = OutlineColor.copy(alpha = 0.4f))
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
                            icon = Icons.Default.Report,
                            label = "Report Moment",
                            tint = ErrorNeon,
                            isDestructive = true,
                            onClick = { showReportConfirmDialog = true }
                        )

                        HorizontalDivider(color = OutlineColor.copy(alpha = 0.4f))

                        ManagementRow(
                            icon = Icons.AutoMirrored.Filled.ExitToApp,
                            label = "Leave Moment",
                            tint = ErrorNeon,
                            isDestructive = true,
                            onClick = { showLeaveConfirmDialog = true }
                        )
                    }
                }
            }
        }
    }

    // ── Confirmation Dialogs ──
    if (showReportConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showReportConfirmDialog = false },
            title = { Text("Report Moment?") },
            text = { Text("Report this moment for inappropriate content or behavior?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showReportConfirmDialog = false
                        handleReport()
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

    if (showLeaveConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showLeaveConfirmDialog = false },
            title = { Text("Leave Moment?") },
            text = { Text("You'll be removed from this moment. This cannot be undone.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showLeaveConfirmDialog = false
                        handleLeave()
                    }
                ) {
                    Text("Leave", color = ErrorNeon)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLeaveConfirmDialog = false }) {
                    Text("Cancel", color = OnSurface)
                }
            },
            containerColor = SurfaceContainer
        )
    }
}

@Composable
fun ManagementRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: androidx.compose.ui.graphics.Color,
    isDestructive: Boolean = false,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = tint, modifier = Modifier.size(20.dp))
        Text(
            text = label,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (isDestructive) com.hushroom.app.ui.theme.ErrorNeon else com.hushroom.app.ui.theme.OnSurface
        )
    }
}
