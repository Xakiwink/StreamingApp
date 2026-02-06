package com.kevnps.LRapp

import android.net.Uri
import android.os.Bundle
import android.view.View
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

    private lateinit var binding: ActivityAddVideoBinding
    private var videoApi: VideoApiService? = null
    private var categories: List<Category> = emptyList()
    private var selectedVideoUri: Uri? = null
    private var selectedThumbnailUri: Uri? = null

    private val pickVideo = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri?.let {
            selectedVideoUri = it
            binding.tvVideoFileSelected.text = it.lastPathSegment ?: "Video selected"
            binding.tvVideoFileSelected.visibility = View.VISIBLE
        }
    }
    private val pickImage = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri?.let {
            selectedThumbnailUri = it
            binding.tvThumbnailFileSelected.text = it.lastPathSegment ?: "Image selected"
            binding.tvThumbnailFileSelected.visibility = View.VISIBLE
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

        uploadVideoFile(selectedVideoUri!!) { videoUrl ->
            if (videoUrl == null) {
                runOnUiThread {
                    binding.progressSaving.visibility = View.GONE
                    binding.btnSave.isEnabled = true
                    binding.btnCancel.isEnabled = true
                    Toast.makeText(this@AddVideoActivity, "Video upload failed", Toast.LENGTH_LONG).show()
                }
                return@uploadVideoFile
            }
            val thumbUrl = if (useThumbnailUrl) {
                binding.etThumbnailUrl.text.toString().trim().takeIf { it.isNotEmpty() }
            } else null
            if (!useThumbnailUrl && selectedThumbnailUri != null) {
                uploadThumbnailThen { thumbUrlRes ->
                    runOnUiThread { doCreate(videoUrl, thumbUrlRes) }
                }
            } else {
                runOnUiThread { doCreate(videoUrl, thumbUrl) }
            }
        }
    }

    private fun uploadVideoFile(uri: Uri, onResult: (String?) -> Unit) {
        val file = copyUriToCache(uri, "upload_video") ?: run {
            onResult(null)
            return
        }
        val part = MultipartBody.Part.createFormData(
            "video_file",
            file.name,
            file.asRequestBody("video/*".toMediaTypeOrNull())
        )
        videoApi!!.uploadVideo(part).enqueue(object : Callback<com.kevnps.LRapp.api.UploadResponse> {
            override fun onResponse(call: Call<com.kevnps.LRapp.api.UploadResponse>, response: Response<com.kevnps.LRapp.api.UploadResponse>) {
                val url = response.body()?.url
                onResult(url)
            }
            override fun onFailure(call: Call<com.kevnps.LRapp.api.UploadResponse>, t: Throwable) {
                onResult(null)
            }
        })
    }

    private fun uploadThumbnailThen(onResult: (String?) -> Unit) {
        val uri = selectedThumbnailUri ?: run {
            onResult(null)
            return
        }
        val file = copyUriToCache(uri, "upload_thumb") ?: run {
            onResult(null)
            return
        }
        val part = MultipartBody.Part.createFormData(
            "thumbnail_file",
            file.name,
            file.asRequestBody("image/*".toMediaTypeOrNull())
        )
        videoApi!!.uploadThumbnail(part).enqueue(object : Callback<com.kevnps.LRapp.api.UploadResponse> {
            override fun onResponse(call: Call<com.kevnps.LRapp.api.UploadResponse>, response: Response<com.kevnps.LRapp.api.UploadResponse>) {
                onResult(response.body()?.url)
            }
            override fun onFailure(call: Call<com.kevnps.LRapp.api.UploadResponse>, t: Throwable) {
                onResult(null)
            }
        })
    }

    private fun copyUriToCache(uri: Uri, prefix: String): File? {
        return try {
            val ext = contentResolver.getType(uri)?.substringAfter("/") ?: "bin"
            val file = File(cacheDir, "$prefix.$ext")
            contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(file).use { output ->
                    input.copyTo(output)
                }
            }
            file
        } catch (e: Exception) {
            null
        }
    }
}
