package com.example.eventmanagementsystem.ui.events

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.example.eventmanagementsystem.data.local.entity.EventEntity
import com.example.eventmanagementsystem.data.local.entity.RegistrationEntity
import com.example.eventmanagementsystem.data.local.entity.UserRoles
import com.example.eventmanagementsystem.data.repository.EventStatus
import com.example.eventmanagementsystem.data.session.UserSessionStore
import com.example.eventmanagementsystem.databinding.ActivityEventDetailBinding
import com.example.eventmanagementsystem.ui.auth.LoginActivity
import com.example.eventmanagementsystem.ui.registrations.RegistrationAccessState
import com.example.eventmanagementsystem.ui.registrations.RegistrationOperationState
import com.example.eventmanagementsystem.ui.registrations.RegistrationViewModel
import com.example.eventmanagementsystem.ui.registrations.EventRegistrationsActivity
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

private enum class PendingAction {
    CANCEL,
    DELETE
}

@AndroidEntryPoint
class EventDetailActivity : AppCompatActivity() {

    private lateinit var binding: ActivityEventDetailBinding
    private val eventViewModel: EventViewModel by viewModels()
    private val registrationViewModel: RegistrationViewModel by viewModels()
    @Inject
    lateinit var userSessionStore: UserSessionStore
    private var userId: Long = INVALID_ID
    private val eventId: Long by lazy {
        intent.getLongExtra(EXTRA_EVENT_ID, INVALID_ID)
    }
    private var isAdministrator = false
    private var isParticipant = false
    private var hasRegistrationHistory: Boolean? = null
    private var currentEvent: EventEntity? = null
    private var activeRegistration: RegistrationEntity? = null
    private var activeRegistrationCount = 0
    private var participantRegistrationReady = false
    private var operationInProgress = false
    private var registrationOperationInProgress = false
    private var pendingAction: PendingAction? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityEventDetailBinding.inflate(layoutInflater)
        setContentView(binding.root)
        eventViewModel.resetOperationState()
        registrationViewModel.resetOperationState()
        userId = userSessionStore.currentUserId() ?: INVALID_ID

        if (userId == INVALID_ID || eventId == INVALID_ID) {
            if (userId == INVALID_ID) {
                startActivity(Intent(this, LoginActivity::class.java))
            }
            finish()
            return
        }

        binding.btnBackToEvents.setOnClickListener { finish() }
        binding.btnEditEvent.setOnClickListener {
            startActivity(
                Intent(this, EventFormActivity::class.java).apply {
                    putExtra(EXTRA_EVENT_ID, eventId)
                }
            )
        }
        binding.btnCancelEvent.setOnClickListener { confirmCancellation() }
        binding.btnDeleteEvent.setOnClickListener { confirmPermanentDeletion() }
        binding.btnViewRegistrations.setOnClickListener {
            startActivity(
                Intent(this, EventRegistrationsActivity::class.java).apply {
                    putExtra(EXTRA_EVENT_ID, eventId)
                }
            )
        }
        binding.btnParticipantRegistration.setOnClickListener {
            if (activeRegistration == null) {
                registrationViewModel.register(userId, eventId)
            } else {
                confirmParticipantRegistrationCancellation(activeRegistration!!)
            }
        }

