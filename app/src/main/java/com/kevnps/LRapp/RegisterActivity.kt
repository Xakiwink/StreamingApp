package com.kevnps.LRapp

import android.content.Intent
import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.kevnps.LRapp.databinding.ActivityRegisterBinding
import com.google.gson.annotations.SerializedName
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.POST

/** Request body: register.php expects JSON {"username": "...", "email": "...", "password": "...", "role": "..."} */
data class RegisterRequest(
    val username: String,
    val email: String,
    val password: String,
    val role: String
)

/** Server can return "status"/"success", "message"/"Message" */
data class RegisterResponse(
    @SerializedName("status") val status: String? = null,
    @SerializedName("Status") val statusAlt: String? = null,
    @SerializedName("success") val success: Boolean? = null,
    @SerializedName("message") val message: String? = null,
    @SerializedName("Message") val messageAlt: String? = null
) {
    val isSuccess: Boolean get() = success == true || (status ?: statusAlt).equals("success", ignoreCase = true)
    val effectiveMessage: String get() = (message ?: messageAlt) ?: ""
}

interface ApiService {
    @POST("auth/register.php")
    fun registerUser(@Body body: RegisterRequest): Call<RegisterResponse>
}

class RegisterActivity : AppCompatActivity() {

    private lateinit var binding: ActivityRegisterBinding
    private lateinit var apiService: ApiService

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityRegisterBinding.inflate(layoutInflater)
        setContentView(binding.root)

        apiService = ApiClient.create()

        val roleAdapter = ArrayAdapter.createFromResource(
            this,
            R.array.role_options,
            android.R.layout.simple_spinner_item
        ).apply { setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item) }
        binding.spinnerRole.adapter = roleAdapter
        binding.spinnerRole.setSelection(0)

        binding.btnRegister.setOnClickListener {
            register()
        }
        binding.tvLogin.setOnClickListener {
            startActivity(Intent(this, LoginActivity::class.java))
        }
    }

    private fun register() {
        val username = binding.etUsername.text.toString().trim()
        val email = binding.etEmail.text.toString().trim()
        val password = binding.etPassword.text.toString().trim()
        val role = binding.spinnerRole.selectedItem.toString()

        binding.etUsername.error = null
        binding.etEmail.error = null
        binding.etPassword.error = null

        when {
            username.isEmpty() -> {
                binding.etUsername.error = "Username is required"
                binding.etUsername.requestFocus()
                return
            }
            email.isEmpty() -> {
                binding.etEmail.error = "Email is required"
                binding.etEmail.requestFocus()
                return
            }
            !android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches() -> {
                binding.etEmail.error = "Enter a valid email address"
                binding.etEmail.requestFocus()
                return
            }
            password.isEmpty() -> {
                binding.etPassword.error = "Password is required"
                binding.etPassword.requestFocus()
                return
            }
            password.length < 6 -> {
                binding.etPassword.error = "Password must be at least 6 characters"
                binding.etPassword.requestFocus()
                return
            }
        }

        apiService.registerUser(RegisterRequest(username, email, password, role))
            .enqueue(object : Callback<RegisterResponse> {

                override fun onResponse(
                    call: Call<RegisterResponse>,
                    response: Response<RegisterResponse>
                ) {
                    val body = response.body()
                    val isSuccess = response.isSuccessful && body != null && body.isSuccess

                    if (isSuccess) {
                        runOnUiThread {
                            Toast.makeText(
                                this@RegisterActivity,
                                body!!.effectiveMessage.ifBlank { "Registration successful" },
                                Toast.LENGTH_LONG
                            ).show()
                            startActivity(Intent(this@RegisterActivity, LoginActivity::class.java))
                            finish()
                        }
                    } else {
                        val msg = when {
                            !response.isSuccessful -> {
                                ApiErrorBody.messageFrom(response)?.takeIf { it.isNotBlank() }
                                    ?: "Registration failed (${response.code()})."
                            }
                            body != null && body.effectiveMessage.isNotBlank() -> body.effectiveMessage
                            else -> "Registration failed. Check your details."
                        }
                        when {
                            msg.contains("Username", ignoreCase = true) -> binding.etUsername.error = msg
                            msg.contains("Email", ignoreCase = true) -> binding.etEmail.error = msg
                            msg.contains("Password", ignoreCase = true) -> binding.etPassword.error = msg
                            else -> Toast.makeText(this@RegisterActivity, msg, Toast.LENGTH_LONG).show()
                        }
                    }
                }

                override fun onFailure(call: Call<RegisterResponse>, t: Throwable) {
                    val msg = "Connection error: ${t.message ?: "Cannot reach server"}"
                    Toast.makeText(this@RegisterActivity, msg, Toast.LENGTH_LONG).show()
                }
            })
    }
}
