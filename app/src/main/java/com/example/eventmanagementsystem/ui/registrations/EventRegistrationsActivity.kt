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
import com.example.eventmanagementsystem.data.local.entity.EventEntity
import com.example.eventmanagementsystem.data.local.entity.UserRoles
import com.example.eventmanagementsystem.data.session.UserSessionStore
import com.example.eventmanagementsystem.databinding.ActivityEventRegistrationsBinding
import com.example.eventmanagementsystem.ui.auth.LoginActivity
import com.example.eventmanagementsystem.ui.events.EventAccessState
import com.example.eventmanagementsystem.ui.events.EXTRA_EVENT_ID
import com.example.eventmanagementsystem.ui.events.EventViewModel
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class EventRegistrationsActivity : AppCompatActivity() {

    private lateinit var binding: ActivityEventRegistrationsBinding
    private val eventViewModel: EventViewModel by viewModels()
    private val registrationViewModel: RegistrationViewModel by viewModels()

    @Inject
    lateinit var userSessionStore: UserSessionStore

    private var userId = INVALID_USER_ID
    private var currentEvent: EventEntity? = null
    private var registrationDataStarted = false
    private val registrationAdapter by lazy { EventRegistrationAdapter() }
    private val eventId: Long by lazy {
        intent.getLongExtra(EXTRA_EVENT_ID, INVALID_EVENT_ID)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityEventRegistrationsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        registrationViewModel.resetOperationState()
        userId = userSessionStore.currentUserId() ?: INVALID_USER_ID

        if (userId == INVALID_USER_ID || eventId == INVALID_EVENT_ID) {
            if (userId == INVALID_USER_ID) {
                startActivity(Intent(this, LoginActivity::class.java))
            }
            finish()
            return
        }

        binding.rvEventRegistrations.layoutManager = LinearLayoutManager(this)
        binding.rvEventRegistrations.adapter = registrationAdapter
        binding.btnBackFromRegistrations.setOnClickListener { finish() }
        observeViewModels()
        eventViewModel.observeEvent(userId, eventId)
    }

    private fun observeViewModels() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    eventViewModel.accessState.collect { state ->
                        when (state) {
                            is EventAccessState.Idle -> Unit
                            is EventAccessState.Loading -> {
                                binding.progressEventRegistrations.visibility =
                                    android.view.View.VISIBLE
                            }
                            is EventAccessState.Ready -> {
                                if (state.role != UserRoles.ADMIN) {
                                    Toast.makeText(
                                        this@EventRegistrationsActivity,
                                        "Administrator access is required.",
                                        Toast.LENGTH_LONG
                                    ).show()
                                    finish()
                                } else if (!registrationDataStarted) {
                                    registrationDataStarted = true
                                    registrationViewModel.observeEventRegistrationHistory(
                                        userId,
                                        eventId
                                    )
                                    registrationViewModel.observeActiveCount(eventId)
                                }
                            }
                            is EventAccessState.Error -> {
                                Toast.makeText(
                                    this@EventRegistrationsActivity,
                                    state.message,
                                    Toast.LENGTH_LONG
                                ).show()
                                finish()
                            }
                        }
                    }
                }
                launch {
                    eventViewModel.selectedEvent.collect { event ->
                        if (event != null) {
                            currentEvent = event
                            binding.tvRegistrationsEventTitle.text = event.title
                            updateSummary()
                        }
                    }
                }
                launch {
                    registrationViewModel.registrationHistory.collect { history ->
                        registrationAdapter.submitList(history)
                        updateSummary()
                        updateEmptyState(history.isEmpty())
                    }
                }
                launch {
                    registrationViewModel.activeRegistrationCount.collect { count ->
                        updateSummary(count)
                    }
                }
                launch {
                    registrationViewModel.accessState.collect { state ->
                        when (state) {
                            is RegistrationAccessState.Idle,
                            is RegistrationAccessState.Loading -> {
                                binding.progressEventRegistrations.visibility =
                                    android.view.View.VISIBLE
                            }
                            is RegistrationAccessState.Ready -> {
                                binding.progressEventRegistrations.visibility =
                                    android.view.View.GONE
                                updateEmptyState(registrationViewModel.registrationHistory.value.isEmpty())
                            }
                            is RegistrationAccessState.Error -> {
                                Toast.makeText(
                                    this@EventRegistrationsActivity,
                                    state.message,
                                    Toast.LENGTH_LONG
                                ).show()
                                finish()
                            }
                        }
                    }
                }
            }
        }
    }

    private fun updateSummary(count: Int = registrationViewModel.activeRegistrationCount.value) {
        val event = currentEvent ?: return
        val remaining = (event.capacity - count).coerceAtLeast(0)
        val historyCount = registrationViewModel.registrationHistory.value.size
        binding.tvRegistrationsSummary.text =
            "Active: $count | Capacity: ${event.capacity} | Remaining: $remaining | History: $historyCount"
    }

    private fun updateEmptyState(isEmpty: Boolean) {
        val isReady = registrationViewModel.accessState.value is RegistrationAccessState.Ready
        binding.tvEmptyEventRegistrations.visibility =
            if (isReady && isEmpty) android.view.View.VISIBLE else android.view.View.GONE
    }

    private companion object {
        const val INVALID_USER_ID = 0L
        const val INVALID_EVENT_ID = 0L
    }
}