        observeViewModel()
        eventViewModel.observeEvent(userId, eventId)
    }

    private fun observeViewModel() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    eventViewModel.accessState.collect { state ->
                        when (state) {
                            is EventAccessState.Idle -> Unit
                            is EventAccessState.Loading -> Unit
                            is EventAccessState.Ready -> {
                                isAdministrator = state.role == UserRoles.ADMIN
                                isParticipant = state.role == UserRoles.PARTICIPANT
                                if (isParticipant) {
                                    registrationViewModel.observeParticipantEvent(userId, eventId)
                                } else {
                                    registrationViewModel.observeActiveCount(eventId)
                                }
                                updateAdminActions()
                            }
                            is EventAccessState.Error -> {
                                if (pendingAction != PendingAction.DELETE || !operationInProgress) {
                                    Toast.makeText(
                                        this@EventDetailActivity,
                                        state.message,
                                        Toast.LENGTH_LONG
                                    ).show()
                                    finish()
                                }
                            }
                        }
                    }
                }
                launch {
                    eventViewModel.selectedEvent.collect { event ->
                        if (event != null) renderEvent(event)
                    }
                }
                launch {
                    eventViewModel.hasRegistrationHistory.collect { hasHistory ->
                        hasRegistrationHistory = hasHistory
                        updateAdminActions()
                    }
                }
                launch {
                    eventViewModel.operationState.collect { state ->
                        when (state) {
                            is EventOperationState.Idle -> Unit
                            is EventOperationState.InProgress -> {
                                operationInProgress = true
                                updateAdminActions()
                            }
                            is EventOperationState.Success -> {
                                operationInProgress = false
                                val completedAction = pendingAction
                                pendingAction = null
                                when (completedAction) {
                                    PendingAction.CANCEL -> Toast.makeText(
                                        this@EventDetailActivity,
                                        "Event cancelled.",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    PendingAction.DELETE -> {
                                        Toast.makeText(
                                            this@EventDetailActivity,
                                            "Event deleted.",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                        finish()
                                    }
                                    null -> Unit
                                }
                                updateAdminActions()
                                eventViewModel.resetOperationState()
                            }
                            is EventOperationState.Error -> {
                                operationInProgress = false
                                pendingAction = null
                                Toast.makeText(
                                    this@EventDetailActivity,
                                    state.message,
                                    Toast.LENGTH_LONG
                                ).show()
                                updateAdminActions()
                                eventViewModel.resetOperationState()
                            }
                        }
                    }
                }
                launch {
                    registrationViewModel.activeRegistration.collect { registration ->
                        activeRegistration = registration
                        updateParticipantRegistration()
                    }
                }
                launch {
                    registrationViewModel.activeRegistrationCount.collect { count ->
                        activeRegistrationCount = count
                        renderRegistrationCount()
                        updateParticipantRegistration()
                    }
                }
                launch {
                    registrationViewModel.accessState.collect { state ->
                        when (state) {
                            is RegistrationAccessState.Idle,
                            is RegistrationAccessState.Loading -> participantRegistrationReady = false
                            is RegistrationAccessState.Ready -> participantRegistrationReady = true
                            is RegistrationAccessState.Error -> {
                                if (isParticipant) {
                                    Toast.makeText(
                                        this@EventDetailActivity,
                                        state.message,
                                        Toast.LENGTH_LONG
                                    ).show()
                                    finish()
                                }
                            }
                        }
                        updateParticipantRegistration()
                    }
                }
                launch {
                    registrationViewModel.operationState.collect { state ->
                        when (state) {
                            is RegistrationOperationState.Idle -> Unit
                            is RegistrationOperationState.InProgress -> {
                                registrationOperationInProgress = true
                                updateParticipantRegistration()
                            }
                            is RegistrationOperationState.Registered -> {
                                registrationOperationInProgress = false
                                Toast.makeText(
                                    this@EventDetailActivity,
                                    "Registration confirmed.",
                                    Toast.LENGTH_SHORT
                                ).show()
                                updateParticipantRegistration()
                                registrationViewModel.resetOperationState()
                            }
                            is RegistrationOperationState.Cancelled -> {
                                registrationOperationInProgress = false
                                Toast.makeText(
                                    this@EventDetailActivity,
                                    "Registration cancelled.",
                                    Toast.LENGTH_SHORT
                                ).show()
                                updateParticipantRegistration()
                                registrationViewModel.resetOperationState()
                            }
                            is RegistrationOperationState.Error -> {
                                registrationOperationInProgress = false
                                Toast.makeText(
                                    this@EventDetailActivity,
                                    state.message,
                                    Toast.LENGTH_LONG
                                ).show()
                                updateParticipantRegistration()
                                registrationViewModel.resetOperationState()
                            }
                        }
                    }
                }
            }
        }
    }

    private fun renderEvent(event: EventEntity) {
        currentEvent = event
        binding.tvEventTitle.text = event.title
        binding.tvEventCategory.text = event.category
        binding.tvEventStatus.text = event.status
        binding.tvEventDescription.text =
            event.description.ifBlank { "No description provided." }
        binding.tvEventDateTime.text =
            "Date and time: ${event.date}, ${event.startTime} - ${event.endTime}"
        binding.tvEventVenue.text = "Venue: ${event.venue}"
        binding.tvEventOrganizer.text = "Organizer: ${event.organizer}"
        binding.tvEventCapacity.text = "Capacity: ${event.capacity}"
        binding.tvEventDeadline.text = "Registration deadline: ${event.registrationDeadline}"
        renderRegistrationCount()
        updateAdminActions()
    }

    private fun renderRegistrationCount() {
        val event = currentEvent ?: return
        val remaining = (event.capacity - activeRegistrationCount).coerceAtLeast(0)
        binding.tvEventCapacity.text =
            "Capacity: ${event.capacity} | Registered: $activeRegistrationCount | Remaining: $remaining"
    }

    private fun updateAdminActions() {
        val event = currentEvent
        binding.btnEditEvent.visibility =
            if (isAdministrator) android.view.View.VISIBLE else android.view.View.GONE
        binding.btnCancelEvent.visibility =
            if (isAdministrator && event != null && event.status != EventStatus.CANCELLED) {
                android.view.View.VISIBLE
            } else {
                android.view.View.GONE
            }
        binding.btnDeleteEvent.visibility =
            if (isAdministrator) android.view.View.VISIBLE else android.view.View.GONE
        binding.btnViewRegistrations.visibility =
            if (isAdministrator && event != null) android.view.View.VISIBLE else android.view.View.GONE
        binding.btnEditEvent.isEnabled = isAdministrator && !operationInProgress
        binding.btnViewRegistrations.isEnabled = isAdministrator && !operationInProgress
        binding.btnCancelEvent.isEnabled =
            isAdministrator && !operationInProgress &&
                event != null && event.status != EventStatus.CANCELLED
        binding.btnDeleteEvent.isEnabled =
            isAdministrator && !operationInProgress && hasRegistrationHistory == false
        binding.tvDeleteBlocked.visibility =
            if (isAdministrator && hasRegistrationHistory == true) {
                android.view.View.VISIBLE
            } else {
                android.view.View.GONE
            }
        updateParticipantRegistration()
    }

    private fun updateParticipantRegistration() {
        val event = currentEvent
        binding.btnParticipantRegistration.visibility =
            if (isParticipant && event != null) android.view.View.VISIBLE else android.view.View.GONE
        binding.tvParticipantRegistrationState.visibility =
            if (isParticipant && event != null) android.view.View.VISIBLE else android.view.View.GONE
        val registration = activeRegistration
        binding.btnParticipantRegistration.text =
            if (registration == null) "Register for event" else "Cancel registration"
        binding.btnParticipantRegistration.isEnabled =
            isParticipant && participantRegistrationReady && !registrationOperationInProgress &&
                (registration != null || canRegisterFor(event))
        binding.tvParticipantRegistrationState.text = when {
            !participantRegistrationReady -> "Checking registration availability..."
            registration != null -> "You are registered for this event."
            event == null -> ""
            event.status != EventStatus.UPCOMING -> "This event is not open for registration."
            !registrationViewModel.isRegistrationDeadlineOpen(event.registrationDeadline) ->
                "The registration deadline has passed."
            activeRegistrationCount >= event.capacity -> "This event has reached capacity."
            else -> "Registration is open."
        }
    }

    private fun canRegisterFor(event: EventEntity?): Boolean =
        event != null &&
            event.status == EventStatus.UPCOMING &&
            registrationViewModel.isRegistrationDeadlineOpen(event.registrationDeadline) &&
            activeRegistrationCount < event.capacity

    private fun confirmParticipantRegistrationCancellation(registration: RegistrationEntity) {
        if (!isParticipant || registrationOperationInProgress) return
        MaterialAlertDialogBuilder(this)
            .setTitle("Cancel your registration?")
            .setMessage("Your registration will remain in the event history.")
            .setNegativeButton("Keep registration", null)
            .setPositiveButton("Cancel registration") { _, _ ->
                registrationViewModel.cancel(userId, registration.registrationId)
            }
            .show()
    }

    private fun confirmCancellation() {
        if (!isAdministrator || operationInProgress) return
        MaterialAlertDialogBuilder(this)
            .setTitle("Cancel this event?")
            .setMessage("The event and its registration history will be kept.")
            .setNegativeButton("Keep event", null)
            .setPositiveButton("Cancel event") { _, _ ->
                pendingAction = PendingAction.CANCEL
                eventViewModel.cancelEvent(userId, eventId)
            }
            .show()
    }

    private fun confirmPermanentDeletion() {
        if (!isAdministrator || operationInProgress) return
        if (hasRegistrationHistory != false) {
            Toast.makeText(
                this,
                "Only events without registration history can be deleted.",
                Toast.LENGTH_LONG
            ).show()
            return
        }
        MaterialAlertDialogBuilder(this)
            .setTitle("Delete this event permanently?")
            .setMessage("This action cannot be undone.")
            .setNegativeButton("Keep event", null)
            .setPositiveButton("Delete permanently") { _, _ ->
                pendingAction = PendingAction.DELETE
                eventViewModel.deleteEvent(userId, eventId)
            }
            .show()
    }

    private companion object {
        const val INVALID_ID = 0L
    }
}
