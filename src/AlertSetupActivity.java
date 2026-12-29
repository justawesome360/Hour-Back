package com.justawesome360.comingsoon;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.media.RingtoneManager;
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
        open(c, new Intent(c, AlertSetupActivity.class).putExtra("scan", scan), callback);
    }

    static void phoneSound(Context c, int type, String current, Result callback) {
        open(c, new Intent(c, AlertSetupActivity.class).putExtra("tone", type)
            .putExtra("current", current), callback);
    }

    private static void open(Context c, Intent intent, Result callback) {
        if (busy()) return;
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
        int type = getIntent().getIntExtra("tone", 0);
        Intent picker;
        if (scan) {
            picker = new Intent(SCAN).putExtra("SCAN_MODE", "QR_CODE_MODE");
        } else if (type != 0) {
            String current = getIntent().getStringExtra("current");
            Uri defaultSound = RingtoneManager.getDefaultUri(type);
            Uri existing = current != null && current.startsWith("content://media/")
                ? Uri.parse(current) : defaultSound;
            picker = new Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, type)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_DEFAULT_URI, defaultSound)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, existing);
        } else {
            picker = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("audio/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                    | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        }
        try {
            startActivityForResult(picker, 1);
        } catch (RuntimeException e) {
            Toast.makeText(this, scan ? "Install a ZXing-compatible QR scanner."
                : type != 0 ? "Phone sounds unavailable. Choose an audio file instead." : "No audio picker found.",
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
                soundResult(data, callback);
            }
        }
        finish();
    }

    @SuppressWarnings("deprecation")
    private void soundResult(Intent data, Result callback) {
        boolean phone = getIntent().getIntExtra("tone", 0) != 0;
        Object picked = phone ? data.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI) : null;
        Uri uri = picked instanceof Uri ? (Uri) picked : data.getData();
        if (uri == null || !"content".equals(uri.getScheme())) {
            Toast.makeText(this, "Choose another sound or an audio file.", Toast.LENGTH_LONG).show();
            return;
        }
        // System tones are normally readable without a document grant.
        // Files must still be readable after the phone restarts.
        if (!phone || (data.getFlags() & Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION) != 0) {
            try {
                getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (SecurityException | IllegalArgumentException denied) {
                if (!phone) {
                    Toast.makeText(this, "Choose a file with persistent read access.", Toast.LENGTH_LONG).show();
                    return;
                }
            }
        }
        callback.accept(uri.toString());
    }

    @Override protected void onDestroy() {
        if (isFinishing()) {
            result = null;
            AlertService.refreshIfRunning();
        }
        super.onDestroy();
    }
}
