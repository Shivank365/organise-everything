package com.shivankar.organiseeverything.ui.today;

import android.content.Context;
import android.text.format.DateFormat;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.shivankar.organiseeverything.R;
import com.shivankar.organiseeverything.data.calendar.Meeting;
import com.shivankar.organiseeverything.databinding.ItemMeetingBinding;

import java.util.Date;
import java.util.Objects;

public class MeetingAdapter extends ListAdapter<Meeting, MeetingAdapter.MeetingHolder> {

    private static final DiffUtil.ItemCallback<Meeting> DIFF =
            new DiffUtil.ItemCallback<Meeting>() {
                @Override
                public boolean areItemsTheSame(@NonNull Meeting a, @NonNull Meeting b) {
                    // A recurring event shares one id across occurrences, so the
                    // start time is part of the identity.
                    return a.eventId == b.eventId && a.beginMillis == b.beginMillis;
                }

                @Override
                public boolean areContentsTheSame(@NonNull Meeting a, @NonNull Meeting b) {
                    return a.endMillis == b.endMillis
                            && Objects.equals(a.title, b.title)
                            && Objects.equals(a.location, b.location)
                            && Objects.equals(a.calendarName, b.calendarName);
                }
            };

    public MeetingAdapter() {
        super(DIFF);
    }

    @NonNull
    @Override
    public MeetingHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new MeetingHolder(ItemMeetingBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull MeetingHolder holder, int position) {
        holder.bind(getItem(position));
    }

    static class MeetingHolder extends RecyclerView.ViewHolder {

        private final ItemMeetingBinding binding;

        MeetingHolder(@NonNull ItemMeetingBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(@NonNull Meeting meeting) {
            Context context = binding.getRoot().getContext();
            // Honours the phone's 12/24-hour setting rather than hard-coding one.
            java.text.DateFormat clock = DateFormat.getTimeFormat(context);

            binding.start.setText(clock.format(new Date(meeting.beginMillis)));
            binding.end.setText(clock.format(new Date(meeting.endMillis)));

            binding.title.setText(meeting.title != null
                    ? meeting.title
                    : context.getString(R.string.today_untitled));

            if (meeting.location != null) {
                binding.location.setText(meeting.location);
                binding.location.setVisibility(View.VISIBLE);
            } else {
                binding.location.setVisibility(View.GONE);
            }
        }
    }
}
