package com.shivankar.organiseeverything.ui.expenses;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.google.android.material.chip.Chip;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.shivankar.organiseeverything.R;
import com.shivankar.organiseeverything.data.CategoryTotal;
import com.shivankar.organiseeverything.data.Expense;
import com.shivankar.organiseeverything.data.MonthlySummary;
import com.shivankar.organiseeverything.data.parse.MoneyParser;
import com.shivankar.organiseeverything.databinding.DialogCategoryBinding;
import com.shivankar.organiseeverything.databinding.FragmentExpensesBinding;
import com.shivankar.organiseeverything.databinding.ItemCategoryBinding;

import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * One month of expenses, its total, and the scan trigger.
 *
 * <p>Scanning happens on resume rather than on a broadcast: the inbox is the
 * source of truth, so one code path covers a message that arrived a second ago
 * and one that arrived while Samsung had the app asleep for two days.
 */
public class ExpensesFragment extends Fragment {

    private static final String PERMISSION = Manifest.permission.READ_SMS;

    private static final DateTimeFormatter MONTH_LABEL =
            DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault());

    private FragmentExpensesBinding binding;
    private ExpensesViewModel viewModel;
    private ExpenseAdapter adapter;

    /** True once the system dialog has been shown and answered at least once. */
    private boolean asked;

    /**
     * Taken from the LiveData, not from the adapter. ListAdapter diffs on a
     * background thread, so getItemCount() still reads zero in the observer
     * that just submitted a non-empty list over an empty one — which left the
     * empty state showing while rows sat in the database.
     */
    private int expenseCount;

    /**
     * Kept from an observer, not read from the LiveData on demand.
     *
     * <p>A Room query does not run until something is observing it, so
     * {@code getCategories().getValue()} inside the dialog was always null and
     * the chips never appeared. Same root cause as the review count in phase
     * seven: a LiveData nobody observes holds nothing.
     */
    @NonNull
    private List<String> usedCategories = Collections.emptyList();

    private final ActivityResultLauncher<String> permissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                asked = true;
                if (granted) {
                    viewModel.scan();
                }
                render();
            });

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentExpensesBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        viewModel = new ViewModelProvider(this).get(ExpensesViewModel.class);

        adapter = new ExpenseAdapter(this::editCategory);
        binding.list.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.list.setAdapter(adapter);

        viewModel.getExpenses().observe(getViewLifecycleOwner(), expenses -> {
            expenseCount = expenses == null ? 0 : expenses.size();
            adapter.submitList(expenses);
            render();
        });

        viewModel.getSummary().observe(getViewLifecycleOwner(), this::renderSummary);
        viewModel.getCategories().observe(getViewLifecycleOwner(), categories ->
                usedCategories = categories == null ? Collections.emptyList() : categories);
        viewModel.getLastScan().observe(getViewLifecycleOwner(), summary -> renderStatus());
        viewModel.getReviewCount().observe(getViewLifecycleOwner(), count -> renderStatus());

        binding.grant.setOnClickListener(v -> requestAccess());
        binding.scan.setOnClickListener(v -> viewModel.scan());
        binding.previousMonth.setOnClickListener(v -> viewModel.showPreviousMonth());
        binding.nextMonth.setOnClickListener(v -> viewModel.showNextMonth());
    }

    @Override
    public void onResume() {
        super.onResume();
        if (hasPermission()) {
            viewModel.scan();
        }
        render();
    }

    private boolean hasPermission() {
        return ContextCompat.checkSelfPermission(requireContext(), PERMISSION)
                == PackageManager.PERMISSION_GRANTED;
    }

    /**
     * Once the system stops showing the dialog, asking again does nothing and
     * looks like a broken button, so send the user to App info instead. On
     * Samsung this is also where Restricted Settings has to be cleared.
     */
    private void requestAccess() {
        if (asked && !shouldShowRequestPermissionRationale(PERMISSION)) {
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", requireContext().getPackageName(), null)));
            return;
        }
        permissionLauncher.launch(PERMISSION);
    }

    private void render() {
        if (binding == null) {
            return;
        }
        boolean granted = hasPermission();
        boolean hasExpenses = expenseCount > 0;

        binding.permissionPrompt.setVisibility(granted ? View.GONE : View.VISIBLE);
        binding.list.setVisibility(granted && hasExpenses ? View.VISIBLE : View.GONE);
        binding.empty.setVisibility(granted && !hasExpenses ? View.VISIBLE : View.GONE);
        binding.scan.setVisibility(granted ? View.VISIBLE : View.GONE);
        binding.summary.setVisibility(granted ? View.VISIBLE : View.GONE);

        // An empty month is not an empty app: say which month is empty, or
        // browsing back through quiet months looks like the data has gone.
        MonthlySummary summary = viewModel.getSummary().getValue();
        binding.empty.setText(summary == null
                ? getString(R.string.expenses_empty)
                : getString(R.string.expenses_month_empty,
                        MONTH_LABEL.format(summary.range.month)));

        binding.grant.setText(asked && !shouldShowRequestPermissionRationale(PERMISSION)
                ? R.string.expenses_open_settings
                : R.string.expenses_grant);

        renderStatus();
    }

    private void renderSummary(@Nullable MonthlySummary summary) {
        if (binding == null || summary == null) {
            return;
        }

        binding.monthLabel.setText(MONTH_LABEL.format(summary.range.month));
        binding.nextMonth.setEnabled(viewModel.canShowNextMonth());

        binding.spent.setText(getString(R.string.summary_spent,
                MoneyParser.format(summary.spentPaise)));

        boolean received = summary.receivedPaise > 0;
        binding.received.setText(received
                ? getString(R.string.summary_received, MoneyParser.format(summary.receivedPaise))
                : "");
        binding.received.setVisibility(received ? View.VISIBLE : View.GONE);

        // What was left out is shown, not hidden. A total that quietly ignores
        // money cannot be told apart from a total that is simply wrong.
        boolean anyExcluded = summary.excludedCount > 0;
        binding.excluded.setText(anyExcluded
                ? getString(R.string.summary_excluded, summary.excludedCount,
                        MoneyParser.format(summary.excludedPaise))
                : "");
        binding.excluded.setVisibility(anyExcluded ? View.VISIBLE : View.GONE);

        renderCategories(summary.categories);
        render();
    }

    private void renderCategories(@NonNull List<CategoryTotal> categories) {
        binding.categories.removeAllViews();
        for (CategoryTotal category : categories) {
            ItemCategoryBinding row = ItemCategoryBinding.inflate(
                    getLayoutInflater(), binding.categories, false);
            row.name.setText(category.isUncategorised()
                    ? getString(R.string.summary_uncategorised)
                    : category.category);
            row.name.setAlpha(category.isUncategorised() ? 0.6f : 1f);
            row.total.setText(MoneyParser.format(category.totalPaise));
            binding.categories.addView(row.getRoot());
        }
        binding.categories.setVisibility(categories.isEmpty() ? View.GONE : View.VISIBLE);
    }

    /**
     * Free text, with what has already been used offered as chips. Typing is
     * the interface; the chips only save the typing, which is why a category
     * the user invents needs no setting-up step first.
     */
    private void editCategory(@NonNull Expense expense) {
        DialogCategoryBinding dialog = DialogCategoryBinding.inflate(getLayoutInflater());
        dialog.input.setText(expense.category == null ? "" : expense.category);
        dialog.input.setSelection(dialog.input.getText().length());

        dialog.existingLabel.setVisibility(usedCategories.isEmpty() ? View.GONE : View.VISIBLE);
        for (String category : usedCategories) {
            Chip chip = new Chip(requireContext());
            chip.setText(category);
            chip.setOnClickListener(v -> {
                dialog.input.setText(category);
                dialog.input.setSelection(category.length());
            });
            dialog.existing.addView(chip);
        }

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.category_title)
                .setView(dialog.getRoot())
                .setPositiveButton(R.string.category_save, (d, which) ->
                        viewModel.setCategory(expense.id, dialog.input.getText().toString()))
                .setNeutralButton(R.string.category_clear, (d, which) ->
                        viewModel.setCategory(expense.id, null))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    /**
     * One line of truth about the last scan. Phase 7 has no review screen yet,
     * so the count is surfaced here instead of being silently accumulated.
     */
    private void renderStatus() {
        if (binding == null) {
            return;
        }
        if (!hasPermission()) {
            binding.status.setVisibility(View.GONE);
            return;
        }

        StringBuilder line = new StringBuilder();
        String summary = viewModel.getLastScan().getValue();
        if (summary != null) {
            line.append(summary);
        }

        Integer review = viewModel.getReviewCount().getValue();
        if (review != null && review > 0) {
            if (line.length() > 0) {
                line.append(" · ");
            }
            line.append(getString(R.string.expenses_review_count, review));
        }

        binding.status.setText(line);
        binding.status.setVisibility(line.length() == 0 ? View.GONE : View.VISIBLE);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
