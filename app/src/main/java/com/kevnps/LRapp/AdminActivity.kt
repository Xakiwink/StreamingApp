package com.kevnps.LRapp

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.Spinner
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.kevnps.LRapp.api.Category
import com.kevnps.LRapp.api.CreateCategoryRequest
import com.kevnps.LRapp.api.CreateUserRequest
import com.kevnps.LRapp.api.UpdateCategoryRequest
import com.kevnps.LRapp.api.UpdateUserRequest
import com.kevnps.LRapp.api.User
import com.kevnps.LRapp.api.UserApiService
import com.kevnps.LRapp.api.VideoApiService
import com.kevnps.LRapp.databinding.ActivityAdminBinding
import com.kevnps.LRapp.databinding.ItemCategoryCardBinding
import com.kevnps.LRapp.databinding.ItemUserRowBinding
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response

class AdminActivity : AppCompatActivity() {

    private lateinit var binding: ActivityAdminBinding
    private var userApi: UserApiService? = null
    private var videoApi: VideoApiService? = null
    private var users: List<User> = emptyList()
    private var categories: List<Category> = emptyList()

    // -------------------------------------------------------------------------
    // Lifecycle
    // -------------------------------------------------------------------------

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAdminBinding.inflate(layoutInflater)
        setContentView(binding.root)

        userApi = ApiClient.create()
        videoApi = ApiClient.create()

        binding.btnBack.setOnClickListener { finish() }
        binding.btnLogout.setOnClickListener {
            startActivity(Intent(this, LoginActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            })
            finish()
        }

        binding.btnAddUser.setOnClickListener { showAddUserDialog() }
        binding.btnAddCategory.setOnClickListener { showAddCategoryDialog() }

