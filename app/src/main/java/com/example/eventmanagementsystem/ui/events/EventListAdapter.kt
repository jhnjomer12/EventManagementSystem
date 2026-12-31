package com.example.eventmanagementsystem.ui.events

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.eventmanagementsystem.data.local.entity.EventEntity
import com.example.eventmanagementsystem.databinding.ItemEventBinding

class EventListAdapter(
    private val onEventClick: (EventEntity) -> Unit
) : ListAdapter<EventEntity, EventListAdapter.EventViewHolder>(EventDiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): EventViewHolder {
        val binding = ItemEventBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return EventViewHolder(binding, onEventClick)
    }

    override fun onBindViewHolder(holder: EventViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    class EventViewHolder(
        private val binding: ItemEventBinding,
        private val onEventClick: (EventEntity) -> Unit
    ) : RecyclerView.ViewHolder(binding.root) {
        fun bind(event: EventEntity) {
            binding.tvEventTitle.text = event.title
            binding.tvEventCategory.text = event.category
            binding.tvEventSchedule.text = "${event.date}  |  ${event.startTime}"
            binding.tvEventVenue.text = event.venue
            binding.tvEventStatus.text = event.status
            binding.root.setOnClickListener { onEventClick(event) }
        }
    }

    private object EventDiffCallback : DiffUtil.ItemCallback<EventEntity>() {
        override fun areItemsTheSame(oldItem: EventEntity, newItem: EventEntity): Boolean =
            oldItem.eventId == newItem.eventId

        override fun areContentsTheSame(oldItem: EventEntity, newItem: EventEntity): Boolean =
            oldItem == newItem
    }
}
