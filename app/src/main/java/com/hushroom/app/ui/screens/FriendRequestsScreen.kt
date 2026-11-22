package com.hushroom.app.ui.screens

import android.widget.Toast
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hushroom.app.HushroomApp
import com.hushroom.app.data.model.PendingRequestDto
import com.hushroom.app.data.remote.performCancelFriendRequest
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
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FriendRequestsScreen(
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val apiService = HushroomApp.instance.apiClient.apiService

    var selectedTab by remember { mutableIntStateOf(0) } // 0: Received, 1: Sent
    val receivedRequests = remember { mutableStateListOf<PendingRequestDto>() }
    val sentRequests = remember { mutableStateListOf<PendingRequestDto>() }
    var isLoading by remember { mutableStateOf(true) }
    val actioningIds = remember { mutableStateListOf<String>() }

    val loadRequests: () -> Unit = {
        scope.launch {
            isLoading = true
            try {
                val recRes = apiService.getPendingFriendRequests()
                if (recRes.isSuccessful && recRes.body()?.data != null) {
                    receivedRequests.clear()
                    receivedRequests.addAll(recRes.body()!!.data!!)
                }

                val sentRes = apiService.getSentFriendRequests()
                if (sentRes.isSuccessful && sentRes.body()?.data != null) {
                    sentRequests.clear()
                    sentRequests.addAll(sentRes.body()!!.data!!)
                }
            } catch (_: Exception) {
            } finally {
                isLoading = false
            }
        }
    }

    LaunchedEffect(Unit) {
        loadRequests()
    }

    val handleAction: (String, String) -> Unit = { requestId, action ->
        scope.launch {
            actioningIds.add(requestId)
            try {
                val res = apiService.respondFriendRequest(requestId, action)
                if (res.isSuccessful) {
                    receivedRequests.removeAll { it.request_id == requestId }
                    val msg = if (action == "accept") "Friend request accepted!" else "Request declined"
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "Could not respond to request", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                Toast.makeText(context, "Network error: ${e.message}", Toast.LENGTH_SHORT).show()
            } finally {
                actioningIds.remove(requestId)
            }
        }
    }

    val handleCancelSent: (PendingRequestDto) -> Unit = { req ->
        val targetId = req.from_user_id ?: req.username ?: ""
        val reqId = req.request_id
        if (targetId.isNotBlank()) {
            scope.launch {
                actioningIds.add(reqId)
                try {
                    val res = apiService.performCancelFriendRequest(targetId)
                    if (res.isSuccessful) {
                        sentRequests.removeAll { it.request_id == reqId }
                        Toast.makeText(context, "Friend request cancelled", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, "Could not cancel request", Toast.LENGTH_SHORT).show()
                    }
                } catch (e: Exception) {
                    Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
                } finally {
                    actioningIds.remove(reqId)
                }
            }
        }
    }

    Scaffold(
        containerColor = SurfaceBackground,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        "Friend Requests",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = OnSurface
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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // ── Segmented Toggle Tabs ──
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(com.hushroom.app.ui.theme.GlassSurfaceFill)
                    .border(1.dp, com.hushroom.app.ui.theme.GlassBorderStroke, RoundedCornerShape(24.dp))
                    .padding(5.dp)
            ) {
                // Received Tab
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(20.dp))
                        .background(if (selectedTab == 0) PrimaryElectricPurple.copy(alpha = 0.15f) else Color.Transparent)
                        .border(
                            1.dp,
                            if (selectedTab == 0) com.hushroom.app.ui.theme.GlassBorderStroke else Color.Transparent,
                            RoundedCornerShape(20.dp)
                        )
                        .clickable { selectedTab = 0 }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Received",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (selectedTab == 0) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (selectedTab == 0) PrimaryElectricPurple else OnSurfaceVariant
                        )
                        if (receivedRequests.isNotEmpty()) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(PrimaryElectricPurple)
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "${receivedRequests.size}",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }

                // Sent Tab
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(20.dp))
                        .background(if (selectedTab == 1) PrimaryElectricPurple.copy(alpha = 0.15f) else Color.Transparent)
                        .border(
                            1.dp,
                            if (selectedTab == 1) com.hushroom.app.ui.theme.GlassBorderStroke else Color.Transparent,
                            RoundedCornerShape(20.dp)
                        )
                        .clickable { selectedTab = 1 }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Sent",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (selectedTab == 1) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (selectedTab == 1) PrimaryElectricPurple else OnSurfaceVariant
                        )
                        if (sentRequests.isNotEmpty()) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(PrimaryElectricPurple.copy(alpha = 0.6f))
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "${sentRequests.size}",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            if (isLoading) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = PrimaryElectricPurple)
                }
            } else {
                val currentList = if (selectedTab == 0) receivedRequests else sentRequests

                if (currentList.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                if (selectedTab == 0) Icons.Default.PersonAdd else Icons.AutoMirrored.Filled.Send,
                                contentDescription = null,
                                tint = OnSurfaceVariant.copy(alpha = 0.4f),
                                modifier = Modifier.size(44.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = if (selectedTab == 0) "No received friend requests" else "No sent friend requests",
                                style = MaterialTheme.typography.bodyMedium,
                                color = OnSurfaceVariant
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        val uniqueRequests = currentList.distinctBy { it.request_id }
                        items(uniqueRequests, key = { "request_${it.request_id}" }) { req ->
                            val isProcessing = actioningIds.contains(req.request_id)
                            val name = req.name ?: req.username ?: "User"
                            val handle = req.username?.let { "@$it" } ?: ""

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(com.hushroom.app.ui.theme.GlassSurfaceFill)
                                    .border(1.dp, com.hushroom.app.ui.theme.GlassBorderStroke, RoundedCornerShape(18.dp))
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(CircleShape)
                                        .background(PrimaryElectricPurple.copy(alpha = 0.12f))
                                        .border(1.dp, com.hushroom.app.ui.theme.GlassBorderStroke, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = name.take(1).uppercase(),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = PrimaryElectricPurple
                                    )
                                }

                                Spacer(modifier = Modifier.width(14.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = OnSurface
                                    )
                                    if (handle.isNotEmpty()) {
                                        Text(
                                            text = handle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = OnSurfaceVariant
                                        )
                                    }
                                }

                                if (isProcessing) {
                                    CircularProgressIndicator(
                                        color = PrimaryElectricPurple,
                                        modifier = Modifier.size(24.dp),
                                        strokeWidth = 2.dp
                                    )
                                } else if (selectedTab == 0) {
                                    // Received Request Actions: Accept / Reject
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = { handleAction(req.request_id, "accept") },
                                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                            shape = RoundedCornerShape(14.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = PrimaryElectricPurple,
                                                contentColor = Color.White
                                            )
                                        ) {
                                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Accept", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                        }

                                        OutlinedButton(
                                            onClick = { handleAction(req.request_id, "reject") },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                            shape = RoundedCornerShape(14.dp),
                                            border = androidx.compose.foundation.BorderStroke(1.dp, ErrorNeon.copy(alpha = 0.4f)),
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                contentColor = ErrorNeon
                                            )
                                        ) {
                                            Icon(Icons.Default.Clear, contentDescription = null, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                } else {
                                    // Sent Request Action: Cancel Request
                                    OutlinedButton(
                                        onClick = { handleCancelSent(req) },
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                        shape = RoundedCornerShape(14.dp),
                                        border = androidx.compose.foundation.BorderStroke(1.dp, ErrorNeon.copy(alpha = 0.4f)),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            contentColor = ErrorNeon
                                        )
                                    ) {
                                        Icon(Icons.Default.Clear, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Cancel", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
