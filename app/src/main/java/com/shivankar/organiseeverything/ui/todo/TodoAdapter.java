package com.shivankar.organiseeverything.ui.todo;

import android.graphics.Paint;
import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.shivankar.organiseeverything.data.TodoItem;
import com.shivankar.organiseeverything.databinding.ItemTodoBinding;

/** Rows for the to-do list. Diffed, so a toggle animates instead of blinking. */
public class TodoAdapter extends ListAdapter<TodoItem, TodoAdapter.ItemHolder> {

    public interface Listener {
        void onToggle(@NonNull TodoItem item, boolean done);

        void onEdit(@NonNull TodoItem item);

        void onDelete(@NonNull TodoItem item);
    }

    private static final DiffUtil.ItemCallback<TodoItem> DIFF =
            new DiffUtil.ItemCallback<TodoItem>() {
                @Override
                public boolean areItemsTheSame(@NonNull TodoItem a, @NonNull TodoItem b) {
                    return a.id == b.id;
                }

                @Override
                public boolean areContentsTheSame(@NonNull TodoItem a, @NonNull TodoItem b) {
                    return a.sameContentAs(b);
                }
            };

    private final Listener listener;

    public TodoAdapter(@NonNull Listener listener) {
        super(DIFF);
        this.listener = listener;
    }

    @NonNull
    @Override
    public ItemHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new ItemHolder(ItemTodoBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull ItemHolder holder, int position) {
        holder.bind(getItem(position));
    }

    class ItemHolder extends RecyclerView.ViewHolder {

        private final ItemTodoBinding binding;

        ItemHolder(@NonNull ItemTodoBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(@NonNull TodoItem item) {
            binding.title.setText(item.title);
            binding.done.setChecked(item.done);

            int flags = binding.title.getPaintFlags();
            binding.title.setPaintFlags(item.done
                    ? flags | Paint.STRIKE_THRU_TEXT_FLAG
                    : flags & ~Paint.STRIKE_THRU_TEXT_FLAG);
            binding.title.setAlpha(item.done ? 0.5f : 1f);

            // Deliberately a click listener, not a checked-change listener:
            // setChecked() above would fire the latter on every recycle and
            // write phantom toggles back to the database.
            binding.done.setOnClickListener(v ->
                    listener.onToggle(item, binding.done.isChecked()));
            binding.getRoot().setOnClickListener(v -> listener.onEdit(item));
            binding.delete.setOnClickListener(v -> listener.onDelete(item));
        }
    }
}
