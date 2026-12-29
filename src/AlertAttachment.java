package com.justawesome360.comingsoon;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.ImageDecoder;
import android.graphics.Matrix;
import android.graphics.Rect;
import android.graphics.SurfaceTexture;
import android.graphics.drawable.Animatable;
import android.graphics.drawable.Animatable2;
import android.graphics.drawable.AnimatedImageDrawable;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.TextureView;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** One bounded, non-interactive attachment for an in-app, lock-screen or floating alert. */
final class AlertAttachment extends FrameLayout {
    private static final ExecutorService LOAD = Executors.newFixedThreadPool(2);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private final Signal signal;
    private final Uri uri;
    private final TextView status;
    private final Rect visibleArea = new Rect();
    private int generation;
    private boolean loaded;
    private boolean suspended;
    private Animatable animation;
    private View video;
    private MediaPlayer player;
    private boolean prepared;
    private boolean playing;

    AlertAttachment(Context context, Signal signal) {
        super(context);
        this.signal = signal;
        uri = Uri.parse(signal.media);
        setBackground(Ui.background(context, Ui.BACKGROUND, 12));
        status = Ui.label(context, "Loading attachment…", 14, Ui.MUTED, false);
        status.setGravity(Gravity.CENTER);
        addView(status, new FrameLayout.LayoutParams(-1, -1));
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        int height = Math.max(Ui.dp(getContext(), 100),
            Math.min(Ui.dp(getContext(), 208), getResources().getDisplayMetrics().heightPixels / 4));
        super.onMeasure(widthSpec, MeasureSpec.makeMeasureSpec(resolveSize(height, heightSpec), MeasureSpec.EXACTLY));
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        post(this::update);
    }

    @Override protected void onDetachedFromWindow() {
        release();
        super.onDetachedFromWindow();
    }

