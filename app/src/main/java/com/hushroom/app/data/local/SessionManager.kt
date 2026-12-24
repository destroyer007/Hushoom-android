package com.hushroom.app.data.local

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.hushroom.app.BuildConfig
import com.hushroom.app.data.model.AuthUser
import com.hushroom.app.data.model.GroupChat

class SessionManager(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
    private val gson = Gson()

    companion object {
        private const val PREF_NAME = "hushroom_prefs"
        private const val KEY_TOKEN = "auth_token"
        private const val KEY_USER = "auth_user"
        private const val KEY_BASE_URL = "base_url"
        private const val KEY_LAST_CODE_DEFAULT_BASE_URL = "last_code_default_base_url"
        private const val KEY_GROUP_CHATS = "group_chats"
        private const val KEY_LAST_INTERACTION = "last_interaction_times"
        private const val KEY_LAST_MESSAGE_PREVIEWS = "last_message_previews"

        // Base URL loaded dynamically from local.properties via BuildConfig
        val DEFAULT_BASE_URL: String = BuildConfig.DEFAULT_BASE_URL
    }

    var token: String?
        get() = prefs.getString(KEY_TOKEN, null)
        set(value) = prefs.edit().putString(KEY_TOKEN, value).apply()

    var currentUser: AuthUser?
        get() {
            val json = prefs.getString(KEY_USER, null) ?: return null
            return try {
                gson.fromJson(json, AuthUser::class.java)
            } catch (e: Exception) {
                null
            }
        }
        set(value) {
            val json = if (value != null) gson.toJson(value) else null
            prefs.edit().putString(KEY_USER, json).apply()
        }

    var baseUrl: String
        get() {
            val savedUrl = prefs.getString(KEY_BASE_URL, null)
            val lastCodeDefault = prefs.getString(KEY_LAST_CODE_DEFAULT_BASE_URL, null)
            if (savedUrl == null || lastCodeDefault != DEFAULT_BASE_URL || (savedUrl.startsWith("http://192.168.") && savedUrl != DEFAULT_BASE_URL)) {
                // Automatically sync saved URL whenever DEFAULT_BASE_URL changes or old IP is found!
                prefs.edit()
                    .putString(KEY_BASE_URL, DEFAULT_BASE_URL)
                    .putString(KEY_LAST_CODE_DEFAULT_BASE_URL, DEFAULT_BASE_URL)
                    .apply()
                return DEFAULT_BASE_URL
            }
            return savedUrl
        }
        set(value) = prefs.edit().putString(KEY_BASE_URL, value).apply()

    val isLoggedIn: Boolean
        get() = !token.isNullOrBlank()

    private val KEY_MOMENT_MAPPING = "moment_mapping"

    fun saveMomentMapping(contactKey: String, momentId: String) {
        val map = getMomentMappingMap().toMutableMap()
        map[contactKey] = momentId
        map[momentId] = contactKey
        prefs.edit().putString(KEY_MOMENT_MAPPING, gson.toJson(map)).apply()
    }

    fun getMappedKey(key: String): String? {
        return getMomentMappingMap()[key]
    }

    private fun getMomentMappingMap(): Map<String, String> {
        val json = prefs.getString(KEY_MOMENT_MAPPING, null) ?: return emptyMap()
        return try {
            val type = object : TypeToken<Map<String, String>>() {}.type
            gson.fromJson(json, type) ?: emptyMap()
        } catch (e: Exception) {
            emptyMap()
        }
    }

    fun getGroupChats(): List<GroupChat> {
        val json = prefs.getString(KEY_GROUP_CHATS, null) ?: return emptyList()
        return try {
            val type = object : TypeToken<List<GroupChat>>() {}.type
            gson.fromJson<List<GroupChat>>(json, type) ?: emptyList()
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun saveGroupChat(groupChat: GroupChat) {
        val currentList = getGroupChats().toMutableList()
        val index = currentList.indexOfFirst { it.id == groupChat.id }
        if (index >= 0) {
            val existing = currentList[index]
            currentList[index] = groupChat.copy(
                memberNames = if (groupChat.memberNames.isNotEmpty()) groupChat.memberNames else existing.memberNames,
                memberIds = if (groupChat.memberIds.isNotEmpty()) groupChat.memberIds else existing.memberIds,
                lastMessagePreview = groupChat.lastMessagePreview ?: existing.lastMessagePreview,
                lastInteractionTime = maxOf(groupChat.lastInteractionTime, existing.lastInteractionTime)
            )
        } else {
            currentList.add(groupChat)
        }
        val json = gson.toJson(currentList)
        prefs.edit().putString(KEY_GROUP_CHATS, json).apply()
        updateLastInteraction(groupChat.id, groupChat.lastInteractionTime)
        if (groupChat.lastMessagePreview != null) {
            saveLastMessagePreview(groupChat.id, groupChat.lastMessagePreview, groupChat.lastInteractionTime)
        }
    }

    fun updateLastInteraction(key: String, timestamp: Long = System.currentTimeMillis()) {
        val map = getLastInteractionMap().toMutableMap()
        map[key] = timestamp
        
        val mappedKey = getMomentMappingMap()[key]
        if (mappedKey != null) {
            map[mappedKey] = timestamp
        }
        
        val json = gson.toJson(map)
        prefs.edit().putString(KEY_LAST_INTERACTION, json).apply()

        // If it's a group chat, also update its lastInteractionTime field in stored list
        val groups = getGroupChats()
        var updated = false
        val newList = groups.toMutableList()
        
        val gIndex = newList.indexOfFirst { it.id == key }
        if (gIndex >= 0) {
            newList[gIndex] = newList[gIndex].copy(lastInteractionTime = timestamp)
            updated = true
        }
        
        if (mappedKey != null) {
            val mIndex = newList.indexOfFirst { it.id == mappedKey }
            if (mIndex >= 0) {
                newList[mIndex] = newList[mIndex].copy(lastInteractionTime = timestamp)
                updated = true
            }
        }
        
        if (updated) {
            prefs.edit().putString(KEY_GROUP_CHATS, gson.toJson(newList)).apply()
        }
    }

    fun getLastInteraction(key: String): Long {
        return getLastInteractionMap()[key] ?: 0L
    }

    private fun getLastInteractionMap(): Map<String, Long> {
        val json = prefs.getString(KEY_LAST_INTERACTION, null) ?: return emptyMap()
        return try {
            val type = object : TypeToken<Map<String, Long>>() {}.type
            gson.fromJson<Map<String, Long>>(json, type) ?: emptyMap()
        } catch (e: Exception) {
            emptyMap()
        }
    }

    fun saveLastMessagePreview(key: String, preview: String, timestamp: Long = System.currentTimeMillis()) {
        val map = getLastMessagePreviewsMap().toMutableMap()
        map[key] = preview
        
        val mappedKey = getMomentMappingMap()[key]
        if (mappedKey != null) {
            map[mappedKey] = preview
        }
        
        val json = gson.toJson(map)
        prefs.edit().putString(KEY_LAST_MESSAGE_PREVIEWS, json).apply()
        updateLastInteraction(key, timestamp)

        // If it's a group chat, also update lastMessagePreview in stored list
        val groups = getGroupChats()
        var updated = false
        val newList = groups.toMutableList()
        
        val gIndex = newList.indexOfFirst { it.id == key }
        if (gIndex >= 0) {
            newList[gIndex] = newList[gIndex].copy(
                lastInteractionTime = timestamp,
                lastMessagePreview = preview
            )
            updated = true
        }
        
        if (mappedKey != null) {
            val mIndex = newList.indexOfFirst { it.id == mappedKey }
            if (mIndex >= 0) {
                newList[mIndex] = newList[mIndex].copy(
                    lastInteractionTime = timestamp,
                    lastMessagePreview = preview
                )
                updated = true
            }
        }
        
        if (updated) {
            prefs.edit().putString(KEY_GROUP_CHATS, gson.toJson(newList)).apply()
        }
    }

    fun getLastMessagePreview(key: String): String? {
        return getLastMessagePreviewsMap()[key]
    }

    private fun getLastMessagePreviewsMap(): Map<String, String> {
        val json = prefs.getString(KEY_LAST_MESSAGE_PREVIEWS, null) ?: return emptyMap()
        return try {
            val type = object : TypeToken<Map<String, String>>() {}.type
            gson.fromJson<Map<String, String>>(json, type) ?: emptyMap()
        } catch (e: Exception) {
            emptyMap()
        }
    }

    fun logout() {
        prefs.edit().remove(KEY_TOKEN).remove(KEY_USER).apply()
    }

    /**
     * Clears any legacy mock test session leftover from previous builds.
     */
    fun ensureLocalSession() {
        if (token == "dev_token_user_1") {
            logout()
        }
    }
}
