package com.justawesome360.comingsoon;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.util.LruCache;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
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
    private static final int DEFAULT_DIM = 69; // 2.0.0 painted a 0xb0 theme tint over photos.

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

    static int cardColor(Context context, boolean customBackground) {
        SharedPreferences prefs = settings(context);
        if (!customBackground && !prefs.contains(PHOTO)) return Ui.CARD;
        return cardTint(customBackground, prefs.getInt("dim", DEFAULT_DIM));
    }

    static int cardTint(boolean customBackground, int dim) {
        // Reduce both layers together so 0% lets the unshaded photo show through.
        int originalAlpha = customBackground ? 0x80 : 0x90;
        int alpha = Math.round(originalAlpha * dim / (float) DEFAULT_DIM);
        return (Ui.CARD & 0xffffff) | (alpha << 24);
    }

    static final class Adjustments {
        final int brightness, contrast, saturation, dim;

        Adjustments(SharedPreferences prefs) {
            this(prefs.getInt("brightness", 0), prefs.getInt("contrast", 100),
                prefs.getInt("saturation", 100), prefs.getInt("dim", DEFAULT_DIM));
        }

        Adjustments(int brightness, int contrast, int saturation, int dim) {
            this.brightness = brightness;
            this.contrast = contrast;
            this.saturation = saturation;
            this.dim = dim;
        }

        int overlayColor() {
            return (Ui.BACKGROUND & 0xffffff) | (Math.round(255f * dim / 100) << 24);
        }

        // One draw-time transform for saturation, contrast around mid-gray, and brightness.
        // Retain the source alpha. The top layer, typography and buttons are never filtered.
        float[] matrix() {
            float c = contrast / 100f, s = saturation / 100f;
            float gray = (1 - s) * c;
            float r = .213f * gray, g = .715f * gray, b = .072f * gray;
            float k = c * s, offset = (1 - c) * 127.5f + 255f * brightness / 100;
            return new float[]{
                r + k, g, b, 0, offset,
                r, g + k, b, 0, offset,
                r, g, b + k, 0, offset,
                0, 0, 0, 1, 0
            };
        }
    }

    static void apply(View view) {
        SharedPreferences prefs = settings(view.getContext());
        String id = prefs.getString(PHOTO, "");
        if (id.isEmpty()) {
            if (view.getBackground() instanceof Wallpaper) {
                Wallpaper previous = (Wallpaper) view.getBackground();
                previous.cancelled = true;
                view.setBackground(previous.base);
            }
            return;
        }
        draw(view, id, prefs.getInt(BLUR, 0), prefs.getBoolean(BOKEH, false));
    }

    static void style(Dialog dialog) {
        if (dialog instanceof AlertDialog) {
            AlertDialog alert = (AlertDialog) dialog;
            Context c = dialog.getContext();
            if (alert.getWindow() != null) {
                alert.getWindow().setBackgroundDrawable(Ui.surface(c, Ui.CARD, Ui.line(), 22));
                int width = Math.min(c.getResources().getDisplayMetrics().widthPixels - Ui.dp(c, 24), Ui.dp(c, 560));
                alert.getWindow().setLayout(width, -2);
                alert.getWindow().getDecorView().setClipToOutline(true);
            }
            for (int id : new int[]{AlertDialog.BUTTON_POSITIVE, AlertDialog.BUTTON_NEGATIVE, AlertDialog.BUTTON_NEUTRAL}) {
                Button button = alert.getButton(id);
                if (button == null) continue;
                button.setAllCaps(false);
                button.setLetterSpacing(0);
                button.setTextColor(id == AlertDialog.BUTTON_POSITIVE ? Ui.MINT : id == AlertDialog.BUTTON_NEUTRAL ? Ui.AMBER : Ui.MUTED);
                Ui.textStyle(button, 15, id == AlertDialog.BUTTON_POSITIVE);
            }
        }
        View content = dialog.findViewById(android.R.id.content);
        if (content != null) {
            apply(content);
        }
    }

    private static void draw(View view, String id, int strength, boolean bokeh) {
        draw(view, id, strength, bokeh, new Adjustments(settings(view.getContext())));
    }

    private static void draw(View view, String id, int strength, boolean bokeh, Adjustments adjustments) {
        // Only blur changes bitmap pixels. Sliders can reuse the existing decoded or blurred image.
        String key = id + "/" + strength + "/" + bokeh;
        Drawable previous = view.getBackground();
        Wallpaper existing = previous instanceof Wallpaper ? (Wallpaper) previous : null;
        if (existing != null && existing.key.equals(key)) {
            existing.adjust(adjustments);
            return;
        }
        if (existing != null) {
            existing.cancelled = true;
        }
        Wallpaper next = new Wallpaper(key, existing == null ? previous : existing.base);
        next.adjust(adjustments);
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
        private int overlayColor;

        Wallpaper(String key, Drawable base) {
            this.key = key;
            this.base = base;
        }

        void adjust(Adjustments values) {
            overlayColor = values.overlayColor();
            paint.setColorFilter(values.brightness == 0 && values.contrast == 100 && values.saturation == 100
                ? null : new ColorMatrixColorFilter(values.matrix()));
            invalidateSelf();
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
            tint.setColor(overlayColor);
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
        for (TrashBin.Entry e : Trash.read(Store.get(context)).entries.values()) {
            obsolete.removeAll(files(e.images()));
        }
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
            LinearLayout card = parent;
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
                        if (!old.isEmpty() && !old.equals(id)) {
                            Trash.add(activity, TrashBin.BACKGROUND, "App background", Trash.data(PHOTO, old));
                        }
                        prefs.edit().putString(PHOTO, id).apply();
                        changed.run();
                    });
                }
            });
            choose.setEnabled(guard.canEdit());
            Ui.add(card, choose, 8);
            String previewId = photo.isEmpty() ? firstBlockerBackground() : photo;
            if (previewId.isEmpty()) return;
            if (photo.isEmpty()) {
                Ui.add(card, Ui.label(activity, "Previewing a blocker background.", 14, Ui.MUTED, false), 6);
            }
            View preview = new View(activity);
            preview.setMinimumHeight(Ui.dp(activity, 142));
            draw(preview, previewId, prefs.getInt(BLUR, 0), prefs.getBoolean(BOKEH, false));
            Ui.add(card, preview, 6);
            Button adjust = Ui.button(activity, "Adjust background", () -> {
                if (guard.canEdit()) adjust(previewId, photo.isEmpty(), changed, guard);
            });
            adjust.setEnabled(guard.canEdit());
            Ui.add(card, adjust, 4);
            if (photo.isEmpty()) return;
            Button remove = Ui.button(activity, "Remove background", () -> {
                if (guard.canEdit()) {
                    Trash.add(activity, TrashBin.BACKGROUND, "App background", Trash.data("photo", photo));
                    prefs.edit().remove(PHOTO).apply();
                    delete(activity, photo);
                    changed.run();
                }
            });
            remove.setEnabled(guard.canEdit());
            Ui.add(card, remove, 4);
        }

        private String firstBlockerBackground() {
            for (Limiter rule : Store.get(activity).limiters.values()) {
                String photo = background(rule.image);
                if (!photo.isEmpty()) return photo;
            }
            return "";
        }

        private void adjust(String photo, boolean custom, Runnable changed, Guard guard) {
            SharedPreferences prefs = settings(activity);
            LinearLayout content = Ui.column(activity);
            // Keep the controls legible even if a pure white or black photo has no tint.
            content.setBackgroundColor(Ui.CARD);
            int gap = Ui.dp(activity, 16);
            LinearLayout preview = Ui.column(activity);
            preview.setMinimumHeight(Ui.dp(activity, 126));
            preview.setGravity(Gravity.BOTTOM | Gravity.START);
            preview.setPadding(gap, gap, gap, gap);
            TextView sample = Ui.label(activity, "12 min left", 16, Ui.TEXT, true);
            sample.setPadding(gap, gap / 2, gap, gap / 2);
            preview.addView(sample);

            LinearLayout form = Ui.column(activity);
            form.setPadding(gap, 0, gap, gap);
            ScrollView scroller = new ScrollView(activity);
            scroller.addView(form);
            // Pin the preview above the sliders unless the screen is too short.
            boolean compact = activity.getResources().getConfiguration().screenHeightDp < 480;
            Ui.add(compact ? form : content, preview, 0);
            content.addView(scroller, new LinearLayout.LayoutParams(-1, -2, 1));
            Ui.add(form, Ui.label(activity,
                "Applies to app and blocker backgrounds. Set Dim overlay to 0% to remove the tint.",
                14, Ui.MUTED, false), 10);

            RadioGroup modes = new RadioGroup(activity);
            modes.setOrientation(LinearLayout.HORIZONTAL);
            RadioButton gaussian = option(modes, "Gaussian", true);
            RadioButton bokeh = option(modes, "Bokeh", true);
            modes.check(prefs.getBoolean(BOKEH, false) ? bokeh.getId() : gaussian.getId());
            Adjustments initial = new Adjustments(prefs);

            class Editor {
                final SeekBar dim = Appearance.slider(form, "Dim overlay", 0, 100, initial.dim, "%", this::update);
                final SeekBar brightness = Appearance.slider(form, "Brightness", -100, 100, initial.brightness, "%", this::update);
                final SeekBar saturation = Appearance.slider(form, "Saturation", 0, 200, initial.saturation, "%", this::update);
                final SeekBar contrast = Appearance.slider(form, "Contrast", 0, 200, initial.contrast, "%", this::update);
                final SeekBar blur = Appearance.slider(form, "Blur", 0, 100, prefs.getInt(BLUR, 0), "%", this::update);

                void update() {
                    Adjustments values = new Adjustments(brightness.getProgress() - 100, contrast.getProgress(),
                        saturation.getProgress(), dim.getProgress());
                    draw(preview, photo, blur.getProgress(), bokeh.isChecked(), values);
                    sample.setBackground(Ui.background(activity, cardTint(custom, values.dim), 14));
                }

                void reset() {
                    dim.setProgress(DEFAULT_DIM);
                    brightness.setProgress(100);
                    saturation.setProgress(100);
                    contrast.setProgress(100);
                    blur.setProgress(0);
                    modes.check(gaussian.getId());
                    update();
                }

                void save() {
                    if (!guard.canEdit()) {
                        Toast.makeText(activity, "Changes are locked during this block.", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    prefs.edit().putInt("dim", dim.getProgress()).putInt("brightness", brightness.getProgress() - 100)
                        .putInt("saturation", saturation.getProgress()).putInt("contrast", contrast.getProgress())
                        .putInt(BLUR, blur.getProgress()).putBoolean(BOKEH, bokeh.isChecked()).apply();
                    changed.run();
                }
            }
            Editor editor = new Editor();
            Ui.add(form, modes, 2);
            modes.setOnCheckedChangeListener((group, checkedId) -> editor.update());
            editor.update();
            AlertDialog dialog = new AlertDialog.Builder(activity).setTitle("Adjust background").setView(content)
                .setNeutralButton("Reset", null).setNegativeButton("Cancel", null)
                .setPositiveButton("Save", (d, which) -> editor.save()).show();
            Button reset = dialog.getButton(AlertDialog.BUTTON_NEUTRAL);
            reset.setContentDescription("Reset background adjustments");
            reset.setOnClickListener(v -> editor.reset());
            dialog.setOnDismissListener(d -> {
                if (preview.getBackground() instanceof Wallpaper) ((Wallpaper)preview.getBackground()).cancelled = true;
            });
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
                View background = new View(picker.activity);
                background.setMinimumHeight(Ui.dp(picker.activity, 142));
                applyPopup(background, backdrop + "|");
                Ui.add(preview, background, 6);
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
