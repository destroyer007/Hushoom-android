package com.hushroom.app.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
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
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.hushroom.app.HushroomApp
import com.hushroom.app.data.model.Contact
import com.hushroom.app.ui.theme.ErrorNeon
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
import com.hushroom.app.ui.theme.SurfaceContainerLowest
import com.hushroom.app.ui.theme.TertiaryNeonGreen
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onNavigateToChat: (momentId: String, title: String, isGroup: Boolean) -> Unit,
    onNavigateToProfile: () -> Unit,
    onNavigateToAddFriends: () -> Unit = {},
    onLogout: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val app = HushroomApp.instance
    val contactRepo = app.contactRepository
    val socketService = app.socketService
    val sessionManager = app.sessionManager

    val isSocketConnected by socketService.isConnected.collectAsState()

    var contacts by remember { mutableStateOf<List<Contact>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var searchQuery by remember { mutableStateOf("") }
    val selectedContacts = remember { mutableStateListOf<Contact>() }

    var selectedTabIndex by remember { mutableIntStateOf(0) }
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
            isLoading = false
        }
    }

    val refreshContacts = {
        scope.launch {
            isLoading = true
            contacts = contactRepo.getContacts()
            isLoading = false
        }
    }

    LaunchedEffect(Unit) {
        if (!hasContactsPermission) {
            permissionLauncher.launch(Manifest.permission.READ_CONTACTS)
        }
        contacts = contactRepo.getContacts()
        isLoading = false
    }

    // Filtered lists
    val filteredContacts = remember(contacts, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) contacts
        else contacts.filter {
            it.name.lowercase().contains(q) ||
                    it.phone.contains(q) ||
                    (it.username != null && it.username.lowercase().contains(q))
        }
    }

    val registeredContacts = remember(filteredContacts) {
        filteredContacts.filter { it.isRegistered }
    }

    val inviteContacts = remember(filteredContacts) {
        filteredContacts.filter { !it.isRegistered }
    }

    // Auto-Group Creation Handler
    val handleStartChat = {
        if (selectedContacts.size == 1) {
            val contact = selectedContacts.first()
            scope.launch {
                val momentId = contactRepo.resolveDirectMoment(contact)
                onNavigateToChat(momentId, contact.name, false)
            }
        } else if (selectedContacts.size > 1) {
            // "if more than 1 searched / selected, automatically create a group chat"
            scope.launch {
                val groupTitle = selectedContacts.take(3).joinToString(", ") { it.name } +
                        if (selectedContacts.size > 3) " +${selectedContacts.size - 3}" else ""
                val momentId = contactRepo.resolveGroupMoment(selectedContacts.toList(), groupTitle)
                onNavigateToChat(momentId, groupTitle, true)
            }
        }
    }

    Scaffold(
        containerColor = SurfaceBackground,
        floatingActionButton = {
            if (selectedContacts.isNotEmpty()) {
                ExtendedFloatingActionButton(
                    onClick = { handleStartChat() },
                    containerColor = PrimaryElectricPurple,
                    contentColor = OnPrimary,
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
            // Top App Bar
            TopHeader(
                currentUserName = sessionManager.currentUser?.name ?: "Alex Rivera",
                isLive = isSocketConnected,
                onProfileClick = onNavigateToProfile,
                onAddFriendsClick = onNavigateToAddFriends,
                onSettingsClick = { showSettingsDialog = true },
                onRefreshClick = { refreshContacts() }
            )

            // Top Search Box (Requested: "on top there will be a search box in which i can search contacts")
            SearchBox(
                query = searchQuery,
                onQueryChange = { searchQuery = it },
                onClear = { searchQuery = "" }
            )

            // Selected Contacts Chips (When multi-selecting contacts to automatically create a group chat)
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

            // Permission banner if not granted
            if (!hasContactsPermission) {
                PermissionBanner(
                    onGrant = { permissionLauncher.launch(Manifest.permission.READ_CONTACTS) }
                )
            }

            // Tabs: "HUSHROOM CONTACTS" vs "INVITE (Non-registered)"
            TabRow(
                selectedTabIndex = selectedTabIndex,
                containerColor = SurfaceContainerLowest,
                contentColor = PrimaryElectricPurple,
                indicator = { tabPositions ->
                    TabRowDefaults.SecondaryIndicator(
                        Modifier.tabIndicatorOffset(tabPositions[selectedTabIndex]),
                        color = PrimaryElectricPurple
                    )
                }
            ) {
                Tab(
                    selected = selectedTabIndex == 0,
                    onClick = { selectedTabIndex = 0 },
                    text = {
                        Text(
                            "Contacts (${registeredContacts.size})",
                            fontWeight = if (selectedTabIndex == 0) FontWeight.Bold else FontWeight.Normal,
                            color = if (selectedTabIndex == 0) PrimaryElectricPurple else OnSurfaceVariant
                        )
                    }
                )
                Tab(
                    selected = selectedTabIndex == 1,
                    onClick = { selectedTabIndex = 1 },
                    text = {
                        Text(
                            "Invite to Hushroom (${inviteContacts.size})",
                            fontWeight = if (selectedTabIndex == 1) FontWeight.Bold else FontWeight.Normal,
                            color = if (selectedTabIndex == 1) SecondaryCyan else OnSurfaceVariant
                        )
                    }
                )
            }

            // Contact Lists
            if (isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = PrimaryElectricPurple)
                }
            } else {
                when (selectedTabIndex) {
                    0 -> {
                        // Registered Contacts List
                        if (registeredContacts.isEmpty()) {
                            EmptyState(
                                message = if (searchQuery.isNotEmpty()) "No matching contacts found" else "No registered contacts yet."
                            )
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                itemsIndexed(
                                    items = registeredContacts,
                                    key = { index, contact -> "reg_${contact.id}_${contact.phone}_$index" }
                                ) { _, contact ->
                                    val isSelected = selectedContacts.contains(contact)
                                    ContactItemCard(
                                        contact = contact,
                                        isSelected = isSelected,
                                        onContactClick = {
                                            if (selectedContacts.isNotEmpty()) {
                                                if (isSelected) selectedContacts.remove(contact)
                                                else selectedContacts.add(contact)
                                            } else {
                                                // Single tap: immediately opens 1-on-1 direct chat
                                                scope.launch {
                                                    val momentId = contactRepo.resolveDirectMoment(contact)
                                                    onNavigateToChat(momentId, contact.name, false)
                                                }
                                            }
                                        },
                                        onToggleSelect = {
                                            if (isSelected) selectedContacts.remove(contact)
                                            else selectedContacts.add(contact)
                                        }
                                    )
                                }
                            }
                        }
                    }
                    1 -> {
                        // Unregistered Contacts (Invite Option)
                        if (inviteContacts.isEmpty()) {
                            EmptyState(message = "All contacts are already on Hushroom!")
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                itemsIndexed(
                                    items = inviteContacts,
                                    key = { index, contact -> "inv_${contact.id}_${contact.phone}_$index" }
                                ) { _, contact ->
                                    InviteContactCard(
                                        contact = contact,
                                        onInvite = {
                                            // Launch SMS Intent to invite contact
                                            val inviteText = "Hey! Join me on Hushroom for disappearing ephemeral messaging: https://hushroom.com"
                                            val intent = Intent(Intent.ACTION_VIEW).apply {
                                                data = Uri.parse("smsto:${contact.phone}")
                                                putExtra("sms_body", inviteText)
                                            }
                                            try {
                                                context.startActivity(intent)
                                            } catch (e: Exception) {
                                                // Fallback to share sheet
                                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                                    type = "text/plain"
                                                    putExtra(Intent.EXTRA_TEXT, inviteText)
                                                }
                                                context.startActivity(Intent.createChooser(shareIntent, "Invite via"))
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
                refreshContacts()
                Toast.makeText(context, "Settings updated. Reconnecting...", Toast.LENGTH_SHORT).show()
            }
        )
    }
}

@Composable
fun TopHeader(
    currentUserName: String,
    isLive: Boolean,
    onProfileClick: () -> Unit,
    onAddFriendsClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onRefreshClick: () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.9f,
        targetValue = 1.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.clickable { onProfileClick() }
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .background(
                        Brush.linearGradient(listOf(PrimaryElectricPurple, SecondaryCyan)),
                        CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = currentUserName.take(1).uppercase(),
                    fontWeight = FontWeight.Black,
                    fontSize = 18.sp,
                    color = Color.Black
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    text = currentUserName,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = OnSurface
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .scale(if (isLive) pulseScale else 1f)
                            .background(
                                if (isLive) TertiaryNeonGreen else ErrorNeon,
                                CircleShape
                            )
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = if (isLive) "Socket Connected" else "Reconnecting...",
                        fontSize = 11.sp,
                        color = if (isLive) TertiaryNeonGreen else ErrorNeon
                    )
                }
            }
        }

        Row {
            IconButton(onClick = onAddFriendsClick) {
                Icon(
                    Icons.Default.PersonAdd,
                    contentDescription = "Find Friends",
                    tint = PrimaryElectricPurple
                )
            }
            IconButton(onClick = onProfileClick) {
                Icon(Icons.Default.Person, contentDescription = "Profile", tint = OnSurfaceVariant)
            }
            IconButton(onClick = onRefreshClick) {
                Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = OnSurfaceVariant)
            }
            IconButton(onClick = onSettingsClick) {
                Icon(Icons.Default.Settings, contentDescription = "Settings", tint = OnSurfaceVariant)
            }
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
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.fillMaxWidth(),
            placeholder = {
                Text(
                    "Search contacts by name or number...",
                    color = OnSurfaceVariant,
                    fontSize = 14.sp
                )
            },
            leadingIcon = {
                Icon(Icons.Default.Search, contentDescription = "Search", tint = PrimaryElectricPurple)
            },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = onClear) {
                        Icon(Icons.Default.Clear, contentDescription = "Clear", tint = OnSurfaceVariant)
                    }
                }
            },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = SurfaceContainerHigh,
                unfocusedContainerColor = SurfaceContainer,
                focusedBorderColor = PrimaryElectricPurple,
                unfocusedBorderColor = OutlineColor,
                focusedTextColor = OnSurface,
                unfocusedTextColor = OnSurface
            ),
            shape = RoundedCornerShape(16.dp)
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
            .padding(horizontal = 16.dp, vertical = 4.dp),
        color = SurfaceContainerHigh,
        shape = RoundedCornerShape(14.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, PrimaryElectricPurple.copy(alpha = 0.5f))
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Creating Group Chat (${selected.size})",
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = PrimaryElectricPurple
                )
                Text(
                    text = "Tap contact to add/remove",
                    fontSize = 11.sp,
                    color = OnSurfaceVariant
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
                            .background(PrimaryContainer.copy(alpha = 0.35f), RoundedCornerShape(20.dp))
                            .border(1.dp, PrimaryElectricPurple, RoundedCornerShape(20.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = contact.name,
                            fontSize = 12.sp,
                            color = OnSurface
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Default.Clear,
                            contentDescription = "Remove",
                            modifier = Modifier
                                .size(14.dp)
                                .clickable { onRemove(contact) },
                            tint = OnSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ContactItemCard(
    contact: Contact,
    isSelected: Boolean,
    onContactClick: () -> Unit,
    onToggleSelect: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onContactClick() },
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) PrimaryContainer.copy(alpha = 0.25f) else SurfaceContainer
        ),
        border = if (isSelected) androidx.compose.foundation.BorderStroke(1.5.dp, PrimaryElectricPurple) else null,
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Avatar with online status
                Box {
                    val initials = contact.name.split(" ")
                        .take(2)
                        .mapNotNull { it.firstOrNull()?.uppercase() }
                        .joinToString("")

                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .background(
                                Brush.linearGradient(
                                    listOf(SurfaceContainerHigh, PrimaryContainer.copy(alpha = 0.4f))
                                ),
                                CircleShape
                            )
                            .border(1.dp, OutlineColor, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = initials.ifEmpty { "U" },
                            fontWeight = FontWeight.Bold,
                            color = PrimaryElectricPurple,
                            fontSize = 16.sp
                        )
                    }

                    if (contact.isOnline) {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .background(TertiaryNeonGreen, CircleShape)
                                .border(2.dp, SurfaceContainer, CircleShape)
                                .align(Alignment.BottomEnd)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(14.dp))

                Column {
                    Text(
                        text = contact.name,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                        color = OnSurface
                    )
                    Text(
                        text = contact.username?.let { "@$it" } ?: contact.phone,
                        fontSize = 13.sp,
                        color = OnSurfaceVariant
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onToggleSelect) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .background(
                                if (isSelected) PrimaryElectricPurple else Color.Transparent,
                                CircleShape
                            )
                            .border(
                                1.5.dp,
                                if (isSelected) PrimaryElectricPurple else OutlineColor,
                                CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isSelected) {
                            Icon(
                                Icons.Default.Check,
                                contentDescription = null,
                                tint = Color.Black,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun InviteContactCard(
    contact: Contact,
    onInvite: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = SurfaceContainer),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val initials = contact.name.split(" ")
                    .take(2)
                    .mapNotNull { it.firstOrNull()?.uppercase() }
                    .joinToString("")

                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .background(SurfaceContainerHigh, CircleShape)
                        .border(1.dp, OutlineColor, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = initials.ifEmpty { "U" },
                        fontWeight = FontWeight.Medium,
                        color = OnSurfaceVariant,
                        fontSize = 15.sp
                    )
                }

                Spacer(modifier = Modifier.width(14.dp))

                Column {
                    Text(
                        text = contact.name,
                        fontWeight = FontWeight.Medium,
                        fontSize = 15.sp,
                        color = OnSurface
                    )
                    Text(
                        text = contact.phone,
                        fontSize = 13.sp,
                        color = OnSurfaceVariant
                    )
                }
            }

            OutlinedButton(
                onClick = onInvite,
                shape = RoundedCornerShape(20.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, SecondaryCyan),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = SecondaryCyan
                ),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Icon(
                    Icons.Default.Share,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Invite", fontSize = 12.sp, fontWeight = FontWeight.Bold)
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
        colors = CardDefaults.cardColors(containerColor = SurfaceContainerHigh),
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
                    color = PrimaryElectricPurple
                )
                Text(
                    "Allow contacts permission to chat with friends directly",
                    fontSize = 11.sp,
                    color = OnSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                onClick = onGrant,
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryElectricPurple),
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text("Allow", fontSize = 12.sp, color = OnPrimary, fontWeight = FontWeight.Bold)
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
            color = OnSurfaceVariant,
            fontSize = 14.sp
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
            Text("Settings & Backend Config", fontWeight = FontWeight.Bold, color = OnSurface)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Tip: If testing on a physical phone, enter your PC's Wi-Fi IP (e.g. http://192.168.1.X:8000). For Android emulator, use http://10.0.2.2:8000.",
                    fontSize = 12.sp,
                    color = SecondaryCyan
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("Backend Base URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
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
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryElectricPurple)
            ) {
                Text("Save", color = OnPrimary)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = OnSurfaceVariant)
            }
        },
        containerColor = SurfaceContainer
    )
}
