package com.nutomic.syncthingandroid.activities;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.google.zxing.ResultPoint;
import com.journeyapps.barcodescanner.BarcodeCallback;
import com.journeyapps.barcodescanner.BarcodeResult;
import com.journeyapps.barcodescanner.DecoratedBarcodeView;
import com.nutomic.syncthingandroid.R;
import com.nutomic.syncthingandroid.permissions.PermissionPrompt;

import java.util.List;

public class QRScannerActivity extends ThemedAppCompatActivity implements BarcodeCallback {

    static final String QR_RESULT_ARG = "QR_CODE";
    static Intent intent(Context context) {
        return new Intent(context, QRScannerActivity.class);
    }

    private final int RC_HANDLE_CAMERA_PERM = 888;

    private DecoratedBarcodeView barcodeView;
    private TextView cancleButton;
    /** A permission dialog or Android's prompt is open; every way out finishes, grants or clears it. */
    private boolean mPrompting = false;
    /** Android's prompt is open. Unlike a dialog it stays open when the phone turns. */
    private boolean mCameraRequested = false;
    private static final String STATE_CAMERA_REQUESTED = "camera_requested";

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.fragment_qr_scanner);

        this.barcodeView = findViewById(R.id.bar_code_scanner_view);

        findViewById(R.id.cancel_button).setOnClickListener(view -> {
            pauseScanner();
            finish();
        });

        if (savedInstanceState != null) {
            mCameraRequested = savedInstanceState.getBoolean(STATE_CAMERA_REQUESTED);
            mPrompting = mCameraRequested;
        }

        // onResume, which always follows, checks the permission; asking here too asked twice.
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBoolean(STATE_CAMERA_REQUESTED, mCameraRequested);
    }

    @Override
    public void onResume() {
        checkPermissionAndStartScanner();
        super.onResume();
    }

    @Override
    public void onStop() {
        pauseScanner();
        super.onStop();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        if (requestCode == RC_HANDLE_CAMERA_PERM) {
            mCameraRequested = false;
            if (grantResults.length == 0) {
                // The prompt was interrupted, which is no refusal: the next onResume asks again.
                mPrompting = false;
            } else if (grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                mPrompting = false;
                startScanner();
            } else if (PermissionPrompt.blockedAfterDenial(this, Manifest.permission.CAMERA)) {
                // Android will not prompt again: offer the app's settings (SPEC:ui-design:R44).
                PermissionPrompt.blockedDialog(this, PermissionPrompt.Use.CAMERA_QR, this::finish);
            } else {
                finish();
            }
        }
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
    }

    @Override
    public void barcodeResult(BarcodeResult result) {
        String code = result.getText();
        Intent intent = new Intent();
        intent.putExtra(QR_RESULT_ARG, code);
        setResult(Activity.RESULT_OK, intent);
        finish();
    }

    @Override
    public void possibleResultPoints(List<ResultPoint> resultPoints) {
        // Unused
    }

    private void checkPermissionAndStartScanner() {
        PermissionPrompt.Step step = PermissionPrompt.step(this, Manifest.permission.CAMERA);
        if (step == PermissionPrompt.Step.GO) {
            startScanner();
            return;
        }
        // Resuming after Android's prompt or a dialog must not ask a second time.
        if (mPrompting) {
            return;
        }
        mPrompting = true;
        if (step == PermissionPrompt.Step.EXPLAIN) {
            // Denied once: say why before asking again (SPEC:ui-design:R44).
            PermissionPrompt.explain(this, PermissionPrompt.Use.CAMERA_QR,
                    this::requestCamera, this::finish);
        } else {
            requestCamera();
        }
    }

    private void requestCamera() {
        mCameraRequested = true;
        ActivityCompat.requestPermissions(this,
                new String[]{Manifest.permission.CAMERA}, RC_HANDLE_CAMERA_PERM);
    }

    private void startScanner() {
        this.barcodeView.resume();
        this.barcodeView.decodeSingle(this);
    }

    private void pauseScanner() {
        this.barcodeView.pause();
    }
}
