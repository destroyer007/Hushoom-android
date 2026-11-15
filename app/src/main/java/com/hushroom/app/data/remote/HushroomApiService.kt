package com.hushroom.app.data.remote

import com.hushroom.app.data.model.AuthResponse
import com.hushroom.app.data.model.CreateMomentRequest
import com.hushroom.app.data.model.FriendsResponse
import com.hushroom.app.data.model.LoginRequest
import com.hushroom.app.data.model.MomentResponse
import com.hushroom.app.data.model.SignupRequest
import com.hushroom.app.data.model.UserSearchResponse
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

interface HushroomApiService {

    @POST("api/v1/auth/login")
    suspend fun login(@Body request: LoginRequest): Response<AuthResponse>

    @POST("api/v1/auth/signup")
    suspend fun signup(@Body request: SignupRequest): Response<AuthResponse>

    @GET("api/v1/friendships")
    suspend fun getFriends(): Response<FriendsResponse>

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
    ): Response<UserSearchResponse>

    @GET("api/v1/moments/direct")
    suspend fun getDirectMoment(
        @Query("pairKey") pairKey: String
    ): Response<MomentResponse>

    @POST("api/v1/moments")
    suspend fun createMoment(
        @Body request: CreateMomentRequest
    ): Response<MomentResponse>
}
