package com.kevnps.LRapp

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.Spinner
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.bumptech.glide.Glide
import com.bumptech.glide.load.resource.drawable.DrawableTransitionOptions
import com.kevnps.LRapp.api.Category
import com.kevnps.LRapp.api.UpdateVideoRequest
import com.kevnps.LRapp.api.Video
import com.kevnps.LRapp.api.VideoApiService
import com.kevnps.LRapp.databinding.ActivityDashboardBinding
import com.kevnps.LRapp.databinding.ItemVideoCardBinding
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response

class DashboardActivity : AppCompatActivity() {

    companion object {
        private const val REQUEST_ADD_VIDEO = 1001
    }

    private lateinit var binding: ActivityDashboardBinding
    private var videoApi: VideoApiService? = null
    private var role: String = "student"
    private var username: String = ""
    private var categories: List<Category> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityDashboardBinding.inflate(layoutInflater)
        setContentView(binding.root)

        videoApi = ApiClient.create()
        username = intent.getStringExtra("username") ?: ""
        role = intent.getStringExtra("role") ?: "student"

        binding.tvWelcome.text = getString(R.string.welcome_format, username, role.replaceFirstChar { it.uppercase() })

        when (role.lowercase()) {
            "admin" -> {
                binding.adminPanelContainer.visibility = View.VISIBLE
                binding.tvAdminPanelLabel.setOnClickListener {
                    startActivity(Intent(this, AdminActivity::class.java).apply {
                        putExtra("username", username)
                        putExtra("role", role)
                    })
                }
                binding.btnAddVideo.visibility = View.VISIBLE
            }
            "instructor" -> {
                binding.adminPanelContainer.visibility = View.GONE
                binding.btnAddVideo.visibility = View.VISIBLE
            }
            else -> {
                binding.adminPanelContainer.visibility = View.GONE
                binding.btnAddVideo.visibility = View.GONE
            }
        }

        binding.btnLogout.setOnClickListener {
            startActivity(Intent(this, LoginActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            })
            finish()
        }

        binding.btnAddVideo.setOnClickListener {
            startActivityForResult(Intent(this, AddVideoActivity::class.java), REQUEST_ADD_VIDEO)
        }

        // Setup swipe-to-refresh
        binding.swipeRefresh.setColorSchemeResources(
            R.color.purple_500,
            R.color.purple_gradient_start,
            R.color.purple_gradient_end
        )
        binding.swipeRefresh.setOnRefreshListener {
            refreshData()
        }