    @Override public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        update();
    }

    @Override protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (signal != null) update();
    }

    void pause() {
        suspended = true;
        release();
    }

    void resume() {
        suspended = false;
        update();
    }

    private boolean active() {
        return !suspended && isAttachedToWindow() && isShown() && getWindowVisibility() == VISIBLE
            && signal.state == Signal.FIRED && !signal.quiet
            && Store.get(getContext()).signals.get(signal.id) == signal;
    }

    void update() {
        if (!active()) {
            if (loaded) release();
            return;
        }
        boolean onScreen = getGlobalVisibleRect(visibleArea);
        if (!onScreen && video != null && signal.mediaLoop) {
            release();
            return;
        }
        boolean show = hasWindowFocus() && onScreen;
        if (!loaded) {
            // A long list may hold many fired reminders. Open only visible files.
            if (!show) return;
            loaded = true;
            if (signal.mediaPlayed && !signal.mediaLoop) {
                status.setText("Playback finished");
            } else if (signal.mediaType.startsWith("video/")) {
                attachVideo();
            } else {
                loadImage();
            }
        }
        if (animation != null && !signal.mediaPlayed) {
            if (show && !animation.isRunning()) animation.start();
            else if (!show && animation.isRunning()) animation.stop();
        }
        if (prepared && player != null && playing != show) {
            try {
                if (show) player.start();
                else player.pause();
                playing = show;
            } catch (RuntimeException unavailable) {
                fail();
            }
        }
    }

    private void release() {
        if (animation != null) {
            if (Build.VERSION.SDK_INT >= 28 && animation instanceof Animatable2) {
                ((Animatable2) animation).clearAnimationCallbacks();
            }
            animation.stop();
        }
        animation = null;
        releasePlayer();
        if (video instanceof TextureView) ((TextureView) video).setSurfaceTextureListener(null);
        video = null;
        if (getChildCount() > 1) removeViews(1, getChildCount() - 1);
        status.setText("Loading attachment…");
        status.setVisibility(VISIBLE);
        loaded = false;
    }

    private void releasePlayer() {
        ++generation;
        if (player != null) player.release();
        player = null;
        playing = prepared = false;
    }

    private void fail() {
        releasePlayer();
        status.setText("Attachment unavailable. Check the file in the alert settings.");
        status.setVisibility(VISIBLE);
        if (video != null) video.setVisibility(GONE);
    }

    @SuppressWarnings("deprecation")
    private void loadImage() {
        final int ticket = ++generation;
        Context context = getContext().getApplicationContext();
        LOAD.execute(() -> {
            try {
                Object decoded = Build.VERSION.SDK_INT >= 28
                    ? ModernImage.read(context, uri) : legacyImage(context, uri);
                MAIN.post(() -> {
                    if (ticket != generation || !active()) return;
                    if (decoded == null) {
                        fail();
                        return;
                    }
                    status.setVisibility(GONE);
                    if (decoded instanceof android.graphics.Movie) {
                        LegacyGif gif = new LegacyGif(getContext(), (android.graphics.Movie) decoded, signal);
                        gif.setContentDescription("Animated GIF");
                        addView(gif, new FrameLayout.LayoutParams(-1, -1));
                        animation = gif;
                    } else {
                        ImageView picture = new ImageView(getContext());
                        picture.setScaleType(ImageView.ScaleType.FIT_CENTER);
                        picture.setContentDescription("Alert picture");
                        Drawable drawable = (Drawable) decoded;
                        picture.setImageDrawable(drawable);
                        addView(picture, new FrameLayout.LayoutParams(-1, -1));
                        if (Build.VERSION.SDK_INT >= 28 && drawable instanceof Animatable) {
                            animation = ModernImage.animate(drawable, signal);
                        }
                    }
                    update();
                });
            } catch (IOException | RuntimeException | OutOfMemoryError unavailable) {
                MAIN.post(() -> { if (ticket == generation) fail(); });
            }
        });
    }

    private static final class ModernImage {
        static Drawable read(Context context, Uri uri) throws IOException {
            ImageDecoder.Source src = ImageDecoder.createSource(context.getContentResolver(), uri);
            return ImageDecoder.decodeDrawable(src, (decoder, info, source) -> {
                decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                int edge = Math.max(info.getSize().getWidth(), info.getSize().getHeight());
                if (edge > 1280) decoder.setTargetSampleSize((edge + 1279) / 1280);
            });
        }

        static Animatable animate(Drawable drawable, Signal signal) {
            if (!(drawable instanceof AnimatedImageDrawable)) return null;
            AnimatedImageDrawable gif = (AnimatedImageDrawable) drawable;
            gif.setRepeatCount(signal.mediaLoop ? AnimatedImageDrawable.REPEAT_INFINITE : 0);
            if (!signal.mediaLoop) {
                gif.registerAnimationCallback(new Animatable2.AnimationCallback() {
                    @Override public void onAnimationEnd(Drawable ignored) {
                        signal.mediaPlayed = true;
                    }
                });
            }
            return gif;
        }
    }

    @SuppressWarnings("deprecation")
    private static Object legacyImage(Context context, Uri uri) throws IOException {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        try (InputStream stream = context.getContentResolver().openInputStream(uri)) {
            BitmapFactory.decodeStream(stream, null, options);
        }
        if (options.outWidth <= 0 || options.outHeight <= 0) return null;
        try (InputStream stream = context.getContentResolver().openInputStream(uri)) {
            if (stream == null) return null;
            if ("image/gif".equals(options.outMimeType)) {
                // Movie lacks downsampling. Reject unsafe canvas dimensions on older phones.
                if ((long) options.outWidth * options.outHeight > 4096L * 2160) return null;
                return android.graphics.Movie.decodeStream(stream);
            }
            options.inJustDecodeBounds = false;
            options.inSampleSize = 1;
            while (Math.max(options.outWidth, options.outHeight) / options.inSampleSize > 1280) {
                options.inSampleSize *= 2;
            }
            Bitmap bitmap = BitmapFactory.decodeStream(stream, null, options);
            return bitmap == null ? null : new BitmapDrawable(context.getResources(), bitmap);
        }
    }

    @SuppressWarnings("deprecation")
    private static final class LegacyGif extends View implements Animatable {
        private final android.graphics.Movie movie;
        private final Signal signal;
        private long started;
        private boolean running;

        LegacyGif(Context context, android.graphics.Movie movie, Signal signal) {
            super(context);
            this.movie = movie;
            this.signal = signal;
            setLayerType(LAYER_TYPE_SOFTWARE, null);
        }

        @Override public boolean isRunning() { return running; }
        @Override public void stop() { running = false; }
        @Override public void start() {
            started = SystemClock.uptimeMillis();
            running = true;
            invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            if (running) {
                long elapsed = SystemClock.uptimeMillis() - started;
                int duration = Math.max(1, movie.duration());
                if (!signal.mediaLoop && elapsed >= duration) {
                    running = false;
                    signal.mediaPlayed = true;
                    movie.setTime(duration - 1);
                } else {
                    movie.setTime((int) (elapsed % duration));
                    postInvalidateDelayed(33);
                }
            }
            float scale = Math.min(getWidth() / (float) movie.width(), getHeight() / (float) movie.height());
            canvas.save();
            canvas.translate((getWidth() - movie.width() * scale) / 2f, (getHeight() - movie.height() * scale) / 2f);
            canvas.scale(scale, scale);
            movie.draw(canvas, 0, 0);
            canvas.restore();
        }
    }

    private void attachVideo() {
        // Software-rendered windows on some older devices cannot draw TextureViews.
        if (!isHardwareAccelerated()) {
            SurfaceView surface = new SurfaceView(getContext());
            surface.setContentDescription("Alert video");
            surface.getHolder().addCallback(new SurfaceHolder.Callback() {
                @Override public void surfaceCreated(SurfaceHolder holder) {
                    if (video == surface) openVideo();
                }
                @Override public void surfaceChanged(SurfaceHolder holder, int format, int w, int h) {}
                @Override public void surfaceDestroyed(SurfaceHolder holder) {
                    if (video == surface) releasePlayer();
                }
            });
            video = surface;
            addView(surface, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
            return;
        }
        TextureView preview = new TextureView(getContext());
        preview.setContentDescription("Alert video");
        preview.setOpaque(false);
        preview.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
            @Override public void onSurfaceTextureAvailable(SurfaceTexture texture, int w, int h) {
                openVideo();
            }
            @Override public void onSurfaceTextureSizeChanged(SurfaceTexture texture, int w, int h) {
                if (prepared) fitVideo();
            }
            @Override public void onSurfaceTextureUpdated(SurfaceTexture texture) {}
            @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture texture) {
                releasePlayer();
                return true;
            }
        });
        video = preview;
        addView(preview, new FrameLayout.LayoutParams(-1, -1));
    }

    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        super.onSizeChanged(w, h, oldW, oldH);
        if (prepared && video instanceof SurfaceView) post(() -> { if (prepared) fitVideo(); });
    }

    private void fitVideo() {
        int w = getWidth(), h = getHeight();
        int vw = player.getVideoWidth(), vh = player.getVideoHeight();
        if (w == 0 || h == 0 || vw == 0 || vh == 0) return;
        float scale = Math.min(w / (float) vw, h / (float) vh);
        if (video instanceof SurfaceView) {
            video.setLayoutParams(new FrameLayout.LayoutParams(Math.max(1, Math.round(vw * scale)),
                Math.max(1, Math.round(vh * scale)), Gravity.CENTER));
            return;
        }
        Matrix transform = new Matrix();
        transform.setScale(vw * scale / w, vh * scale / h, w / 2f, h / 2f);
        ((TextureView) video).setTransform(transform);
    }

    private void openVideo() {
        if (signal.mediaPlayed && !signal.mediaLoop) return;
        final int ticket = ++generation;
        Context context = getContext().getApplicationContext();
        int usage = signal.ringing() ? AudioAttributes.USAGE_ALARM : AudioAttributes.USAGE_NOTIFICATION;
        LOAD.execute(() -> {
            MediaPlayer pending = null;
            try {
                pending = new MediaPlayer();
                pending.setAudioAttributes(new AudioAttributes.Builder().setUsage(usage)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build());
                pending.setDataSource(context, uri);
                MediaPlayer current = pending;
                MAIN.post(() -> {
                    if (ticket != generation || !active()) {
                        current.release();
                        return;
                    }
                    prepareVideo(current);
                });
            } catch (IOException | RuntimeException unavailable) {
                if (pending != null) pending.release();
                MAIN.post(() -> { if (ticket == generation) fail(); });
            }
        });
    }

    private void prepareVideo(MediaPlayer current) {
        player = current;
        try {
            if (video instanceof SurfaceView) {
                current.setDisplay(((SurfaceView) video).getHolder());
            } else {
                Surface surface = new Surface(((TextureView) video).getSurfaceTexture());
                try {
                    current.setSurface(surface);
                } finally {
                    surface.release();
                }
            }
            current.setOnPreparedListener(ready -> {
                if (ready != player || !active()) return;
                try {
                    ready.setLooping(signal.mediaLoop);
                    float volume = signal.videoAudio ? 1f : 0f;
                    ready.setVolume(volume, volume);
                    prepared = true;
                    fitVideo();
                    status.setVisibility(GONE);
                    update();
                } catch (RuntimeException unavailable) {
                    fail();
                }
            });
            current.setOnCompletionListener(done -> {
                if (player != done) return;
                // Some Android decoders still deliver completion with looping enabled.
                if (signal.mediaLoop) {
                    playing = false;
                    update();
                    return;
                }
                signal.mediaPlayed = true;
                releasePlayer();
                video.setVisibility(GONE);
                status.setText("Video finished");
                status.setVisibility(VISIBLE);
            });
            current.setOnErrorListener((failed, what, extra) -> {
                if (failed == player) fail();
                return true;
            });
            current.prepareAsync();
        } catch (RuntimeException unavailable) {
            fail();
        }
    }
}
