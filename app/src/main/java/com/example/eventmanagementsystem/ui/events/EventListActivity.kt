package com.example.eventmanagementsystem.ui.events

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.eventmanagementsystem.R
import com.example.eventmanagementsystem.data.local.entity.UserRoles
import com.example.eventmanagementsystem.data.repository.EventStatus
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
    private var categoryValues: List<String> = emptyList()
    private val statusFilterValues: List<String?> by lazy {
        listOf(
            null,
            EventStatus.UPCOMING,
            EventStatus.ONGOING,
            EventStatus.COMPLETED,
            EventStatus.CANCELLED,
            EventStatus.FULL
        )
    }
    private val statusFilterLabels: List<String> by lazy {
        listOf(
            getString(R.string.all_statuses),
            getString(R.string.status_upcoming),
            getString(R.string.status_ongoing),
            getString(R.string.status_completed),
            getString(R.string.status_cancelled),
            getString(R.string.status_full)
        )
    }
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
        configureFilters()
        binding.btnCreateEvent.setOnClickListener {
            startActivity(Intent(this, EventFormActivity::class.java))
        }

        observeViewModel()
        eventViewModel.observeEvents(userId)
    }

    private fun configureFilters() {
        binding.actvCategoryFilter.setAdapter(
            ArrayAdapter(
                this,
                android.R.layout.simple_dropdown_item_1line,
                listOf(getString(R.string.all_categories))
            )
        )
        binding.actvCategoryFilter.setOnItemClickListener { _, _, position, _ ->
            eventViewModel.setCategoryFilter(categoryValues.getOrNull(position - 1))
        }

        binding.actvStatusFilter.setAdapter(
            ArrayAdapter(
                this,
                android.R.layout.simple_dropdown_item_1line,
                statusFilterLabels
            )
        )
        binding.actvStatusFilter.setOnItemClickListener { _, _, position, _ ->
            eventViewModel.setStatusFilter(statusFilterValues.getOrNull(position))
        }

        binding.etSearchEvents.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit

            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit

            override fun afterTextChanged(editable: Editable?) {
                eventViewModel.setSearchQuery(editable?.toString().orEmpty())
            }
        })

        binding.btnClearFilters.setOnClickListener {
            eventViewModel.clearFilters()
        }
    }

    private fun observeViewModel() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    eventViewModel.events.collect { events ->
                        eventAdapter.submitList(events)
                        renderEmptyEvents(events.isEmpty())
                    }
                }
                launch {
                    eventViewModel.categories.collect { categories ->
                        categoryValues = categories
                        val options = listOf(getString(R.string.all_categories)) + categories
                        binding.actvCategoryFilter.setAdapter(
                            ArrayAdapter(
                                this@EventListActivity,
                                android.R.layout.simple_dropdown_item_1line,
                                options
                            )
                        )
                        renderSelectedCategory(eventViewModel.selectedCategory.value)
                    }
                }
                launch {
                    eventViewModel.searchQuery.collect { query ->
                        if (binding.etSearchEvents.text?.toString() != query) {
                            binding.etSearchEvents.setText(query)
                            binding.etSearchEvents.setSelection(query.length)
                        }
                    }
                }
                launch {
                    eventViewModel.selectedCategory.collect(::renderSelectedCategory)
                }
                launch {
                    eventViewModel.selectedStatus.collect(::renderSelectedStatus)
                }
                launch {
                    eventViewModel.hasActiveFilters.collect { hasFilters ->
                        binding.btnClearFilters.isEnabled = hasFilters
                        binding.tvEmptyEvents.setText(
                            if (hasFilters) {
                                R.string.no_matching_events
                            } else {
                                R.string.no_events_yet
                            }
                        )
                    }
                }
                launch {
                    eventViewModel.accessState.collect { state ->
                        when (state) {
                            is EventAccessState.Idle -> Unit
                            is EventAccessState.Loading -> {
                                binding.progressEvents.visibility = View.VISIBLE
                                binding.tvEmptyEvents.visibility = View.GONE
                            }
                            is EventAccessState.Ready -> {
                                binding.progressEvents.visibility = View.GONE
                                binding.btnCreateEvent.visibility =
                                    if (state.role == UserRoles.ADMIN) View.VISIBLE else View.GONE
                                renderEmptyEvents(eventViewModel.events.value.isEmpty())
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

    private fun renderSelectedCategory(category: String?) {
        val options = listOf(getString(R.string.all_categories)) + categoryValues
        val categoryIndex = category?.let(categoryValues::indexOf)
            ?.takeIf { it >= 0 }
            ?.plus(1)
            ?: 0
        binding.actvCategoryFilter.setText(options[categoryIndex], false)
    }

    private fun renderSelectedStatus(status: String?) {
        val index = statusFilterValues.indexOf(status).coerceAtLeast(0)
        binding.actvStatusFilter.setText(statusFilterLabels[index], false)
    }

    private fun renderEmptyEvents(isEmpty: Boolean) {
        binding.tvEmptyEvents.visibility =
            if (isEmpty && eventViewModel.accessState.value is EventAccessState.Ready) {
                View.VISIBLE
            } else {
                View.GONE
            }
    }

    private companion object {
        const val INVALID_USER_ID = 0L
    }
}
