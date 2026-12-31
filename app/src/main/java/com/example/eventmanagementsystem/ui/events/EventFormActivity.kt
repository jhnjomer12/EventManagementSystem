package com.example.eventmanagementsystem.ui.events

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.eventmanagementsystem.data.local.entity.EventEntity
import com.example.eventmanagementsystem.data.local.entity.UserRoles
import com.example.eventmanagementsystem.data.repository.EventStatus
import com.example.eventmanagementsystem.data.session.UserSessionStore
import com.example.eventmanagementsystem.databinding.ActivityEventFormBinding
import com.example.eventmanagementsystem.ui.auth.LoginActivity
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import javax.inject.Inject

@AndroidEntryPoint
class EventFormActivity : AppCompatActivity() {

    private lateinit var binding: ActivityEventFormBinding
    private val eventViewModel: EventViewModel by viewModels()
    @Inject
    lateinit var userSessionStore: UserSessionStore
    private var userId: Long = INVALID_ID
    private val eventId: Long by lazy {
        intent.getLongExtra(EXTRA_EVENT_ID, INVALID_ID)
    }
    private var existingEvent: EventEntity? = null
    private var formPopulated = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityEventFormBinding.inflate(layoutInflater)
        setContentView(binding.root)
        eventViewModel.resetOperationState()

        userId = userSessionStore.currentUserId() ?: INVALID_ID
        if (userId == INVALID_ID) {
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
            return
        }

        binding.tvFormTitle.text = if (isEditing) "Edit event" else "Create event"
        binding.btnSaveEvent.isEnabled = false
        setUpPickers()
        binding.btnSaveEvent.setOnClickListener { submitEvent() }
        observeViewModel()

