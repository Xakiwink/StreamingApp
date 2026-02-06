package com.kevnps.LRapp.api

import com.google.gson.annotations.SerializedName
import retrofit2.Call
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Query

/** User list item from API */
data class User(
    @SerializedName("id") val id: Int,
    @SerializedName("username") val username: String,
    @SerializedName("email") val email: String,
    @SerializedName("role") val role: String,
    @SerializedName("created_at") val createdAt: String? = null
)

/** Response: { success, message, data: { users, pagination } } */
data class UsersResponse(
    @SerializedName("success") val success: Boolean? = null,
    @SerializedName("data") val data: UsersData? = null
) {
    val list: List<User> get() = data?.users ?: emptyList()
}

data class UsersData(
    @SerializedName("users") val users: List<User>? = null,
    @SerializedName("pagination") val pagination: Pagination? = null
)

/** Request: POST /api/users/create.php */
data class CreateUserRequest(
    @SerializedName("username") val username: String,
    @SerializedName("email") val email: String,
    @SerializedName("password") val password: String,
    @SerializedName("role") val role: String = "student"
)

/** Request: PUT /api/users/update.php */
data class UpdateUserRequest(
    @SerializedName("id") val id: Int,
    @SerializedName("username") val username: String,
    @SerializedName("email") val email: String,
    @SerializedName("role") val role: String,
    @SerializedName("password") val password: String? = null
)

/** Response: { success, message, data: User } */
data class UserDetailResponse(
    @SerializedName("success") val success: Boolean? = null,
    @SerializedName("data") val data: User? = null
) {
    val item: User? get() = data
}

interface UserApiService {
    @GET("users/list.php")
    fun listUsers(
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 100,
        @Query("role") role: String? = null
    ): Call<UsersResponse>

    @GET("users/get.php")
    fun getUser(@Query("id") id: Int): Call<UserDetailResponse>

    @POST("users/create.php")
    fun createUser(@Body body: CreateUserRequest): Call<UserDetailResponse>

    @PUT("users/update.php")
    fun updateUser(@Body body: UpdateUserRequest): Call<UserDetailResponse>

    @DELETE("users/delete.php")
    fun deleteUser(@Query("id") id: Int): Call<GenericSuccessResponse>
}
