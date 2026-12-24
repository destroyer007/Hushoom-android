package com.hushroom.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.hushroom.app.HushroomApp
import com.hushroom.app.data.model.Contact
import com.hushroom.app.data.model.GroupChat
import com.hushroom.app.ui.theme.HushroomOnPresenceContainer
import com.hushroom.app.ui.theme.HushroomPresence
import com.hushroom.app.ui.theme.HushroomPresenceContainer
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class HomeChatItem(
    val id: String,
    val title: String,
    val isGroup: Boolean,
    val contact: Contact? = null,
    val groupChat: GroupChat? = null,
    val avatarUrl: String? = null,
    val isOnline: Boolean = false,
    val lastInteractionTime: Long = 0L,
    val lastMessagePreview: String? = null,
    val subtitleText: String? = null
)

fun formatTimeAgo(timestamp: Long): String {
    if (timestamp <= 0) return ""
    val now = System.currentTimeMillis()
    val diffSec = (now - timestamp) / 1000
    if (diffSec < 60) return "Just now"
    val diffMin = diffSec / 60
    if (diffMin < 60) return "${diffMin}m ago"
    val diffHours = diffMin / 60
    if (diffHours < 24) return "${diffHours}h ago"
    val diffDays = diffHours / 24
    if (diffDays < 7) return "${diffDays}d ago"
    val sdf = SimpleDateFormat("MMM d", Locale.getDefault())
    return sdf.format(Date(timestamp))
}