        if (isEditing) {
            eventViewModel.observeEvent(userId, eventId)
        } else {
            setCreateDefaults()
            eventViewModel.verifyUser(userId)
        }
    }

    private val isEditing: Boolean
        get() = eventId != INVALID_ID

    private fun setUpPickers() {
        binding.etEventDate.setOnClickListener {
            showDatePicker(binding.etEventDate)
        }
        binding.etRegistrationDeadline.setOnClickListener {
            showDatePicker(binding.etRegistrationDeadline)
        }
        binding.etStartTime.setOnClickListener {
            showTimePicker(binding.etStartTime)
        }
        binding.etEndTime.setOnClickListener {
            showTimePicker(binding.etEndTime)
        }
    }

    private fun setCreateDefaults() {
        val today = formatDate(Calendar.getInstance())
        binding.etEventDate.setText(today)
        binding.etRegistrationDeadline.setText(today)
        binding.etStartTime.setText("09:00")
        binding.etEndTime.setText("10:00")
    }

    private fun showDatePicker(field: android.widget.TextView) {
        val initialDate = parseDate(field.text.toString()) ?: Calendar.getInstance()
        DatePickerDialog(
            this,
            { _, year, month, day ->
                val selected = Calendar.getInstance().apply {
                    set(year, month, day)
                }
                field.text = formatDate(selected)
            },
            initialDate.get(Calendar.YEAR),
            initialDate.get(Calendar.MONTH),
            initialDate.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    private fun showTimePicker(field: android.widget.TextView) {
        val parts = field.text.toString().split(":")
        val hour = parts.getOrNull(0)?.toIntOrNull() ?: 9
        val minute = parts.getOrNull(1)?.toIntOrNull() ?: 0
        TimePickerDialog(
            this,
            { _, selectedHour, selectedMinute ->
                field.text = String.format(
                    Locale.US,
                    "%02d:%02d",
                    selectedHour,
                    selectedMinute
                )
            },
            hour,
            minute,
            true
        ).show()
    }

    private fun observeViewModel() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    eventViewModel.accessState.collect { state ->
                        when (state) {
                            is EventAccessState.Idle,
                            is EventAccessState.Loading -> binding.btnSaveEvent.isEnabled = false
                            is EventAccessState.Ready -> {
                                if (state.role != UserRoles.ADMIN) {
                                    Toast.makeText(
                                        this@EventFormActivity,
                                        "Administrator access is required.",
                                        Toast.LENGTH_LONG
                                    ).show()
                                    finish()
                                } else {
                                    binding.btnSaveEvent.isEnabled = true
                                }
                            }
                            is EventAccessState.Error -> {
                                Toast.makeText(this@EventFormActivity, state.message, Toast.LENGTH_LONG).show()
                                finish()
                            }
                        }
                    }
                }
                launch {
                    eventViewModel.selectedEvent.collect { event ->
                        if (event != null && isEditing && !formPopulated) {
                            existingEvent = event
                            populateForm(event)
                            formPopulated = true
                        }
                    }
                }
                launch {
                    eventViewModel.operationState.collect { state ->
                        when (state) {
                            is EventOperationState.Idle -> Unit
                            is EventOperationState.InProgress -> binding.btnSaveEvent.isEnabled = false
                            is EventOperationState.Success -> {
                                Toast.makeText(
                                    this@EventFormActivity,
                                    if (isEditing) "Event updated." else "Event created.",
                                    Toast.LENGTH_SHORT
                                ).show()
                                finish()
                            }
                            is EventOperationState.Error -> {
                                binding.btnSaveEvent.isEnabled = true
                                Toast.makeText(this@EventFormActivity, state.message, Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                }
            }
        }
    }

    private fun populateForm(event: EventEntity) {
        binding.etTitle.setText(event.title)
        binding.etDescription.setText(event.description)
        binding.etCategory.setText(event.category)
        binding.etEventDate.setText(event.date)
        binding.etStartTime.setText(event.startTime)
        binding.etEndTime.setText(event.endTime)
        binding.etVenue.setText(event.venue)
        binding.etOrganizer.setText(event.organizer)
        binding.etCapacity.setText(event.capacity.toString())
        binding.etRegistrationDeadline.setText(event.registrationDeadline)
    }

    private fun submitEvent() {
        val title = binding.etTitle.text.toString().trim()
        val category = binding.etCategory.text.toString().trim()
        val eventDate = binding.etEventDate.text.toString()
        val startTime = binding.etStartTime.text.toString()
        val endTime = binding.etEndTime.text.toString()
        val venue = binding.etVenue.text.toString().trim()
        val organizer = binding.etOrganizer.text.toString().trim()
        val capacity = binding.etCapacity.text.toString().toIntOrNull()
        val deadline = binding.etRegistrationDeadline.text.toString()

        if (title.isEmpty()) return showFieldError(binding.etTitle, "Event title is required")
        if (category.isEmpty()) return showFieldError(binding.etCategory, "Category is required")
        if (parseDate(eventDate) == null) return showFieldError(binding.etEventDate, "Choose a valid event date")
        if (parseMinutes(startTime) == null) return showFieldError(binding.etStartTime, "Choose a valid start time")
        if (parseMinutes(endTime) == null) return showFieldError(binding.etEndTime, "Choose a valid end time")
        if (parseMinutes(endTime)!! <= parseMinutes(startTime)!!) {
            return showFieldError(binding.etEndTime, "End time must be after start time")
        }
        if (venue.isEmpty()) return showFieldError(binding.etVenue, "Venue is required")
        if (organizer.isEmpty()) return showFieldError(binding.etOrganizer, "Organizer is required")
        if (capacity == null || capacity <= 0) {
            return showFieldError(binding.etCapacity, "Capacity must be greater than zero")
        }
        val eventDateValue = parseDate(eventDate)!!
        val deadlineValue = parseDate(deadline)
            ?: return showFieldError(binding.etRegistrationDeadline, "Choose a valid registration deadline")
        if (deadlineValue.after(eventDateValue)) {
            return showFieldError(
                binding.etRegistrationDeadline,
                "Registration deadline cannot be after the event date"
            )
        }

        val event = EventEntity(
            eventId = existingEvent?.eventId ?: 0L,
            title = title,
            description = binding.etDescription.text.toString().trim(),
            category = category,
            date = eventDate,
            startTime = startTime,
            endTime = endTime,
            venue = venue,
            organizer = organizer,
            capacity = capacity,
            registrationDeadline = deadline,
            status = existingEvent?.status ?: EventStatus.UPCOMING,
            imageUrl = existingEvent?.imageUrl
        )
        if (isEditing) {
            eventViewModel.updateEvent(userId, event)
        } else {
            eventViewModel.createEvent(userId, event)
        }
    }

    private fun showFieldError(field: android.widget.TextView, message: String) {
        field.error = message
        field.requestFocus()
    }

    private fun parseDate(value: String): Calendar? {
        val formatter = SimpleDateFormat(DATE_PATTERN, Locale.US).apply {
            isLenient = false
        }
        return try {
            val parsed = formatter.parse(value) ?: return null
            if (formatter.format(parsed) != value) return null
            Calendar.getInstance().apply { time = parsed }
        } catch (_: ParseException) {
            null
        }
    }

    private fun parseMinutes(value: String): Int? {
        val parts = value.split(":")
        if (parts.size != 2) return null
        val hours = parts[0].toIntOrNull() ?: return null
        val minutes = parts[1].toIntOrNull() ?: return null
        if (hours !in 0..23 || minutes !in 0..59) return null
        return hours * MINUTES_PER_HOUR + minutes
    }

    private fun formatDate(calendar: Calendar): String =
        SimpleDateFormat(DATE_PATTERN, Locale.US).format(calendar.time)

    private companion object {
        const val INVALID_ID = 0L
        const val DATE_PATTERN = "yyyy-MM-dd"
        const val MINUTES_PER_HOUR = 60
    }
}