        // Spinner: "All Categories" + load categories from API
        val allCategories = listOf(getString(R.string.all_categories))
        val categoryAdapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, allCategories.toMutableList()).apply {
            setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        }
        binding.spinnerCategory.adapter = categoryAdapter

        videoApi!!.getCategories().enqueue(object : Callback<com.kevnps.LRapp.api.CategoriesResponse> {
            override fun onResponse(
                call: Call<com.kevnps.LRapp.api.CategoriesResponse>,
                response: Response<com.kevnps.LRapp.api.CategoriesResponse>
            ) {
                val body = response.body()
                if (response.isSuccessful && body != null) {
                    categories = body.list
                    val names = listOf(getString(R.string.all_categories)) + categories.map { it.name }
                    binding.spinnerCategory.adapter = ArrayAdapter(this@DashboardActivity, android.R.layout.simple_spinner_item, names).apply {
                        setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
                    }
                    binding.spinnerCategory.setOnItemSelectedListener(object : android.widget.AdapterView.OnItemSelectedListener {
                        override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: View?, pos: Int, id: Long) {
                            val categoryId = if (pos == 0) null else categories.getOrNull(pos - 1)?.id
                            loadVideos(categoryId, username)
                        }
                        override fun onNothingSelected(parent: android.widget.AdapterView<*>?) {}
                    })
                    loadVideos(null, username)
                } else {
                    loadVideos(null, username)
                }
            }
            override fun onFailure(call: Call<com.kevnps.LRapp.api.CategoriesResponse>, t: Throwable) {
                Toast.makeText(this@DashboardActivity, "Failed to load categories: ${t.message}", Toast.LENGTH_SHORT).show()
                loadVideos(null, username)
            }
        })
    }

    // -------------------------------------------------------------------------
    // Data loading
    // -------------------------------------------------------------------------

    private fun refreshData() {
        val categoryId = binding.spinnerCategory.selectedItemPosition.let { pos ->
            if (pos <= 0) null else categories.getOrNull(pos - 1)?.id
        }
        loadVideos(categoryId, username)
    }

    private fun loadVideos(categoryId: Int?, username: String) {
        binding.containerVideos.removeAllViews()
        videoApi ?: run {
            binding.swipeRefresh.isRefreshing = false
            return
        }
        videoApi!!.getVideos(categoryId).enqueue(object : Callback<com.kevnps.LRapp.api.VideosResponse> {
            override fun onResponse(
                call: Call<com.kevnps.LRapp.api.VideosResponse>,
                response: Response<com.kevnps.LRapp.api.VideosResponse>
            ) {
                val body = response.body()
                val list = if (response.isSuccessful && body != null) body.list else emptyList()
                runOnUiThread {
                    showVideos(list, username)
                    binding.swipeRefresh.isRefreshing = false
                }
            }
            override fun onFailure(call: Call<com.kevnps.LRapp.api.VideosResponse>, t: Throwable) {
                runOnUiThread {
                    Toast.makeText(this@DashboardActivity, "Failed to load videos: ${t.message}", Toast.LENGTH_SHORT).show()
                    binding.swipeRefresh.isRefreshing = false
                }
            }
        })
    }

    private fun showVideos(videos: List<Video>, username: String) {
        binding.containerVideos.removeAllViews()
        val showVideoActions = role.lowercase() in listOf("instructor", "admin")

        for (video in videos) {
            val meta = buildString {
                append(video.categoryName ?: "")
                if (video.uploaderName != null) append(" • ").append(video.uploaderName)
            }
            val cardBinding = ItemVideoCardBinding.inflate(
                LayoutInflater.from(this),
                binding.containerVideos,
                false
            )
            // Load thumbnail from API (thumbnail_url); resolve relative URLs via ApiConfig
            val thumbUrl = ApiConfig.resolveMediaUrl(video.thumbnailUrl)
            if (!thumbUrl.isNullOrEmpty()) {
                Glide.with(this)
                    .load(thumbUrl)
                    .placeholder(R.drawable.placeholder_thumbnail)
                    .error(R.drawable.placeholder_thumbnail)
                    .transition(DrawableTransitionOptions.withCrossFade())
                    .centerCrop()
                    .into(cardBinding.ivThumbnail)
            }
            // else: ImageView keeps layout background (gray placeholder)
            cardBinding.tvVideoTitle.text = video.title
            cardBinding.tvVideoMeta.text = meta.ifEmpty { "Video" }
            cardBinding.containerVideoActions.visibility = if (showVideoActions) View.VISIBLE else View.GONE
            cardBinding.btnEdit.setOnClickListener { showEditVideoDialog(video, username) }
            cardBinding.btnDelete.setOnClickListener { showDeleteVideoConfirm(video, username) }
            cardBinding.root.setOnClickListener {
                startActivity(Intent(this, VideoActivity::class.java).apply {
                    putExtra(VideoActivity.EXTRA_VIDEO_ID, video.id)
                    putExtra(VideoActivity.EXTRA_USERNAME, username)
                    putExtra(VideoActivity.EXTRA_TITLE, video.title)
                    putExtra(VideoActivity.EXTRA_VIDEO_URL, video.videoUrl)
                    putExtra(VideoActivity.EXTRA_CATEGORY, video.categoryName ?: "")
                    putExtra(VideoActivity.EXTRA_UPLOADED_BY, video.uploaderName ?: "")
                    putExtra(VideoActivity.EXTRA_UPLOAD_DATE, video.createdAt ?: "")
                    putExtra(VideoActivity.EXTRA_DESCRIPTION, video.description ?: "")
                })
            }
            binding.containerVideos.addView(cardBinding.root)
        }
    }

    private fun showEditVideoDialog(video: Video, username: String) {
        val view = layoutInflater.inflate(R.layout.dialog_video_form, null)
        val etTitle = view.findViewById<EditText>(R.id.etVideoTitle)
        val etDescription = view.findViewById<EditText>(R.id.etVideoDescription)
        val spinnerCategory = view.findViewById<Spinner>(R.id.spinnerVideoCategory)
        val etVideoUrl = view.findViewById<EditText>(R.id.etVideoUrl)
        val etThumbnailUrl = view.findViewById<EditText>(R.id.etVideoThumbnailUrl)

        etTitle.setText(video.title)
        etDescription.setText(video.description ?: "")
        etVideoUrl.setText(video.videoUrl)
        etThumbnailUrl.setText(video.thumbnailUrl ?: "")

        val categoryNames = listOf(getString(R.string.no_category)) + categories.map { it.name }
        spinnerCategory.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, categoryNames).apply {
            setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        }
        val categoryIndex = video.categoryId?.let { id -> categories.indexOfFirst { it.id == id } } ?: -1
        spinnerCategory.setSelection(if (categoryIndex >= 0) categoryIndex + 1 else 0)

        AlertDialog.Builder(this)
            .setTitle(getString(R.string.edit))
            .setView(view)
            .setPositiveButton(R.string.save) { _, _ ->
                val title = etTitle.text.toString().trim()
                val description = etDescription.text.toString().trim().takeIf { it.isNotEmpty() }
                val videoUrl = etVideoUrl.text.toString().trim()
                val thumbnailUrl = etThumbnailUrl.text.toString().trim().takeIf { it.isNotEmpty() }
                val categoryPos = spinnerCategory.selectedItemPosition
                val categoryId = if (categoryPos <= 0) null else categories.getOrNull(categoryPos - 1)?.id
                if (title.isEmpty() || videoUrl.isEmpty()) {
                    Toast.makeText(this, "Title and Video URL are required", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                videoApi?.updateVideo(UpdateVideoRequest(
                    id = video.id,
                    title = title,
                    description = description,
                    categoryId = categoryId,
                    videoUrl = videoUrl,
                    thumbnailUrl = thumbnailUrl
                ))?.enqueue(object : Callback<com.kevnps.LRapp.api.VideoDetailResponse> {
                    override fun onResponse(call: Call<com.kevnps.LRapp.api.VideoDetailResponse>, response: Response<com.kevnps.LRapp.api.VideoDetailResponse>) {
                        if (response.isSuccessful) {
                            Toast.makeText(this@DashboardActivity, R.string.video_updated, Toast.LENGTH_SHORT).show()
                            val categoryId = binding.spinnerCategory.selectedItemPosition.let { pos ->
                                if (pos <= 0) null else categories.getOrNull(pos - 1)?.id
                            }
                            loadVideos(categoryId, username)
                        } else {
                            Toast.makeText(this@DashboardActivity, ApiErrorBody.messageFrom(response) ?: "Failed to update video", Toast.LENGTH_SHORT).show()
                        }
                    }
                    override fun onFailure(call: Call<com.kevnps.LRapp.api.VideoDetailResponse>, t: Throwable) {
                        Toast.makeText(this@DashboardActivity, "Error: ${t.message}", Toast.LENGTH_SHORT).show()
                    }
                })
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun showDeleteVideoConfirm(video: Video, username: String) {
        AlertDialog.Builder(this)
            .setTitle(R.string.delete)
            .setMessage("Delete video \"${video.title}\"?")
            .setPositiveButton(R.string.delete) { _, _ ->
                videoApi?.deleteVideo(video.id)?.enqueue(object : Callback<com.kevnps.LRapp.api.GenericSuccessResponse> {
                    override fun onResponse(call: Call<com.kevnps.LRapp.api.GenericSuccessResponse>, response: Response<com.kevnps.LRapp.api.GenericSuccessResponse>) {
                        if (response.isSuccessful) {
                            Toast.makeText(this@DashboardActivity, R.string.video_deleted, Toast.LENGTH_SHORT).show()
                            val categoryId = binding.spinnerCategory.selectedItemPosition.let { pos ->
                                if (pos <= 0) null else categories.getOrNull(pos - 1)?.id
                            }
                            loadVideos(categoryId, username)
                        } else {
                            Toast.makeText(this@DashboardActivity, ApiErrorBody.messageFrom(response) ?: "Failed to delete", Toast.LENGTH_SHORT).show()
                        }
                    }
                    override fun onFailure(call: Call<com.kevnps.LRapp.api.GenericSuccessResponse>, t: Throwable) {
                        Toast.makeText(this@DashboardActivity, "Error: ${t.message}", Toast.LENGTH_SHORT).show()
                    }
                })
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_ADD_VIDEO && resultCode == RESULT_OK) {
            val categoryId = binding.spinnerCategory.selectedItemPosition.let { pos ->
                if (pos <= 0) null else categories.getOrNull(pos - 1)?.id
            }
            loadVideos(categoryId, username)
        }
    }
}
