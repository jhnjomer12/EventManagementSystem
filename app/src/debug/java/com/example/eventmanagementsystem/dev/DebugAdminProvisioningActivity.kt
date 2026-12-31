package com.example.eventmanagementsystem.dev

import android.database.sqlite.SQLiteConstraintException
import android.os.Bundle
import android.util.Patterns
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.example.eventmanagementsystem.data.local.dao.UserDao
import com.example.eventmanagementsystem.data.local.entity.UserEntity
import com.example.eventmanagementsystem.data.local.entity.UserRoles
import com.example.eventmanagementsystem.data.security.EmailNormalizer
import com.example.eventmanagementsystem.data.security.PasswordHasher
import com.example.eventmanagementsystem.databinding.ActivityDebugAdminProvisioningBinding
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@AndroidEntryPoint
class DebugAdminProvisioningActivity : AppCompatActivity() {

    @Inject
    lateinit var userDao: UserDao

    private lateinit var binding: ActivityDebugAdminProvisioningBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityDebugAdminProvisioningBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.btnProvisionAdmin.setOnClickListener { provisionAdmin() }
    }

    private fun provisionAdmin() {
        val fullName = binding.etFullName.text.toString().trim()
        val email = binding.etEmail.text.toString().trim()
        val password = binding.etPassword.text.toString()
        val confirmPassword = binding.etConfirmPassword.text.toString()

        if (fullName.isEmpty()) {
            binding.etFullName.error = "Full name is required"
            return
        }
        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            binding.etEmail.error = "Enter a valid email address"
            return
        }
        if (password.length < MIN_PASSWORD_LENGTH) {
            binding.etPassword.error =
                "Password must be at least $MIN_PASSWORD_LENGTH characters"
            return
        }
        if (password != confirmPassword) {
            binding.etConfirmPassword.error = "Passwords do not match"
            return
        }

        binding.btnProvisionAdmin.isEnabled = false
        lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val digest = PasswordHasher.hash(password)
                    userDao.insertUser(
                        UserEntity(
                            fullName = fullName,
                            email = EmailNormalizer.normalize(email),
                            passwordHash = digest.hash,
                            passwordSalt = digest.salt,
                            passwordIterations = digest.iterations,
                            role = UserRoles.ADMIN
                        )
                    )
                }
                binding.etPassword.text?.clear()
                binding.etConfirmPassword.text?.clear()
                Toast.makeText(
                    this@DebugAdminProvisioningActivity,
                    "Debug administrator account created.",
                    Toast.LENGTH_LONG
                ).show()
            } catch (e: SQLiteConstraintException) {
                Toast.makeText(
                    this@DebugAdminProvisioningActivity,
                    "That email address is already registered.",
                    Toast.LENGTH_LONG
                ).show()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Toast.makeText(
                    this@DebugAdminProvisioningActivity,
                    "Admin provisioning failed. Check the supplied information and retry.",
                    Toast.LENGTH_LONG
                ).show()
            } finally {
                binding.btnProvisionAdmin.isEnabled = true
            }
        }
    }

    private companion object {
        const val MIN_PASSWORD_LENGTH = 8
    }
}
