package com.justawesome360.comingsoon;

import android.app.Activity;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.lang.ref.WeakReference;
import java.util.HashSet;
import java.util.Locale;

/** Pick a single document without requesting access to the entire media library. */
final class AlertMedia {
    private static final int PICK = 7231;
    private static WeakReference<Editor> target = new WeakReference<>(null);

    private AlertMedia() {}

    static boolean result(Activity activity, int request, int code, Intent data) {
        if (request != PICK) return false;
        Editor editor = target.get();
        cancelPicker(activity);
        if (editor != null && editor.activity == activity && code == Activity.RESULT_OK && data != null) {
            editor.select(data.getData());
        }
        return true;
    }

    static void cancelPicker(Activity activity) {
        Editor editor = target.get();
        if (editor != null && editor.activity == activity) target.clear();
    }

    static final class Editor {
        private final Activity activity;
        private final String initial;
        private final HashSet<String> grants = new HashSet<>();
        private final TextView name;
        private final Button choose;
        private final Button clear;
        private final CheckBox loop;
        private final CheckBox audio;
        private final TextView soundHint;
        private String media;
        private String type;
        private String selectedName;

        Editor(Activity activity, LinearLayout box, Signal signal) {
            this.activity = activity;
            initial = media = signal.media;
            type = signal.mediaType;
            name = Ui.label(activity, "", 15, Ui.MINT, true);
            Ui.add(box, name, 6);
            choose = Ui.button(activity, "", this::pick);
            Ui.add(box, choose, 4);
            clear = Ui.button(activity, "Remove attachment", () -> {
                media = type = "";
                selectedName = null;
                refresh();
            });
            Ui.add(box, clear, 0);
            loop = Forms.check(box, "", signal.mediaLoop);
            audio = Forms.check(box, "Include video audio", signal.videoAudio);
            soundHint = Ui.label(activity, "Video audio plays alongside the alarm or chime.", 13, Ui.MUTED, false);
            Ui.add(box, soundHint, 0);
            Ui.add(box, Ui.label(activity, "Shown on the alert and when you open its notification. " +
                "Lock-screen alerts can show this attachment while the phone is locked. " +
                "Keep the original file on this device.", 13, Ui.MUTED, false), 6);
            refresh();
        }

        private void pick() {
            Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("*/*").putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"image/*", "video/*"})
                .putExtra(Intent.EXTRA_LOCAL_ONLY, true)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
            target = new WeakReference<>(this);
            try {
                activity.startActivityForResult(picker, PICK);
            } catch (RuntimeException missing) {
                cancelPicker(activity);
                message("No file picker is available.");
            }
        }

        private void select(Uri uri) {
            try {
                if (uri == null || !"content".equals(uri.getScheme())) {
                    message("Choose a picture, GIF or video on this device.");
                    return;
                }
                String mime = activity.getContentResolver().getType(uri);
                if (mime == null || (!mime.startsWith("image/") && !mime.startsWith("video/"))) {
                    message("Choose a picture, GIF or video.");
                    return;
                }
                boolean changed = !uri.toString().equals(media);
                media = uri.toString();
                type = mime.toLowerCase(Locale.ROOT);
                selectedName = null;
                if (changed) {
                    audio.setChecked(false);
                    loop.setChecked(false);
                }
                refresh();
            } catch (RuntimeException unavailable) {
                message("Could not read that file. Try a different attachment.");
            }
        }

        private String displayName() {
            try (Cursor cursor = activity.getContentResolver().query(Uri.parse(media),
                    new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
                if (cursor != null && cursor.moveToFirst() && !cursor.isNull(0)) return cursor.getString(0);
            } catch (RuntimeException unavailable) {
                // A missing attachment should never prevent editing the alert.
            }
            return "Attachment";
        }

        private void refresh() {
            boolean selected = !media.isEmpty();
            boolean video = type.startsWith("video/");
            boolean motion = video || type.equals("image/gif");
            choose.setText(selected ? "Change attachment" : "Choose a picture, GIF or video");
            if (selected && selectedName == null) selectedName = displayName();
            name.setText(selected ? selectedName : "");
            name.setVisibility(selected ? View.VISIBLE : View.GONE);
            clear.setVisibility(selected ? View.VISIBLE : View.GONE);
            loop.setText((video ? "Loop video" : "Loop GIF") + " · leave off to play once");
            loop.setVisibility(motion ? View.VISIBLE : View.GONE);
            audio.setVisibility(video ? View.VISIBLE : View.GONE);
            soundHint.setVisibility(video ? View.VISIBLE : View.GONE);
        }

        boolean apply(Signal signal) {
            // Keep a grant only for the final selection, not every file browsed.
            if (!media.isEmpty() && !media.equals(initial)) {
                try {
                    activity.getContentResolver().takePersistableUriPermission(Uri.parse(media),
                        Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    grants.add(media);
                } catch (RuntimeException denied) {
                    message("Choose a local attachment with persistent read access.");
                    return false;
                }
            }
            signal.media = media;
            signal.mediaType = type;
            signal.mediaLoop = (type.startsWith("video/") || type.equals("image/gif")) && loop.isChecked();
            signal.videoAudio = type.startsWith("video/") && audio.isChecked();
            return true;
        }

        void releaseUnused(Store store) {
            if (!grants.isEmpty()) Trash.releaseUnused(store, Trash.read(store), grants);
        }

        private void message(String text) {
            Toast.makeText(activity, text, Toast.LENGTH_LONG).show();
        }
    }
}
