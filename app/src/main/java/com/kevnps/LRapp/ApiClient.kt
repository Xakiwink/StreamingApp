package com.kevnps.LRapp

import android.util.Log
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import okhttp3.JavaNetCookieJar
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.net.CookieHandler
import java.net.CookieManager
import java.net.CookiePolicy
import java.util.concurrent.TimeUnit

/**
 * Shared API client: OkHttp + logging + cookie jar, Retrofit with Gson.
 * All APIs use ApiConfig.BASE_URL.
 * Categories/videos require session (require_auth); cookie jar sends session after login.
 */
object ApiClient {

    private val cookieManager = CookieManager().apply {
        setCookiePolicy(CookiePolicy.ACCEPT_ALL)
    }.also { CookieHandler.setDefault(it) }

    private val logging = HttpLoggingInterceptor { Log.d("API", it) }.apply {
        level = HttpLoggingInterceptor.Level.BODY
    }

    private val okHttp = OkHttpClient.Builder()
        .cookieJar(JavaNetCookieJar(cookieManager))
        .addInterceptor(logging)
        .connectTimeout(60, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .build()

    /** Same OkHttpClient used by Retrofit. Use for ExoPlayer OkHttpDataSource so video requests send session cookies. */
    val okHttpClient: OkHttpClient get() = okHttp

    /** OkHttpClient for video playback: same cookies as API, longer read timeout for buffering. */
    val okHttpClientForMedia: OkHttpClient by lazy {
        okHttp.newBuilder()
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .build()
    }

    val retrofit: Retrofit by lazy {
        Retrofit.Builder()
            .baseUrl(ApiConfig.BASE_URL)
            .client(okHttp)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
    }

    inline fun <reified T> create(): T = retrofit.create(T::class.java)
}

/** Error body for 4xx/5xx: {"success": false, "message": "..."} - use for login/register/etc. */
data class ApiErrorBody(
    @SerializedName("success") val success: Boolean? = null,
    @SerializedName("message") val message: String? = null
) {
    companion object {
        private val gson = Gson()
        fun messageFrom(response: Response<*>): String? {
            val errStr = response.errorBody()?.string() ?: return null
            return gson.fromJson(errStr, ApiErrorBody::class.java)?.message
        }
    }
}
