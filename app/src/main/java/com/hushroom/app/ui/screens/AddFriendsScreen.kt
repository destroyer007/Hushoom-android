package com.hushroom.app.ui.screens

import android.content.Intent
import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.material.icons.filled.Share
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.hushroom.app.HushroomApp
import com.hushroom.app.data.remote.performCancelFriendRequest
import com.hushroom.app.data.model.Contact
import com.hushroom.app.data.model.FriendRequestSendRequest
import com.hushroom.app.data.model.PendingRequestDto
import com.hushroom.app.data.model.SearchUserDto
import com.hushroom.app.data.model.parseUserSearchResponse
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val PAGE_SIZE = 20

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddFriendsScreen(
    onBack: () -> Unit,
    onNavigateToFriendProfile: (userId: String) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val app = HushroomApp.instance
    val apiService = app.apiClient.apiService
    val contactRepo = app.contactRepository

    var searchQuery by remember { mutableStateOf("") }
    val nonFriends = remember { mutableStateListOf<SearchUserDto>() }
    val friends = remember { mutableStateListOf<SearchUserDto>() }
    var hasMore by remember { mutableStateOf(false) }
    var isSearching by remember { mutableStateOf(false) }
    var isLoadingMore by remember { mutableStateOf(false) }
    var hasSearched by remember { mutableStateOf(false) }

    val sentRequests = remember { mutableStateListOf<String>() }
    val sendingIds = remember { mutableStateListOf<String>() }
    val cancellingIds = remember { mutableStateListOf<String>() }

    val pendingRequests = remember { mutableStateListOf<PendingRequestDto>() }
    var pendingLoading by remember { mutableStateOf(true) }
    val actioningIds = remember { mutableStateListOf<String>() }

    val suggestions = remember { mutableStateListOf<SearchUserDto>() }
    var suggestionsLoading by remember { mutableStateOf(true) }

    val unregisteredContacts = remember { mutableStateListOf<Contact>() }
    var contactsLoading by remember { mutableStateOf(true) }

    // Fetch initial idle data: Pending Requests, Suggestions, Unregistered Contacts for Invite
    LaunchedEffect(Unit) {
        // 1. Fetch pending requests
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

        // 2. Fetch device/seed contacts first for cross-referencing
        var contactsList = emptyList<Contact>()
        contactsLoading = true
        try {
            contactsList = contactRepo.getContacts()
            unregisteredContacts.clear()
            unregisteredContacts.addAll(contactsList.filter { !it.isRegistered })
        } catch (e: Exception) {
            // silent fallback
        } finally {
            contactsLoading = false
        }

        // 3. Fetch user suggestions (excluding current friends and logged-in user)
        suggestionsLoading = true
        try {
            val friendUserIds = mutableSetOf<String>()
            val currentUserId = app.sessionManager.currentUser?.id
            if (!currentUserId.isNullOrBlank()) {
                friendUserIds.add(currentUserId)
            }

            try {
                val friendsRes = apiService.getFriends()
                if (friendsRes.isSuccessful && friendsRes.body()?.friends != null) {
                    for (f in friendsRes.body()!!.friends!!) {
                        friendUserIds.add(f.userId)
                    }
                }
            } catch (e: Exception) {
                // ignore
            }

            val res = apiService.searchUsers(query = "a", offset = 0, limit = 15)
            suggestions.clear()
            if (res.isSuccessful && res.body() != null) {
                val parsed = parseUserSearchResponse(res.body())
                val filtered = parsed.nonFriends.filter { user ->
                    user.relationship != "friends" &&
                    !friendUserIds.contains(user.user_id) &&
                    (user.name == null || !friendUserIds.any { fId -> fId.lowercase() == user.name?.lowercase() })
                }
                suggestions.addAll(filtered)
            }

            // Also add registered contacts who aren't friends yet as suggestions
            val registeredNotAdded = contactsList.filter { contact ->
                contact.isRegistered &&
                !contact.userId.isNullOrBlank() &&
                !friendUserIds.contains(contact.userId) &&
                suggestions.none { s -> s.user_id == contact.userId }
            }
            for (c in registeredNotAdded) {
                suggestions.add(
                    SearchUserDto(
                        rawUserId = c.userId!!,
                        rawUsername = c.username ?: c.name.lowercase().replace(" ", "_"),
                        rawName = c.name,
                        profile_pic_url = c.avatarUrl,
                        rawRelationship = "none"
                    )
                )
            }
        } catch (e: Exception) {
            // silent fallback
        } finally {
            suggestionsLoading = false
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
            if (response.isSuccessful && response.body() != null) {
                val parsed = parseUserSearchResponse(response.body())
                nonFriends.clear()
                nonFriends.addAll(parsed.nonFriends)
                friends.clear()
                friends.addAll(parsed.friends)
                hasMore = parsed.hasMore
            } else {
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

    val handleCancelRequest: (String) -> Unit = { userId ->
        if (!cancellingIds.contains(userId)) {
            scope.launch {
                cancellingIds.add(userId)
                try {
                    val res = apiService.performCancelFriendRequest(userId)
                    if (res.isSuccessful || res.code() == 200 || res.code() == 204) {
                        sentRequests.remove(userId)

                        val nfIdx = nonFriends.indexOfFirst { it.user_id == userId }
                        if (nfIdx != -1) {
                            val existing = nonFriends[nfIdx]
                            nonFriends[nfIdx] = SearchUserDto(
                                rawUserId = existing.user_id,
                                rawUsername = existing.username,
                                rawName = existing.name,
                                profile_pic_url = existing.profile_pic_url,
                                rawRelationship = "none"
                            )
                        }

                        val sugIdx = suggestions.indexOfFirst { it.user_id == userId }
                        if (sugIdx != -1) {
                            val existing = suggestions[sugIdx]
                            suggestions[sugIdx] = SearchUserDto(
                                rawUserId = existing.user_id,
                                rawUsername = existing.username,
                                rawName = existing.name,
                                profile_pic_url = existing.profile_pic_url,
                                rawRelationship = "none"
                            )
                        }

                        Toast.makeText(context, "Friend request cancelled", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, "Could not cancel request", Toast.LENGTH_SHORT).show()
                    }
                } catch (e: Exception) {
                    Toast.makeText(context, "Network error: ${e.message}", Toast.LENGTH_SHORT).show()
                } finally {
                    cancellingIds.remove(userId)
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
                        // Section: SEARCH RESULTS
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
                                val isCancelling = user.user_id.isNotBlank() && cancellingIds.contains(user.user_id)
                                val isAlreadyFriend = user.relationship == "friends"
                                val isPendingReceived = user.relationship == "pending_received"

                                SearchUserRow(
                                    user = user,
                                    isSending = isSending,
                                    isCancelling = isCancelling,
                                    isRequested = isRequested,
                                    isAlreadyFriend = isAlreadyFriend,
                                    isPendingReceived = isPendingReceived,
                                    onSendRequest = { handleSendRequest(user.user_id) },
                                    onCancelRequest = { handleCancelRequest(user.user_id) },
                                    onUserClick = { if (user.user_id.isNotBlank()) onNavigateToFriendProfile(user.user_id) }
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

                        // Section: ALREADY FRIENDS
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
                                    onSendRequest = {},
                                    onUserClick = { if (user.user_id.isNotBlank()) onNavigateToFriendProfile(user.user_id) }
                                )
                            }
                        }
                    }
                }
            } else {
                // Default Mode when opening Add Friends: Pending Requests -> Suggestions -> Invite to Hushroom
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // -------------------------------------------------------------
                    // 1. PENDING REQUESTS
                    // -------------------------------------------------------------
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
                                    .padding(vertical = 16.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = PrimaryElectricPurple, modifier = Modifier.size(24.dp))
                            }
                        }
                    } else if (pendingRequests.isEmpty()) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(SurfaceContainer.copy(alpha = 0.5f))
                                    .padding(14.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "No pending friend requests",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = OnSurfaceVariant.copy(alpha = 0.7f)
                                )
                            }
                        }
                    } else {
                        val uniquePending = pendingRequests.distinctBy { it.request_id }
                        items(uniquePending, key = { "pending_${it.request_id}" }) { req ->
                            val isActioning = actioningIds.contains(req.request_id)
                            PendingRequestRow(
                                request = req,
                                isActioning = isActioning,
                                onAccept = { handleAction(req.request_id, "accept") },
                                onDeny = { handleAction(req.request_id, "reject") },
                                onUserClick = { req.from_user_id?.let { id -> onNavigateToFriendProfile(id) } }
                            )
                        }
                    }

                    // -------------------------------------------------------------
                    // 2. SUGGESTIONS
                    // -------------------------------------------------------------
                    item {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "SUGGESTIONS",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = OnSurfaceVariant,
                            letterSpacing = 0.8.sp,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    }

                    if (suggestionsLoading) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 16.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = PrimaryElectricPurple, modifier = Modifier.size(24.dp))
                            }
                        }
                    } else if (suggestions.isEmpty()) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(SurfaceContainer.copy(alpha = 0.5f))
                                    .padding(14.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "No suggestions right now",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = OnSurfaceVariant.copy(alpha = 0.7f)
                                )
                            }
                        }
                    } else {
                        itemsIndexed(
                            suggestions,
                            key = { index, user -> if (user.user_id.isNotBlank()) "sug_${user.user_id}" else "sug_idx_$index" }
                        ) { _, user ->
                            val isRequested = (user.user_id.isNotBlank() && sentRequests.contains(user.user_id)) || user.relationship == "pending_sent"
                            val isSending = user.user_id.isNotBlank() && sendingIds.contains(user.user_id)
                            val isCancelling = user.user_id.isNotBlank() && cancellingIds.contains(user.user_id)
                            val isAlreadyFriend = user.relationship == "friends"
                            val isPendingReceived = user.relationship == "pending_received"

                            SearchUserRow(
                                user = user,
                                isSending = isSending,
                                isCancelling = isCancelling,
                                isRequested = isRequested,
                                isAlreadyFriend = isAlreadyFriend,
                                isPendingReceived = isPendingReceived,
                                onSendRequest = { handleSendRequest(user.user_id) },
                                onCancelRequest = { handleCancelRequest(user.user_id) },
                                onUserClick = { if (user.user_id.isNotBlank()) onNavigateToFriendProfile(user.user_id) }
                            )
                        }
                    }

                    // -------------------------------------------------------------
                    // 3. INVITE TO HUSHROOM
                    // -------------------------------------------------------------
                    item {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "INVITE TO HUSHROOM",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = OnSurfaceVariant,
                            letterSpacing = 0.8.sp,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    }

                    // Share Link Banner
                    item {
                        InviteBannerCard(
                            onShare = {
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, "Join me on Hushroom — where presence matters! https://hushroom.com/invite")
                                }
                                context.startActivity(Intent.createChooser(shareIntent, "Invite Friends to Hushroom"))
                            }
                        )
                    }

                    if (contactsLoading) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 16.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = PrimaryElectricPurple, modifier = Modifier.size(24.dp))
                            }
                        }
                    } else {
                        val uniqueUnregistered = unregisteredContacts.distinctBy { it.id }
                        items(
                            items = uniqueUnregistered,
                            key = { "invite_${it.id}" }
                        ) { contact ->
                            InviteContactRow(
                                contact = contact,
                                onInvite = {
                                    try {
                                        val smsIntent = Intent(Intent.ACTION_SENDTO).apply {
                                            data = Uri.parse("smsto:${contact.phone}")
                                            putExtra("sms_body", "Join me on Hushroom — where presence matters! https://hushroom.com/invite")
                                        }
                                        context.startActivity(smsIntent)
                                    } catch (e: Exception) {
                                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, "Join me on Hushroom — where presence matters! https://hushroom.com/invite")
                                        }
                                        context.startActivity(Intent.createChooser(shareIntent, "Invite ${contact.name}"))
                                    }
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
fun SearchUserRow(
    user: SearchUserDto,
    isSending: Boolean,
    isCancelling: Boolean = false,
    isRequested: Boolean,
    isAlreadyFriend: Boolean,
    isPendingReceived: Boolean,
    onSendRequest: () -> Unit,
    onCancelRequest: () -> Unit = {},
    onUserClick: () -> Unit = {}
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
                .border(1.dp, PrimaryElectricPurple.copy(alpha = 0.4f), CircleShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { onUserClick() },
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

        Column(
            modifier = Modifier
                .weight(1f)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { onUserClick() }
        ) {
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
            isSending || isCancelling -> {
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
                    onClick = onCancelRequest,
                    shape = RoundedCornerShape(20.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = ErrorNeon
                    ),
                    border = androidx.compose.foundation.BorderStroke(1.dp, ErrorNeon.copy(alpha = 0.6f))
                ) {
                    Text("Cancel Request", fontSize = 12.sp, fontWeight = FontWeight.Medium)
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
    onDeny: () -> Unit,
    onUserClick: () -> Unit = {}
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
                .border(1.dp, PrimaryElectricPurple.copy(alpha = 0.4f), CircleShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { onUserClick() },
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

        Column(
            modifier = Modifier
                .weight(1f)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { onUserClick() }
        ) {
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

@Composable
fun InviteBannerCard(
    onShare: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(SurfaceContainer)
            .border(1.dp, PrimaryElectricPurple.copy(alpha = 0.3f), RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(PrimaryElectricPurple.copy(alpha = 0.15f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Default.Share,
                contentDescription = null,
                tint = PrimaryElectricPurple,
                modifier = Modifier.size(22.dp)
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Share Invite Link",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = OnSurface
            )
            Text(
                text = "Invite friends via SMS, WhatsApp, or Socials",
                style = MaterialTheme.typography.bodySmall,
                color = OnSurfaceVariant
            )
        }

        Spacer(modifier = Modifier.width(8.dp))

        Button(
            onClick = onShare,
            shape = RoundedCornerShape(20.dp),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = PrimaryElectricPurple,
                contentColor = SurfaceBackground
            )
        ) {
            Text("Share", fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun InviteContactRow(
    contact: Contact,
    onInvite: () -> Unit
) {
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
                .border(1.dp, OutlineColor, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (!contact.avatarUrl.isNullOrBlank()) {
                AsyncImage(
                    model = contact.avatarUrl,
                    contentDescription = contact.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Text(
                    text = contact.name.take(1).uppercase(),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = SecondaryCyan
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = contact.name,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = OnSurface
            )
            Text(
                text = contact.phone,
                style = MaterialTheme.typography.bodySmall,
                color = OnSurfaceVariant
            )
        }

        OutlinedButton(
            onClick = onInvite,
            shape = RoundedCornerShape(20.dp),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
            colors = ButtonDefaults.outlinedButtonColors(
                contentColor = SecondaryCyan
            ),
            border = androidx.compose.foundation.BorderStroke(1.dp, SecondaryCyan.copy(alpha = 0.6f))
        ) {
            Icon(
                Icons.Default.Share,
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                tint = SecondaryCyan
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text("Invite", fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
}
