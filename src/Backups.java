package com.justawesome360.comingsoon;

import android.app.Activity;
import android.app.AlarmManager;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.widget.Toast;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.text.DateFormat;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

final class Backups {
    private static final int EXPORT = 8230, IMPORT = 8231;
    private static final ExecutorService WORK = Executors.newSingleThreadExecutor();
    private static final int MB = 1024 * 1024;
    private static final String MANIFEST = "settings.json";

    private Backups() {}

    static void choose(MainActivity activity, boolean export) {
        Intent intent = new Intent(export ? Intent.ACTION_CREATE_DOCUMENT : Intent.ACTION_OPEN_DOCUMENT)
            .setType("application/zip").addCategory(Intent.CATEGORY_OPENABLE);
        if (export) intent.putExtra(Intent.EXTRA_TITLE, "Hour-Back-settings.zip");
        try {
            activity.startActivityForResult(intent, export ? EXPORT : IMPORT);
        } catch (ActivityNotFoundException | SecurityException unavailable) {
            toast(activity, "Install a document picker to access your files.");
        }
    }

    static boolean result(MainActivity activity, int request, int result, Intent data) {
        if (request != EXPORT && request != IMPORT) return false;
        Uri uri = data == null ? null : data.getData();
        if (result != Activity.RESULT_OK || uri == null || !"content".equals(uri.getScheme())) return true;
        if (request == IMPORT) {
            read(activity, uri, null);
        } else {
            WORK.execute(() -> {
                try (OutputStream out = activity.getContentResolver().openOutputStream(uri, "wt")) {
                    if (out == null) throw new IOException();
                    save(activity, snapshot(activity), out);
                    toast(activity, "Settings exported.");
                } catch (IOException | JSONException | RuntimeException error) {
                    toast(activity, "Export failed. Check storage space and the selected folder.");
                }
            });
        }
        return true;
    }

    private static void toast(Activity activity, String message) {
        activity.runOnUiThread(() -> Toast.makeText(activity.getApplicationContext(), message, Toast.LENGTH_LONG).show());
    }

    private static BackupData snapshot(Context c) throws JSONException {
        return new BackupData(new JSONObject(Panel.prefs(c).getAll()), new JSONObject(Ui.preferences(c).getAll()), false);
    }

    private static File[] local(Context context) {
        File[] files = context.getNoBackupFilesDir().listFiles((dir, name) -> name.matches("settings-[0-9]+[.]zip"));
        if (files == null) return new File[0];
        Arrays.sort(files, Collections.reverseOrder());
        return files;
    }

