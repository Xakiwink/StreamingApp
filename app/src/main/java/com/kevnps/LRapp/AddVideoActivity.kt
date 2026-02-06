package com.kevnps.LRapp

import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.util.Log
import android.view.View
import android.webkit.MimeTypeMap
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.kevnps.LRapp.api.Category
import com.kevnps.LRapp.api.CreateVideoRequest
import com.kevnps.LRapp.api.VideoApiService
import com.kevnps.LRapp.databinding.ActivityAddVideoBinding
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response
import java.io.File
import java.io.FileOutputStream

class AddVideoActivity : AppCompatActivity() {

    companion object {
        private const val TAG = "AddVideoActivity"
    }

    private lateinit var binding: ActivityAddVideoBinding
    private var videoApi: VideoApiService? = null
    private var categories: List<Category> = emptyList()
    private var selectedVideoUri: Uri? = null
    private var selectedThumbnailUri: Uri? = null
    private var selectedVideoFileName: String? = null
    private var selectedThumbnailFileName: String? = null

    private val pickVideo = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri?.let {
            selectedVideoUri = it
            selectedVideoFileName = getFileName(it)
            val displayName = selectedVideoFileName ?: "Video selected"
            binding.tvVideoFileSelected.text = displayName
            binding.tvVideoFileSelected.visibility = View.VISIBLE
            Log.d(TAG, "Video selected: $displayName, URI: $it")
        }
    }
    private val pickImage = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri?.let {
            selectedThumbnailUri = it
            selectedThumbnailFileName = getFileName(it)
            val displayName = selectedThumbnailFileName ?: "Image selected"
            binding.tvThumbnailFileSelected.text = displayName
            binding.tvThumbnailFileSelected.visibility = View.VISIBLE
            Log.d(TAG, "Thumbnail selected: $displayName, URI: $it")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAddVideoBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.btnBack.setOnClickListener { finish() }
        binding.btnCancel.setOnClickListener { finish() }
        binding.btnSave.setOnClickListener { saveVideo() }

        binding.rgVideoSource.setOnCheckedChangeListener { _, checkedId ->
            val useUrl = checkedId == R.id.rbVideoUrl
            binding.groupVideoUrl.visibility = if (useUrl) View.VISIBLE else View.GONE
            binding.groupVideoUpload.visibility = if (useUrl) View.GONE else View.VISIBLE
        }
        binding.rgThumbnailSource.setOnCheckedChangeListener { _, checkedId ->
            val useUrl = checkedId == R.id.rbThumbnailUrl
            binding.groupThumbnailUrl.visibility = if (useUrl) View.VISIBLE else View.GONE
            binding.groupThumbnailUpload.visibility = if (useUrl) View.GONE else View.VISIBLE
        }

        binding.btnUseFromVideoUrl.setOnClickListener {
            val videoUrl = binding.etVideoUrl.text.toString().trim()
            val thumb = getThumbnailFromVideoUrl(videoUrl)
            if (thumb != null) {
                binding.etThumbnailUrl.setText(thumb)
                Toast.makeText(this, "Thumbnail URL set from video URL", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "Paste a YouTube or Vimeo video URL first", Toast.LENGTH_SHORT).show()
            }
        }

        binding.btnSelectVideo.setOnClickListener { pickVideo.launch("video/*") }
        binding.btnSelectThumbnail.setOnClickListener { pickImage.launch("image/*") }

        videoApi = ApiClient.create()
        loadCategories()
    }

    private fun getThumbnailFromVideoUrl(videoUrl: String?): String? {
        if (videoUrl.isNullOrBlank()) return null
        val u = videoUrl.trim()
        val youtubeId = Regex("[?&]v=([^&]+)").find(u)?.groupValues?.get(1)
            ?: Regex("youtu\\.be/([^/?&]+)").find(u)?.groupValues?.get(1)
            ?: Regex("youtube\\.com/embed/([^/?&]+)").find(u)?.groupValues?.get(1)
        if (youtubeId != null) return "https://img.youtube.com/vi/$youtubeId/hqdefault.jpg"
        val vimeoId = Regex("vimeo\\.com/(?:video/)?(\\d+)").find(u)?.groupValues?.get(1)
        if (vimeoId != null) return "https://vumbnail.com/$vimeoId.jpg"
        return null
    }

    private fun loadCategories() {
        videoApi ?: return
        videoApi!!.getCategories().enqueue(object : Callback<com.kevnps.LRapp.api.CategoriesResponse> {
            override fun onResponse(
                call: Call<com.kevnps.LRapp.api.CategoriesResponse>,
                response: Response<com.kevnps.LRapp.api.CategoriesResponse>
            ) {
                val body = response.body()
                if (response.isSuccessful && body != null) {
                    categories = body.list
                    val names = listOf(getString(R.string.no_category)) + categories.map { it.name }
                    binding.spinnerCategory.adapter = ArrayAdapter(
                        this@AddVideoActivity,
                        android.R.layout.simple_spinner_item,
                        names
                    ).apply {
                        setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
                    }
                }
            }
            override fun onFailure(call: Call<com.kevnps.LRapp.api.CategoriesResponse>, t: Throwable) {
                Toast.makeText(this@AddVideoActivity, "Failed to load categories: ${t.message}", Toast.LENGTH_SHORT).show()
            }
        })
    }

    private fun saveVideo() {
        val title = binding.etTitle.text.toString().trim()
        val description = binding.etDescription.text.toString().trim().takeIf { it.isNotEmpty() }
        val categoryPos = binding.spinnerCategory.selectedItemPosition
        val categoryId = if (categoryPos <= 0) null else categories.getOrNull(categoryPos - 1)?.id

        if (title.isEmpty()) {
            Toast.makeText(this, "Title is required", Toast.LENGTH_SHORT).show()
            return
        }

        val useVideoUrl = binding.rbVideoUrl.isChecked
        val useThumbnailUrl = binding.rbThumbnailUrl.isChecked

        binding.progressSaving.visibility = View.VISIBLE
        binding.btnSave.isEnabled = false
        binding.btnCancel.isEnabled = false

        fun doCreate(videoUrl: String, thumbnailUrl: String?) {
            val request = CreateVideoRequest(
                title = title,
                description = description,
                categoryId = categoryId,
                videoUrl = videoUrl,
                thumbnailUrl = thumbnailUrl
            )
            videoApi!!.createVideo(request).enqueue(object : Callback<com.kevnps.LRapp.api.VideoDetailResponse> {
                override fun onResponse(
                    call: Call<com.kevnps.LRapp.api.VideoDetailResponse>,
                    response: Response<com.kevnps.LRapp.api.VideoDetailResponse>
                ) {
                    binding.progressSaving.visibility = View.GONE
                    binding.btnSave.isEnabled = true
                    binding.btnCancel.isEnabled = true
                    if (response.isSuccessful && response.body()?.success == true) {
                        Toast.makeText(this@AddVideoActivity, getString(R.string.video_created), Toast.LENGTH_SHORT).show()
                        setResult(RESULT_OK)
                        finish()
                    } else {
                        val msg = ApiErrorBody.messageFrom(response) ?: "Failed to create video"
                        Toast.makeText(this@AddVideoActivity, msg, Toast.LENGTH_LONG).show()
                    }
                }
                override fun onFailure(call: Call<com.kevnps.LRapp.api.VideoDetailResponse>, t: Throwable) {
                    binding.progressSaving.visibility = View.GONE
                    binding.btnSave.isEnabled = true
                    binding.btnCancel.isEnabled = true
                    Toast.makeText(this@AddVideoActivity, "Error: ${t.message}", Toast.LENGTH_LONG).show()
                }
            })
        }

        if (useVideoUrl) {
            val videoUrl = binding.etVideoUrl.text.toString().trim()
            if (videoUrl.isEmpty()) {
                binding.progressSaving.visibility = View.GONE
                binding.btnSave.isEnabled = true
                binding.btnCancel.isEnabled = true
                Toast.makeText(this, "Video URL is required", Toast.LENGTH_SHORT).show()
                return
            }
            when {
                useThumbnailUrl -> doCreate(videoUrl, binding.etThumbnailUrl.text.toString().trim().takeIf { it.isNotEmpty() })
                selectedThumbnailUri != null -> uploadThumbnailThen { doCreate(videoUrl, it) }
                else -> doCreate(videoUrl, null)
            }
            return
        }

        if (selectedVideoUri == null) {
            binding.progressSaving.visibility = View.GONE
            binding.btnSave.isEnabled = true
            binding.btnCancel.isEnabled = true
            Toast.makeText(this, "Select a video file to upload", Toast.LENGTH_SHORT).show()
            return
        }

        Log.d(TAG, "Starting video upload from storage...")
        Toast.makeText(this, "Uploading video...", Toast.LENGTH_SHORT).show()
        
        uploadVideoFile(selectedVideoUri!!) { videoUrl ->
            if (videoUrl == null) {
                runOnUiThread {
                    binding.progressSaving.visibility = View.GONE
                    binding.btnSave.isEnabled = true
                    binding.btnCancel.isEnabled = true
                    Toast.makeText(this@AddVideoActivity, "Video upload failed. Check server connection.", Toast.LENGTH_LONG).show()
                }
                return@uploadVideoFile
            }
            Log.d(TAG, "Video uploaded successfully: $videoUrl")
            val thumbUrl = if (useThumbnailUrl) {
                binding.etThumbnailUrl.text.toString().trim().takeIf { it.isNotEmpty() }
            } else null
            if (!useThumbnailUrl && selectedThumbnailUri != null) {
                runOnUiThread { Toast.makeText(this@AddVideoActivity, "Uploading thumbnail...", Toast.LENGTH_SHORT).show() }
                uploadThumbnailThen { thumbUrlRes ->
                    runOnUiThread { doCreate(videoUrl, thumbUrlRes) }
                }
            } else {
                runOnUiThread { doCreate(videoUrl, thumbUrl) }
            }
        }
    }

    private fun uploadVideoFile(uri: Uri, onResult: (String?) -> Unit) {
        Thread {
            try {
                val fileName = selectedVideoFileName ?: "video_${System.currentTimeMillis()}.mp4"
                val mimeType = getMimeType(uri) ?: "video/mp4"
                Log.d(TAG, "Uploading video: $fileName, MIME: $mimeType")
                
                val file = copyUriToCache(uri, fileName) ?: run {
                    Log.e(TAG, "Failed to copy video file to cache")
                    runOnUiThread { onResult(null) }
                    return@Thread
                }
                
                Log.d(TAG, "Video file copied to cache: ${file.absolutePath}, size: ${file.length()} bytes")
                
                val part = MultipartBody.Part.createFormData(
                    "video_file",
                    fileName,
                    file.asRequestBody(mimeType.toMediaTypeOrNull())
                )
                
                runOnUiThread {
                    videoApi!!.uploadVideo(part).enqueue(object : Callback<com.kevnps.LRapp.api.UploadResponse> {
                        override fun onResponse(call: Call<com.kevnps.LRapp.api.UploadResponse>, response: Response<com.kevnps.LRapp.api.UploadResponse>) {
                            val body = response.body()
                            Log.d(TAG, "Upload response code: ${response.code()}")
                            Log.d(TAG, "Upload response: success=${body?.success}, url=${body?.url}, message=${body?.message}")
                            
                            if (response.isSuccessful && body?.url != null) {
                                onResult(body.url)
                            } else if (response.isSuccessful && body?.success == true && body.data?.url != null) {
                                onResult(body.data.url)
                            } else {
                                val errorBody = response.errorBody()?.string()
                                val errorMsg = body?.message ?: errorBody ?: "Upload failed (code: ${response.code()})"
                                Log.e(TAG, "Video upload failed: $errorMsg")
                                Log.e(TAG, "Error body: $errorBody")
                                runOnUiThread {
                                    Toast.makeText(this@AddVideoActivity, "Upload error: $errorMsg", Toast.LENGTH_LONG).show()
                                }
                                onResult(null)
                            }
                            // Clean up temp file
                            file.delete()
                        }
                        override fun onFailure(call: Call<com.kevnps.LRapp.api.UploadResponse>, t: Throwable) {
                            Log.e(TAG, "Video upload network error: ${t.message}", t)
                            runOnUiThread {
                                Toast.makeText(this@AddVideoActivity, "Network error: ${t.message}", Toast.LENGTH_LONG).show()
                            }
                            onResult(null)
                            file.delete()
                        }
                    })
                }
            } catch (e: Exception) {
                Log.e(TAG, "Exception during video upload", e)
                runOnUiThread { onResult(null) }
            }
        }.start()
    }

    private fun uploadThumbnailThen(onResult: (String?) -> Unit) {
        val uri = selectedThumbnailUri ?: run {
            onResult(null)
            return
        }
        Thread {
            try {
                val fileName = selectedThumbnailFileName ?: "thumb_${System.currentTimeMillis()}.jpg"
                val mimeType = getMimeType(uri) ?: "image/jpeg"
                Log.d(TAG, "Uploading thumbnail: $fileName, MIME: $mimeType")
                
                val file = copyUriToCache(uri, fileName) ?: run {
                    Log.e(TAG, "Failed to copy thumbnail file to cache")
                    runOnUiThread { onResult(null) }
                    return@Thread
                }
                
                Log.d(TAG, "Thumbnail file copied to cache: ${file.absolutePath}, size: ${file.length()} bytes")
                
                val part = MultipartBody.Part.createFormData(
                    "thumbnail_file",
                    fileName,
                    file.asRequestBody(mimeType.toMediaTypeOrNull())
                )
                
                runOnUiThread {
                    videoApi!!.uploadThumbnail(part).enqueue(object : Callback<com.kevnps.LRapp.api.UploadResponse> {
                        override fun onResponse(call: Call<com.kevnps.LRapp.api.UploadResponse>, response: Response<com.kevnps.LRapp.api.UploadResponse>) {
                            val body = response.body()
                            Log.d(TAG, "Thumbnail upload response: success=${body?.success}, url=${body?.url}")
                            if (response.isSuccessful && body?.success == true) {
                                onResult(body.url)
                            } else {
                                Log.e(TAG, "Thumbnail upload failed: ${body?.message}")
                                onResult(null)
                            }
                            file.delete()
                        }
                        override fun onFailure(call: Call<com.kevnps.LRapp.api.UploadResponse>, t: Throwable) {
                            Log.e(TAG, "Thumbnail upload error", t)
                            onResult(null)
                            file.delete()
                        }
                    })
                }
            } catch (e: Exception) {
                Log.e(TAG, "Exception during thumbnail upload", e)
                runOnUiThread { onResult(null) }
            }
        }.start()
    }

    private fun getFileName(uri: Uri): String? {
        var result: String? = null
        if (uri.scheme == "content") {
            try {
                contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (nameIndex >= 0) {
                            result = cursor.getString(nameIndex)
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error getting file name", e)
            }
        }
        if (result == null) {
            result = uri.path?.substringAfterLast('/')
        }
        return result
    }

    private fun getMimeType(uri: Uri): String? {
        return if (uri.scheme == "content") {
            contentResolver.getType(uri)
        } else {
            val extension = MimeTypeMap.getFileExtensionFromUrl(uri.toString())
            MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension?.lowercase())
        }
    }

    private fun copyUriToCache(uri: Uri, fileName: String): File? {
        return try {
            // Sanitize filename
            val sanitizedName = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val file = File(cacheDir, sanitizedName)
            
            contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(file).use { output ->
                    val buffer = ByteArray(8192)
                    var bytesRead: Int
                    while (input.read(buffer).also { bytesRead = it } != -1) {
                        output.write(buffer, 0, bytesRead)
                    }
                    output.flush()
                }
            }
            
            if (file.exists() && file.length() > 0) {
                Log.d(TAG, "File copied successfully: ${file.absolutePath}, size: ${file.length()}")
                file
            } else {
                Log.e(TAG, "File copy failed or file is empty")
                null
            }
        } catch (e: Exception) {
            Log.e(TAG, "Exception copying file to cache", e)
            null
        }
    }
}
