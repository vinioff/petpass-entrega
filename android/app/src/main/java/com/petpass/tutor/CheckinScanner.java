package com.petpass.tutor;

import android.Manifest;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;

import androidx.activity.ComponentActivity;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.StringRes;
import androidx.core.content.ContextCompat;

import com.google.zxing.client.android.Intents;
import com.journeyapps.barcodescanner.ScanContract;
import com.journeyapps.barcodescanner.ScanOptions;

import java.util.function.Consumer;
import java.util.function.IntConsumer;

public final class CheckinScanner {
    private final ComponentActivity activity;
    private final int prompt;
    private final boolean qrOnly;
    private final IntConsumer onMessage;
    private final ActivityResultLauncher<ScanOptions> scan;
    private final ActivityResultLauncher<String> permission;

    public CheckinScanner(ComponentActivity activity, @StringRes int prompt, boolean qrOnly,
            Consumer<String> onRead, IntConsumer onMessage) {
        this.activity = activity;
        this.prompt = prompt;
        this.qrOnly = qrOnly;
        this.onMessage = onMessage;
        scan = activity.registerForActivityResult(new ScanContract(), result -> {
            Intent intent = result.getOriginalIntent();
            if (result.getContents() != null) {
                onRead.accept(result.getContents());
            } else if (intent != null && intent.getBooleanExtra(Intents.Scan.MISSING_CAMERA_PERMISSION, false)) {
                onMessage.accept(R.string.checkin_camera_denied);
            } else {
                onMessage.accept(R.string.checkin_scan_cancelled);
            }
        });
        permission = activity.registerForActivityResult(new ActivityResultContracts.RequestPermission(),
                granted -> {
                    if (granted) launch();
                    else onMessage.accept(R.string.checkin_camera_denied);
                });
    }

    public void open() {
        if (!activity.getPackageManager().hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)) {
            onMessage.accept(R.string.checkin_camera_unavailable);
        } else if (ContextCompat.checkSelfPermission(activity, Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED) {
            launch();
        } else {
            permission.launch(Manifest.permission.CAMERA);
        }
    }

    private void launch() {
        ScanOptions options = new ScanOptions();
        options.setPrompt(activity.getString(prompt));
        options.setOrientationLocked(false);
        if (qrOnly) options.setDesiredBarcodeFormats(ScanOptions.QR_CODE);
        try {
            scan.launch(options);
        } catch (ActivityNotFoundException | SecurityException ignored) {
            onMessage.accept(R.string.checkin_camera_unavailable);
        }
    }
}
