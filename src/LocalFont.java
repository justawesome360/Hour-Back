package com.justawesome360.comingsoon;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.io.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** User-selected fonts stay private and are never loaded from a backup archive. */
final class LocalFont {
    private static final int PICK = 8232;
    private static final String NAME = "custom-font";
    private static final ExecutorService WORK = Executors.newSingleThreadExecutor();
    private static Typeface cached;

    private LocalFont() {}

    static boolean available(Context c) {
        return c.getFileStreamPath(NAME).isFile();
    }

    static Typeface get(Context c) {
        if (cached == null && available(c)) {
            try {
                cached = Typeface.createFromFile(c.getFileStreamPath(NAME));
            } catch (RuntimeException unavailable) {
                c.deleteFile(NAME);
            }
        }
        return cached == null ? Typeface.DEFAULT : cached;
    }

    static void choose(MainActivity a) {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
        try {
            a.startActivityForResult(intent, PICK);
        } catch (ActivityNotFoundException | SecurityException unavailable) {
            Toast.makeText(a, "Install a file picker to choose a font.", Toast.LENGTH_LONG).show();
        }
    }

    static boolean result(MainActivity a, int request, int result, Intent data) {
        if (request != PICK) return false;
        Uri uri = data == null ? null : data.getData();
        if (result != Activity.RESULT_OK || uri == null || !"content".equals(uri.getScheme())) return true;
        WORK.execute(() -> {
            try {
                File temp = File.createTempFile("font-", ".tmp", a.getCacheDir());
                try {
                    byte[] buffer = new byte[16384];
                    try (InputStream input = a.getContentResolver().openInputStream(uri);
                        FileOutputStream output = new FileOutputStream(temp)) {
                        if (input == null) throw new IOException();
                        int count, bytes = 0;
                        while ((count = input.read(buffer)) != -1) {
                            bytes += count;
                            if (bytes > 16 * 1024 * 1024) throw new IOException();
                            output.write(buffer, 0, count);
                        }
                    }
                    try (DataInputStream header = new DataInputStream(new FileInputStream(temp))) {
                        int magic = header.readInt();
                        if (magic != 0x00010000 && magic != 0x4f54544f) throw new IOException();
                    }
                    Typeface font = Typeface.createFromFile(temp);
                    a.runOnUiThread(() -> preview(a, temp, font));
                } catch (IOException | RuntimeException invalid) {
                    temp.delete();
                    throw invalid;
                }
            } catch (IOException | RuntimeException invalid) {
                a.runOnUiThread(() -> Toast.makeText(a.getApplicationContext(),
                    "Choose a readable TTF or OTF font up to 16 MB.", Toast.LENGTH_LONG).show());
            }
        });
        return true;
    }

    private static void preview(MainActivity a, File temp, Typeface font) {
        if (a.isFinishing() || a.isDestroyed() || Store.get(a).allLocked()) {
            temp.delete();
            return;
        }
        LinearLayout box = Ui.column(a);
        int gap = Ui.dp(a, 22);
        box.setPadding(gap, gap, gap, gap);
        TextView sample = Ui.label(a, "Time limit active\n12 min left · 09:30\nAa Bb Cc 123", 19, Ui.TEXT, false);
        sample.setTypeface(font);
        Ui.add(box, sample, 0);
        Ui.add(box, Ui.label(a, "This font stays on this device. You can switch back in Appearance.", 14, Ui.MUTED, false), 14);
        AlertDialog dialog = new AlertDialog.Builder(a).setTitle("Use this font?").setView(box)
            .setNegativeButton("Cancel", null).setPositiveButton("Use font", (d, which) -> {
                if (Store.get(a).allLocked()) return;
                if (!temp.renameTo(a.getFileStreamPath(NAME))) {
                    Toast.makeText(a, "Could not save this font.", Toast.LENGTH_LONG).show();
                    return;
                }
                cached = font;
                Ui.preferences(a).edit().putInt("font", Ui.FONT_NAMES.length - 1).apply();
                a.recreate();
            }).show();
        dialog.setOnDismissListener(ignored -> temp.delete());
        Backdrop.style(dialog);
    }
}
