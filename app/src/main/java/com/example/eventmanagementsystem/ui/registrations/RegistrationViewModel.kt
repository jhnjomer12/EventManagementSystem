package com.example.eventmanagementsystem.ui.registrations

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.eventmanagementsystem.data.local.entity.RegistrationEntity
import com.example.eventmanagementsystem.data.local.model.RegistrationHistoryItem
import com.example.eventmanagementsystem.data.repository.RegistrationRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed class RegistrationAccessState {
    object Idle : RegistrationAccessState()
    object Loading : RegistrationAccessState()
    object Ready : RegistrationAccessState()
    data class Error(val message: String) : RegistrationAccessState()
}

sealed class RegistrationOperationState {
    object Idle : RegistrationOperationState()
    object InProgress : RegistrationOperationState()
    data class Registered(val registrationId: Long) : RegistrationOperationState()
    object Cancelled : RegistrationOperationState()
    data class Error(val message: String) : RegistrationOperationState()
}

@HiltViewModel
class RegistrationViewModel @Inject constructor(
    private val registrationRepository: RegistrationRepository
) : ViewModel() {

    private val _activeRegistration = MutableStateFlow<RegistrationEntity?>(null)
    val activeRegistration: StateFlow<RegistrationEntity?> = _activeRegistration.asStateFlow()

    private val _activeRegistrationCount = MutableStateFlow(0)
    val activeRegistrationCount: StateFlow<Int> = _activeRegistrationCount.asStateFlow()

    private val _registrationHistory = MutableStateFlow<List<RegistrationHistoryItem>>(emptyList())
    val registrationHistory: StateFlow<List<RegistrationHistoryItem>> =
        _registrationHistory.asStateFlow()

    private val _accessState = MutableStateFlow<RegistrationAccessState>(RegistrationAccessState.Idle)
    val accessState: StateFlow<RegistrationAccessState> = _accessState.asStateFlow()

    private val _operationState =
        MutableStateFlow<RegistrationOperationState>(RegistrationOperationState.Idle)
    val operationState: StateFlow<RegistrationOperationState> = _operationState.asStateFlow()

    private var eventObservationJob: Job? = null
    private var historyObservationJob: Job? = null
    private var countObservationJob: Job? = null

    fun observeActiveCount(eventId: Long) {
        countObservationJob?.cancel()
        countObservationJob = viewModelScope.launch {
            try {
                registrationRepository.observeActiveCount(eventId).collect { count ->
                    _activeRegistrationCount.value = count
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _accessState.value = RegistrationAccessState.Error(
                    e.message ?: "Unable to load registration count"
                )
            }
        }
    }

    fun observeParticipantEvent(userId: Long, eventId: Long) {
        eventObservationJob?.cancel()
        _activeRegistration.value = null
        _activeRegistrationCount.value = 0
        _accessState.value = RegistrationAccessState.Loading
        eventObservationJob = viewModelScope.launch {
            try {
                val activeRegistration = registrationRepository
                    .observeParticipantRegistration(userId, eventId)
                combine(
                    activeRegistration,
                    registrationRepository.observeActiveCount(eventId)
                ) { registration, count ->
                    registration to count
                }.collect { (registration, count) ->
                    _activeRegistration.value = registration
                    _activeRegistrationCount.value = count
                    _accessState.value = RegistrationAccessState.Ready
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _accessState.value = RegistrationAccessState.Error(
                    e.message ?: "Unable to load registration"
                )
            }
        }
    }

    fun observeMyRegistrations(userId: Long) {
        historyObservationJob?.cancel()
        _registrationHistory.value = emptyList()
        _accessState.value = RegistrationAccessState.Loading
        historyObservationJob = viewModelScope.launch {
            try {
                registrationRepository.registrationHistoryForParticipant(userId).collect { history ->
                    _registrationHistory.value = history
                    _accessState.value = RegistrationAccessState.Ready
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _accessState.value = RegistrationAccessState.Error(
                    e.message ?: "Unable to load registrations"
                )
            }
        }
    }

    fun observeEventRegistrationHistory(adminId: Long, eventId: Long) {
        historyObservationJob?.cancel()
        _registrationHistory.value = emptyList()
        _accessState.value = RegistrationAccessState.Loading
        historyObservationJob = viewModelScope.launch {
            try {
                registrationRepository.registrationHistoryForEvent(adminId, eventId).collect { history ->
                    _registrationHistory.value = history
                    _accessState.value = RegistrationAccessState.Ready
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _accessState.value = RegistrationAccessState.Error(
                    e.message ?: "Unable to load event registration history"
                )
            }
        }
    }

    fun register(userId: Long, eventId: Long) {
        launchOperation {
            RegistrationOperationState.Registered(
                registrationRepository.register(userId, eventId)
            )
        }
    }

    fun cancel(userId: Long, registrationId: Long) {
        launchOperation {
            registrationRepository.cancel(userId, registrationId)
            RegistrationOperationState.Cancelled
        }
    }

    fun isRegistrationDeadlineOpen(deadline: String): Boolean =
        registrationRepository.isRegistrationDeadlineOpen(deadline)

    fun resetOperationState() {
        _operationState.value = RegistrationOperationState.Idle
    }

    private fun launchOperation(operation: suspend () -> RegistrationOperationState) {
        viewModelScope.launch {
            _operationState.value = RegistrationOperationState.InProgress
            try {
                _operationState.value = operation()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _operationState.value = RegistrationOperationState.Error(
                    e.message ?: "Registration operation failed"
                )
            }
        }
    }
}
