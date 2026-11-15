package com.hushroom.app.data.local

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson
import com.hushroom.app.data.model.AuthUser

class SessionManager(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
    private val gson = Gson()

    companion object {
        private const val PREF_NAME = "hushroom_prefs"
        private const val KEY_TOKEN = "auth_token"
        private const val KEY_USER = "auth_user"
        private const val KEY_BASE_URL = "base_url"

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