        loadUsers()
        loadCategories()
    }

    // -------------------------------------------------------------------------
    // User management
    // -------------------------------------------------------------------------

    private fun loadUsers() {
        userApi ?: return
        userApi!!.listUsers(1, 100).enqueue(object : Callback<com.kevnps.LRapp.api.UsersResponse> {
            override fun onResponse(
                call: Call<com.kevnps.LRapp.api.UsersResponse>,
                response: Response<com.kevnps.LRapp.api.UsersResponse>
            ) {
                val list = response.body()?.list ?: emptyList()
                users = list
                runOnUiThread { showUsers(list) }
            }
            override fun onFailure(call: Call<com.kevnps.LRapp.api.UsersResponse>, t: Throwable) {
                runOnUiThread {
                    Toast.makeText(this@AdminActivity, "Failed to load users: ${t.message}", Toast.LENGTH_SHORT).show()
                    showUsers(emptyList())
                }
            }
        })
    }

    private fun showUsers(list: List<User>) {
        binding.containerUsers.removeAllViews()
        for (user in list) {
            val row = ItemUserRowBinding.inflate(LayoutInflater.from(this), binding.containerUsers, false)
            row.tvUserInitial.text = user.username.firstOrNull()?.uppercase() ?: "?"
            row.tvUsername.text = user.username
            row.tvEmail.text = user.email
            row.tvRole.text = user.role.replaceFirstChar { it.uppercase() }
            row.btnEditUser.setOnClickListener { showEditUserDialog(user) }
            row.btnDeleteUser.setOnClickListener { showDeleteUserConfirm(user) }
            binding.containerUsers.addView(row.root)
        }
    }

    private fun showAddUserDialog() {
        val view = layoutInflater.inflate(R.layout.dialog_user_form, null)
        val etUsername = view.findViewById<EditText>(R.id.etUsername)
        val etEmail = view.findViewById<EditText>(R.id.etEmail)
        val etPassword = view.findViewById<EditText>(R.id.etPassword)
        val spinnerRole = view.findViewById<Spinner>(R.id.spinnerRole)
        spinnerRole.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, listOf("student", "instructor", "admin")).apply {
            setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.add_user)
            .setView(view)
            .setPositiveButton(R.string.save) { _, _ ->
                val username = etUsername.text.toString().trim()
                val email = etEmail.text.toString().trim()
                val password = etPassword.text.toString()
                val role = spinnerRole.selectedItem?.toString() ?: "student"
                if (username.isBlank() || email.isBlank() || password.isBlank()) {
                    Toast.makeText(this, "Username, email and password required", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                userApi?.createUser(CreateUserRequest(username, email, password, role))?.enqueue(object : Callback<com.kevnps.LRapp.api.UserDetailResponse> {
                    override fun onResponse(call: Call<com.kevnps.LRapp.api.UserDetailResponse>, response: Response<com.kevnps.LRapp.api.UserDetailResponse>) {
                        if (response.isSuccessful) {
                            Toast.makeText(this@AdminActivity, R.string.user_created, Toast.LENGTH_SHORT).show()
                            loadUsers()
                        } else {
                            Toast.makeText(this@AdminActivity, ApiErrorBody.messageFrom(response) ?: "Failed to create user", Toast.LENGTH_SHORT).show()
                        }
                    }
                    override fun onFailure(call: Call<com.kevnps.LRapp.api.UserDetailResponse>, t: Throwable) {
                        Toast.makeText(this@AdminActivity, "Error: ${t.message}", Toast.LENGTH_SHORT).show()
                    }
                })
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun showEditUserDialog(user: User) {
        val view = layoutInflater.inflate(R.layout.dialog_user_form, null)
        val etUsername = view.findViewById<EditText>(R.id.etUsername)
        val etEmail = view.findViewById<EditText>(R.id.etEmail)
        val etPassword = view.findViewById<EditText>(R.id.etPassword)
        val spinnerRole = view.findViewById<Spinner>(R.id.spinnerRole)
        etUsername.setText(user.username)
        etEmail.setText(user.email)
        etPassword.hint = getString(R.string.password_label) + " (leave blank to keep)"
        spinnerRole.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, listOf("student", "instructor", "admin")).apply {
            setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        }
        spinnerRole.setSelection(listOf("student", "instructor", "admin").indexOf(user.role).coerceAtLeast(0))
        AlertDialog.Builder(this)
            .setTitle(getString(R.string.edit) + " " + user.username)
            .setView(view)
            .setPositiveButton(R.string.save) { _, _ ->
                val username = etUsername.text.toString().trim()
                val email = etEmail.text.toString().trim()
                val password = etPassword.text.toString()
                val role = spinnerRole.selectedItem?.toString() ?: "student"
                if (username.isBlank() || email.isBlank()) {
                    Toast.makeText(this, "Username and email required", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                userApi?.updateUser(UpdateUserRequest(user.id, username, email, role, password.ifBlank { null }))?.enqueue(object : Callback<com.kevnps.LRapp.api.UserDetailResponse> {
                    override fun onResponse(call: Call<com.kevnps.LRapp.api.UserDetailResponse>, response: Response<com.kevnps.LRapp.api.UserDetailResponse>) {
                        if (response.isSuccessful) {
                            Toast.makeText(this@AdminActivity, R.string.user_updated, Toast.LENGTH_SHORT).show()
                            loadUsers()
                        } else {
                            Toast.makeText(this@AdminActivity, ApiErrorBody.messageFrom(response) ?: "Failed to update user", Toast.LENGTH_SHORT).show()
                        }
                    }
                    override fun onFailure(call: Call<com.kevnps.LRapp.api.UserDetailResponse>, t: Throwable) {
                        Toast.makeText(this@AdminActivity, "Error: ${t.message}", Toast.LENGTH_SHORT).show()
                    }
                })
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun showDeleteUserConfirm(user: User) {
        AlertDialog.Builder(this)
            .setTitle(R.string.delete)
            .setMessage("Delete user \"${user.username}\"?")
            .setPositiveButton(R.string.delete) { _, _ ->
                userApi?.deleteUser(user.id)?.enqueue(object : Callback<com.kevnps.LRapp.api.GenericSuccessResponse> {
                    override fun onResponse(call: Call<com.kevnps.LRapp.api.GenericSuccessResponse>, response: Response<com.kevnps.LRapp.api.GenericSuccessResponse>) {
                        if (response.isSuccessful) {
                            Toast.makeText(this@AdminActivity, R.string.user_deleted, Toast.LENGTH_SHORT).show()
                            loadUsers()
                        } else {
                            Toast.makeText(this@AdminActivity, ApiErrorBody.messageFrom(response) ?: "Failed to delete", Toast.LENGTH_SHORT).show()
                        }
                    }
                    override fun onFailure(call: Call<com.kevnps.LRapp.api.GenericSuccessResponse>, t: Throwable) {
                        Toast.makeText(this@AdminActivity, "Error: ${t.message}", Toast.LENGTH_SHORT).show()
                    }
                })
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    // -------------------------------------------------------------------------
    // Category management
    // -------------------------------------------------------------------------

    private fun loadCategories() {
        videoApi ?: return
        videoApi!!.getCategories().enqueue(object : Callback<com.kevnps.LRapp.api.CategoriesResponse> {
            override fun onResponse(
                call: Call<com.kevnps.LRapp.api.CategoriesResponse>,
                response: Response<com.kevnps.LRapp.api.CategoriesResponse>
            ) {
                val list = response.body()?.list ?: emptyList()
                categories = list
                runOnUiThread { showCategories(list) }
            }
            override fun onFailure(call: Call<com.kevnps.LRapp.api.CategoriesResponse>, t: Throwable) {
                runOnUiThread {
                    Toast.makeText(this@AdminActivity, "Failed to load categories: ${t.message}", Toast.LENGTH_SHORT).show()
                    showCategories(emptyList())
                }
            }
        })
    }

    private fun showCategories(list: List<Category>) {
        binding.containerCategories.removeAllViews()
        for (cat in list) {
            val card = ItemCategoryCardBinding.inflate(LayoutInflater.from(this), binding.containerCategories, false)
            card.tvCategoryName.text = cat.name
            card.tvCategoryDesc.text = cat.description?.ifEmpty { "-" } ?: "-"
            card.tvVideoCount.text = getString(R.string.videos_count, cat.videoCount ?: 0)
            card.btnEditCategory.setOnClickListener { showEditCategoryDialog(cat) }
            card.btnDeleteCategory.setOnClickListener { showDeleteCategoryConfirm(cat) }
            binding.containerCategories.addView(card.root)
        }
    }

    private fun showAddCategoryDialog() {
        val view = layoutInflater.inflate(R.layout.dialog_category_form, null)
        val etName = view.findViewById<EditText>(R.id.etCategoryName)
        val etDesc = view.findViewById<EditText>(R.id.etCategoryDesc)
        AlertDialog.Builder(this)
            .setTitle(R.string.add_category)
            .setView(view)
            .setPositiveButton(R.string.save) { _, _ ->
                val name = etName.text.toString().trim()
                val desc = etDesc.text.toString().trim().ifBlank { null }
                if (name.isBlank()) {
                    Toast.makeText(this, "Name required", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                videoApi?.createCategory(CreateCategoryRequest(name, desc))?.enqueue(object : Callback<com.kevnps.LRapp.api.CategoryDetailResponse> {
                    override fun onResponse(call: Call<com.kevnps.LRapp.api.CategoryDetailResponse>, response: Response<com.kevnps.LRapp.api.CategoryDetailResponse>) {
                        if (response.isSuccessful) {
                            Toast.makeText(this@AdminActivity, R.string.category_created, Toast.LENGTH_SHORT).show()
                            loadCategories()
                        } else {
                            Toast.makeText(this@AdminActivity, ApiErrorBody.messageFrom(response) ?: "Failed to create category", Toast.LENGTH_SHORT).show()
                        }
                    }
                    override fun onFailure(call: Call<com.kevnps.LRapp.api.CategoryDetailResponse>, t: Throwable) {
                        Toast.makeText(this@AdminActivity, "Error: ${t.message}", Toast.LENGTH_SHORT).show()
                    }
                })
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun showEditCategoryDialog(cat: Category) {
        val view = layoutInflater.inflate(R.layout.dialog_category_form, null)
        val etName = view.findViewById<EditText>(R.id.etCategoryName)
        val etDesc = view.findViewById<EditText>(R.id.etCategoryDesc)
        etName.setText(cat.name)
        etDesc.setText(cat.description ?: "")
        AlertDialog.Builder(this)
            .setTitle(getString(R.string.edit) + " " + cat.name)
            .setView(view)
            .setPositiveButton(R.string.save) { _, _ ->
                val name = etName.text.toString().trim()
                val desc = etDesc.text.toString().trim().ifBlank { null }
                if (name.isBlank()) {
                    Toast.makeText(this, "Name required", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                videoApi?.updateCategory(UpdateCategoryRequest(cat.id, name, desc))?.enqueue(object : Callback<com.kevnps.LRapp.api.CategoryDetailResponse> {
                    override fun onResponse(call: Call<com.kevnps.LRapp.api.CategoryDetailResponse>, response: Response<com.kevnps.LRapp.api.CategoryDetailResponse>) {
                        if (response.isSuccessful) {
                            Toast.makeText(this@AdminActivity, R.string.category_updated, Toast.LENGTH_SHORT).show()
                            loadCategories()
                        } else {
                            Toast.makeText(this@AdminActivity, ApiErrorBody.messageFrom(response) ?: "Failed to update category", Toast.LENGTH_SHORT).show()
                        }
                    }
                    override fun onFailure(call: Call<com.kevnps.LRapp.api.CategoryDetailResponse>, t: Throwable) {
                        Toast.makeText(this@AdminActivity, "Error: ${t.message}", Toast.LENGTH_SHORT).show()
                    }
                })
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun showDeleteCategoryConfirm(cat: Category) {
        AlertDialog.Builder(this)
            .setTitle(R.string.delete)
            .setMessage("Delete category \"${cat.name}\"?")
            .setPositiveButton(R.string.delete) { _, _ ->
                videoApi?.deleteCategory(cat.id)?.enqueue(object : Callback<com.kevnps.LRapp.api.GenericSuccessResponse> {
                    override fun onResponse(call: Call<com.kevnps.LRapp.api.GenericSuccessResponse>, response: Response<com.kevnps.LRapp.api.GenericSuccessResponse>) {
                        if (response.isSuccessful) {
                            Toast.makeText(this@AdminActivity, R.string.category_deleted, Toast.LENGTH_SHORT).show()
                            loadCategories()
                        } else {
                            Toast.makeText(this@AdminActivity, ApiErrorBody.messageFrom(response) ?: "Failed to delete", Toast.LENGTH_SHORT).show()
                        }
                    }
                    override fun onFailure(call: Call<com.kevnps.LRapp.api.GenericSuccessResponse>, t: Throwable) {
                        Toast.makeText(this@AdminActivity, "Error: ${t.message}", Toast.LENGTH_SHORT).show()
                    }
                })
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }
}
