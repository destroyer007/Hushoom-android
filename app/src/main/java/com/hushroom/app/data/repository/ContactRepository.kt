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

        // 3. Fallback to seed contacts if no registered contacts exist anywhere
        val hasRegistered = result.any { it.isRegistered }
        if (!hasRegistered) {
            if (deviceContacts.isEmpty()) {
                return@withContext getSeedContacts()
            } else {
                val seeds = getSeedContacts().filter { it.isRegistered }
                return@withContext seeds + result
            }
        }

        return@withContext result
    }

    private fun getSeedContacts(): List<Contact> {
        return listOf(
            Contact(
                id = "seed_usr_alex",
                name = "Alex Rivera",
                phone = "+1 (555) 019-2831",
                isRegistered = true,
                userId = "uuid_alex_123",
                username = "arivera",
                isOnline = false
            ),
            Contact(
                id = "seed_usr_sora",
                name = "Sora Chen",
                phone = "+1 (555) 024-9102",
                isRegistered = true,
                userId = "uuid_sora_456",
                username = "sora",
                isOnline = false
            ),
            Contact(
                id = "seed_usr_liam",
                name = "Liam Vance",
                phone = "+1 (555) 038-4421",
                isRegistered = true,
                userId = "uuid_liam_789",
                username = "liamv",
                isOnline = false
            ),
            Contact(
                id = "seed_usr_elena",
                name = "Elena Rostova",
                phone = "+1 (555) 049-1184",
                isRegistered = true,
                userId = "uuid_elena_321",
                username = "elena",
                isOnline = false
            ),
            // Unregistered contacts that should appear under "Invite"
            Contact(
                id = "seed_contact_jordan",
                name = "Jordan Miller",
                phone = "+1 (555) 051-9988",
                isRegistered = false
            ),
            Contact(
                id = "seed_contact_maya",
                name = "Maya Patel",
                phone = "+1 (555) 062-7711",
                isRegistered = false
            ),
            Contact(
                id = "seed_contact_chris",
                name = "Chris Evans",
                phone = "+1 (555) 073-6622",
                isRegistered = false
            ),
            Contact(
                id = "seed_contact_taylor",
                name = "Taylor Swift",
                phone = "+1 (555) 084-5533",
                isRegistered = false
            ),
            Contact(
                id = "seed_contact_sam",
                name = "Sam Altman",
                phone = "+1 (555) 095-4422",
                isRegistered = false
            )
        )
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
                return@withContext getRes.body()!!.moment!!.id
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
                return@withContext postRes.body()!!.moment!!.id
            }
        } catch (e: Exception) {
            Log.w(TAG, "createMoment API error, fallback to pairKey: ${e.message}")
        }

        return@withContext "moment_$pairKey"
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
            updateLastInteraction(existingGroup.id, System.currentTimeMillis())
            return@withContext existingGroup.id
        }

        val title = customTitle ?: (contacts.take(3).joinToString(", ") { it.name } +
                if (contacts.size > 3) " +${contacts.size - 3}" else "")

        var momentId = "group_${UUID.randomUUID()}"

        try {
            val res = apiService.createMoment(
                CreateMomentRequest(
                    members = allMembers,
                    name = title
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
            updateLastInteraction(existingGroupById.id, System.currentTimeMillis())
            return@withContext existingGroupById.id
        }

        val groupChat = GroupChat(
            id = momentId,
            title = title,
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
