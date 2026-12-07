package com.shivankar.organiseeverything.ui.todo;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.shivankar.organiseeverything.R;
import com.shivankar.organiseeverything.data.TodoItem;
import com.shivankar.organiseeverything.databinding.DialogTodoEditBinding;
import com.shivankar.organiseeverything.databinding.FragmentTodoBinding;

/**
 * The to-do list: add, check off, edit, delete. Every write goes through the
 * ViewModel to Room, so the list is whatever the database says after a restart.
 */
public class TodoFragment extends Fragment implements TodoAdapter.Listener {

    private FragmentTodoBinding binding;
    private TodoViewModel viewModel;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentTodoBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        viewModel = new ViewModelProvider(this).get(TodoViewModel.class);

        TodoAdapter adapter = new TodoAdapter(this);
        binding.list.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.list.setAdapter(adapter);

        viewModel.getItems().observe(getViewLifecycleOwner(), items -> {
            adapter.submitList(items);
            boolean empty = items == null || items.isEmpty();
            binding.empty.setVisibility(empty ? View.VISIBLE : View.GONE);
        });

        binding.add.setOnClickListener(v -> showEditor(null));
    }

    /** One dialog for both jobs: {@code null} means a new item. */
    private void showEditor(@Nullable TodoItem existing) {
        DialogTodoEditBinding dialogBinding =
                DialogTodoEditBinding.inflate(LayoutInflater.from(requireContext()));
        if (existing != null) {
            dialogBinding.input.setText(existing.title);
            dialogBinding.input.setSelection(existing.title.length());
        }

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(existing == null ? R.string.todo_add : R.string.todo_edit)
                .setView(dialogBinding.getRoot())
                .setPositiveButton(R.string.todo_save, (dialog, which) -> {
                    CharSequence typed = dialogBinding.input.getText();
                    String title = typed == null ? "" : typed.toString();
                    if (existing == null) {
                        viewModel.add(title);
                    } else {
                        viewModel.rename(existing.id, title);
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    @Override
    public void onToggle(@NonNull TodoItem item, boolean done) {
        viewModel.setDone(item.id, done);
    }

    @Override
    public void onEdit(@NonNull TodoItem item) {
        showEditor(item);
    }

    @Override
    public void onDelete(@NonNull TodoItem item) {
        viewModel.delete(item.id);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
