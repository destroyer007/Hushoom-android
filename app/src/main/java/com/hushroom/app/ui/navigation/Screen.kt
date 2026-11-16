package com.hushroom.app.ui.navigation

import java.net.URLEncoder
import java.nio.charset.StandardCharsets

sealed class Screen(val route: String) {
    object Home : Screen("home")
    object Login : Screen("login")
    object CreateMoment : Screen("create_moment")
    object Profile : Screen("profile")
    object ProfileEdit : Screen("profile_edit")
    object FriendList : Screen("friend_list")
    object FriendRequests : Screen("friend_requests")
    object CloseFriends : Screen("close_friends")
    object BlockedUsers : Screen("blocked_users")
    object AddFriends : Screen("add_friends")

    object ChatRoom : Screen("chat_room/{momentId}?title={title}&isGroup={isGroup}") {
        fun createRoute(momentId: String, title: String, isGroup: Boolean = false): String {
            val encodedTitle = URLEncoder.encode(title, StandardCharsets.UTF_8.toString())
            return "chat_room/$momentId?title=$encodedTitle&isGroup=$isGroup"
        }
    }

    object MomentRoom : Screen("moment_room/{momentId}") {
        fun createRoute(momentId: String) = "moment_room/$momentId"
    }

    object FriendProfile : Screen("friend_profile/{userId}") {
        fun createRoute(userId: String) = "friend_profile/$userId"
    }

    object GroupDetails : Screen("group_details/{momentId}") {
        fun createRoute(momentId: String) = "group_details/$momentId"
    }
}
