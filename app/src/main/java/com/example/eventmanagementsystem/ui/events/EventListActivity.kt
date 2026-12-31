package com.example.eventmanagementsystem.ui.events

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.eventmanagementsystem.data.local.entity.UserRoles
import com.example.eventmanagementsystem.data.session.UserSessionStore
import com.example.eventmanagementsystem.databinding.ActivityEventListBinding
import com.example.eventmanagementsystem.ui.auth.LoginActivity
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class EventListActivity : AppCompatActivity() {

    private lateinit var binding: ActivityEventListBinding
    private val eventViewModel: EventViewModel by viewModels()
    @Inject
    lateinit var userSessionStore: UserSessionStore
    private var userId: Long = INVALID_USER_ID
    private val eventAdapter by lazy {
        EventListAdapter { event ->
            startActivity(
                Intent(this, EventDetailActivity::class.java).apply {
                    putExtra(EXTRA_EVENT_ID, event.eventId)
                }
            )
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityEventListBinding.inflate(layoutInflater)
        setContentView(binding.root)

        userId = userSessionStore.currentUserId() ?: INVALID_USER_ID
        if (userId == INVALID_USER_ID) {
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
            return
        }

        binding.rvEvents.layoutManager = LinearLayoutManager(this)
        binding.rvEvents.adapter = eventAdapter
        binding.btnCreateEvent.setOnClickListener {
            startActivity(Intent(this, EventFormActivity::class.java))
        }

        observeViewModel()
        eventViewModel.observeEvents(userId)
    }

    private fun observeViewModel() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    eventViewModel.events.collect { events ->
                        eventAdapter.submitList(events)
                        binding.tvEmptyEvents.visibility =
                            if (events.isEmpty()) View.VISIBLE else View.GONE
                    }
                }
                launch {
                    eventViewModel.accessState.collect { state ->
                        when (state) {
                            is EventAccessState.Idle -> Unit
                            is EventAccessState.Loading -> {
                                binding.progressEvents.visibility = View.VISIBLE
                            }
                            is EventAccessState.Ready -> {
                                binding.progressEvents.visibility = View.GONE
                                binding.btnCreateEvent.visibility =
                                    if (state.role == UserRoles.ADMIN) View.VISIBLE else View.GONE
                            }
                            is EventAccessState.Error -> {
                                binding.progressEvents.visibility = View.GONE
                                Toast.makeText(this@EventListActivity, state.message, Toast.LENGTH_LONG).show()
                                finish()
                            }
                        }
                    }
                }
            }
        }
    }

    private companion object {
        const val INVALID_USER_ID = 0L
    }
}
