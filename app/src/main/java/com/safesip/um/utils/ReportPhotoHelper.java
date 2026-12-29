
package com.safesip.um.utils;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.net.Uri;

import androidx.core.content.FileProvider;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;

public final class ReportPhotoHelper {

    public static final int MAX_PHOTO_BYTES = 150 * 1024;

    private static final int MAX_IMAGE_DIMENSION = 1280;

    private ReportPhotoHelper() {
    }

    // Create a temporary file for camera capture.
    public static File createCameraFile(Context context)
            throws IOException {

        File directory = new File(
                context.getCacheDir(),
                "report_photos"
        );

        if (!directory.exists() && !directory.mkdirs()) {
            throw new IOException(
                    "Unable to create photo directory."
            );
        }

        return File.createTempFile(
                "station_",
                ".jpg",
                directory
        );
    }

    // Generate a secure URI for the external camera app.
    public static Uri getCameraUri(
            Context context,
            File file
    ) {

        return FileProvider.getUriForFile(
                context,
                context.getPackageName() + ".fileprovider",
                file
        );
    }

    // Decode and compress a selected photo.
    public static byte[] compressPhoto(
            Context context,
            Uri uri
    ) throws IOException {

        BitmapFactory.Options bounds =
                new BitmapFactory.Options();

        bounds.inJustDecodeBounds = true;

        try (InputStream input =
                     context.getContentResolver()
                             .openInputStream(uri)) {

            if (input == null) {
                throw new IOException("Unable to open photo.");
            }

            BitmapFactory.decodeStream(
                    input,
                    null,
                    bounds
            );
        }

        if (bounds.outWidth <= 0 ||
                bounds.outHeight <= 0) {

            throw new IOException(
                    "The selected file is not a valid image."
            );
        }

        int sampleSize = 1;

        while (Math.max(
                bounds.outWidth / sampleSize,
                bounds.outHeight / sampleSize
        ) > MAX_IMAGE_DIMENSION) {

            sampleSize *= 2;
        }

        BitmapFactory.Options options =
                new BitmapFactory.Options();

        options.inSampleSize = sampleSize;

        Bitmap bitmap;

        try (InputStream input =
                     context.getContentResolver()
                             .openInputStream(uri)) {

            if (input == null) {
                throw new IOException("Unable to read photo.");
            }

            bitmap = BitmapFactory.decodeStream(
                    input,
                    null,
                    options
            );
        }

        if (bitmap == null) {
            throw new IOException("Unable to decode photo.");
        }

        try {

            Bitmap corrected =
                    correctOrientation(context, uri, bitmap);

            if (corrected != bitmap) {
                bitmap.recycle();
                bitmap = corrected;
            }

            while (true) {

                for (int quality = 90;
                     quality >= 30;
                     quality -= 10) {

                    ByteArrayOutputStream output =
                            new ByteArrayOutputStream();

                    boolean compressed = bitmap.compress(
                            Bitmap.CompressFormat.JPEG,
                            quality,
                            output
                    );

                    if (!compressed) {
                        throw new IOException(
                                "Unable to compress photo."
                        );
                    }

                    byte[] photoBytes = output.toByteArray();

                    if (photoBytes.length > 0 &&
                            photoBytes.length <= MAX_PHOTO_BYTES) {
                        return photoBytes;
                    }
                }

                int newWidth = Math.max(
                        1,
                        Math.round(bitmap.getWidth() * 0.75f)
                );

                int newHeight = Math.max(
                        1,
                        Math.round(bitmap.getHeight() * 0.75f)
                );

                if (newWidth == bitmap.getWidth() &&
                        newHeight == bitmap.getHeight()) {

                    throw new IOException(
                            "Photo could not be compressed."
                    );
                }

                Bitmap resized = Bitmap.createScaledBitmap(
                        bitmap,
                        newWidth,
                        newHeight,
                        true
                );

                if (resized != bitmap) {
                    bitmap.recycle();
                    bitmap = resized;
                }
            }

        } finally {
            bitmap.recycle();
        }
    }

    // Correct camera rotation and mirrored orientations.
    private static Bitmap correctOrientation(
            Context context,
            Uri uri,
            Bitmap bitmap
    ) {

        int orientation;

        try (InputStream input =
                     context.getContentResolver()
                             .openInputStream(uri)) {

            if (input == null) {
                return bitmap;
            }

            ExifInterface exif = new ExifInterface(input);

            orientation = exif.getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
            );

        } catch (IOException | RuntimeException error) {
            return bitmap;
        }

        Matrix matrix = new Matrix();

        switch (orientation) {

            case ExifInterface.ORIENTATION_FLIP_HORIZONTAL:
                matrix.setScale(-1f, 1f);
                break;

            case ExifInterface.ORIENTATION_ROTATE_180:
                matrix.setRotate(180f);
                break;

            case ExifInterface.ORIENTATION_FLIP_VERTICAL:
                matrix.setScale(1f, -1f);
                break;

            case ExifInterface.ORIENTATION_TRANSPOSE:
                matrix.setRotate(90f);
                matrix.postScale(-1f, 1f);
                break;

            case ExifInterface.ORIENTATION_ROTATE_90:
                matrix.setRotate(90f);                break;

            case ExifInterface.ORIENTATION_TRANSVERSE:
                matrix.setRotate(-90f);
                matrix.postScale(-1f, 1f);
                break;

            case ExifInterface.ORIENTATION_ROTATE_270:
                matrix.setRotate(270f);
                break;

            default:
                return bitmap;
        }

        return Bitmap.createBitmap(
                bitmap,
                0,
                0,
                bitmap.getWidth(),
                bitmap.getHeight(),
                matrix,
                true
        );
    }
}
