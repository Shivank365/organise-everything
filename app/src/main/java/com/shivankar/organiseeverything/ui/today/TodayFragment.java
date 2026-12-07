package com.shivankar.organiseeverything.ui.today;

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
import com.shivankar.organiseeverything.databinding.FragmentTodayBinding;

/**
 * Today's meetings, read straight from the calendar provider.
 *
 * <p>Three states: no permission, permission but nothing scheduled, and a list.
 * The permission is requested from this screen rather than at launch, so the
 * other two tabs work for someone who never grants it.
 */
public class TodayFragment extends Fragment {

    private static final String PERMISSION = Manifest.permission.READ_CALENDAR;

    private FragmentTodayBinding binding;
    private TodayViewModel viewModel;
    private MeetingAdapter adapter;

    /** True once the system dialog has been shown and answered at least once. */
    private boolean asked;

    private final ActivityResultLauncher<String> permissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                asked = true;
                if (granted) {
                    viewModel.refresh();
                }
                render();
            });

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentTodayBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        viewModel = new ViewModelProvider(this).get(TodayViewModel.class);

        adapter = new MeetingAdapter();
        binding.list.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.list.setAdapter(adapter);

        viewModel.getMeetings().observe(getViewLifecycleOwner(), meetings -> {
            adapter.submitList(meetings);
            render();
        });

        binding.grant.setOnClickListener(v -> requestAccess());
    }

    @Override
    public void onResume() {
        super.onResume();
        // Covers coming back from Settings, and a meeting added elsewhere
        // while this app sat in the background.
        if (hasPermission()) {
            viewModel.refresh();
        }
        render();
    }

    private boolean hasPermission() {
        return ContextCompat.checkSelfPermission(requireContext(), PERMISSION)
                == PackageManager.PERMISSION_GRANTED;
    }

    /**
     * Once the system stops showing the dialog, asking again does nothing and
     * looks like a broken button, so send the user to App info instead.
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
        boolean hasMeetings = adapter != null && adapter.getItemCount() > 0;

        binding.permissionPrompt.setVisibility(granted ? View.GONE : View.VISIBLE);
        binding.list.setVisibility(granted && hasMeetings ? View.VISIBLE : View.GONE);
        binding.empty.setVisibility(granted && !hasMeetings ? View.VISIBLE : View.GONE);

        binding.grant.setText(asked && !shouldShowRequestPermissionRationale(PERMISSION)
                ? R.string.today_open_settings
                : R.string.today_grant);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
