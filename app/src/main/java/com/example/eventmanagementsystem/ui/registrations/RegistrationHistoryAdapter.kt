package com.example.eventmanagementsystem.ui.registrations

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.eventmanagementsystem.data.local.entity.RegistrationStatus
import com.example.eventmanagementsystem.data.local.model.RegistrationHistoryItem
import com.example.eventmanagementsystem.databinding.ItemRegistrationBinding

class RegistrationHistoryAdapter(
    private val onCancel: (RegistrationHistoryItem) -> Unit
) : ListAdapter<RegistrationHistoryItem, RegistrationHistoryAdapter.RegistrationViewHolder>(
    RegistrationDiffCallback
) {
    private var cancellationEnabled = true

    fun setCancellationEnabled(enabled: Boolean) {
        cancellationEnabled = enabled
        notifyItemRangeChanged(0, itemCount)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RegistrationViewHolder {
        val binding = ItemRegistrationBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return RegistrationViewHolder(binding, onCancel)
    }

    override fun onBindViewHolder(holder: RegistrationViewHolder, position: Int) {
        holder.bind(getItem(position), cancellationEnabled)
    }

    class RegistrationViewHolder(
        private val binding: ItemRegistrationBinding,
        private val onCancel: (RegistrationHistoryItem) -> Unit
    ) : RecyclerView.ViewHolder(binding.root) {
        fun bind(item: RegistrationHistoryItem, cancellationEnabled: Boolean) {
            binding.tvRegistrationEventTitle.text = item.eventTitle ?: "Event unavailable"
            binding.tvRegistrationEventDetails.text = listOfNotNull(
                item.eventDate,
                item.eventStartTime,
                item.eventVenue
                ).joinToString(" | ").ifBlank { "Event details unavailable" }
            binding.tvRegistrationDate.text = "Registered on ${item.registrationDate}"
            binding.tvRegistrationStatus.text =
                if (item.status == RegistrationStatus.REGISTERED) "Registered" else "Cancelled"
            binding.btnCancelRegistration.visibility =
                if (item.status == RegistrationStatus.REGISTERED) {
                    android.view.View.VISIBLE
                } else {
                    android.view.View.GONE
                }
            binding.btnCancelRegistration.isEnabled = cancellationEnabled
            binding.btnCancelRegistration.setOnClickListener { onCancel(item) }
        }
    }

    private object RegistrationDiffCallback : DiffUtil.ItemCallback<RegistrationHistoryItem>() {
        override fun areItemsTheSame(
            oldItem: RegistrationHistoryItem,
            newItem: RegistrationHistoryItem
        ): Boolean = oldItem.registrationId == newItem.registrationId

        override fun areContentsTheSame(
            oldItem: RegistrationHistoryItem,
            newItem: RegistrationHistoryItem
        ): Boolean = oldItem == newItem
    }
}
