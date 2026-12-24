package com.hushroom.app.data.model

import com.google.gson.annotations.SerializedName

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
    val message: String? = null,
    val isNewUser: Boolean? = null
)

data class SendOtpRequest(
    val phone: String
)

data class SendOtpResponse(
    val success: Boolean,
    val message: String? = null,
    val otp: String? = null,
    val error: String? = null
)

data class VerifyOtpRequest(
    val phone: String,
    val code: String,
    val name: String? = null,
    val mode: String = "login"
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

data class SearchUserDto(
    @SerializedName("user_id") val rawUserId: String? = null,
    @SerializedName("userId") val rawUserId2: String? = null,
    @SerializedName("id") val rawId: String? = null,
    @SerializedName("_id") val rawId2: String? = null,
    @SerializedName("username") val rawUsername: String? = null,
    @SerializedName("name") val rawName: String? = null,
    @SerializedName("profile_pic_url") val profile_pic_url: String? = null,
    @SerializedName("relationship") val rawRelationship: String? = null
) {
    val user_id: String
        get() = rawUserId ?: rawUserId2 ?: rawId ?: rawId2 ?: ""

    val username: String
        get() = rawUsername ?: rawName ?: "user"

    val name: String?
        get() = rawName ?: rawUsername

    val relationship: String
        get() = rawRelationship ?: "none"
}

data class ParsedUserSearchResult(
    val nonFriends: List<SearchUserDto>,
    val friends: List<SearchUserDto>,
    val hasMore: Boolean
)

fun parseUserSearchResponse(json: com.google.gson.JsonElement?, gson: com.google.gson.Gson = com.google.gson.Gson()): ParsedUserSearchResult {
    if (json == null || json.isJsonNull) {
        return ParsedUserSearchResult(emptyList(), emptyList(), false)
    }

    val nonFriendsList = mutableListOf<SearchUserDto>()
    val friendsList = mutableListOf<SearchUserDto>()
    var hasMore = false

    try {
        if (json.isJsonArray) {
            val array = json.asJsonArray
            for (elem in array) {
                val user = gson.fromJson(elem, SearchUserDto::class.java)
                if (user != null) {
                    if (user.relationship == "friends") {
                        friendsList.add(user)
                    } else {
                        nonFriendsList.add(user)
                    }
                }
            }
        } else if (json.isJsonObject) {
            val obj = json.asJsonObject

            if (obj.has("hasMore")) {
                hasMore = try { obj.get("hasMore").asBoolean } catch (e: Exception) { false }
            }

            val dataElem = obj.get("data")
            if (dataElem != null && dataElem.isJsonArray) {
                for (elem in dataElem.asJsonArray) {
                    val user = gson.fromJson(elem, SearchUserDto::class.java)
                    if (user != null) {
                        if (user.relationship == "friends") {
                            friendsList.add(user)
                        } else {
                            nonFriendsList.add(user)
                        }
                    }
                }
            } else {
                val rootObj = if (dataElem != null && dataElem.isJsonObject) dataElem.asJsonObject else obj

                val nfElem = if (rootObj.has("nonFriends")) rootObj.get("nonFriends") else obj.get("nonFriends")
                val frElem = if (rootObj.has("friends")) rootObj.get("friends") else obj.get("friends")
                val usersElem = if (rootObj.has("users")) rootObj.get("users") else if (rootObj.has("results")) rootObj.get("results") else null

                if (nfElem != null && nfElem.isJsonArray) {
                    for (elem in nfElem.asJsonArray) {
                        val user = gson.fromJson(elem, SearchUserDto::class.java)
                        if (user != null) nonFriendsList.add(user)
                    }
                }
                if (frElem != null && frElem.isJsonArray) {
                    for (elem in frElem.asJsonArray) {
                        val user = gson.fromJson(elem, SearchUserDto::class.java)
                        if (user != null) friendsList.add(user)
                    }
                }
                if (usersElem != null && usersElem.isJsonArray) {
                    for (elem in usersElem.asJsonArray) {
                        val user = gson.fromJson(elem, SearchUserDto::class.java)
                        if (user != null) {
                            if (user.relationship == "friends") friendsList.add(user) else nonFriendsList.add(user)
                        }
                    }
                }
            }
        }
    } catch (e: Exception) {
        android.util.Log.e("UserSearchParser", "Error parsing search response JSON: $json", e)
    }

    return ParsedUserSearchResult(nonFriendsList, friendsList, hasMore)
}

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
    @SerializedName("request_id") val rawRequestId: String? = null,
    @SerializedName("id") val rawId: String? = null,
    @SerializedName("from_user_id") val rawFromUserId: String? = null,
    @SerializedName("userId") val rawFromUserId2: String? = null,
    @SerializedName("username") val rawUsername: String? = null,
    @SerializedName("name") val rawName: String? = null,
    @SerializedName("profile_pic_url") val profile_pic_url: String? = null,
    @SerializedName("created_at") val created_at: String? = null
) {
    val request_id: String
        get() = rawRequestId ?: rawId ?: ""

    val from_user_id: String?
        get() = rawFromUserId ?: rawFromUserId2

    val username: String?
        get() = rawUsername ?: rawName

    val name: String?
        get() = rawName ?: rawUsername
}

data class PendingRequestsResponse(
    val data: List<PendingRequestDto>? = null,
    val success: Boolean? = null
)

data class BlockedUserDto(
    @SerializedName("userId") val userId: String,
    @SerializedName("name") val name: String? = null,
    @SerializedName("username") val username: String? = null,
    @SerializedName("thumbnailUrl") val thumbnailUrl: String? = null
)

data class BlockedUsersResponse(
    @SerializedName("users") val users: List<BlockedUserDto>? = null,
    @SerializedName("success") val success: Boolean? = null,
    @SerializedName("count") val count: Int? = null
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
    @SerializedName("toUserId") val toUserId: String,
    @SerializedName("to_user_id") val to_user_id: String = toUserId
)

data class CancelFriendRequest(
    @SerializedName("toUserId") val toUserId: String? = null,
    @SerializedName("to_user_id") val to_user_id: String? = toUserId,
    @SerializedName("targetUserId") val targetUserId: String? = toUserId,
    @SerializedName("target_user_id") val target_user_id: String? = toUserId,
    @SerializedName("userId") val userId: String? = toUserId,
    @SerializedName("user_id") val user_id: String? = toUserId,
    @SerializedName("userB") val userB: String? = toUserId,
    @SerializedName("user_b") val user_b: String? = toUserId
)



