package com.kevnps.LRapp

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.kevnps.LRapp.databinding.ActivityLoginBinding
import com.google.gson.annotations.SerializedName
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.POST

/** Request body: login.php expects JSON {"username": "...", "password": "..."} */
data class LoginRequest(
    val username: String,
    val password: String
)

/** Server can return "status": "success" or "success": true; user in "user", "data", or at top level */
 data class LoginResponse(
    @SerializedName("status") val status: String? = null,
    @SerializedName("Status") val statusAlt: String? = null,
    @SerializedName("success") val success: Boolean? = null,
    @SerializedName("message") val message: String? = null,
    @SerializedName("Message") val messageAlt: String? = null,
    @SerializedName("user") val user: User? = null,
    @SerializedName("User") val userAlt: User? = null,
    @SerializedName("data") val data: User? = null,
    @SerializedName("id") val id: Int? = null,
    @SerializedName("username") val username: String? = null,
    @SerializedName("role") val role: String? = null
) {
    val isSuccess: Boolean get() = success == true || (status ?: statusAlt).equals("success", ignoreCase = true)
    val effectiveMessage: String get() = (message ?: messageAlt) ?: ""
    val effectiveUser: User?
        get() = user ?: userAlt ?: data ?: (id?.let { User(id = it, username = username ?: "", role = role) }.takeIf { username != null })
}

data class User(
    @SerializedName("id", alternate = ["Id"]) val id: Int = 0,
    @SerializedName("username", alternate = ["Username"]) val username: String? = null,
    @SerializedName("email", alternate = ["Email"]) val email: String? = null,
    @SerializedName("phone", alternate = ["Phone"]) val phone: String? = null,
    @SerializedName("role", alternate = ["Role"]) val role: String? = "student"
)

 interface LoginApiService {
    @POST("auth/login.php")
    fun loginUser(@Body body: LoginRequest): Call<LoginResponse>
}

 class LoginActivity : AppCompatActivity() {

    private lateinit var binding: ActivityLoginBinding
    private lateinit var apiService: LoginApiService

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        binding = ActivityLoginBinding.inflate(layoutInflater)
        setContentView(binding.root)

        apiService = ApiClient.create()

        binding.btnLogin.setOnClickListener {
            login()
        }
        binding.tvRegister.setOnClickListener {
            startActivity(Intent(this, RegisterActivity::class.java))
        }
    }

    private fun login() {
        val username = binding.etUsername.text.toString().trim()
        val password = binding.etPassword.text.toString().trim()

        binding.etUsername.error = null
        binding.etPassword.error = null

        when {
            username.isEmpty() -> {
                binding.etUsername.error = "Username is required"
                binding.etUsername.requestFocus()
                return
            }
            password.isEmpty() -> {
                binding.etPassword.error = "Password is required"
                binding.etPassword.requestFocus()
                return
            }
        }

        apiService.loginUser(LoginRequest(username, password))
            .enqueue(object : Callback<LoginResponse> {

                override fun onResponse(
                    call: Call<LoginResponse>,
                    response: Response<LoginResponse>
                ) {
                    val body = response.body()
                    val user = body?.effectiveUser
                    val isSuccess = response.isSuccessful &&
                        body != null &&
                        body.isSuccess &&
                        user != null &&
                        !user.username.isNullOrBlank()

                    if (isSuccess && user != null) {
                        val u = user
                        runOnUiThread {
                            Toast.makeText(
                                this@LoginActivity,
                                body!!.effectiveMessage.ifBlank { "Welcome" },
                                Toast.LENGTH_LONG
                            ).show()
                            startActivity(Intent(this@LoginActivity, DashboardActivity::class.java).apply {
                                putExtra("id", u.id)
                                putExtra("username", u.username ?: "")
                                putExtra("phone", u.phone ?: "")
                                putExtra("role", u.role ?: "student")
                            })
                            finish()
                        }
                    } else {
                        val msg = when {
                            !response.isSuccessful -> {
                                ApiErrorBody.messageFrom(response)?.takeIf { it.isNotBlank() }
                                    ?: "Login failed (${response.code()}). Check username/password."
                            }
                            body != null && body.effectiveMessage.isNotBlank() -> body.effectiveMessage
                            body != null && body.effectiveUser == null -> "Login failed. Server did not return user data."
                            body == null -> "Login failed. Server response format may not match. Check Logcat (tag: LoginAPI)."
                            else -> "Login failed. Check username/password."
                        }
                        when {
                            msg.contains("Username", ignoreCase = true) -> binding.etUsername.error = msg
                            msg.contains("Password", ignoreCase = true) -> binding.etPassword.error = msg
                            else -> Toast.makeText(this@LoginActivity, msg, Toast.LENGTH_LONG).show()
                        }
                    }
                }

                override fun onFailure(call: Call<LoginResponse>, t: Throwable) {
                    val msg = "Connection error: ${t.message ?: "Cannot reach server"}"
                    Toast.makeText(this@LoginActivity, msg, Toast.LENGTH_LONG).show()
                }
            })
    }
}
