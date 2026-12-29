package com.justawesome360.comingsoon;

import android.app.Activity;
import android.app.Dialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.util.LruCache;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.Random;
import android.text.TextUtils;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class Backdrop {
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor();
    private static final class Rendered {
        static final LruCache<String, Bitmap> CACHE = new LruCache<>(2);
    }
    private static final String PHOTO = "photo";
    private static final String BLUR = "blur";
    private static final String BOKEH = "bokeh";

    private static final Random RANDOM = new Random();

    private Backdrop() {}

    // A single photo ID remains valid. New choices use background|photo,photo.
    static String background(String ids) {
        int separator = ids.indexOf('|');
        return separator < 0 ? "" : ids.substring(0, separator);
    }

    static List<String> choices(String ids) {
        String photos = ids.substring(ids.indexOf('|') + 1);
        ArrayList<String> names = new ArrayList<>();
        for (String id : photos.split(",")) {
            if (!id.isEmpty()) {
                names.add(id);
            }
        }
        return names;
    }

    static Set<String> files(String ids) {
        Set<String> names = new LinkedHashSet<>(choices(ids));
        String background = background(ids);
        if (!background.isEmpty()) {
            names.add(background);
        }
        return names;
    }

    static String randomImage(String ids) {
        List<String> photos = choices(ids);
        return photos.isEmpty() ? "" : photos.get(RANDOM.nextInt(photos.size()));
    }

    static String randomMessage(String text) {
        ArrayList<String> messages = new ArrayList<>();
        for (String line : text.split("\n")) {
            if (!line.trim().isEmpty()) {
                messages.add(line.trim());
            }
        }
        return messages.isEmpty() ? "" : messages.get(RANDOM.nextInt(messages.size()));
    }

    // Files are immutable. delete() garbage-collects only unreferenced photos.
    static String copy(Context context, String ids) {
        return ids;
    }

    static void applyPopup(View view, String ids) {
        String photo = background(ids);
        if (photo.isEmpty()) {
            apply(view);
        } else {
            SharedPreferences prefs = settings(view.getContext());
            draw(view, photo, prefs.getInt(BLUR, 0), prefs.getBoolean(BOKEH, false));
        }
    }

    private static SharedPreferences settings(Context context) {
        return context.getSharedPreferences("appearance", Context.MODE_PRIVATE);
    }

    static boolean hasPhoto(Context context) {
        return settings(context).contains(PHOTO);
    }

    static void apply(View view) {
        SharedPreferences prefs = settings(view.getContext());
        String id = prefs.getString(PHOTO, "");
        if (id.isEmpty()) {
            if (view.getBackground() instanceof Wallpaper) {
                view.setBackground(((Wallpaper) view.getBackground()).base);
            }
            return;
        }
        draw(view, id, prefs.getInt(BLUR, 0), prefs.getBoolean(BOKEH, false));
    }

    static void style(Dialog dialog) {
        View content = dialog.findViewById(android.R.id.content);
        if (content != null) {
            apply(content);
        }
    }

    private static void draw(View view, String id, int strength, boolean bokeh) {
        String key = id + "/" + strength + "/" + bokeh;
        Drawable previous = view.getBackground();
        Wallpaper existing = previous instanceof Wallpaper ? (Wallpaper) previous : null;
        if (existing != null && existing.key.equals(key)) {
            return;
        }
        if (existing != null) {
            existing.cancelled = true;
        }
        Wallpaper next = new Wallpaper(key, existing == null ? previous : existing.base);
        next.bitmap = Rendered.CACHE.get(key);
        view.setBackground(next);
        if (next.bitmap != null) {
            return;
        }
        // Keep the last preview on screen while the worker renders the new blur.
        if (existing != null) {
            next.bitmap = existing.bitmap;
        }
        Context context = view.getContext().getApplicationContext();
        WORKER.execute(() -> {
            if (next.cancelled) {
                return;
            }
            Bitmap bitmap = Rendered.CACHE.get(key);
            if (bitmap == null) {
                bitmap = Photos.render(context, id, strength, bokeh);
                if (bitmap == null || next.cancelled) {
                    return;
                }
                Rendered.CACHE.put(key, bitmap);
            }
            Bitmap result = bitmap;
            view.post(() -> {
                if (view.getBackground() == next) {
                    next.bitmap = result;
                    next.invalidateSelf();
                }
            });
        });
    }

    private static final class Wallpaper extends Drawable {
        final Drawable base;
        final String key;
        volatile boolean cancelled;
        Bitmap bitmap;
        private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
        private final Paint tint = new Paint();
        private final Rect crop = new Rect();

        Wallpaper(String key, Drawable base) {
            this.key = key;
            this.base = base;
        }

        @Override public void draw(Canvas canvas) {
            Rect bounds = getBounds();
            if (bitmap == null || bounds.isEmpty()) {
                tint.setColor(Ui.BACKGROUND);
                canvas.drawRect(bounds, tint);
                return;
            }
            int width = bitmap.getWidth();
            int height = bitmap.getHeight();
            float scale = Math.max((float) bounds.width() / width, (float) bounds.height() / height);
            int dx = (int) ((width - bounds.width() / scale) / 2);
            int dy = (int) ((height - bounds.height() / scale) / 2);
            crop.set(dx, dy, width - dx, height - dy);
            canvas.drawBitmap(bitmap, crop, bounds, paint);
            tint.setColor(Ui.BACKGROUND & 0xb0ffffff);
            canvas.drawRect(bounds, tint);
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    static View image(Context context, String id) {
        ImageView image = new ImageView(context);
        image.setAdjustViewBounds(true);
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        image.setMaxHeight(Ui.dp(context, 180));
        image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        if (!id.isEmpty()) {
            Context app = context.getApplicationContext();
            WORKER.execute(() -> {
                // A picker can display seven photos simultaneously. Bound each decoded thumbnail.
                BitmapFactory.Options thumbnail = new BitmapFactory.Options();
                thumbnail.inSampleSize = 2;
                Bitmap bitmap = BitmapFactory.decodeFile(app.getFileStreamPath(id).getPath(), thumbnail);
                image.post(() -> image.setImageBitmap(bitmap));
            });
        }
        return image;
    }

    static void delete(Context context, String id) {
        if (id == null || id.isEmpty()) {
            return;
        }
        Set<String> obsolete = files(id);
        obsolete.remove(settings(context).getString(PHOTO, ""));
        for (Limiter limiter : Store.get(context).limiters.values()) {
            obsolete.removeAll(files(limiter.image));
            obsolete.removeAll(files(LimitOptions.pendingImage(limiter)));
        }
        for (String photo : obsolete) {
            if (photo.matches("photo-[0-9a-f-]{36}[.]jpg")) {
                context.deleteFile(photo);
            }
        }
    }

    interface Guard {
        boolean canEdit();
    }

    private interface Result {
        void received(String id);
    }

    static final class Picker {
        private static final int PICK_IMAGE = 8120;
        private final Activity activity;
        private Result pending;

        Picker(Activity activity) {
            this.activity = activity;
        }

        private void pick(Result callback) {
            pending = callback;
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("image/*");
            try {
                activity.startActivityForResult(intent, PICK_IMAGE);
            } catch (ActivityNotFoundException missing) {
                pending = null;
                callback.received("");
                Toast.makeText(activity, "Install a file picker to choose a photo.", Toast.LENGTH_LONG).show();
            }
        }

        boolean onResult(int requestCode, int resultCode, Intent data) {
            if (requestCode != PICK_IMAGE) {
                return false;
            }
            Result callback = pending;
            pending = null;
            if (callback == null) {
                return true;
            }
            Uri uri = data == null ? null : data.getData();
            if (resultCode != Activity.RESULT_OK || uri == null || !"content".equals(uri.getScheme())) {
                callback.received("");
                return true;
            }
            Context app = activity.getApplicationContext();
            WORKER.execute(() -> {
                try {
                    String id = Photos.importPhoto(app, uri);
                    activity.runOnUiThread(() -> {
                        if (activity.isDestroyed() || activity.isFinishing()) {
                            delete(app, id);
                        } else {
                            callback.received(id);
                        }
                    });
                } catch (IOException | RuntimeException error) {
                    activity.runOnUiThread(() -> {
                        callback.received("");
                        Toast.makeText(app, "Choose a readable image up to 64 MB.", Toast.LENGTH_LONG).show();
                    });
                }
            });
            return true;
        }

        Selection limiter(LinearLayout form, String id) {
            return new Selection(this, form, id);
        }

        void appearance(LinearLayout parent, Runnable changed, Guard guard) {
            SharedPreferences prefs = settings(activity);
            String photo = prefs.getString(PHOTO, "");
            LinearLayout card = Ui.card(activity);
            Ui.add(parent, card, 12);
            Ui.add(card, Ui.label(activity, "Background", 18, Ui.TEXT, true), 0);
            Button choose = Ui.button(activity, photo.isEmpty() ? "Choose photo" : "Change photo", () -> {
                if (guard.canEdit()) {
                    pick(id -> {
                        if (id.isEmpty()) {
                            return;
                        }
                        if (!guard.canEdit()) {
                            delete(activity, id);
                            return;
                        }
                        String old = prefs.getString(PHOTO, "");
                        prefs.edit().putString(PHOTO, id).apply();
                        delete(activity, old);
                        changed.run();
                    });
                }
            });
            choose.setEnabled(guard.canEdit());
            Ui.add(card, choose, 8);
            if (photo.isEmpty()) {
                return;
            }
            View preview = new View(activity);
            preview.setMinimumHeight(Ui.dp(activity, 142));
            apply(preview);
            Ui.add(card, preview, 6);
            int strength = prefs.getInt(BLUR, 0);
            boolean bokeh = prefs.getBoolean(BOKEH, false);
            RadioGroup modes = new RadioGroup(activity);
            modes.setOrientation(LinearLayout.HORIZONTAL);
            RadioButton gaussianChoice = option(modes, "Gaussian", guard.canEdit());
            RadioButton bokehChoice = option(modes, "Bokeh", guard.canEdit());
            modes.check(bokeh ? bokehChoice.getId() : gaussianChoice.getId());
            Ui.add(card, modes, 6);
            TextView label = Ui.label(activity, "Blur · " + strength + "%", 15, Ui.MUTED, false);
            Ui.add(card, label, 4);
            SeekBar blur = new SeekBar(activity);
            blur.setContentDescription("Background blur");
            blur.setProgress(strength);
            blur.setMinimumHeight(Ui.dp(activity, 48));
            blur.setEnabled(guard.canEdit());
            Ui.add(card, blur, 0);

            Runnable commit = () -> {
                if (guard.canEdit() && photo.equals(prefs.getString(PHOTO, ""))) {
                    prefs.edit().putInt(BLUR, blur.getProgress()).putBoolean(BOKEH, bokehChoice.isChecked()).apply();
                    changed.run();
                }
            };
            modes.setOnCheckedChangeListener((group, checkedId) -> commit.run());
            blur.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                private boolean dragging;

                @Override public void onStartTrackingTouch(SeekBar bar) {
                    dragging = true;
                }

                @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                    if (fromUser && guard.canEdit()) {
                        label.setText("Blur · " + progress + "%");
                        draw(preview, photo, progress, bokehChoice.isChecked());
                        if (!dragging) {
                            commit.run();
                        }
                    }
                }

                @Override public void onStopTrackingTouch(SeekBar bar) {
                    dragging = false;
                    commit.run();
                }
            });
            Button remove = Ui.button(activity, "Remove background", () -> {
                if (guard.canEdit()) {
                    prefs.edit().remove(PHOTO).apply();
                    delete(activity, photo);
                    changed.run();
                }
            });
            remove.setEnabled(guard.canEdit());
            Ui.add(card, remove, 4);
        }

        private RadioButton option(RadioGroup group, String name, boolean enabled) {
            RadioButton option = new RadioButton(activity);
            option.setId(View.generateViewId());
            option.setText(name);
            option.setEnabled(enabled);
            group.addView(option, new RadioGroup.LayoutParams(0, -2, 1));
            return option;
        }
    }

    static final class Selection {
        private final Picker picker;
        private final Set<String> original;
        private final LinearLayout preview;
        private final List<String> pool;
        private final Button choose;
        private final Button wallpaper;
        private String backdrop;
        private boolean loading;
        private boolean closed;
        private boolean saved;

        private Selection(Picker picker, LinearLayout form, String ids) {
            this.picker = picker;
            original = files(ids);
            pool = choices(ids);
            backdrop = background(ids);
            preview = Ui.column(picker.activity);
            Ui.add(form, preview, 4);
            choose = Ui.button(picker.activity, "Add popup image", () -> pick(false));
            wallpaper = Ui.button(picker.activity, "Choose blocker background", () -> pick(true));
            Ui.add(form, choose, 0);
            Ui.add(form, wallpaper, 0);
            refresh();
        }

        private void pick(boolean isBackground) {
            loading = true;
            buttons();
            picker.pick(id -> {
                loading = false;
                if (closed) {
                    delete(picker.activity, id);
                    return;
                }
                if (!id.isEmpty()) {
                    if (isBackground) {
                        discard(backdrop);
                        backdrop = id;
                    } else {
                        pool.add(id);
                    }
                }
                refresh();
            });
        }

        private void discard(String id) {
            if (!original.contains(id)) {
                delete(picker.activity, id);
            }
        }

        private void refresh() {
            preview.removeAllViews();
            if (!backdrop.isEmpty()) {
                Ui.add(preview, image(picker.activity, backdrop), 6);
                Ui.add(preview, Ui.button(picker.activity, "Use app background", () -> {
                    discard(backdrop);
                    backdrop = "";
                    refresh();
                }), 0);
            }
            if (pool.size() > 1) {
                Ui.add(preview, Ui.label(picker.activity, "A random image appears each time.", 14, Ui.MUTED, false), 8);
            }
            for (String name : pool) {
                Ui.add(preview, image(picker.activity, name), 8);
                Ui.add(preview, Ui.button(picker.activity, "Remove popup image", () -> {
                    pool.remove(name);
                    discard(name);
                    refresh();
                }), 0);
            }
            buttons();
        }

        private void buttons() {
            choose.setEnabled(!loading && pool.size() < 6);
            choose.setText(loading ? "Loading image…" : "Add popup image (" + pool.size() + "/6)");
            wallpaper.setEnabled(!loading);
            wallpaper.setText(backdrop.isEmpty() ? "Choose blocker background" : "Change blocker background");
        }

        boolean ready() {
            return !loading;
        }

        String id() {
            saved = true;
            return (backdrop.isEmpty() ? "" : backdrop + "|") + TextUtils.join(",", pool);
        }

        void close() {
            closed = true;
            if (!saved) {
                discard(backdrop);
                for (String name : pool) {
                    discard(name);
                }
            }
        }
    }
}
