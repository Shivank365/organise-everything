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

import com.shivankar.organiseeverything.R;
import com.shivankar.organiseeverything.databinding.FragmentExpensesBinding;

/**
 * The raw expense list, plus the scan trigger.
 *
 * <p>Scanning happens on resume rather than on a broadcast: the inbox is the
 * source of truth, so one code path covers a message that arrived a second ago
 * and one that arrived while Samsung had the app asleep for two days.
 */
public class ExpensesFragment extends Fragment {

    private static final String PERMISSION = Manifest.permission.READ_SMS;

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

        adapter = new ExpenseAdapter();
        binding.list.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.list.setAdapter(adapter);

        viewModel.getExpenses().observe(getViewLifecycleOwner(), expenses -> {
            expenseCount = expenses == null ? 0 : expenses.size();
            adapter.submitList(expenses);
            render();
        });

        viewModel.getLastScan().observe(getViewLifecycleOwner(), summary -> renderStatus());
        viewModel.getReviewCount().observe(getViewLifecycleOwner(), count -> renderStatus());

        binding.grant.setOnClickListener(v -> requestAccess());
        binding.scan.setOnClickListener(v -> viewModel.scan());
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

        binding.grant.setText(asked && !shouldShowRequestPermissionRationale(PERMISSION)
                ? R.string.expenses_open_settings
                : R.string.expenses_grant);

        renderStatus();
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
