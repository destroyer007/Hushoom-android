package com.hushroom.app.data.local

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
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
        private const val KEY_GROUP_CHATS = "group_chats"
        private const val KEY_LAST_INTERACTION = "last_interaction_times"
        private const val KEY_LAST_MESSAGE_PREVIEWS = "last_message_previews"

        // Your laptop's local Wi-Fi IP address
        const val DEFAULT_BASE_URL = "http://192.168.1.7:8000"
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
        get() = prefs.getString(KEY_BASE_URL, DEFAULT_BASE_URL) ?: DEFAULT_BASE_URL
        set(value) = prefs.edit().putString(KEY_BASE_URL, value).apply()

    val isLoggedIn: Boolean
        get() = !token.isNullOrBlank()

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
            currentList[index] = groupChat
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
        val json = gson.toJson(map)
        prefs.edit().putString(KEY_LAST_INTERACTION, json).apply()

        // If it's a group chat, also update its lastInteractionTime field in stored list
        val groups = getGroupChats()
        val gIndex = groups.indexOfFirst { it.id == key }
        if (gIndex >= 0) {
            val updatedGroup = groups[gIndex].copy(lastInteractionTime = timestamp)
            val updatedList = groups.toMutableList().apply { set(gIndex, updatedGroup) }
            prefs.edit().putString(KEY_GROUP_CHATS, gson.toJson(updatedList)).apply()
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
        val json = gson.toJson(map)
        prefs.edit().putString(KEY_LAST_MESSAGE_PREVIEWS, json).apply()
        updateLastInteraction(key, timestamp)

        // If it's a group chat, also update lastMessagePreview in stored list
        val groups = getGroupChats()
        val gIndex = groups.indexOfFirst { it.id == key }
        if (gIndex >= 0) {
            val updatedGroup = groups[gIndex].copy(
                lastInteractionTime = timestamp,
                lastMessagePreview = preview
            )
            val updatedList = groups.toMutableList().apply { set(gIndex, updatedGroup) }
            prefs.edit().putString(KEY_GROUP_CHATS, gson.toJson(updatedList)).apply()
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
