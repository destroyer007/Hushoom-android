package com.hushroom.app.data.remote

import com.hushroom.app.data.model.AuthResponse
import com.hushroom.app.data.model.BlockUserRequest
import com.hushroom.app.data.model.BlockedUsersResponse
import com.hushroom.app.data.model.CancelFriendRequest
import com.hushroom.app.data.model.CloseFriendsResponse
import com.hushroom.app.data.model.CreateMomentRequest
import com.hushroom.app.data.model.FriendRequestSendRequest
import com.hushroom.app.data.model.FriendsResponse
import com.hushroom.app.data.model.LoginRequest
import com.hushroom.app.data.model.MomentResponse
import com.hushroom.app.data.model.PendingRequestsResponse
import com.hushroom.app.data.model.ProfileApiResponse
import com.hushroom.app.data.model.SendOtpRequest
import com.hushroom.app.data.model.SendOtpResponse
import com.hushroom.app.data.model.VerifyOtpRequest
import com.hushroom.app.data.model.SignupRequest
import com.hushroom.app.data.model.UpdateProfileRequest
import com.hushroom.app.data.model.ProfilePictureUploadResponse
import com.hushroom.app.data.model.ProfilePictureUrlResponse
import com.hushroom.app.data.model.CallTokenRequest
import com.hushroom.app.data.model.CallTokenResponse
import com.hushroom.app.data.model.CallTokenApiResponse
import okhttp3.MultipartBody
import okhttp3.RequestBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Multipart
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Url

interface HushroomApiService {

    @POST("api/v1/auth/send-otp")
    suspend fun sendOtp(@Body request: SendOtpRequest): Response<SendOtpResponse>

    @POST("api/v1/auth/verify-otp")
    suspend fun verifyOtp(@Body request: VerifyOtpRequest): Response<AuthResponse>

    @POST("api/v1/auth/login")
    suspend fun login(@Body request: LoginRequest): Response<AuthResponse>

    @POST("api/v1/auth/signup")
    suspend fun signup(@Body request: SignupRequest): Response<AuthResponse>

    @POST("api/v1/calls/token")
    suspend fun getCallToken(@Body request: CallTokenRequest): Response<CallTokenApiResponse>

    @GET("api/v1/profile/me")
    suspend fun getProfile(): Response<ProfileApiResponse>

    @PUT("api/v1/profile/me")
    suspend fun updateProfile(@Body request: UpdateProfileRequest): Response<ProfileApiResponse>

    @Multipart
    @POST("api/v1/profile-pictures/upload")
    suspend fun uploadProfilePicture(
        @Part file: MultipartBody.Part
    ): Response<ProfilePictureUploadResponse>

    @GET("api/v1/profile-pictures/{userId}/thumbnail")
    suspend fun getProfileThumbnail(
        @Path("userId") userId: String
    ): Response<ProfilePictureUrlResponse>

    @GET("api/v1/profile-pictures/{userId}/original")
    suspend fun getProfileOriginal(
        @Path("userId") userId: String
    ): Response<ProfilePictureUrlResponse>

    @DELETE("api/v1/profile-pictures")
    suspend fun deleteProfilePicture(): Response<Map<String, Any>>

    @GET("api/v1/friend-requests/pending")
    suspend fun getPendingFriendRequests(): Response<PendingRequestsResponse>

    @GET("api/v1/friend-requests/sent")
    suspend fun getSentFriendRequests(): Response<PendingRequestsResponse>

    @POST("api/v1/friend-requests/{requestId}/{action}")
    suspend fun respondFriendRequest(
        @Path("requestId") requestId: String,
        @Path("action") action: String
    ): Response<Map<String, Any>>

    @POST("api/v1/friend-requests")
    suspend fun sendFriendRequest(@Body request: FriendRequestSendRequest): Response<Map<String, Any>>

