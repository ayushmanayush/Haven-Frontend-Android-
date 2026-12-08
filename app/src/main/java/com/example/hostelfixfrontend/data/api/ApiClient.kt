package com.example.hostelfixfrontend.data.api

import com.example.hostelfixfrontend.BuildConfig
import com.example.hostelfixfrontend.data.auth.SessionStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

object ApiClient {
    fun create(session: SessionStore): HostelApi {
        val authHeader = Interceptor { chain ->
            val original = chain.request()
            val publicAuthRequest = original.url.encodedPath.startsWith("/api/v1/auth/")
            val token = if (publicAuthRequest) null else runBlocking { session.accessToken.first() }
            val request = original.newBuilder().apply {
                if (publicAuthRequest) removeHeader("Authorization")
                else if (!token.isNullOrBlank()) header("Authorization", "Bearer $token")
            }.build()
            chain.proceed(request)
        }
        val client = OkHttpClient.Builder()
            .addInterceptor(authHeader)
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
        return Retrofit.Builder()
            .baseUrl(BuildConfig.API_BASE_URL)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(HostelApi::class.java)
    }
}
