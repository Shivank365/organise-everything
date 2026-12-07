package com.shivankar.organiseeverything.debug;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.Settings;
import android.provider.Telephony;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.shivankar.organiseeverything.databinding.ActivitySpikeBinding;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Phase 1 spike. Debug builds only; it ships in no release APK.
 *
 * <p>It establishes one fact: whether a sideloaded app that is not the default SMS
 * handler can obtain READ_SMS on a given device and read the inbox. A refusal has
 * two causes that look identical to a naive implementation, so this screen separates
 * them: the dialog appeared and was refused, or no dialog appeared at all because
 * Restricted Settings blocked it. The second returns almost instantly, which is how
 * it is detected here.
 *
 * <p>An adb install exempts the app from the hard restriction on SMS permissions, so
 * a pass over adb says nothing about a tap-to-install APK. Install the way you intend
 * to install before believing the result.
 *
 * <p>The probe never displays or logs a message body.
 */
public class SpikeActivity extends AppCompatActivity {

    /** Below this, in milliseconds, the system answered without ever drawing a dialog. */
    private static final long NO_DIALOG_THRESHOLD_MS = 250L;

    private final SimpleDateFormat timestampFormat =
            new SimpleDateFormat("dd-MM-yy HH:mm:ss", Locale.UK);

    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    private ActivitySpikeBinding binding;
    private long requestStartedAt;

    private final ActivityResultLauncher<String> permissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                long elapsed = SystemClock.elapsedRealtime() - requestStartedAt;
                boolean canShowRationale = ActivityCompat.shouldShowRequestPermissionRationale(
                        this, Manifest.permission.READ_SMS);

                if (granted) {
                    log("GRANTED after " + elapsed + " ms. The spike has passed on this device, "
                            + "for this install method.");
                } else if (elapsed < NO_DIALOG_THRESHOLD_MS && !canShowRationale) {
                    log("DENIED after " + elapsed + " ms, with no dialog shown.\n"
                            + "\n"
                            + "That is the signature of Restricted Settings blocking a sideloaded "
                            + "app, or of the permission having been denied permanently.\n"
                            + "\n"
                            + "Fix: tap Open App Info, then the three-dot menu in its top right, "
                            + "then 'Allow restricted settings'. Come back and request again.");
                } else {
                    log("DENIED after " + elapsed + " ms. The dialog appeared and was refused "
                            + "or dismissed, so the permission itself is not blocked.");
                }
                refreshStatus();
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivitySpikeBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        binding.requestButton.setOnClickListener(v -> requestPermission());
        binding.readButton.setOnClickListener(v -> probeInbox());
        binding.settingsButton.setOnClickListener(v -> openAppInfo());

        log("Phase 1 spike. Request the permission, then probe the inbox.");
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshStatus();
    }

    @Override
    protected void onDestroy() {
        executor.shutdownNow();
        super.onDestroy();
    }

    private boolean hasPermission() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.READ_SMS)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void refreshStatus() {
        binding.status.setText(hasPermission() ? "READ_SMS: granted" : "READ_SMS: not granted");
        binding.readButton.setEnabled(hasPermission());
    }

    private void requestPermission() {
        if (hasPermission()) {
            log("Already granted. Revoke it first if you want to see the dialog:\n"
                    + "adb shell pm revoke com.shivankar.organiseeverything "
                    + "android.permission.READ_SMS");
            return;
        }
        requestStartedAt = SystemClock.elapsedRealtime();
        permissionLauncher.launch(Manifest.permission.READ_SMS);
    }

    private void openAppInfo() {
        startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", getPackageName(), null)));
    }

    /**
     * Reads the single newest message in the inbox. A throwaway probe, not the scanner:
     * it is unscoped by date and counts the whole inbox, which SmsScanner will never do.
     */
    private void probeInbox() {
        if (!hasPermission()) {
            log("Cannot probe: permission not granted.");
            return;
        }
        log("Probing...");
        executor.execute(() -> {
            String outcome;
            try (Cursor cursor = getContentResolver().query(
                    Telephony.Sms.Inbox.CONTENT_URI,
                    new String[]{Telephony.Sms.ADDRESS, Telephony.Sms.DATE, Telephony.Sms.BODY},
                    null,
                    null,
                    Telephony.Sms.DATE + " DESC")) {

                if (cursor == null) {
                    outcome = "Query returned a null cursor. The read did not happen.";
                } else if (!cursor.moveToFirst()) {
                    outcome = "Query succeeded, but the inbox is empty. "
                            + "Access works; there is simply nothing to read.";
                } else {
                    String sender = cursor.getString(0);
                    long sentAt = cursor.getLong(1);
                    String body = cursor.getString(2);
                    outcome = "READ OK.\n"
                            + "Inbox holds " + cursor.getCount() + " messages.\n"
                            + "Newest sender: " + sender + "\n"
                            + "Newest timestamp: " + timestampFormat.format(new Date(sentAt)) + "\n"
                            + "Newest body length: " + (body == null ? 0 : body.length()) + " chars\n"
                            + "\n"
                            + "The body itself is deliberately neither displayed nor logged.";
                }
            } catch (SecurityException e) {
                outcome = "SecurityException despite a granted permission: " + e.getMessage();
            } catch (RuntimeException e) {
                outcome = "Query failed: " + e;
            }

            final String message = outcome;
            runOnUiThread(() -> log(message));
        });
    }

    private void log(String message) {
        binding.log.setText(message);
    }
}
