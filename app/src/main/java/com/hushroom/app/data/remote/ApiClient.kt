package com.hushroom.app.data.remote

import com.hushroom.app.data.local.SessionManager
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

class ApiClient(private val sessionManager: SessionManager) {

    private val dynamicHostInterceptor = Interceptor { chain ->
        var request = chain.request()
        val currentBaseUrl = sessionManager.baseUrl.toHttpUrlOrNull()
        val requestUrl = request.url

        // Do NOT modify host/port or inject auth headers for direct S3 / MinIO presigned uploads
        val isPresignedUpload = requestUrl.queryParameterNames.any { it.startsWith("X-Amz-") } ||
                (currentBaseUrl != null && requestUrl.port != -1 && requestUrl.port != currentBaseUrl.port)

        if (!isPresignedUpload && currentBaseUrl != null) {
            val newUrl = request.url.newBuilder()
                .scheme(currentBaseUrl.scheme)
                .host(currentBaseUrl.host)
                .port(currentBaseUrl.port)
                .build()
            request = request.newBuilder().url(newUrl).build()
        }

        val builder = request.newBuilder()
        if (!isPresignedUpload) {
            sessionManager.token?.let { token ->
                builder.header("Authorization", "Bearer $token")
                builder.header("Cookie", "token=$token")
            }
            if (request.header("Content-Type") == null && request.body !is okhttp3.MultipartBody) {
                builder.header("Content-Type", "application/json")
            }
        }
        chain.proceed(builder.build())
    }

    private val loggingInterceptor = HttpLoggingInterceptor().apply {
        level = HttpLoggingInterceptor.Level.BODY
    }

    private val okHttpClient = OkHttpClient.Builder()
        .addInterceptor(dynamicHostInterceptor)
        .addInterceptor(loggingInterceptor)
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    val apiService: HushroomApiService by lazy {
        Retrofit.Builder()
            .baseUrl("http://localhost:8000/") // Base URL placeholder; dynamicHostInterceptor overrides with sessionManager.baseUrl
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(HushroomApiService::class.java)
    }
}
