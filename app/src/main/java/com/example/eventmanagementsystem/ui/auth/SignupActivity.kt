package com.example.eventmanagementsystem.ui.auth

import android.os.Bundle
import android.util.Patterns
import android.widget.Toast
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.eventmanagementsystem.R
import com.example.eventmanagementsystem.databinding.ActivitySignupBinding
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

@AndroidEntryPoint
class SignupActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySignupBinding
    private val authViewModel: AuthViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySignupBinding.inflate(layoutInflater)
        setContentView(binding.root)
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, windowInsets ->
            view.updatePadding(
                bottom = windowInsets.getInsets(WindowInsetsCompat.Type.ime()).bottom
            )
            windowInsets
        }
        ViewCompat.requestApplyInsets(binding.root)

        setupListeners()
        observeViewModel()
    }

    private fun setupListeners() {
        binding.btnSignup.setOnClickListener {
            val fullName = binding.etFullName.text.toString().trim()
            val email = binding.etEmail.text.toString().trim()
            val password = binding.etPassword.text.toString()
            val confirmPassword = binding.etConfirmPassword.text.toString()

            if (fullName.isEmpty()) {
                binding.etFullName.error = getString(R.string.signup_full_name_required)
                return@setOnClickListener
            }
            if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
                binding.etEmail.error = getString(R.string.signup_email_invalid)
                return@setOnClickListener
            }
            if (password.length < MIN_PASSWORD_LENGTH) {
                binding.etPassword.error = getString(
                    R.string.signup_password_min_length,
                    MIN_PASSWORD_LENGTH
                )
                return@setOnClickListener
            }
            if (password != confirmPassword) {
                binding.etConfirmPassword.error = getString(R.string.signup_password_mismatch)
                return@setOnClickListener
            }

            authViewModel.register(fullName, email, password)
        }

        binding.tvToLogin.setOnClickListener {
            finish()
        }
    }

    private fun observeViewModel() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                authViewModel.uiState.collect { state ->
                    when (state) {
                        is AuthUiState.Idle -> binding.btnSignup.isEnabled = true
                        is AuthUiState.Loading -> binding.btnSignup.isEnabled = false
                        is AuthUiState.Success -> {
                            binding.btnSignup.isEnabled = true
                            Toast.makeText(
                                this@SignupActivity,
                                getString(R.string.signup_success),
                                Toast.LENGTH_SHORT
                            ).show()
                            finish()
                        }
                        is AuthUiState.Error -> {
                            binding.btnSignup.isEnabled = true
                            Toast.makeText(this@SignupActivity, state.message, Toast.LENGTH_LONG).show()
                        }
                    }
                }
            }
        }
    }

    private companion object {
        const val MIN_PASSWORD_LENGTH = 8
    }
}