    @POST("api/v1/friend-requests/cancel")
    suspend fun cancelFriendRequest(
        @Body request: CancelFriendRequest
    ): Response<Map<String, Any>>

    @POST("api/v1/friend-requests/{userId}/cancel")
    suspend fun cancelFriendRequestTargetInPath(
        @Path("userId") userId: String
    ): Response<Map<String, Any>>

    @DELETE("api/v1/friend-requests/{userId}")
    suspend fun deleteFriendRequest(
        @Path("userId") userId: String
    ): Response<Map<String, Any>>

    @DELETE("api/v1/friend-requests/cancel/{userId}")
    suspend fun deleteCancelFriendRequest(
        @Path("userId") userId: String
    ): Response<Map<String, Any>>

    @GET("api/v1/friendships")
    suspend fun getFriends(): Response<FriendsResponse>

    @GET("api/v1/friendships/close-circle")
    suspend fun getCloseFriends(): Response<CloseFriendsResponse>

    @GET("api/v1/friendships/blocked")
    suspend fun getBlockedUsers(): Response<BlockedUsersResponse>

    @PATCH("api/v1/connections/{userId}/block")
    suspend fun setBlockUser(
        @Path("userId") userId: String,
        @Body request: BlockUserRequest
    ): Response<Map<String, Any>>

    @GET("api/v1/friends/{userId}")
    suspend fun getFriendList(
        @Path("userId") userId: String,
        @Query("limit") limit: Int = 50,
        @Query("offset") offset: Int = 0
    ): Response<FriendsResponse>

    @GET("api/v1/users/search")
    suspend fun searchUsers(
        @Query("query") query: String,
        @Query("limit") limit: Int = 20,
        @Query("offset") offset: Int = 0
    ): Response<com.google.gson.JsonElement>

    @GET("api/v1/moments/direct")
    suspend fun getDirectMoment(
        @Query("pairKey") pairKey: String
    ): Response<MomentResponse>

    @POST("api/v1/moments")
    suspend fun createMoment(
        @Body request: CreateMomentRequest
    ): Response<MomentResponse>

    @POST("api/v1/account/pause")
    suspend fun pauseAccount(): Response<Map<String, Any>>

    @DELETE("api/v1/account/delete")
    suspend fun deleteAccount(): Response<Map<String, Any>>

    @GET("api/v1/friends/{userId}/profile")
    suspend fun getFriendProfile(
        @Path("userId") userId: String
    ): Response<com.hushroom.app.data.model.FriendProfileResponse>

    @GET("api/v1/users/{userId}/common-groups")
    suspend fun getCommonGroups(
        @Path("userId") userId: String,
        @Query("limit") limit: Int = 20
    ): Response<com.hushroom.app.data.model.CommonGroupsResponse>

    @GET("api/v1/friends/{userId}/mutual")
    suspend fun getMutualFriends(
        @Path("userId") userId: String,
        @Query("limit") limit: Int = 50,
        @Query("offset") offset: Int = 0
    ): Response<com.hushroom.app.data.model.MutualFriendsResponse>

    @PATCH("api/v1/connections/{userId}/close-circle")
    suspend fun setCloseCircle(
        @Path("userId") userId: String,
        @Body request: com.hushroom.app.data.model.SetConnectionFlagRequest
    ): Response<Map<String, Any>>

    @PATCH("api/v1/connections/{userId}/mute")
    suspend fun setFriendMuted(
        @Path("userId") userId: String,
        @Body request: com.hushroom.app.data.model.SetConnectionFlagRequest
    ): Response<Map<String, Any>>

    @PATCH("api/v1/connections/{userId}/block")
    suspend fun setFriendBlocked(
        @Path("userId") userId: String,
        @Body request: com.hushroom.app.data.model.SetConnectionFlagRequest
    ): Response<Map<String, Any>>

    @POST("api/v1/friendships/remove")
    suspend fun removeFriend(
        @Body request: com.hushroom.app.data.model.RemoveFriendRequest
    ): Response<Map<String, Any>>

