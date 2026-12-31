package dev.frostkeys.ime;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;

final class ThemePhoto extends Drawable {
    private static String cachedName;
    private static Bitmap cached;
    private final Bitmap image;
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final int tint;

    static synchronized Bitmap load(Context context, String name) {
        if (name.isEmpty()) return null;
        if (!name.equals(cachedName)) {
            cached = BitmapFactory.decodeFile(context.getFileStreamPath(name).getPath());
            cachedName = name;
        }
        return cached;
    }

    ThemePhoto(Bitmap image, int tint) {
        this.image = image;
        this.tint = tint;
    }

    @Override public void draw(Canvas canvas) {
        Rect bounds = getBounds();
        float scale = Math.max((float) bounds.width() / image.getWidth(),
                (float) bounds.height() / image.getHeight());
        if (scale <= 0) return;
        int save = canvas.save();
        canvas.clipRect(bounds);
        canvas.translate(bounds.exactCenterX(), bounds.exactCenterY());
        canvas.scale(scale, scale);
        canvas.drawBitmap(image, -image.getWidth() / 2f, -image.getHeight() / 2f, paint);
        canvas.drawColor(tint);
        canvas.restoreToCount(save);
    }

    @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); invalidateSelf(); }
    @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); invalidateSelf(); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
