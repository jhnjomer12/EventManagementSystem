package com.example.eventmanagementsystem.ui.events

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.eventmanagementsystem.data.local.entity.EventEntity
import com.example.eventmanagementsystem.data.local.entity.UserRoles
import com.example.eventmanagementsystem.data.repository.EventAccessDeniedException
import com.example.eventmanagementsystem.data.repository.EventRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed class EventAccessState {
    object Idle : EventAccessState()
    object Loading : EventAccessState()
    data class Ready(val role: String) : EventAccessState()
    data class Error(val message: String) : EventAccessState()
}

sealed class EventOperationState {
    object Idle : EventOperationState()
    object InProgress : EventOperationState()
    data class Success(val createdEventId: Long? = null) : EventOperationState()
    data class Error(val message: String) : EventOperationState()
}

@HiltViewModel
class EventViewModel @Inject constructor(
    private val eventRepository: EventRepository
) : ViewModel() {

    private val _events = MutableStateFlow<List<EventEntity>>(emptyList())
    val events: StateFlow<List<EventEntity>> = _events.asStateFlow()

    private val _categories = MutableStateFlow<List<String>>(emptyList())
    val categories: StateFlow<List<String>> = _categories.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedCategory = MutableStateFlow<String?>(null)
    val selectedCategory: StateFlow<String?> = _selectedCategory.asStateFlow()

    private val _selectedStatus = MutableStateFlow<String?>(null)
    val selectedStatus: StateFlow<String?> = _selectedStatus.asStateFlow()

    private val _hasActiveFilters = MutableStateFlow(false)
    val hasActiveFilters: StateFlow<Boolean> = _hasActiveFilters.asStateFlow()

    private val _selectedEvent = MutableStateFlow<EventEntity?>(null)
    val selectedEvent: StateFlow<EventEntity?> = _selectedEvent.asStateFlow()

    private val _hasRegistrationHistory = MutableStateFlow<Boolean?>(null)
    val hasRegistrationHistory: StateFlow<Boolean?> = _hasRegistrationHistory.asStateFlow()

    private val _accessState = MutableStateFlow<EventAccessState>(EventAccessState.Idle)
    val accessState: StateFlow<EventAccessState> = _accessState.asStateFlow()

    private val _operationState = MutableStateFlow<EventOperationState>(EventOperationState.Idle)
    val operationState: StateFlow<EventOperationState> = _operationState.asStateFlow()

    private var observationJob: Job? = null

    fun verifyUser(userId: Long) {
        observationJob?.cancel()
        _accessState.value = EventAccessState.Loading
        observationJob = viewModelScope.launch {
            try {
                _accessState.value = EventAccessState.Ready(requireKnownUser(userId))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _accessState.value = EventAccessState.Error(
                    e.message ?: "Unable to verify account"
                )
            }
        }
    }

    fun observeEvents(userId: Long) {
        observationJob?.cancel()
        _accessState.value = EventAccessState.Loading
        observationJob = viewModelScope.launch {
            try {
                val role = requireKnownUser(userId)
                coroutineScope {
                    launch {
                        eventRepository.observeCategories().collect { categories ->
                            _categories.value = categories
                            if (_selectedCategory.value !in categories) {
                                setCategoryFilter(null)
                            }
                        }
                    }
                    launch {
                        combine(
                            _searchQuery,
                            _selectedCategory,
                            _selectedStatus
                        ) { query, category, status ->
                            Triple(query, category, status)
                        }.collectLatest { (query, category, status) ->
                            eventRepository.observeEvents(query, category, status).collect { events ->
                                _events.value = events
                                if (_accessState.value is EventAccessState.Loading) {
                                    _accessState.value = EventAccessState.Ready(role)
                                }
                            }
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _accessState.value = EventAccessState.Error(
                    e.message ?: "Unable to load events"
                )
            }
        }
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
        updateHasActiveFilters()
    }

    fun setCategoryFilter(category: String?) {
        _selectedCategory.value = category?.takeIf(String::isNotBlank)
        updateHasActiveFilters()
    }

    fun setStatusFilter(status: String?) {
        _selectedStatus.value = status?.takeIf(String::isNotBlank)
        updateHasActiveFilters()
    }

    fun clearFilters() {
        _searchQuery.value = ""
        _selectedCategory.value = null
        _selectedStatus.value = null
        updateHasActiveFilters()
    }

    fun observeEvent(userId: Long, eventId: Long) {
        observationJob?.cancel()
        _selectedEvent.value = null
        _hasRegistrationHistory.value = null
        _accessState.value = EventAccessState.Loading
        observationJob = viewModelScope.launch {
            try {
                val role = requireKnownUser(userId)
                _accessState.value = EventAccessState.Ready(role)
                combine(
                    eventRepository.observeEvent(eventId),
                    eventRepository.observeHasRegistrationHistory(eventId)
                ) { event, hasRegistrationHistory ->
                    event to hasRegistrationHistory
                }.collect { (event, hasRegistrationHistory) ->
                    _selectedEvent.value = event
                    _hasRegistrationHistory.value = hasRegistrationHistory
                    if (event == null) {
                        _accessState.value = EventAccessState.Error("Event not found")
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _accessState.value = EventAccessState.Error(
                    e.message ?: "Unable to load event"
                )
            }
        }
    }

    fun createEvent(userId: Long, event: EventEntity) {
        launchOperation {
            EventOperationState.Success(eventRepository.createEvent(userId, event))
        }
    }

    fun updateEvent(userId: Long, event: EventEntity) {
        launchOperation {
            eventRepository.updateEvent(userId, event)
            EventOperationState.Success()
        }
    }

    fun cancelEvent(userId: Long, eventId: Long) {
        launchOperation {
            eventRepository.cancelEvent(userId, eventId)
            EventOperationState.Success()
        }
    }

    fun deleteEvent(userId: Long, eventId: Long) {
        launchOperation {
            eventRepository.deleteEvent(userId, eventId)
            EventOperationState.Success()
        }
    }

    fun resetOperationState() {
        _operationState.value = EventOperationState.Idle
    }

    private suspend fun requireKnownUser(userId: Long): String {
        val role = eventRepository.getUserRole(userId)
        if (role != UserRoles.ADMIN && role != UserRoles.PARTICIPANT) {
            throw EventAccessDeniedException()
        }
        return role
    }

    private fun updateHasActiveFilters() {
        _hasActiveFilters.value =
            _searchQuery.value.isNotBlank() ||
                _selectedCategory.value != null ||
                _selectedStatus.value != null
    }

    private fun launchOperation(operation: suspend () -> EventOperationState) {
        viewModelScope.launch {
            _operationState.value = EventOperationState.InProgress
            try {
                _operationState.value = operation()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _operationState.value = EventOperationState.Error(
                    e.message ?: "Event operation failed"
                )
            }
        }
    }
}
