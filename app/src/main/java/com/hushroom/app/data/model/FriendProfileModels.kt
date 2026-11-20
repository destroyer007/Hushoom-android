package com.hushroom.app.data.model

import com.google.gson.annotations.SerializedName

data class FriendPublicProfile(
    @SerializedName("user_id") val userId: String? = null,
    @SerializedName("username") val username: String? = null,
    @SerializedName("name") val name: String? = null,
    @SerializedName("bio") val bio: String? = null,
    @SerializedName("profile_pic_url") val profilePicUrl: String? = null,
    @SerializedName("is_online") val isOnline: Boolean = false,
    @SerializedName("are_friends") val areFriends: Boolean = false,
    @SerializedName("is_in_close_circle") val isInCloseCircle: Boolean = false,
    @SerializedName("is_muted") val isMuted: Boolean = false,
    @SerializedName("is_blocked") val isBlocked: Boolean = false,
    @SerializedName("vibe") val vibe: FriendVibeDto? = null,
    @SerializedName("friends_since") val friendsSince: String? = null,
    @SerializedName("mutual_friends_count") val mutualFriendsCount: Int = 0,
    @SerializedName("shared_groups") val sharedGroups: List<String>? = null,
    @SerializedName("tags") val tags: List<String>? = null,
    @SerializedName("relationship") val relationship: String? = null,
    @SerializedName("has_pending_request") val hasPendingRequest: Boolean = false
)

data class FriendVibeDto(
    val emoji: String,
    val text: String
)

data class FriendProfileResponse(
    val success: Boolean = false,
    val data: FriendPublicProfile? = null
)

data class CommonGroupDto(
    val id: String,
    val title: String? = null,
    @SerializedName("theme_id") val themeId: Int = 0,
    @SerializedName("member_count") val memberCount: Int = 0,
    @SerializedName("creation_date") val creationDate: String? = null,
    @SerializedName("last_updated") val lastUpdated: String? = null
)

data class CommonGroupsResponse(
    val success: Boolean = false,
    val data: List<CommonGroupDto>? = null
)

data class MutualFriendDto(
    @SerializedName("user_id") val userId: String? = null,
    @SerializedName("name") val name: String? = null,
    @SerializedName("username") val username: String? = null,
    @SerializedName("thumbnail_url") val thumbnailUrl: String? = null,
    @SerializedName("profile_pic_url") val profilePicUrl: String? = null
)

data class MutualFriendsResponse(
    val success: Boolean = false,
    val data: List<MutualFriendDto>? = null
)

data class SetConnectionFlagRequest(
    val value: Boolean
)

data class RemoveFriendRequest(
    @SerializedName("targetUserId") val targetUserId: String
)

data class MomentMemberDto(
    val id: String,
    val name: String? = null,
    val username: String? = null,
    val isOnline: Boolean = false,
    val isMe: Boolean = false
)

data class MomentDetailsDto(
    val id: String,
    val title: String? = null,
    val type: String? = null,
    val createdAt: String? = null,
    val isMuted: Boolean = false,
    val members: List<MomentMemberDto> = emptyList()
)

data class MomentDetailsResponse(
    val success: Boolean = false,
    val moment: MomentDetailsDto? = null
)

data class ReportMomentRequest(
    val reason: String? = null
)
