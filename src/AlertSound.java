package com.justawesome360.comingsoon;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.database.Cursor;
import android.media.RingtoneManager;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.HashSet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

// The same selection is played once for a chime and looped for a ringing alert.
final class AlertSound {
    private static final ExecutorService NAMES = Executors.newSingleThreadExecutor();
    private static final String[] SOURCES = {"Notification sounds", "Alarm sounds", "Ringtones"};
    private static final int[] TYPES = {RingtoneManager.TYPE_NOTIFICATION,
        RingtoneManager.TYPE_ALARM, RingtoneManager.TYPE_RINGTONE};

    private final TextView name;
    private final Button reset;
    private final String defaultLabel;
    private final HashSet<String> picked = new HashSet<>();
    private String sound;

    AlertSound(Activity activity, LinearLayout form, Signal original, boolean alarm) {
        this(activity, form, original.sound, alarm ? "System alarm sound" : "Default chime or system alarm");
        if (!alarm) Ui.add(form, Ui.label(activity,
            "A chime plays the sound once. An alarm repeats it until you snooze or complete the reminder.",
            13, Ui.MUTED, false), 4);
    }

    AlertSound(Activity activity, LinearLayout form, String original, String label) {
        defaultLabel = label;
        name = Ui.label(activity, "", 15, Ui.MINT, true);
        name.setMaxLines(2);
        Ui.add(form, name, 8);
        Ui.add(form, Ui.button(activity, "Choose a phone sound", () -> {
            AlertDialog dialog = new AlertDialog.Builder(activity).setTitle("Phone sounds")
                .setItems(SOURCES, (d, index) ->
                    AlertSetupActivity.phoneSound(activity, TYPES[index], sound, this::pickedSound))
                .setNegativeButton("Cancel", null).show();
            Backdrop.style(dialog);
        }), 6);
        Ui.add(form, Ui.button(activity, "Choose an audio file",
            () -> AlertSetupActivity.launch(activity, false, this::pickedSound)), 0);
        reset = Ui.button(activity, "Use default sound", () -> select(""));
        Ui.add(form, reset, 0);
        select(original);
    }

    String value() { return sound; }

    private void pickedSound(String value) {
        picked.add(value);
        select(value);
    }

    void releaseUnused(Store store) {
        if (!picked.isEmpty()) Trash.releaseUnused(store, Trash.read(store), picked);
    }

    private void select(String value) {
        sound = value;
        reset.setEnabled(!value.isEmpty());
        if (value.isEmpty()) {
            name.setText(defaultLabel);
            return;
        }
        Uri uri = Uri.parse(value);
        int type = RingtoneManager.getDefaultType(uri);
        for (int i = 0; i < TYPES.length; i++) {
            if (type == TYPES[i]) {
                name.setText(new String[]{"Default notification sound", "Default alarm sound", "Default ringtone"}[i]);
                return;
            }
        }
        name.setText("Custom sound selected");
        Context context = name.getContext().getApplicationContext();
        // Cloud document providers can take time to return a display name.
        NAMES.execute(() -> {
            String[] columns = {OpenableColumns.DISPLAY_NAME};
            try (Cursor cursor = context.getContentResolver().query(uri, columns, null, null, null)) {
                if (cursor != null && cursor.moveToFirst()) {
                    String label = cursor.getString(0);
                    if (label != null && !label.isEmpty()) name.post(() -> {
                        if (sound.equals(value)) name.setText(label);
                    });
                }
            } catch (RuntimeException ignored) {
                // A tone may be playable by Android without exposing its file name.
            }
        });
    }

    void apply(Signal signal) {
        signal.sound = sound;
    }
}
