package com.justawesome360.comingsoon;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.util.Base64;
import android.widget.Toast;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/** Delegates QR scans and audio selection to installed apps. No camera or library access. */
public final class AlertSetupActivity extends Activity {
    interface Result { void accept(String value); }
    private static Result result;
    private static final String SCAN = "com.google.zxing.client.android.SCAN";

    static boolean busy() { return result != null; }

    static boolean scannerAvailable(Context c) {
        return new Intent(SCAN).resolveActivity(c.getPackageManager()) != null;
    }

    static void launch(Context c, boolean scan, Result callback) {
        if (busy()) return;
        Intent intent = new Intent(c, AlertSetupActivity.class).putExtra("scan", scan);
        if (!(c instanceof Activity)) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        result = callback;
        try {
            c.startActivity(intent);
        } catch (RuntimeException e) {
            result = null;
            Toast.makeText(c, "Open Hour Back and try again.", Toast.LENGTH_SHORT).show();
        }
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        SettingsExtras.init(this);
        if (result == null) {
            finish();
            return;
        }
        if (state != null) return;
        AlertService.refreshIfRunning();
        boolean scan = getIntent().getBooleanExtra("scan", false);
        Intent picker = scan ? new Intent(SCAN).putExtra("SCAN_MODE", "QR_CODE_MODE")
            : new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("audio/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                    | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try {
            startActivityForResult(picker, 1);
        } catch (RuntimeException e) {
            Toast.makeText(this, scan ? "Install a ZXing-compatible QR scanner." : "No audio picker found.",
                Toast.LENGTH_LONG).show();
            finish();
        }
    }

    // Match scans locally without backing up the scanned text itself.
    private static String digest(String value) {
        try {
            return Base64.encodeToString(MessageDigest.getInstance("SHA-256")
                .digest(value.getBytes(StandardCharsets.UTF_8)), Base64.NO_WRAP);
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    @Override protected void onActivityResult(int request, int code, Intent data) {
        super.onActivityResult(request, code, data);
        Result callback = result;
        result = null;
        if (code == RESULT_OK && data != null && callback != null) {
            if (getIntent().getBooleanExtra("scan", false)) {
                String value = data.getStringExtra("SCAN_RESULT");
                if (value != null && !value.isEmpty()) callback.accept(digest(value));
            } else {
                Uri uri = data.getData();
                if (uri != null && "content".equals(uri.getScheme())) {
                    try {
                        getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        callback.accept(uri.toString());
                    } catch (SecurityException denied) {
                        Toast.makeText(this, "Choose a file with persistent read access.", Toast.LENGTH_LONG).show();
                    }
                }
            }
        }
        finish();
    }

    @Override protected void onDestroy() {
        if (isFinishing()) {
            result = null;
            AlertService.refreshIfRunning();
        }
        super.onDestroy();
    }
}
