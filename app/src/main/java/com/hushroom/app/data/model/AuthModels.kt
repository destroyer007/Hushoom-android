package com.hushroom.app.data.model

data class AuthUser(
    val id: String,
    val email: String? = null,
    val phone: String? = null,
    val username: String? = null,
    val name: String? = null
)

data class AuthResponse(
    val success: Boolean,
    val token: String? = null,
    val user: AuthUser? = null,
    val error: String? = null,
    val message: String? = null
)

data class LoginRequest(
    val identifier: String,
    val password: String
)

data class SignupRequest(
    val identifier: String,
    val password: String,
    val name: String
)

data class MomentResponse(
    val moment: MomentDto? = null,
    val message: String? = null,
    val error: String? = null
)

data class MomentDto(
    val id: String,
    val title: String? = null,
    val type: String? = null,
    val pairKey: String? = null,
    val adminId: String? = null,
    val creationDate: String? = null
)

data class CreateMomentRequest(
    val pairKey: String? = null,
    val members: List<String>,
    val name: String? = null
)

data class FriendsResponse(
    val friends: List<FriendDto>? = null,
    val totalCount: Int? = null
)

data class FriendDto(
    val userId: String,
    val name: String? = null,
    val username: String? = null,
    val thumbnailUrl: String? = null
)

data class UserSearchResponse(
    val data: List<SearchUserDto>? = null
)

data class SearchUserDto(
    val user_id: String,
    val username: String,
    val name: String? = null,
    val profile_pic_url: String? = null,
    val relationship: String? = null
)
