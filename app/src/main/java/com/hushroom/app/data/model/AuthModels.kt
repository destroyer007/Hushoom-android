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

data class UserProfileData(
    val id: String? = null,
    val name: String? = null,
    val username: String? = null,
    val bio: String? = null,
    val profile_pic_url: String? = null,
    val email: String? = null,
    val phone: String? = null,
    val gender: String? = null,
    val date_of_birth: String? = null,
    val active_status_enabled: Boolean? = true
)

data class ProfileApiResponse(
    val data: UserProfileData? = null,
    val success: Boolean? = null,
    val message: String? = null
)

data class UpdateProfileRequest(
    val name: String? = null,
    val username: String? = null,
    val bio: String? = null,
    val gender: String? = null,
    val date_of_birth: String? = null,
    val profile_pic_url: String? = null,
    val active_status_enabled: Boolean? = null
)

data class PendingRequestDto(
    val request_id: String,
    val from_user_id: String? = null,
    val username: String? = null,
    val name: String? = null,
    val profile_pic_url: String? = null,
    val created_at: String? = null
)

data class PendingRequestsResponse(
    val data: List<PendingRequestDto>? = null,
    val success: Boolean? = null
)

data class BlockedUserDto(
    val userId: String,
    val name: String? = null,
    val username: String? = null,
    val thumbnailUrl: String? = null
)

data class BlockedUsersResponse(
    val users: List<BlockedUserDto>? = null,
    val success: Boolean? = null
)

data class CloseFriendDto(
    val userId: String,
    val name: String? = null,
    val username: String? = null,
    val thumbnailUrl: String? = null
)

data class CloseFriendsResponse(
    val friends: List<CloseFriendDto>? = null,
    val success: Boolean? = null
)

data class BlockUserRequest(
    val value: Boolean
)

data class FriendRequestSendRequest(
    val to_user_id: String
)

