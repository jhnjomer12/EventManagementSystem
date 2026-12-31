package com.example.eventmanagementsystem.ui.registrations

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.eventmanagementsystem.data.local.model.RegistrationHistoryItem
import com.example.eventmanagementsystem.data.session.UserSessionStore
import com.example.eventmanagementsystem.databinding.ActivityMyRegistrationsBinding
import com.example.eventmanagementsystem.ui.auth.LoginActivity
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MyRegistrationsActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMyRegistrationsBinding
    private val registrationViewModel: RegistrationViewModel by viewModels()

    @Inject
    lateinit var userSessionStore: UserSessionStore

    private var userId = INVALID_USER_ID
    private val registrationAdapter by lazy {
        RegistrationHistoryAdapter(::confirmCancellation)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMyRegistrationsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        registrationViewModel.resetOperationState()
        userId = userSessionStore.currentUserId() ?: INVALID_USER_ID

        if (userId == INVALID_USER_ID) {
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
            return
        }

        binding.rvRegistrations.layoutManager = LinearLayoutManager(this)
        binding.rvRegistrations.adapter = registrationAdapter
        binding.btnBackToDashboard.setOnClickListener { finish() }
        observeViewModel()
        registrationViewModel.observeMyRegistrations(userId)
    }

    private fun observeViewModel() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    registrationViewModel.registrationHistory.collect { history ->
                        registrationAdapter.submitList(history)
                        binding.tvEmptyRegistrations.visibility =
                            if (
                                history.isEmpty() &&
                                registrationViewModel.accessState.value is RegistrationAccessState.Ready
                            ) {
                                android.view.View.VISIBLE
                            } else {
                                android.view.View.GONE
                            }
                    }
                }
                launch {
                    registrationViewModel.accessState.collect { state ->
                        when (state) {
                            is RegistrationAccessState.Idle -> Unit
                            is RegistrationAccessState.Loading -> {
                                binding.progressRegistrations.visibility = android.view.View.VISIBLE
                                binding.tvEmptyRegistrations.visibility = android.view.View.GONE
                            }
                            is RegistrationAccessState.Ready -> {
                                binding.progressRegistrations.visibility = android.view.View.GONE
                                binding.tvEmptyRegistrations.visibility =
                                    if (registrationViewModel.registrationHistory.value.isEmpty()) {
                                        android.view.View.VISIBLE
                                    } else {
                                        android.view.View.GONE
                                    }
                            }
                            is RegistrationAccessState.Error -> {
                                Toast.makeText(this@MyRegistrationsActivity, state.message, Toast.LENGTH_LONG).show()
                                finish()
                            }
                        }
                    }
                }
                launch {
                    registrationViewModel.operationState.collect { state ->
                        when (state) {
                            is RegistrationOperationState.Idle -> Unit
                            is RegistrationOperationState.InProgress -> {
                                registrationAdapter.setCancellationEnabled(false)
                            }
                            is RegistrationOperationState.Registered -> Unit
                            is RegistrationOperationState.Cancelled -> {
                                registrationAdapter.setCancellationEnabled(true)
                                Toast.makeText(
                                    this@MyRegistrationsActivity,
                                    "Registration cancelled.",
                                    Toast.LENGTH_SHORT
                                ).show()
                                registrationViewModel.resetOperationState()
                            }
                            is RegistrationOperationState.Error -> {
                                registrationAdapter.setCancellationEnabled(true)
                                Toast.makeText(
                                    this@MyRegistrationsActivity,
                                    state.message,
                                    Toast.LENGTH_LONG
                                ).show()
                                registrationViewModel.resetOperationState()
                            }
                        }
                    }
                }
            }
        }
    }

    private fun confirmCancellation(registration: RegistrationHistoryItem) {
        MaterialAlertDialogBuilder(this)
            .setTitle("Cancel this registration?")
            .setMessage(
                "Your registration for ${registration.eventTitle ?: "this event"} " +
                    "will remain in the history."
            )
            .setNegativeButton("Keep registration", null)
            .setPositiveButton("Cancel registration") { _, _ ->
                registrationViewModel.cancel(userId, registration.registrationId)
            }
            .show()
    }

    private companion object {
        const val INVALID_USER_ID = 0L
    }
}
