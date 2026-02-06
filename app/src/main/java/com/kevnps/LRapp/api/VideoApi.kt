package com.kevnps.LRapp.api

import com.google.gson.annotations.SerializedName
import okhttp3.MultipartBody
import retrofit2.Call
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Part
import retrofit2.http.Query

/**
 * API models and service for dashboard & video pages.
 * Server path: /var/www/html/streaming/ → API at /streaming/api/
 * Matches PHP endpoints and response format there.
 *
 * Auth: categories and videos require session (require_auth); use same OkHttp client
 * with cookie jar after login so session cookie is sent.
 */

data class Category(
    @SerializedName("id") val id: Int,
    @SerializedName("name") val name: String,
    @SerializedName("description") val description: String? = null,
    @SerializedName("video_count") val videoCount: Int? = null
)

data class Video(
    @SerializedName("id") val id: Int,
    @SerializedName("title") val title: String,
    @SerializedName("description") val description: String? = null,
    @SerializedName("category_id") val categoryId: Int? = null,
    @SerializedName("video_url") val videoUrl: String,
    @SerializedName("thumbnail_url") val thumbnailUrl: String? = null,
    @SerializedName("uploaded_by") val uploadedBy: Int,
    @SerializedName("created_at") val createdAt: String? = null,
    @SerializedName("updated_at") val updatedAt: String? = null,
    @SerializedName("category_name") val categoryName: String? = null,
    @SerializedName("uploaded_by_username") val uploaderName: String? = null
)

/** Response: send_success_response($categories, ...) -> { success, message, data: [Category] } */
data class CategoriesResponse(
    @SerializedName("success") val success: Boolean? = null,
    @SerializedName("data") val data: List<Category>? = null
) {
    val list: List<Category> get() = data ?: emptyList()
}

/** Response: send_success_response($category, ...) -> { success, message, data: Category } */
data class CategoryDetailResponse(
    @SerializedName("success") val success: Boolean? = null,
    @SerializedName("data") val data: Category? = null
) {
    val item: Category? get() = data
}

/** Request: POST /api/categories/create.php */
data class CreateCategoryRequest(
    @SerializedName("name") val name: String,
    @SerializedName("description") val description: String? = null
)

/** Request: PUT /api/categories/update.php */
data class UpdateCategoryRequest(
    @SerializedName("id") val id: Int,
    @SerializedName("name") val name: String,
    @SerializedName("description") val description: String? = null
)

/** Generic { success, message } for delete APIs */
data class GenericSuccessResponse(
    @SerializedName("success") val success: Boolean? = null,
    @SerializedName("message") val message: String? = null
)

/** Response: send_success_response([videos, pagination], ...) -> { success, message, data: { videos, pagination } } */
data class VideosResponse(
    @SerializedName("success") val success: Boolean? = null,
    @SerializedName("data") val data: VideosData? = null
) {
    val list: List<Video> get() = data?.videos ?: emptyList()
}

data class VideosData(
    @SerializedName("videos") val videos: List<Video>? = null,
    @SerializedName("pagination") val pagination: Pagination? = null
)

data class Pagination(
    @SerializedName("page") val page: Int = 1,
    @SerializedName("limit") val limit: Int = 10,
    @SerializedName("total") val total: Int = 0,
    @SerializedName("pages") val pages: Int = 0
)

/** Response: send_success_response($video, ...) -> { success, message, data: Video } */
data class VideoDetailResponse(
    @SerializedName("success") val success: Boolean? = null,
    @SerializedName("data") val data: Video? = null
) {
    val item: Video? get() = data
}

/** Request body for POST /api/videos/create.php */
data class CreateVideoRequest(
    @SerializedName("title") val title: String,
    @SerializedName("description") val description: String? = null,
    @SerializedName("category_id") val categoryId: Int? = null,
    @SerializedName("video_url") val videoUrl: String,
    @SerializedName("thumbnail_url") val thumbnailUrl: String? = null
)

