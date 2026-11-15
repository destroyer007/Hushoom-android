package com.hushroom.app.ui.screens

import android.util.Log
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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

import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.hushroom.app.HushroomApp
import com.hushroom.app.data.model.FriendRequestSendRequest
import com.hushroom.app.data.model.PendingRequestDto
import com.hushroom.app.data.model.SearchUserDto
import com.hushroom.app.data.model.parseUserSearchResponse
import com.hushroom.app.ui.theme.OnSurface
import com.hushroom.app.ui.theme.OnSurfaceVariant
import com.hushroom.app.ui.theme.OutlineColor
import com.hushroom.app.ui.theme.PrimaryElectricPurple
import com.hushroom.app.ui.theme.SecondaryCyan
import com.hushroom.app.ui.theme.SurfaceBackground
import com.hushroom.app.ui.theme.SurfaceContainer
import com.hushroom.app.ui.theme.SurfaceContainerHigh
import com.hushroom.app.ui.theme.TertiaryNeonGreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val PAGE_SIZE = 20

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddFriendsScreen(
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val apiService = HushroomApp.instance.apiClient.apiService

    var searchQuery by remember { mutableStateOf("") }
    val nonFriends = remember { mutableStateListOf<SearchUserDto>() }
    val friends = remember { mutableStateListOf<SearchUserDto>() }
    var hasMore by remember { mutableStateOf(false) }
    var isSearching by remember { mutableStateOf(false) }
    var isLoadingMore by remember { mutableStateOf(false) }
    var hasSearched by remember { mutableStateOf(false) }

    val sentRequests = remember { mutableStateListOf<String>() }
    val sendingIds = remember { mutableStateListOf<String>() }

    val pendingRequests = remember { mutableStateListOf<PendingRequestDto>() }
    var pendingLoading by remember { mutableStateOf(true) }
    val actioningIds = remember { mutableStateListOf<String>() }

    // Fetch pending requests on initial launch
    LaunchedEffect(Unit) {
        pendingLoading = true
        try {
            val response = apiService.getPendingFriendRequests()
            if (response.isSuccessful && response.body()?.data != null) {
                pendingRequests.clear()
                pendingRequests.addAll(response.body()!!.data!!)
            }
        } catch (e: Exception) {
            // silent fallback
        } finally {
            pendingLoading = false
        }
    }

    // Debounced search effect
    LaunchedEffect(searchQuery) {
        val q = searchQuery.trim().removePrefix("@")
        if (q.isEmpty()) {
            nonFriends.clear()
            friends.clear()
            hasMore = false
            hasSearched = false
            isSearching = false
            return@LaunchedEffect
        }

        isSearching = true
        delay(300) // 300ms debounce

        Log.d("AddFriendsSearch", "Executing search query: '$q'")
        try {
            val response = apiService.searchUsers(query = q, offset = 0, limit = PAGE_SIZE)
            Log.d("AddFriendsSearch", "Search response code: ${response.code()}")
            if (response.isSuccessful && response.body() != null) {
                val parsed = parseUserSearchResponse(response.body())
                Log.d("AddFriendsSearch", "Search results parsed - nonFriends: ${parsed.nonFriends.size}, friends: ${parsed.friends.size}, hasMore: ${parsed.hasMore}")
                nonFriends.clear()
                nonFriends.addAll(parsed.nonFriends)
                friends.clear()
                friends.addAll(parsed.friends)
                hasMore = parsed.hasMore
            } else {
                Log.e("AddFriendsSearch", "Search unsuccessful: ${response.errorBody()?.string()}")
                nonFriends.clear()
                friends.clear()
                hasMore = false
            }
        } catch (e: Exception) {
            Log.e("AddFriendsSearch", "Search error for '$q'", e)
            nonFriends.clear()
            friends.clear()
            hasMore = false
        } finally {
            isSearching = false
            hasSearched = true
        }
    }

    val loadMore: () -> Unit = {
        val q = searchQuery.trim().removePrefix("@")
        if (!isLoadingMore && hasMore && q.isNotBlank()) {
            scope.launch {
                isLoadingMore = true
                try {
                    val response = apiService.searchUsers(
                        query = q,
                        offset = nonFriends.size,
                        limit = PAGE_SIZE
                    )
                    if (response.isSuccessful && response.body() != null) {
                        val parsed = parseUserSearchResponse(response.body())
                        nonFriends.addAll(parsed.nonFriends)
                        hasMore = parsed.hasMore
                    }
                } catch (e: Exception) {
                    Log.e("AddFriendsSearch", "LoadMore error", e)
                } finally {
                    isLoadingMore = false
                }
            }
        }
    }

    val handleSendRequest: (String) -> Unit = { userId ->
        if (!sentRequests.contains(userId) && !sendingIds.contains(userId)) {
            scope.launch {
                sendingIds.add(userId)
                try {
                    val res = apiService.sendFriendRequest(FriendRequestSendRequest(toUserId = userId))
                    if (res.isSuccessful || res.code() == 409 || res.code() == 400) {
                        sentRequests.add(userId)
                        Toast.makeText(context, "Friend request sent!", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, "Could not send request", Toast.LENGTH_SHORT).show()
                    }
                } catch (e: Exception) {
                    Toast.makeText(context, "Network error: ${e.message}", Toast.LENGTH_SHORT).show()
                } finally {
                    sendingIds.remove(userId)
                }
            }
        }
    }

    val handleAction: (String, String) -> Unit = { requestId, action ->
        scope.launch {
            actioningIds.add(requestId)
            try {
                val res = apiService.respondFriendRequest(requestId, action)
                if (res.isSuccessful) {
                    pendingRequests.removeAll { it.request_id == requestId }
                    Toast.makeText(
                        context,
                        if (action == "accept") "Friend request accepted!" else "Request declined",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            } catch (e: Exception) {
                // keep row
            } finally {
                actioningIds.remove(requestId)
            }
        }
    }

    val isSearchMode = searchQuery.trim().isNotEmpty()

    Scaffold(
        containerColor = SurfaceBackground,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        "ADD FRIENDS",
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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Search Input Field
            Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search by name or @username...", color = OnSurfaceVariant) },
                    leadingIcon = {
                        Icon(
                            Icons.Default.Search,
                            contentDescription = null,
                            tint = PrimaryElectricPurple
                        )
                    },
                    trailingIcon = {
                        if (isSearching) {
                            CircularProgressIndicator(
                                color = PrimaryElectricPurple,
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp
                            )
                        } else if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(
                                    Icons.Default.Clear,
                                    contentDescription = "Clear",
                                    tint = OnSurfaceVariant
                                )
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = PrimaryElectricPurple,
                        unfocusedBorderColor = OutlineColor,
                        focusedContainerColor = SurfaceContainer,
                        unfocusedContainerColor = SurfaceContainer,
                        focusedTextColor = OnSurface,
                        unfocusedTextColor = OnSurface
                    )
                )
            }

            if (isSearchMode) {
                // Search Results Mode
                if (isSearching && nonFriends.isEmpty() && friends.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = PrimaryElectricPurple)
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Section 1: Suggested People (nonFriends)
                        item {
                            Text(
                                text = "SUGGESTED PEOPLE",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = OnSurfaceVariant,
                                letterSpacing = 0.8.sp,
                                modifier = Modifier.padding(vertical = 4.dp)
                            )
                        }

                        if (nonFriends.isEmpty() && hasSearched) {
                            item {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 16.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "No new people found",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = OnSurfaceVariant
                                    )
                                }
                            }
                        } else {
                            itemsIndexed(nonFriends, key = { index, user -> if (user.user_id.isNotBlank()) "nf_${user.user_id}" else "nf_idx_$index" }) { _, user ->
                                val isRequested = (user.user_id.isNotBlank() && sentRequests.contains(user.user_id)) || user.relationship == "pending_sent"
                                val isSending = user.user_id.isNotBlank() && sendingIds.contains(user.user_id)
                                val isAlreadyFriend = user.relationship == "friends"
                                val isPendingReceived = user.relationship == "pending_received"

                                SearchUserRow(
                                    user = user,
                                    isSending = isSending,
                                    isRequested = isRequested,
                                    isAlreadyFriend = isAlreadyFriend,
                                    isPendingReceived = isPendingReceived,
                                    onSendRequest = { handleSendRequest(user.user_id) }
                                )
                            }

                            if (hasMore) {
                                item {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 8.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (isLoadingMore) {
                                            CircularProgressIndicator(
                                                color = PrimaryElectricPurple,
                                                modifier = Modifier.size(24.dp)
                                            )
                                        } else {
                                            OutlinedButton(
                                                onClick = loadMore,
                                                shape = RoundedCornerShape(20.dp),
                                                colors = ButtonDefaults.outlinedButtonColors(
                                                    contentColor = PrimaryElectricPurple
                                                )
                                            ) {
                                                Text("View More", fontWeight = FontWeight.SemiBold)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Section 2: Already Friends
                        if (friends.isNotEmpty()) {
                            item {
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = "ALREADY FRIENDS",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = OnSurfaceVariant,
                                    letterSpacing = 0.8.sp,
                                    modifier = Modifier.padding(vertical = 4.dp)
                                )
                            }

                            itemsIndexed(friends, key = { index, user -> if (user.user_id.isNotBlank()) "fr_${user.user_id}" else "fr_idx_$index" }) { _, user ->
                                SearchUserRow(
                                    user = user,
                                    isSending = false,
                                    isRequested = false,
                                    isAlreadyFriend = true,
                                    isPendingReceived = false,
                                    onSendRequest = {}
                                )
                            }
                        }
                    }
                }
            } else {
                // Idle Mode: Pending Friend Requests
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        Text(
                            text = "PENDING REQUESTS",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = OnSurfaceVariant,
                            letterSpacing = 0.8.sp,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    }

                    if (pendingLoading) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 32.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = PrimaryElectricPurple)
                            }
                        }
                    } else if (pendingRequests.isEmpty()) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 32.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(
                                        Icons.Default.PersonAdd,
                                        contentDescription = null,
                                        tint = OnSurfaceVariant.copy(alpha = 0.4f),
                                        modifier = Modifier.size(48.dp)
                                    )
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Text(
                                        text = "No pending requests",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = OnSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "Search by username above to find & add friends!",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = OnSurfaceVariant.copy(alpha = 0.7f)
                                    )
                                }
                            }
                        }
                    } else {
                        items(pendingRequests, key = { it.request_id }) { req ->
                            val isActioning = actioningIds.contains(req.request_id)
                            PendingRequestRow(
                                request = req,
                                isActioning = isActioning,
                                onAccept = { handleAction(req.request_id, "accept") },
                                onDeny = { handleAction(req.request_id, "reject") }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SearchUserRow(
    user: SearchUserDto,
    isSending: Boolean,
    isRequested: Boolean,
    isAlreadyFriend: Boolean,
    isPendingReceived: Boolean,
    onSendRequest: () -> Unit
) {
    val name = user.name.takeIf { !it.isNullOrBlank() } ?: user.username
    val handle = "@${user.username}"

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(SurfaceContainer)
            .border(1.dp, OutlineColor, RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Thumbnail avatar
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(SurfaceContainerHigh)
                .border(1.dp, PrimaryElectricPurple.copy(alpha = 0.4f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (!user.profile_pic_url.isNullOrBlank()) {
                AsyncImage(
                    model = user.profile_pic_url,
                    contentDescription = name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Text(
                    text = name.take(1).uppercase(),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = PrimaryElectricPurple
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = name,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = OnSurface
            )
            Text(
                text = handle,
                style = MaterialTheme.typography.bodySmall,
                color = SecondaryCyan
            )
        }

        when {
            isSending -> {
                CircularProgressIndicator(
                    color = PrimaryElectricPurple,
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp
                )
            }
            isAlreadyFriend -> {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(TertiaryNeonGreen.copy(alpha = 0.15f))
                        .border(1.dp, TertiaryNeonGreen.copy(alpha = 0.4f), RoundedCornerShape(20.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.Check,
                            contentDescription = null,
                            tint = TertiaryNeonGreen,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            "Friends",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = TertiaryNeonGreen
                        )
                    }
                }
            }
            isRequested -> {
                OutlinedButton(
                    onClick = {},
                    enabled = false,
                    shape = RoundedCornerShape(20.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        disabledContentColor = OnSurfaceVariant.copy(alpha = 0.6f)
                    )
                ) {
                    Text("Requested", fontSize = 12.sp, fontWeight = FontWeight.Normal)
                }
            }
            isPendingReceived -> {
                Button(
                    onClick = onSendRequest,
                    shape = RoundedCornerShape(20.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SecondaryCyan,
                        contentColor = SurfaceBackground
                    )
                ) {
                    Text("Respond ↑", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
            else -> {
                Button(
                    onClick = onSendRequest,
                    shape = RoundedCornerShape(20.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PrimaryElectricPurple,
                        contentColor = SurfaceBackground
                    )
                ) {
                    Icon(
                        Icons.Default.PersonAdd,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun PendingRequestRow(
    request: PendingRequestDto,
    isActioning: Boolean,
    onAccept: () -> Unit,
    onDeny: () -> Unit
) {
    val name = request.name.takeIf { !it.isNullOrBlank() } ?: request.username ?: "Unknown User"
    val handle = if (!request.username.isNullOrBlank()) "@${request.username}" else ""

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(SurfaceContainer)
            .border(1.dp, OutlineColor, RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(SurfaceContainerHigh)
                .border(1.dp, PrimaryElectricPurple.copy(alpha = 0.4f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (!request.profile_pic_url.isNullOrBlank()) {
                AsyncImage(
                    model = request.profile_pic_url,
                    contentDescription = name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Text(
                    text = name.take(1).uppercase(),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = PrimaryElectricPurple
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = name,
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

        if (isActioning) {
            CircularProgressIndicator(
                color = PrimaryElectricPurple,
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.dp
            )
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(
                    onClick = onAccept,
                    shape = RoundedCornerShape(18.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PrimaryElectricPurple,
                        contentColor = SurfaceBackground
                    )
                ) {
                    Text("Accept", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = onDeny,
                    shape = RoundedCornerShape(18.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = OnSurfaceVariant
                    )
                ) {
                    Text("Deny", fontSize = 12.sp)
                }
            }
        }
    }
}
