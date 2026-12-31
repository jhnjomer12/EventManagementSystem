package com.example.eventmanagementsystem.ui.registrations

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.eventmanagementsystem.data.local.entity.RegistrationStatus
import com.example.eventmanagementsystem.data.local.model.RegistrationHistoryItem
import com.example.eventmanagementsystem.databinding.ItemEventRegistrationBinding
import com.google.android.material.color.MaterialColors

class EventRegistrationAdapter :
    ListAdapter<RegistrationHistoryItem, EventRegistrationAdapter.RegistrationViewHolder>(
        RegistrationDiffCallback
    ) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RegistrationViewHolder {
        val binding = ItemEventRegistrationBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return RegistrationViewHolder(binding)
    }

    override fun onBindViewHolder(holder: RegistrationViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    class RegistrationViewHolder(
        private val binding: ItemEventRegistrationBinding
    ) : RecyclerView.ViewHolder(binding.root) {
        fun bind(item: RegistrationHistoryItem) {
            binding.tvAttendeeName.text = item.participantName
            binding.tvAttendeeEmail.text = item.participantEmail
            binding.tvAttendeeRegistrationDate.text =
                "Registered on ${item.registrationDate}"
            val isActive = item.status == RegistrationStatus.REGISTERED
            binding.tvAttendeeRegistrationStatus.text =
                if (isActive) "Registered" else "Cancelled"
            binding.tvAttendeeRegistrationStatus.setTextColor(
                MaterialColors.getColor(
                    binding.root,
                    if (isActive) {
                        com.google.android.material.R.attr.colorPrimary
                    } else {
                        com.google.android.material.R.attr.colorError
                    }
                )
            )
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
