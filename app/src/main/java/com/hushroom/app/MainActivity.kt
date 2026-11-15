package com.hushroom.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.hushroom.app.ui.navigation.Screen
import com.hushroom.app.ui.screens.AddFriendsScreen
import com.hushroom.app.ui.screens.BlockedUsersScreen
import com.hushroom.app.ui.screens.ChatRoomScreen
import com.hushroom.app.ui.screens.CloseFriendsScreen
import com.hushroom.app.ui.screens.CreateMomentScreen
import com.hushroom.app.ui.screens.FriendListScreen
import com.hushroom.app.ui.screens.FriendRequestsScreen
import com.hushroom.app.ui.screens.HomeScreen
import com.hushroom.app.ui.screens.LoginScreen
import com.hushroom.app.ui.screens.MomentRoomScreen
import com.hushroom.app.ui.screens.ProfileEditScreen
import com.hushroom.app.ui.screens.ProfileScreen
import com.hushroom.app.ui.theme.HushroomTheme
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            HushroomTheme {
                val navController = rememberNavController()
                val isLoggedIn = HushroomApp.instance.sessionManager.isLoggedIn
                val startDest = if (isLoggedIn) Screen.Home.route else Screen.Login.route

                NavHost(
                    navController = navController,
                    startDestination = startDest
                ) {
                    composable(Screen.Login.route) {
                        LoginScreen(
                            onLoginSuccess = {
                                navController.navigate(Screen.Home.route) {
                                    popUpTo(Screen.Login.route) { inclusive = true }
                                }
                            }
                        )
                    }

                    composable(Screen.Home.route) {
                        HomeScreen(
                            onNavigateToChat = { momentId, title, isGroup ->
                                navController.navigate(
                                    Screen.ChatRoom.createRoute(momentId, title, isGroup)
                                )
                            },
                            onNavigateToProfile = { navController.navigate(Screen.Profile.route) },
                            onNavigateToAddFriends = { navController.navigate(Screen.AddFriends.route) },
                            onLogout = {
                                navController.navigate(Screen.Login.route) {
                                    popUpTo(0) { inclusive = true }
                                }
                            }
                        )
                    }

                    composable(
                        route = Screen.ChatRoom.route,
                        arguments = listOf(
                            navArgument("momentId") { type = NavType.StringType },
                            navArgument("title") {
                                type = NavType.StringType
                                defaultValue = "Chat"
                            },
                            navArgument("isGroup") {
                                type = NavType.BoolType
                                defaultValue = false
                            }
                        )
                    ) { backStackEntry ->
                        val momentId = backStackEntry.arguments?.getString("momentId") ?: ""
                        val rawTitle = backStackEntry.arguments?.getString("title") ?: "Chat"
                        val title = try {
                            URLDecoder.decode(rawTitle, StandardCharsets.UTF_8.toString())
                        } catch (e: Exception) {
                            rawTitle
                        }
                        val isGroup = backStackEntry.arguments?.getBoolean("isGroup") ?: false

                        ChatRoomScreen(
                            momentId = momentId,
                            title = title,
                            isGroup = isGroup,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(Screen.CreateMoment.route) {
                        CreateMomentScreen(
                            onBack = { navController.popBackStack() },
                            onMomentCreated = { navController.popBackStack() }
                        )
                    }

                    composable(
                        route = Screen.MomentRoom.route,
                        arguments = listOf(navArgument("momentId") { type = NavType.StringType })
                    ) { backStackEntry ->
                        val momentId = backStackEntry.arguments?.getString("momentId") ?: "1"
                        MomentRoomScreen(
                            momentId = momentId,
                            onLeaveRoom = { navController.popBackStack() }
                        )
                    }

                    composable(Screen.Profile.route) {
                        ProfileScreen(
                            onBack = { navController.popBackStack() },
                            onLogout = {
                                navController.navigate(Screen.Login.route) {
                                    popUpTo(0) { inclusive = true }
                                }
                            },
                            onNavigateToEditProfile = { navController.navigate(Screen.ProfileEdit.route) },
                            onNavigateToFriends = { navController.navigate(Screen.FriendList.route) },
                            onNavigateToFriendRequests = { navController.navigate(Screen.FriendRequests.route) },
                            onNavigateToCloseFriends = { navController.navigate(Screen.CloseFriends.route) },
                            onNavigateToAddFriends = { navController.navigate(Screen.AddFriends.route) },
                            onNavigateToBlockedUsers = { navController.navigate(Screen.BlockedUsers.route) }
                        )
                    }

                    composable(Screen.ProfileEdit.route) {
                        ProfileEditScreen(
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(Screen.FriendList.route) {
                        FriendListScreen(
                            onBack = { navController.popBackStack() },
                            onNavigateToAddFriends = { navController.navigate(Screen.AddFriends.route) }
                        )
                    }

                    composable(Screen.FriendRequests.route) {
                        FriendRequestsScreen(
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(Screen.CloseFriends.route) {
                        CloseFriendsScreen(
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(Screen.BlockedUsers.route) {
                        BlockedUsersScreen(
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(Screen.AddFriends.route) {
                        AddFriendsScreen(
                            onBack = { navController.popBackStack() }
                        )
                    }
                }
            }
        }
    }
}
