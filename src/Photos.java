package com.justawesome360.comingsoon;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.net.Uri;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.UUID;

final class Photos {
    // Bound memory and keep a local, metadata-free copy so access to the original can expire.
    private static final int PHOTO_EDGE = 1280;
    private static final int BLUR_EDGE = 448;

    private Photos() {}

    static String importPhoto(Context context, Uri uri) throws IOException {
        File temporary = File.createTempFile("incoming", ".img", context.getCacheDir());
        try {
            try (InputStream input = context.getContentResolver().openInputStream(uri);
                 FileOutputStream output = new FileOutputStream(temporary)) {
                if (input == null) {
                    throw new IOException("Image unavailable");
                }
                byte[] buffer = new byte[32 * 1024];
                int size = 0;
                int count;
                while ((count = input.read(buffer)) != -1) {
                    size += count;
                    if (size > 64 * 1024 * 1024) {
                        throw new IOException("Image exceeds 64 MB");
                    }
                    output.write(buffer, 0, count);
                }
            }
            Bitmap bitmap = read(temporary.getPath(), PHOTO_EDGE);
            if (bitmap == null) {
                throw new IOException("Unsupported image");
            }
            Bitmap oriented = orient(bitmap, temporary.getPath());
            String id = "photo-" + UUID.randomUUID() + ".jpg";
            try (FileOutputStream stream = context.openFileOutput(id, Context.MODE_PRIVATE)) {
                if (!oriented.compress(Bitmap.CompressFormat.JPEG, 92, stream)) {
                    throw new IOException("Could not save this photo");
                }
            } catch (IOException error) {
                context.deleteFile(id);
                throw error;
            }
            return id;
        } finally {
            temporary.delete();
        }
    }

    private static Bitmap read(String path, int edge) {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(path, options);
        int size = Math.max(options.outWidth, options.outHeight);
        if (size <= 0) {
            return null;
        }
        options.inJustDecodeBounds = false;
        options.inSampleSize = 1;
        while (size / options.inSampleSize > edge * 1.5) {
            options.inSampleSize *= 2;
        }
        Bitmap decoded = BitmapFactory.decodeFile(path, options);
        if (decoded == null) {
            return null;
        }
        float scale = (float) edge / Math.max(decoded.getWidth(), decoded.getHeight());
        if (scale >= 1) {
            return decoded;
        }
        return Bitmap.createScaledBitmap(decoded, Math.max(1, Math.round(decoded.getWidth() * scale)),
            Math.max(1, Math.round(decoded.getHeight() * scale)), true);
    }

    private static Bitmap orient(Bitmap bitmap, String path) {
        int orientation;
        try {
            ExifInterface exif = new ExifInterface(path);
            orientation = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
        } catch (IOException missingExif) {
            return bitmap;
        }
        Matrix transform = new Matrix();
        switch (orientation) {
            case ExifInterface.ORIENTATION_FLIP_HORIZONTAL:
                transform.setScale(-1, 1);
                break;
            case ExifInterface.ORIENTATION_FLIP_VERTICAL:
                transform.setScale(1, -1);
                break;
            case ExifInterface.ORIENTATION_TRANSPOSE:
            case ExifInterface.ORIENTATION_ROTATE_90:
                transform.setRotate(90);
                break;
            case ExifInterface.ORIENTATION_ROTATE_180:
                transform.setRotate(180);
                break;
            case ExifInterface.ORIENTATION_TRANSVERSE:
            case ExifInterface.ORIENTATION_ROTATE_270:
                transform.setRotate(270);
                break;
            default:
                return bitmap;
        }
        if (orientation == ExifInterface.ORIENTATION_TRANSPOSE || orientation == ExifInterface.ORIENTATION_TRANSVERSE) {
            transform.postScale(-1, 1);
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.getWidth(), bitmap.getHeight(), transform, true);
    }

    static Bitmap render(Context context, String id, int strength, boolean bokeh) {
        Bitmap photo = read(context.getFileStreamPath(id).getPath(), strength == 0 ? PHOTO_EDGE : BLUR_EDGE);
        if (photo == null || strength == 0) {
            return photo;
        }
        int width = photo.getWidth();
        int height = photo.getHeight();
        int[] pixels = new int[width * height];
        int radius = Math.max(1, Math.round(Math.max(width, height) * strength / 1600f));
        photo.getPixels(pixels, 0, width, 0, 0, width, height);
        int[] result = PhotoBlur.render(pixels, width, height, radius, bokeh);
        return Bitmap.createBitmap(result, width, height, Bitmap.Config.ARGB_8888);
    }
}