/** Request body for PUT /api/videos/update.php */
data class UpdateVideoRequest(
    @SerializedName("id") val id: Int,
    @SerializedName("title") val title: String,
    @SerializedName("description") val description: String? = null,
    @SerializedName("category_id") val categoryId: Int? = null,
    @SerializedName("video_url") val videoUrl: String,
    @SerializedName("thumbnail_url") val thumbnailUrl: String? = null
)

/** Response: upload.php / upload_thumbnail.php -> { success, message, data: { url, filename, size, type } } */
data class UploadResponse(
    @SerializedName("success") val success: Boolean? = null,
    @SerializedName("message") val message: String? = null,
    @SerializedName("data") val data: UploadData? = null
) {
    val url: String? get() = data?.url
}
data class UploadData(
    @SerializedName("url") val url: String? = null,
    @SerializedName("filename") val filename: String? = null,
    @SerializedName("size") val size: Long? = null,
    @SerializedName("type") val type: String? = null
)

interface VideoApiService {
    /** GET /api/categories/list.php - requires auth */
    @GET("categories/list.php")
    fun getCategories(): Call<CategoriesResponse>

    /** GET /api/categories/get.php?id= - requires auth */
    @GET("categories/get.php")
    fun getCategoryById(@Query("id") id: Int): Call<CategoryDetailResponse>

    /** POST /api/categories/create.php - requires admin */
    @POST("categories/create.php")
    fun createCategory(@Body body: CreateCategoryRequest): Call<CategoryDetailResponse>

    /** PUT /api/categories/update.php - requires admin */
    @PUT("categories/update.php")
    fun updateCategory(@Body body: UpdateCategoryRequest): Call<CategoryDetailResponse>

    /** DELETE /api/categories/delete.php - requires admin */
    @DELETE("categories/delete.php")
    fun deleteCategory(@Query("id") id: Int): Call<GenericSuccessResponse>

    /** GET /api/videos/list.php?category_id=&page=&limit= - requires auth */
    @GET("videos/list.php")
    fun getVideos(
        @Query("category_id") categoryId: Int? = null,
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 50
    ): Call<VideosResponse>

    /** GET /api/videos/feed.php?page=&limit= - recent videos feed (same response as list) */
    @GET("videos/feed.php")
    fun getFeed(
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 20
    ): Call<VideosResponse>

    /** GET /api/videos/recent.php?limit= - latest N videos */
    @GET("videos/recent.php")
    fun getRecent(@Query("limit") limit: Int = 20): Call<VideosResponse>

    /** GET /api/videos/search.php?q=&page=&limit= - search by title/description */
    @GET("videos/search.php")
    fun searchVideos(
        @Query("q") query: String,
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 20
    ): Call<VideosResponse>

    /** GET /api/videos/get.php?id= - requires auth */
    @GET("videos/get.php")
    fun getVideoById(@Query("id") id: Int): Call<VideoDetailResponse>

    /** POST /api/videos/create.php - requires auth (instructor/admin) */
    @POST("videos/create.php")
    fun createVideo(@Body body: CreateVideoRequest): Call<VideoDetailResponse>

    /** PUT /api/videos/update.php - requires auth (instructor/admin, owner or admin) */
    @PUT("videos/update.php")
    fun updateVideo(@Body body: UpdateVideoRequest): Call<VideoDetailResponse>

    /** DELETE /api/videos/delete.php?id= - requires auth (instructor/admin, owner or admin) */
    @DELETE("videos/delete.php")
    fun deleteVideo(@Query("id") id: Int): Call<GenericSuccessResponse>

    /** POST /api/videos/upload.php - multipart video_file - returns data.url */
    @Multipart
    @POST("videos/upload.php")
    fun uploadVideo(@Part file: MultipartBody.Part): Call<UploadResponse>

    /** POST /api/videos/upload_thumbnail.php - multipart thumbnail_file - returns data.url */
    @Multipart
    @POST("videos/upload_thumbnail.php")
    fun uploadThumbnail(@Part file: MultipartBody.Part): Call<UploadResponse>
}
