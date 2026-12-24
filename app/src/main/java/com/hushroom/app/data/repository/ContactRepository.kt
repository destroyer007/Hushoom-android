package com.hushroom.app.data.repository

import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract
import android.util.Log
import androidx.core.content.ContextCompat
import com.hushroom.app.data.local.SessionManager
import com.hushroom.app.data.model.Contact
import com.hushroom.app.data.model.CreateMomentRequest
import com.hushroom.app.data.model.FriendDto
import com.hushroom.app.data.model.GroupChat
import com.hushroom.app.data.remote.HushroomApiService
import com.hushroom.app.utils.ImageUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID

class ContactRepository(
    private val context: Context,
    private val apiService: HushroomApiService,
    private val sessionManager: SessionManager
) {
    private val TAG = "ContactRepository"

    fun getGroupChats(): List<GroupChat> {
        return sessionManager.getGroupChats()
    }

    suspend fun refreshGroupChats(): List<GroupChat> = withContext(Dispatchers.IO) {
        try {
            val response = apiService.getUserGroups(page = 1, limit = 50)
            if (response.isSuccessful && response.body() != null) {
                val serverGroups = response.body()!!
                val mappedGroups = serverGroups.mapNotNull { dto ->
                    // Exclude 1-on-1 direct moments
                    val pairKey = dto.pairKey
                    if (!pairKey.isNullOrEmpty() && pairKey != "null") return@mapNotNull null
                    val parsedTime = parseIsoToEpochMilli(dto.lastUpdated ?: dto.creationDate)
                    GroupChat(
                        id = dto.id,
                        title = dto.title ?: "Group",
                        lastInteractionTime = parsedTime ?: System.currentTimeMillis()
                    )
                }
                mappedGroups.forEach { sessionManager.saveGroupChat(it) }
                Log.d(TAG, "Refreshed ${mappedGroups.size} group chats from server")
                try {
                    com.hushroom.app.HushroomApp.instance.socketService.joinAllUserGroups()
                } catch (_: Throwable) {}
                return@withContext sessionManager.getGroupChats()
            }
        } catch (e: Exception) {
            Log.d(TAG, "Failed to refresh group chats: ${e.message}")
        }
        return@withContext sessionManager.getGroupChats()
    }

    private fun parseIsoToEpochMilli(isoString: String?): Long? {
        if (isoString.isNullOrEmpty()) return null
        return try {
            java.time.Instant.parse(isoString).toEpochMilli()
        } catch (_: Exception) {
            try {
                val format = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", java.util.Locale.US).apply {
                    timeZone = java.util.TimeZone.getTimeZone("UTC")
                }
                format.parse(isoString)?.time
            } catch (_: Exception) {
                null
            }
        }
    }

    fun saveGroupChat(groupChat: GroupChat) {
        sessionManager.saveGroupChat(groupChat)
    }

    fun updateLastInteraction(key: String, timestamp: Long = System.currentTimeMillis()) {
        sessionManager.updateLastInteraction(key, timestamp)
    }

    fun getLastInteraction(key: String): Long {
        return sessionManager.getLastInteraction(key)
    }

    fun saveLastMessagePreview(key: String, preview: String, timestamp: Long = System.currentTimeMillis()) {
        sessionManager.saveLastMessagePreview(key, preview, timestamp)
    }

    fun getLastMessagePreview(key: String): String? {
        return sessionManager.getLastMessagePreview(key)
    }

    suspend fun getContacts(): List<Contact> = withContext(Dispatchers.IO) {
        val deviceContacts = mutableListOf<Contact>()

        val hasPermission = ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED

        if (hasPermission) {
            try {
                val projection = arrayOf(
                    ContactsContract.CommonDataKinds.Phone._ID,
                    ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER,
                    ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI
                )

                val cursor = context.contentResolver.query(
                    ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    projection,
                    null,
                    null,
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " ASC"
                )

                cursor?.use {
                    val rowIdCol = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone._ID)
                    val contactIdCol = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
                    val nameCol = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                    val numberCol = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                    val photoCol = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI)

                    val seenNumbers = mutableSetOf<String>()

                    while (it.moveToNext()) {
                        val rowId = if (rowIdCol >= 0) it.getString(rowIdCol) else null
                        val contactId = if (contactIdCol >= 0) it.getString(contactIdCol) else null
                        val name = if (nameCol >= 0) it.getString(nameCol) ?: "Unknown" else "Unknown"
                        val number = if (numberCol >= 0) it.getString(numberCol) ?: "" else ""
                        val photo = if (photoCol >= 0) it.getString(photoCol) else null

                        val normalized = normalizePhoneNumber(number)
                        if (normalized.isNotEmpty() && seenNumbers.add(normalized)) {
                            val uniqueId = rowId ?: "contact_${contactId ?: UUID.randomUUID()}_$normalized"
                            deviceContacts.add(
                                Contact(
                                    id = uniqueId,
                                    name = name.trim(),
                                    phone = number.trim(),
                                    avatarUrl = photo,
                                    isRegistered = false
                                )
                            )
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error querying device contacts: ${e.message}", e)
            }
        }

        // Try to fetch registered friends from the backend
        val backendFriends = mutableListOf<FriendDto>()
        val registeredMap = mutableMapOf<String, FriendDto>() // name/username -> FriendDto

        try {
            val response = apiService.getFriends()
            if (response.isSuccessful && response.body()?.friends != null) {
                val friendsList = response.body()!!.friends!!
                backendFriends.addAll(friendsList)
                for (friend in friendsList) {
                    friend.name?.let { registeredMap[it.lowercase().trim()] = friend }
                    friend.username?.let { registeredMap[it.lowercase().trim()] = friend }
                }
            }
        } catch (e: Exception) {
            Log.d(TAG, "Backend getFriends not reachable: ${e.message}")
        }

        val matchedFriendUserIds = mutableSetOf<String>()
        val result = mutableListOf<Contact>()

        // 1. Process device contacts and match with backend friends
        for (contact in deviceContacts) {
            val matchedFriend = registeredMap[contact.name.lowercase().trim()]
                ?: contact.username?.let { registeredMap[it.lowercase().trim()] }
            if (matchedFriend != null) {
                matchedFriendUserIds.add(matchedFriend.userId)
                val sanitizedAvatar = ImageUtils.sanitizeImageUrl(matchedFriend.thumbnailUrl, sessionManager.baseUrl)
                    ?: contact.avatarUrl
                result.add(
                    contact.copy(
                        isRegistered = true,
                        userId = matchedFriend.userId,
                        username = matchedFriend.username ?: contact.name.lowercase().replace(" ", "_"),
                        avatarUrl = sanitizedAvatar,
                        isOnline = false
                    )
                )
            } else {
                result.add(contact)
            }
        }

        // 2. Add backend friends that were NOT matched to device contacts
        for (friend in backendFriends) {
            if (!matchedFriendUserIds.contains(friend.userId)) {
                val sanitizedAvatar = ImageUtils.sanitizeImageUrl(friend.thumbnailUrl, sessionManager.baseUrl)
                val displayName = friend.name ?: friend.username ?: "Friend"
                val friendContact = Contact(
                    id = "friend_${friend.userId}",
                    name = displayName,
                    phone = friend.username?.let { "@$it" } ?: "",
                    avatarUrl = sanitizedAvatar,
                    isRegistered = true,
                    userId = friend.userId,
                    username = friend.username,
                    isOnline = false
                )
                result.add(0, friendContact)
            }
        }

        // No fallback to seed contacts anymore
        return@withContext result
    }

    suspend fun resolveDirectMoment(
        contact: Contact
    ): String = withContext(Dispatchers.IO) {
        val currentUserId = sessionManager.currentUser?.id ?: "usr_local_test_1"
        val friendId = contact.userId ?: contact.id
        val pairKey = listOf(currentUserId, friendId).sorted().joinToString("_")

        try {
            val getRes = apiService.getDirectMoment(pairKey)
            if (getRes.isSuccessful && getRes.body()?.moment?.id != null) {
                val momentId = getRes.body()!!.moment!!.id
                sessionManager.saveMomentMapping(friendId, momentId)
                return@withContext momentId
            }
        } catch (e: Exception) {
            Log.d(TAG, "Direct moment not found, creating new: ${e.message}")
        }

        try {
            val postRes = apiService.createMoment(
                CreateMomentRequest(
                    pairKey = pairKey,
                    members = listOf(currentUserId, friendId),
                    name = contact.name
                )
            )
            if (postRes.isSuccessful && postRes.body()?.moment?.id != null) {
                val momentId = postRes.body()!!.moment!!.id
                sessionManager.saveMomentMapping(friendId, momentId)
                return@withContext momentId
            }
        } catch (e: Exception) {
            Log.w(TAG, "createMoment API error, fallback to pairKey: ${e.message}")
        }

        val fallbackId = "moment_$pairKey"
        sessionManager.saveMomentMapping(friendId, fallbackId)
        return@withContext fallbackId
    }

    suspend fun resolveGroupMoment(
        contacts: List<Contact>,
        customTitle: String? = null
    ): String = withContext(Dispatchers.IO) {
        val currentUserId = sessionManager.currentUser?.id ?: "usr_local_test_1"
        val memberIds = contacts.mapNotNull { contact ->
            (contact.userId ?: contact.id).takeIf { it.isNotBlank() }
        }
        val allMembers = (listOf(currentUserId) + memberIds).distinct()
        val allMembersSet = allMembers.toSet()

        // Check if a group chat with the exact same members already exists locally
        val existingGroup = sessionManager.getGroupChats().find { group ->
            group.memberIds.isNotEmpty() && group.memberIds.toSet() == allMembersSet
        }

        if (existingGroup != null) {
            return@withContext existingGroup.id
        }

        val requestTitle = customTitle?.takeIf { it.isNotBlank() }
        val displayTitle = requestTitle ?: (contacts.take(3).joinToString(", ") { it.name } +
                if (contacts.size > 3) " +${contacts.size - 3}" else "")

        var momentId = "group_${UUID.randomUUID()}"

        try {
            val res = apiService.createMoment(
                CreateMomentRequest(
                    members = allMembers,
                    name = requestTitle
                )
            )
            if (res.isSuccessful && res.body()?.moment?.id != null) {
                momentId = res.body()!!.moment!!.id
            }
        } catch (e: Exception) {
            Log.w(TAG, "resolveGroupMoment error, fallback to local group: ${e.message}")
        }

        val existingGroupById = sessionManager.getGroupChats().find { it.id == momentId }
        if (existingGroupById != null) {
            return@withContext existingGroupById.id
        }

        val groupChat = GroupChat(
            id = momentId,
            title = displayTitle,
            memberNames = contacts.map { it.name },
            memberIds = allMembers,
            lastInteractionTime = System.currentTimeMillis()
        )
        saveGroupChat(groupChat)

        return@withContext momentId
    }

    private fun normalizePhoneNumber(phone: String): String {
        return phone.replace("[^0-9+]".toRegex(), "")
    }
}