    static void list(MainActivity activity) {
        File[] files = local(activity);
        if (files.length == 0) {
            toast(activity, "No backups yet. Leave Hour Back once with automatic backups on.");
            return;
        }
        DateFormat format = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.MEDIUM);
        String[] labels = new String[files.length];
        for (int i = 0; i < labels.length; i++) labels[i] = format.format(new Date(files[i].lastModified()));
        AlertDialog dialog = new AlertDialog.Builder(activity).setTitle("Restore a local backup")
            .setItems(labels, (d, which) -> read(activity, null, files[which]))
            .setNegativeButton("Cancel", null).show();
        Backdrop.style(dialog);
    }

    static void automatic(Context context) {
        WORK.execute(() -> {
            File temp = null;
            try {
                BackupData data = snapshot(context);
                File[] files = local(context);
                if (files.length > 0) {
                    try (InputStream stream = new FileInputStream(files[0]);
                         ZipInputStream zip = new ZipInputStream(stream)) {
                        if (manifest(zip).equals(data.json())) return;
                    } catch (IOException unavailable) {
                        // Replace a damaged snapshot with the current configuration.
                    }
                }
                File dir = context.getNoBackupFilesDir();
                temp = File.createTempFile("settings-", ".tmp", dir);
                try (FileOutputStream out = new FileOutputStream(temp)) {
                    save(context, data, out);
                }
                File next = new File(dir, "settings-" + System.currentTimeMillis() + ".zip");
                if (!temp.renameTo(next)) throw new IOException();
                for (int i = 2; i < files.length; i++) files[i].delete();
            } catch (IOException | JSONException | RuntimeException error) {
                android.util.Log.w("HourBack", "Could not save local backup", error);
            } finally {
                if (temp != null) temp.delete();
            }
        });
    }

    private static int copy(InputStream in, OutputStream out, int max) throws IOException {
        byte[] buffer = new byte[32768];
        int count, total = 0;
        while ((count = in.read(buffer)) != -1) {
            total += count;
            if (total > max) throw new IOException("Backup too large");
            out.write(buffer, 0, count);
        }
        return total;
    }

    private static void save(Context c, BackupData data, OutputStream out) throws IOException, JSONException {
        try (ZipOutputStream zip = new ZipOutputStream(new BufferedOutputStream(out))) {
            byte[] json = data.json().getBytes(StandardCharsets.UTF_8);
            if (json.length > 2 * MB) throw new IOException();
            zip.putNextEntry(new ZipEntry(MANIFEST));
            zip.write(json);
            zip.closeEntry();
            int budget = 128 * MB;
            zip.setLevel(0);  // JPEG data is already compressed.
            for (String name : data.photos) {
                try (FileInputStream photo = c.openFileInput(name)) {
                    zip.putNextEntry(new ZipEntry(name));
                    budget -= copy(photo, zip, Math.min(5 * MB, budget));
                    zip.closeEntry();
                }
            }
        }
    }

    private static String manifest(ZipInputStream zip) throws IOException {
        ZipEntry entry = zip.getNextEntry();
        if (entry == null || !MANIFEST.equals(entry.getName())) throw new IOException();
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        copy(zip, buffer, 2 * MB);
        return buffer.toString("UTF-8");
    }

    private static void read(MainActivity a, Uri uri, File local) {
        WORK.execute(() -> {
            Import staged = new Import();
            try (InputStream raw = local != null ? new FileInputStream(local) : a.getContentResolver().openInputStream(uri);
                 ZipInputStream zip = new ZipInputStream(new BufferedInputStream(raw))) {
                JSONObject root = new JSONObject(manifest(zip));
                if (root.getInt("hour_back_backup") != 1) throw new JSONException("Unknown version");
                staged.data = new BackupData(root.getJSONObject("hour_back"), root.getJSONObject("appearance"), true);
                staged.photos(a, zip);
                staged.data.prepare(staged.names);
            } catch (IOException | JSONException | RuntimeException | StackOverflowError error) {
                staged.discard();
                toast(a, "Could not read a valid Hour Back backup. Your settings are unchanged.");
                return;
            }
            a.runOnUiThread(() -> staged.confirm(a));
        });
    }

    private static final class Import {
        BackupData data;
        final Map<String, String> names = new HashMap<>();
        final Map<File, File> staged = new LinkedHashMap<>();

        void photos(Context context, ZipInputStream zip) throws IOException {
            int budget = 128 * MB;
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                String name = entry.getName();
                if (!data.photos.contains(name) || names.containsKey(name)) throw new IOException();
                // No path from an external archive is ever used as a filesystem destination.
                File temp = File.createTempFile("import", ".jpg", context.getCacheDir());
                String fresh = "photo-" + UUID.randomUUID() + ".jpg";
                names.put(name, fresh);
                staged.put(temp, context.getFileStreamPath(fresh));
                try (FileOutputStream out = new FileOutputStream(temp)) {
                    budget -= copy(zip, out, Math.min(5 * MB, budget));
                }
                BitmapFactory.Options bounds = new BitmapFactory.Options();
                bounds.inJustDecodeBounds = true;
                BitmapFactory.decodeFile(temp.getPath(), bounds);
                if (!"image/jpeg".equals(bounds.outMimeType) || bounds.outHeight < 1 || bounds.outWidth < 1
                        || bounds.outHeight > 1280 || bounds.outWidth > 1280) throw new IOException();
            }
            if (!names.keySet().equals(data.photos)) throw new IOException();
        }

        void discard() {
            for (File temp : staged.keySet()) temp.delete();
        }

        void confirm(MainActivity a) {
            if (a.isFinishing() || a.isDestroyed()) {
                discard();
                return;
            }
            String message = "Replace settings, blockers and alerts with this backup? Only use a file you trust.\n\n"
                + data.rules.length() + " blockers will be restored disabled. Website filtering will also be off.\n"
                + data.alerts.length() + " alerts and timers will be restored. Current countdowns stop and imported timers start out ready. Expired one-time alerts are skipped. Reselect alert sounds, attachments and custom fonts. Trash stays on this device.\n\n"
                + "The emergency challenge, activity history and earned balance stay on this device.";
            AlertDialog dialog = new AlertDialog.Builder(a).setTitle("Restore settings?").setMessage(message)
                .setNegativeButton("Cancel", null).setPositiveButton("Restore", (ignored, which) -> install(a)).show();
            dialog.setOnDismissListener(ignored -> discard());
            Backdrop.style(dialog);
        }

        void install(MainActivity a) {
            Store store = Store.get(a);
            store.refresh(System.currentTimeMillis());
            for (Limiter rule : store.limiters.values()) {
                if (store.locked(rule)) {
                    toast(a, "Wait for locked blockers to end before restoring.");
                    return;
                }
            }
            for (Signal s : store.signals.values()) {
                if (s.state != Signal.WAITING) {
                    toast(a, "Finish active alerts before restoring.");
                    return;
                }
            }
            for (Map.Entry<File, File> file : staged.entrySet()) {
                if (!file.getKey().renameTo(file.getValue())) {
                    for (File dest : staged.values()) dest.delete();
                    toast(a, "Could not save photos. Your settings are unchanged.");
                    return;
                }
            }
            Set<String> old = new HashSet<>();
            old.add(Ui.preferences(a).getString("photo", ""));
            for (Limiter rule : store.limiters.values()) {
                old.addAll(Backdrop.files(rule.image));
                old.addAll(Backdrop.files(LimitOptions.pendingImage(rule)));
            }
            // Cancel replaced alarm intents without publishing intermediate states.
            Set<String> documents = new HashSet<>();
            for (Limiter rule : store.limiters.values()) {
                documents.add(rule.endSound);
                documents.add(LimitOptions.pendingSound(rule));
            }
            for (Signal signal : store.signals.values()) {
                if (signal.timer != null) TimerNotice.cancel(a, signal.id);
                documents.add(signal.sound);
                documents.add(signal.media);
                Intent intent = new Intent(a, AlertReceiver.class).setAction(Alerts.DUE);
                PendingIntent due = PendingIntent.getBroadcast(a, signal.id, intent,
                    PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE);
                if (due != null) a.getSystemService(AlarmManager.class).cancel(due);
            }
            data.restore(store.preferences, Ui.preferences(a));
            store.reload();
            Trash.releaseUnused(store, Trash.read(store), documents);
            Profiles.sync(a, true);
            Alerts.changed(a);
            for (String name : old) Backdrop.delete(a, name);
            toast(a, "Settings restored." + (!store.signals.isEmpty() && !Alerts.exactAllowed(a)
                ? " Allow exact alarms to schedule alerts." : ""));
            a.recreate();
        }
    }
}
