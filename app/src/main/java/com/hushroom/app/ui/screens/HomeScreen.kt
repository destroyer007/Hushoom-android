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
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Share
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
import com.hushroom.app.ui.theme.OnPrimary
import com.hushroom.app.ui.theme.OnSurface
import com.hushroom.app.ui.theme.OnSurfaceVariant
import com.hushroom.app.ui.theme.OutlineColor
import com.hushroom.app.ui.theme.PrimaryContainer
import com.hushroom.app.ui.theme.PrimaryElectricPurple
import com.hushroom.app.ui.theme.SecondaryCyan
import com.hushroom.app.ui.theme.SurfaceBackground
import com.hushroom.app.ui.theme.SurfaceContainer
import com.hushroom.app.ui.theme.SurfaceContainerHigh
import com.hushroom.app.ui.theme.TertiaryNeonGreen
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

    val isSocketConnected by socketService.isConnected.collectAsState()
    val onlineUserIds by socketService.onlineUserIds.collectAsState()

    var contacts by remember { mutableStateOf<List<Contact>>(emptyList()) }
    var groupChats by remember { mutableStateOf<List<GroupChat>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var searchQuery by remember { mutableStateOf("") }
    val selectedContacts = remember { mutableStateListOf<Contact>() }

    var showSettingsDialog by remember { mutableStateOf(false) }

    // Permission state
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

    // Refresh groups on real-time activation or incoming message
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

    // Build unified home items (Friends 1-on-1 + Group Chats)
    val registeredContacts = remember(contacts) {
        contacts.filter { it.isRegistered }
    }

    val allHomeItems = remember(registeredContacts, groupChats, onlineUserIds) {
        val items = mutableListOf<HomeChatItem>()

        // 1. Group Chats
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
                    subtitleText = ""
                )
            )
        }

        // 2. Direct 1-on-1 Registered Friends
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
                    subtitleText = ""
                )
            )
        }

        // Arrange in DECREASING activity of last interaction (most recent first)
        items.sortedByDescending { it.lastInteractionTime }
    }

    // Filter home items by search query
    val filteredHomeItems = remember(allHomeItems, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) {
            allHomeItems
        } else {
            allHomeItems.filter { item ->
                if (item.isGroup) {
                    item.title.lowercase().contains(q) ||
                            (item.groupChat?.memberNames?.any { it.lowercase().contains(q) } == true)
                } else {
                    item.title.lowercase().contains(q) ||
                            (item.contact?.phone?.contains(q) == true) ||
                            (item.contact?.username?.lowercase()?.contains(q) == true)
                }
            }
        }
    }

    // Auto-Group Creation Handler
    val handleStartChat = {
        if (selectedContacts.size == 1) {
            val contact = selectedContacts.first()
            selectedContacts.clear()
            scope.launch {
                val momentId = contactRepo.resolveDirectMoment(contact)
                onNavigateToChat(momentId, contact.name, false)
            }
        } else if (selectedContacts.size > 1) {
            // Create group chat or open existing matching group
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
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            if (selectedContacts.isNotEmpty()) {
                ExtendedFloatingActionButton(
                    onClick = { handleStartChat() },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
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
            // Top Header
            TopHeader(
                onProfileClick = onNavigateToProfile,
                onAddFriendsClick = onNavigateToAddFriends
            )

            // Search Box
            SearchBox(
                query = searchQuery,
                onQueryChange = { searchQuery = it },
                onClear = { searchQuery = "" }
            )

            // Selected Contacts Chips
            AnimatedVisibility(
                visible = selectedContacts.isNotEmpty(),
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                SelectedContactsBar(
                    selected = selectedContacts,
                    onRemove = { selectedContacts.remove(it) },
                    onStartGroup = { handleStartChat() }
                )
            }

            // Permission banner
            if (!hasContactsPermission) {
                PermissionBanner(
                    onGrant = { permissionLauncher.launch(Manifest.permission.READ_CONTACTS) }
                )
            }

            // Home List
            if (isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            } else {
                if (filteredHomeItems.isEmpty()) {
                    EmptyState(
                        message = if (searchQuery.isNotEmpty())
                            "No matching friends or group chats found"
                        else
                            "No conversations yet. Connect with friends or create a group chat!"
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        itemsIndexed(
                            items = filteredHomeItems,
                            key = { index, item -> "home_${item.isGroup}_${item.id}_$index" }
                        ) { _, item ->
                            val contact = item.contact
                            val isSelected = contact != null && selectedContacts.contains(contact)

                            HomeChatItemCard(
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
    onAddFriendsClick: () -> Unit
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
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Profile Icon with Glassy Purple Border
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .background(
                        MaterialTheme.colorScheme.primaryContainer,
                        CircleShape
                    )
                    .border(1.5.dp, com.hushroom.app.ui.theme.GlassBorderStroke, CircleShape)
                    .clickable { onProfileClick() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Person,
                    contentDescription = "Profile",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }

            // Styled App Name with Launch-ready typography
            Text(
                text = "Hushroom",
                style = TextStyle(
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.6).sp
                )
            )
        }

        Box(
            modifier = Modifier
                .size(40.dp)
                .background(
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                    CircleShape
                )
                .border(1.dp, com.hushroom.app.ui.theme.GlassBorderStroke, CircleShape)
                .clickable { onAddFriendsClick() },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Default.PersonAdd,
                contentDescription = "Find Friends",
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
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 6.dp)
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.fillMaxWidth(),
            placeholder = {
                Text(
                    "Search contacts or group chats...",
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    fontSize = 14.sp
                )
            },
            leadingIcon = {
                Icon(Icons.Default.Search, contentDescription = "Search", tint = MaterialTheme.colorScheme.primary)
            },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = onClear) {
                        Icon(Icons.Default.Clear, contentDescription = "Clear", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = com.hushroom.app.ui.theme.GlassSurfaceFill,
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = com.hushroom.app.ui.theme.GlassBorderStroke,
                focusedTextColor = MaterialTheme.colorScheme.onSurface,
                unfocusedTextColor = MaterialTheme.colorScheme.onSurface
            ),
            shape = RoundedCornerShape(18.dp)
        )
    }
}

@Composable
fun SelectedContactsBar(
    selected: List<Contact>,
    onRemove: (Contact) -> Unit,
    onStartGroup: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 6.dp),
        color = com.hushroom.app.ui.theme.GlassSurfaceFill,
        shape = RoundedCornerShape(18.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, com.hushroom.app.ui.theme.GlassBorderStroke)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Creating Group Chat (${selected.size})",
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Tap contact to remove",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(
                    items = selected,
                    key = { index, contact -> "sel_${contact.id}_${contact.phone}_$index" }
                ) { _, contact ->
                    Row(
                        modifier = Modifier
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f), RoundedCornerShape(20.dp))
                            .border(1.dp, com.hushroom.app.ui.theme.GlassBorderStroke, RoundedCornerShape(20.dp))
                            .padding(horizontal = 12.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = contact.name,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Default.Clear,
                            contentDescription = "Remove",
                            modifier = Modifier
                                .size(14.dp)
                                .clickable { onRemove(contact) },
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun HomeChatItemCard(
    item: HomeChatItem,
    isSelected: Boolean,
    onItemClick: () -> Unit,
    onAvatarClick: () -> Unit = {},
    onToggleSelect: () -> Unit
) {
    val timeAgo = remember(item.lastInteractionTime) { formatTimeAgo(item.lastInteractionTime) }

    var currentTime by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(item.lastInteractionTime) {
        while (true) {
            currentTime = System.currentTimeMillis()
            if (currentTime - item.lastInteractionTime > 50_000) break
            kotlinx.coroutines.delay(1000)
        }
    }
    
    val hasActiveMessage = (currentTime - item.lastInteractionTime) < 50_000 && item.lastInteractionTime > 0

    val infiniteTransition = rememberInfiniteTransition(label = "glow")
    val glowAlpha by infiniteTransition.animateFloat(
        initialValue = 0.15f,
        targetValue = 0.45f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glowAlpha"
    )

    val containerColor = if (hasActiveMessage) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = glowAlpha)
    } else if (isSelected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
    } else {
        com.hushroom.app.ui.theme.GlassSurfaceFill
    }

    val borderColor = if (hasActiveMessage) {
        MaterialTheme.colorScheme.primary.copy(alpha = glowAlpha + 0.3f)
    } else if (isSelected) {
        MaterialTheme.colorScheme.primary
    } else {
        com.hushroom.app.ui.theme.GlassBorderStroke
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onItemClick() },
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = androidx.compose.foundation.BorderStroke(1.dp, borderColor),
        shape = RoundedCornerShape(18.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Avatar
                if (item.isGroup) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .background(
                                MaterialTheme.colorScheme.secondaryContainer,
                                CircleShape
                            )
                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f), CircleShape)
                            .clickable { onAvatarClick() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Group,
                            contentDescription = "Group",
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier.clickable { onAvatarClick() }
                    ) {
                        val initials = item.title.split(" ")
                            .take(2)
                            .mapNotNull { it.firstOrNull()?.uppercase() }
                            .joinToString("")

                        if (!item.avatarUrl.isNullOrBlank()) {
                            SubcomposeAsyncImage(
                                model = ImageRequest.Builder(LocalContext.current)
                                    .data(item.avatarUrl)
                                    .crossfade(true)
                                    .build(),
                                contentDescription = item.title,
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(CircleShape)
                                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f), CircleShape),
                                contentScale = ContentScale.Crop,
                                error = {
                                    Box(
                                        modifier = Modifier
                                            .size(46.dp)
                                            .background(
                                                MaterialTheme.colorScheme.surfaceVariant,
                                                CircleShape
                                            )
                                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f), CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = initials.ifEmpty { "U" },
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontSize = 16.sp
                                        )
                                    }
                                }
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .background(
                                        MaterialTheme.colorScheme.surfaceVariant,
                                        CircleShape
                                    )
                                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = initials.ifEmpty { "U" },
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontSize = 16.sp
                                )
                            }
                        }

                        if (item.isOnline) {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .background(MaterialTheme.colorScheme.tertiary, CircleShape)
                                    .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape)
                                    .align(Alignment.BottomEnd)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(14.dp))

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = item.title,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1
                        )
                        if (item.isGroup) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = "GROUP",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    if (!item.subtitleText.isNullOrEmpty()) {
                        Spacer(modifier = Modifier.height(2.dp))

                        Text(
                            text = item.subtitleText,
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.Center
            ) {
                if (timeAgo.isNotEmpty()) {
                    Text(
                        text = timeAgo,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Medium
                    )
                }

                if (!item.isGroup && item.contact != null) {
                    Spacer(modifier = Modifier.height(4.dp))
                    IconButton(
                        onClick = onToggleSelect,
                        modifier = Modifier.size(24.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .background(
                                    if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                    CircleShape
                                )
                                .border(
                                    2.dp,
                                    if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                    CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSelected) {
                                Icon(
                                    Icons.Default.Check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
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
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "Sync Contacts",
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    "Allow contacts permission to chat with friends directly",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                onClick = onGrant,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text("Allow", fontSize = 12.sp, color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold)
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
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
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
            Text("Settings & Backend Config", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Tip: If testing on a physical phone, enter your PC's Wi-Fi IP (e.g. http://192.168.1.X:8000). For Android emulator, use http://10.0.2.2:8000.",
                    fontSize = 12.sp,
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