enum class RoomFilter { ALL, FRIENDS, GROUPS }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onNavigateToChat: (momentId: String, title: String, isGroup: Boolean) -> Unit,
    onNavigateToProfile: () -> Unit,
    onNavigateToAddFriends: () -> Unit = {},
    onNavigateToFriendProfile: (userId: String) -> Unit = {},
    onNavigateToGroupDetails: (momentId: String) -> Unit = {},
    onLogout: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val app = HushroomApp.instance
    val contactRepo = app.contactRepository
    val socketService = app.socketService
    val sessionManager = app.sessionManager

    val onlineUserIds by socketService.onlineUserIds.collectAsState()

    var contacts by remember { mutableStateOf<List<Contact>>(emptyList()) }
    var groupChats by remember { mutableStateOf<List<GroupChat>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf(RoomFilter.ALL) }
    val selectedContacts = remember { mutableStateListOf<Contact>() }

    var showSettingsDialog by remember { mutableStateOf(false) }

    var hasContactsPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_CONTACTS
            ) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        hasContactsPermission = isGranted
        scope.launch {
            isLoading = true
            contacts = contactRepo.getContacts()
            groupChats = contactRepo.getGroupChats()
            isLoading = false
        }
    }

    val refreshData = {
        scope.launch {
            isLoading = true
            contacts = contactRepo.getContacts()
            groupChats = contactRepo.refreshGroupChats()
            isLoading = false
        }
    }

    LaunchedEffect(Unit) {
        if (!hasContactsPermission) {
            permissionLauncher.launch(Manifest.permission.READ_CONTACTS)
        }
        contacts = contactRepo.getContacts()
        groupChats = contactRepo.refreshGroupChats()
        isLoading = false
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                scope.launch {
                    contacts = contactRepo.getContacts()
                    groupChats = contactRepo.refreshGroupChats()
                    isLoading = false
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(Unit) {
        scope.launch {
            socketService.groupActivatedFlow.collect {
                contacts = contactRepo.getContacts()
                groupChats = contactRepo.refreshGroupChats()
            }
        }
    }
    LaunchedEffect(Unit) {
        scope.launch {
            socketService.rawIncomingMessageFlow.collect {
                contacts = contactRepo.getContacts()
                groupChats = contactRepo.refreshGroupChats()
            }
        }
    }

    val registeredContacts = remember(contacts) {
        contacts.filter { it.isRegistered }
    }

    val allHomeItems = remember(registeredContacts, groupChats, onlineUserIds) {
        val items = mutableListOf<HomeChatItem>()

        for (g in groupChats) {
            val lastInteraction = g.lastInteractionTime.coerceAtLeast(contactRepo.getLastInteraction(g.id))
            val lastPreview = g.lastMessagePreview ?: contactRepo.getLastMessagePreview(g.id)
            items.add(
                HomeChatItem(
                    id = g.id,
                    title = g.title,
                    isGroup = true,
                    groupChat = g,
                    lastInteractionTime = lastInteraction,
                    lastMessagePreview = lastPreview,
                    subtitleText = "Group"
                )
            )
        }

        for (c in registeredContacts) {
            val contactKey = c.userId ?: c.id
            val lastInteraction = contactRepo.getLastInteraction(contactKey)
            val lastPreview = contactRepo.getLastMessagePreview(contactKey)
            val isUserOnline = (c.userId != null && onlineUserIds.contains(c.userId)) || c.isOnline
            items.add(
                HomeChatItem(
                    id = contactKey,
                    title = c.name,
                    isGroup = false,
                    contact = c,
                    avatarUrl = c.avatarUrl,
                    isOnline = isUserOnline,
                    lastInteractionTime = lastInteraction,
                    lastMessagePreview = lastPreview,
                    subtitleText = null
                )
            )
        }

        items.sortedByDescending { it.lastInteractionTime }
    }

    val filteredHomeItems = remember(allHomeItems, searchQuery, selectedFilter) {
        val q = searchQuery.trim().lowercase()
        allHomeItems.filter { item ->
            val matchesFilter = when (selectedFilter) {
                RoomFilter.ALL -> true
                RoomFilter.FRIENDS -> !item.isGroup
                RoomFilter.GROUPS -> item.isGroup
            }
            val matchesQuery = if (q.isEmpty()) true else {
                if (item.isGroup) {
                    item.title.lowercase().contains(q) ||
                            (item.groupChat?.memberNames?.any { it.lowercase().contains(q) } == true)
                } else {
                    item.title.lowercase().contains(q) ||
                            (item.contact?.phone?.contains(q) == true) ||
                            (item.contact?.username?.lowercase()?.contains(q) == true)
                }
            }
            matchesFilter && matchesQuery
        }
    }

    val liveFriends = remember(allHomeItems) {
        allHomeItems.filter { !it.isGroup && it.isOnline }
    }

    val handleStartChat = {
        if (selectedContacts.size == 1) {
            val contact = selectedContacts.first()
            selectedContacts.clear()
            scope.launch {
                val momentId = contactRepo.resolveDirectMoment(contact)
                onNavigateToChat(momentId, contact.name, false)
            }
        } else if (selectedContacts.size > 1) {
            scope.launch {
                val fallbackTitle = selectedContacts.take(3).joinToString(", ") { it.name } +
                        if (selectedContacts.size > 3) " +${selectedContacts.size - 3}" else ""
                val momentId = contactRepo.resolveGroupMoment(selectedContacts.toList(), customTitle = null)
                val existingGroup = contactRepo.getGroupChats().find { it.id == momentId }
                val titleToUse = existingGroup?.title ?: fallbackTitle
                selectedContacts.clear()
                onNavigateToChat(momentId, titleToUse, true)
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        floatingActionButton = {
            if (selectedContacts.isNotEmpty()) {
                ExtendedFloatingActionButton(
                    onClick = { handleStartChat() },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shape = CircleShape,
                    icon = {
                        Icon(
                            if (selectedContacts.size > 1) Icons.Default.GroupAdd else Icons.Default.Send,
                            contentDescription = null
                        )
                    },
                    text = {
                        Text(
                            if (selectedContacts.size > 1)
                                "Create Group Chat (${selectedContacts.size})"
                            else
                                "Chat with ${selectedContacts.first().name}"
                        )
                    }
                )
            }
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            // Top App Header
            TopHeader(
                onProfileClick = onNavigateToProfile,
                onAddFriendsClick = onNavigateToAddFriends,
                userAvatarUrl = null
            )

            // Main Content Container
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Search Box
                SearchBox(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    onClear = { searchQuery = "" }
                )

                // Selected Contacts Bar
                AnimatedVisibility(
                    visible = selectedContacts.isNotEmpty(),
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    SelectedContactsBar(
                        selected = selectedContacts,
                        onRemove = { selectedContacts.remove(it) }
                    )
                }

                // Permission Banner
                if (!hasContactsPermission) {
                    PermissionBanner(
                        onGrant = { permissionLauncher.launch(Manifest.permission.READ_CONTACTS) }
                    )
                }

                // Around Now Presence Strip
                AroundNowSection(
                    liveFriends = liveFriends,
                    allHomeItems = allHomeItems,
                    onItemClick = { item ->
                        if (item.isGroup) {
                            onNavigateToChat(item.id, item.title, true)
                        } else if (item.contact != null) {
                            scope.launch {
                                val momentId = contactRepo.resolveDirectMoment(item.contact)
                                onNavigateToChat(momentId, item.contact.name, false)
                            }
                        }
                    }
                )

                // Rooms Header & Filter Pills
                RoomsHeaderSection(
                    selectedFilter = selectedFilter,
                    onFilterSelect = { selectedFilter = it }
                )

                // Rooms / Chat List
                if (isLoading) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                } else if (filteredHomeItems.isEmpty()) {
                    EmptyState(
                        message = if (searchQuery.isNotEmpty())
                            "No friends or rooms match that search."
                        else
                            "No conversations yet. Connect with friends or create a group room!"
                    )
                } else {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(20.dp)
                    ) {
                        LazyColumn(
                            modifier = Modifier.padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            itemsIndexed(
                                items = filteredHomeItems,
                                key = { index, item -> "home_${item.isGroup}_${item.id}_$index" }
                            ) { _, item ->
                                val contact = item.contact
                                val isSelected = contact != null && selectedContacts.contains(contact)

                                HomeChatItemRow(
                                    item = item,
                                    isSelected = isSelected,
                                    onItemClick = {
                                        if (selectedContacts.isNotEmpty()) {
                                            if (contact != null) {
                                                if (isSelected) selectedContacts.remove(contact)
                                                else selectedContacts.add(contact)
                                            }
                                        } else {
                                            if (item.isGroup) {
                                                onNavigateToChat(item.id, item.title, true)
                                            } else if (contact != null) {
                                                scope.launch {
                                                    val momentId = contactRepo.resolveDirectMoment(contact)
                                                    onNavigateToChat(momentId, contact.name, false)
                                                }
                                            }
                                        }
                                    },
                                    onAvatarClick = {
                                        if (item.isGroup) {
                                            onNavigateToGroupDetails(item.id)
                                        } else {
                                            val fId = contact?.userId ?: contact?.id ?: item.id
                                            if (fId.isNotBlank()) {
                                                onNavigateToFriendProfile(fId)
                                            }
                                        }
                                    },
                                    onToggleSelect = {
                                        if (contact != null) {
                                            if (isSelected) selectedContacts.remove(contact)
                                            else selectedContacts.add(contact)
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

    if (showSettingsDialog) {
        BackendSettingsDialog(
            currentBaseUrl = sessionManager.baseUrl,
            currentUserName = sessionManager.currentUser?.name ?: "",
            onDismiss = { showSettingsDialog = false },
            onSave = { newUrl, newName ->
                sessionManager.baseUrl = newUrl
                sessionManager.currentUser = sessionManager.currentUser?.copy(name = newName)
                showSettingsDialog = false
                socketService.disconnect()
                socketService.connect()
                refreshData()
                Toast.makeText(context, "Settings updated. Reconnecting...", Toast.LENGTH_SHORT).show()
            }
        )
    }
}

@Composable
fun TopHeader(
    onProfileClick: () -> Unit,
    onAddFriendsClick: () -> Unit,
    userAvatarUrl: String? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Gradient border avatar
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.sweepGradient(
                            listOf(
                                MaterialTheme.colorScheme.secondaryContainer,
                                MaterialTheme.colorScheme.surfaceVariant,
                                MaterialTheme.colorScheme.tertiaryContainer,
                                MaterialTheme.colorScheme.secondaryContainer
                            )
                        )
                    )
                    .padding(2.dp)
                    .clickable { onProfileClick() },
                contentAlignment = Alignment.Center
            ) {
                if (!userAvatarUrl.isNullOrBlank()) {
                    SubcomposeAsyncImage(
                        model = ImageRequest.Builder(LocalContext.current)
                            .data(userAvatarUrl)
                            .crossfade(true)
                            .build(),
                        contentDescription = "Profile",
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape),
                        contentScale = ContentScale.Crop,
                        error = {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(MaterialTheme.colorScheme.surface, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Person,
                                    contentDescription = "Profile",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.surface, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Person,
                            contentDescription = "Profile",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            // Wordmark Title
            Text(
                text = "Hushroom",
                style = TextStyle(
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 26.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    letterSpacing = (-0.3).sp
                )
            )
        }

        // Add Friends Icon Button
        IconButton(
            onClick = onAddFriendsClick,
            modifier = Modifier
                .size(40.dp)
                .background(MaterialTheme.colorScheme.surfaceContainerLow, CircleShape)
        ) {
            Icon(
                Icons.Default.PersonAdd,
                contentDescription = "Add Friends",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
fun SearchBox(
    query: String,
    onQueryChange: (String) -> Unit,
    onClear: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerLow, CircleShape)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Default.Search,
            contentDescription = "Search",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.weight(1f),
            placeholder = {
                Text(
                    "Search friends or rooms...",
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
        if (query.isNotEmpty()) {
            IconButton(onClick = onClear, modifier = Modifier.size(20.dp)) {
                Icon(
                    imageVector = Icons.Default.Clear,
                    contentDescription = "Clear",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun AroundNowSection(
    liveFriends: List<HomeChatItem>,
    allHomeItems: List<HomeChatItem>,
    onItemClick: (HomeChatItem) -> Unit
) {
    val itemsToShow = remember(liveFriends, allHomeItems) {
        if (liveFriends.isNotEmpty()) liveFriends else allHomeItems.take(5)
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Around now",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Surface(
                color = HushroomPresenceContainer,
                shape = CircleShape
            ) {
                Text(
                    text = "${liveFriends.size} live",
                    style = MaterialTheme.typography.labelSmall,
                    color = HushroomOnPresenceContainer,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            itemsIndexed(
                items = itemsToShow,
                key = { idx, item -> "around_${item.id}_$idx" }
            ) { _, item ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.clickable { onItemClick(item) }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        val initial = item.title.firstOrNull()?.uppercase() ?: "?"

                        if (item.isGroup) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Group,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        } else {
                            if (!item.avatarUrl.isNullOrBlank()) {
                                SubcomposeAsyncImage(
                                    model = ImageRequest.Builder(LocalContext.current)
                                        .data(item.avatarUrl)
                                        .crossfade(true)
                                        .build(),
                                    contentDescription = item.title,
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(CircleShape),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(56.dp)
                                        .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = initial,
                                        style = MaterialTheme.typography.titleLarge,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                        }

                        if (item.isOnline) {
                            Box(
                                modifier = Modifier
                                    .size(14.dp)
                                    .background(HushroomPresence, CircleShape)
                                    .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape)
                                    .align(Alignment.BottomEnd)
                            )
                        }
                    }

                    Text(
                        text = item.title.split(" ").firstOrNull() ?: item.title,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (item.isOnline) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
fun RoomsHeaderSection(
    selectedFilter: RoomFilter,
    onFilterSelect: (RoomFilter) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "Rooms",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )

        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            RoomFilterPill(
                label = "All",
                isSelected = selectedFilter == RoomFilter.ALL,
                onClick = { onFilterSelect(RoomFilter.ALL) }
            )
            RoomFilterPill(
                label = "Friends",
                isSelected = selectedFilter == RoomFilter.FRIENDS,
                onClick = { onFilterSelect(RoomFilter.FRIENDS) }
            )
            RoomFilterPill(
                label = "Groups",
                isSelected = selectedFilter == RoomFilter.GROUPS,
                onClick = { onFilterSelect(RoomFilter.GROUPS) }
            )
        }
    }
}

@Composable
fun RoomFilterPill(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

@Composable
fun HomeChatItemRow(
    item: HomeChatItem,
    isSelected: Boolean,
    onItemClick: () -> Unit,
    onAvatarClick: () -> Unit,
    onToggleSelect: () -> Unit
) {
    val timeAgo = remember(item.lastInteractionTime) { formatTimeAgo(item.lastInteractionTime) }
    val initial = item.title.firstOrNull()?.uppercase() ?: "?"

    Surface(
        onClick = onItemClick,
        shape = RoundedCornerShape(16.dp),
        color = if (isSelected) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainerLowest,
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Avatar
                Box(modifier = Modifier.clickable { onAvatarClick() }) {
                    if (item.isGroup) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Group,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    } else {
                        if (!item.avatarUrl.isNullOrBlank()) {
                            SubcomposeAsyncImage(
                                model = ImageRequest.Builder(LocalContext.current)
                                    .data(item.avatarUrl)
                                    .crossfade(true)
                                    .build(),
                                contentDescription = item.title,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = initial,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }

                        if (item.isOnline) {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .background(HushroomPresence, CircleShape)
                                    .border(2.dp, MaterialTheme.colorScheme.surfaceContainerLowest, CircleShape)
                                    .align(Alignment.BottomEnd)
                            )
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                    Text(
                        text = if (item.isGroup) "Group · $timeAgo" else if (timeAgo.isNotEmpty()) timeAgo else "Tap to chat",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Room Action Button
            IconButton(
                onClick = onToggleSelect,
                modifier = Modifier
                    .size(32.dp)
                    .background(
                        if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                        CircleShape
                    )
            ) {
                Icon(
                    imageVector = Icons.Default.MeetingRoom,
                    contentDescription = "Meeting room",
                    tint = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
fun SelectedContactsBar(
    selected: List<Contact>,
    onRemove: (Contact) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Group (${selected.size}):",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )

            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                itemsIndexed(selected) { _, contact ->
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        onClick = { onRemove(contact) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = contact.name,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Icon(
                                imageVector = Icons.Default.Clear,
                                contentDescription = "Remove",
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PermissionBanner(onGrant: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "Sync Contacts",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    "Allow contacts permission to chat with friends directly",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                onClick = onGrant,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                shape = CircleShape
            ) {
                Text("Allow", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimary)
            }
        }
    }
}

@Composable
fun EmptyState(message: String) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = message,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
    }
}

@Composable
fun BackendSettingsDialog(
    currentBaseUrl: String,
    currentUserName: String,
    onDismiss: () -> Unit,
    onSave: (url: String, name: String) -> Unit
) {
    var url by remember { mutableStateOf(currentBaseUrl) }
    var name by remember { mutableStateOf(currentUserName) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("Settings & Backend Config", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Tip: If testing on a physical phone, enter your PC's Wi-Fi IP (e.g. http://192.168.1.X:8000). For Android emulator, use http://10.0.2.2:8000.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.secondary
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("Backend Base URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { url = com.hushroom.app.data.local.SessionManager.DEFAULT_BASE_URL },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                    ) {
                        Text("Reset to Code IP", fontSize = 10.sp)
                    }
                    OutlinedButton(
                        onClick = { url = "http://10.0.2.2:8000" },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                    ) {
                        Text("Emulator IP", fontSize = 10.sp)
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Display Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(url.trim(), name.trim()) },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
            ) {
                Text("Save", color = MaterialTheme.colorScheme.onPrimary)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        containerColor = MaterialTheme.colorScheme.surface
    )
}
