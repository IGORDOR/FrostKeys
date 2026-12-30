package dev.frostkeys.ime;

import android.content.Context;
import android.content.res.Configuration;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;

final class FrostColors {
    final boolean dark;
    final int surface, raised, text, muted, outline, primary, onPrimary, accent, onAccent;
    final int panelStart, panelEnd, key;

    FrostColors(Context context) {
        dark = (context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        surface = dynamic(context, dark ? android.R.color.system_neutral1_900
                : android.R.color.system_neutral1_10, dark ? 0xff16141d : 0xfffaf7ff);
        raised = dynamic(context, dark ? android.R.color.system_neutral2_800
                : android.R.color.system_neutral2_50, dark ? 0xff292633 : 0xffeee8f6);
        text = dynamic(context, dark ? android.R.color.system_neutral1_50
                : android.R.color.system_neutral1_900, dark ? 0xfff0eafa : 0xff201a2a);
        muted = dark ? 0xffccc4d9 : 0xff51495e;
        outline = dark ? 0xff514960 : 0xffd9cfe5;
        primary = dynamic(context, dark ? android.R.color.system_accent1_200
                : android.R.color.system_accent1_600, dark ? 0xffd3bcff : 0xff634496);
        onPrimary = dark ? 0xff23163c : Color.WHITE;
        accent = dynamic(context, dark ? android.R.color.system_accent2_700
                : android.R.color.system_accent2_100, dark ? 0xff483a61 : 0xffe6dcfa);
        onAccent = dark ? 0xfff0e4ff : 0xff322448;
        panelStart = mix(surface, accent, dark ? 0.30f : 0.35f);
        panelEnd = mix(raised, primary, dark ? 0.08f : 0.15f);
        key = withAlpha(dark ? mix(raised, text, 0.10f) : Color.WHITE, dark ? 179 : 183);
    }

    private static int dynamic(Context context, int id, int fallback) {
        return Build.VERSION.SDK_INT >= 31 ? context.getColor(id) : fallback;
    }

    private static int mix(int from, int to, float fraction) {
        return Color.rgb(
                Math.round(Color.red(from) + (Color.red(to) - Color.red(from)) * fraction),
                Math.round(Color.green(from) + (Color.green(to) - Color.green(from)) * fraction),
                Math.round(Color.blue(from) + (Color.blue(to) - Color.blue(from)) * fraction));
    }

    static int withAlpha(int color, int alpha) {
        return (color & 0x00ffffff) | (alpha << 24);
    }

    GradientDrawable frostedPanel(Context context, boolean blur) {
        // Only let the backdrop contribute color when Android can blur it.
        int opacity = dark ? 226 : 218;
        GradientDrawable panel = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[] {
                    withAlpha(mix(panelStart, Color.WHITE, dark ? 0.045f : 0.22f), blur ? opacity : 255),
                    withAlpha(surface, blur ? opacity - 6 : 255),
                    withAlpha(panelEnd, blur ? opacity + 6 : 255)
                });
        panel.setStroke(Math.max(1, dp(context, 0.6f)), withAlpha(Color.WHITE, dark ? 44 : 128));
        int radius = dp(context, 24);
        panel.setCornerRadii(new float[] {radius, radius, radius, radius, 0, 0, 0, 0});
        return panel;
    }

    static int dp(Context context, float value) {
        return Math.round(context.getResources().getDisplayMetrics().density * value);
    }

    static GradientDrawable shape(Context context, int color, float radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(context, radius));
        return shape;
    }

    RippleDrawable glassKey(Context context, int color, int ink, float radius) {
        int alpha = Color.alpha(color);
        int highlight = withAlpha(mix(color, Color.WHITE, dark ? 0.07f : 0.14f),
                Math.min(255, alpha + 16));
        int shade = withAlpha(mix(color, panelEnd, 0.14f), alpha - 10);
        GradientDrawable face = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[] {highlight, color, shade});
        face.setCornerRadius(dp(context, radius));
        int border = dark ? withAlpha(Color.WHITE, 32) : withAlpha(text, 104);
        face.setStroke(Math.max(1, dp(context, dark ? 0.5f : 1f)), border);
        return new RippleDrawable(ColorStateList.valueOf(withAlpha(ink, 64)),
                face, shape(context, Color.WHITE, radius));
    }

    static RippleDrawable ripple(Context context, int color, int ink, float radius) {
        return ripple(context, color, ink, radius, 36);
    }

    static RippleDrawable ripple(Context context, int color, int ink, float radius, int rippleAlpha) {
        return new RippleDrawable(ColorStateList.valueOf(withAlpha(ink, rippleAlpha)),
                shape(context, color, radius), shape(context, Color.WHITE, radius));
    }
}