    @GET("api/v1/moments/{momentId}")
    suspend fun getMomentDetails(
        @Path("momentId") momentId: String
    ): Response<com.hushroom.app.data.model.MomentDetailsResponse>

    @PATCH("api/v1/moments/{momentId}/mute")
    suspend fun setMomentMuted(
        @Path("momentId") momentId: String,
        @Body request: com.hushroom.app.data.model.SetConnectionFlagRequest
    ): Response<Map<String, Any>>

    @POST("api/v1/moments/{momentId}/report")
    suspend fun reportMoment(
        @Path("momentId") momentId: String,
        @Body request: com.hushroom.app.data.model.ReportMomentRequest = com.hushroom.app.data.model.ReportMomentRequest()
    ): Response<Map<String, Any>>

    @POST("api/v1/moments/{momentId}/leave")
    suspend fun leaveMoment(
        @Path("momentId") momentId: String
    ): Response<Map<String, Any>>

    @GET("api/v1/groups")
    suspend fun getUserGroups(
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 50
    ): Response<List<com.hushroom.app.data.model.ServerGroupDto>>

    @POST("api/v1/media/prepare")
    suspend fun prepareUpload(
        @Body request: com.hushroom.app.data.model.PrepareUploadRequest
    ): Response<com.hushroom.app.data.model.PrepareUploadResponse>

    @POST("api/v1/media/prepare-batch")
    suspend fun prepareUploadBatch(
        @Body request: com.hushroom.app.data.model.PrepareUploadBatchRequest
    ): Response<com.hushroom.app.data.model.PrepareUploadBatchResponse>

    @POST("api/v1/media/confirm")
    suspend fun confirmUpload(
        @Body request: com.hushroom.app.data.model.ConfirmUploadRequest
    ): Response<Map<String, Any>>

    @POST("api/v1/media/confirm-batch")
    suspend fun confirmUploadBatch(
        @Body request: com.hushroom.app.data.model.ConfirmUploadBatchRequest
    ): Response<com.hushroom.app.data.model.ConfirmUploadBatchResponse>

    @GET("api/v1/media/{id}/download-url")
    suspend fun getMediaDownloadUrl(
        @Path("id") mediaId: String,
        @Query("thumb") thumb: Boolean = false
    ): Response<com.hushroom.app.data.model.MediaDownloadUrlResponse>

    @PUT
    suspend fun uploadToPresignedUrl(
        @Url url: String,
        @Header("Host") hostHeader: String? = null,
        @Body body: RequestBody
    ): Response<Void>
}

suspend fun HushroomApiService.performCancelFriendRequest(targetUserId: String): Response<Map<String, Any>> {
    val req = CancelFriendRequest(toUserId = targetUserId)

    // 1. POST api/v1/friend-requests/cancel with JSON body
    try {
        val res1 = cancelFriendRequest(req)
        if (res1.isSuccessful || res1.code() == 200 || res1.code() == 204) return res1
    } catch (_: Exception) {}

    // 2. POST api/v1/friend-requests/{userId}/cancel
    try {
        val res2 = cancelFriendRequestTargetInPath(targetUserId)
        if (res2.isSuccessful || res2.code() == 200 || res2.code() == 204) return res2
    } catch (_: Exception) {}

    // 3. DELETE api/v1/friend-requests/{userId}
    try {
        val res3 = deleteFriendRequest(targetUserId)
        if (res3.isSuccessful || res3.code() == 200 || res3.code() == 204) return res3
    } catch (_: Exception) {}

    // 4. DELETE api/v1/friend-requests/cancel/{userId}
    try {
        val res4 = deleteCancelFriendRequest(targetUserId)
        if (res4.isSuccessful || res4.code() == 200 || res4.code() == 204) return res4
    } catch (_: Exception) {}

    return cancelFriendRequest(req)
}
