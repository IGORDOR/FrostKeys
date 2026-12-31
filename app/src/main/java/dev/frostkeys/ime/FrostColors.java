package dev.frostkeys.ime;

import android.content.Context;
import android.content.res.Configuration;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;

final class FrostColors {
    enum Palette {
        SYSTEM(0), OCEAN(0xff1956ad), FOREST(0xff126653), VIOLET(0xff7041a0),
        ROSE(0xffa02e60), AMBER(0xff904608), CUSTOM(0xff6750a4);

        final int color;
        Palette(int color) { this.color = color; }
    }

    static boolean animations(Context context) {
        return android.animation.ValueAnimator.areAnimatorsEnabled()
                && !context.getSharedPreferences("settings", 0).getBoolean("disable_motion", false);
    }

    final Palette keyboardPalette;
    final int keyboardSeed;
    final boolean dark, glass, borders, fillKeys, fillEnter, fillLanguage, fillDelete, fillSymbols, fillSuggestions;
    final int surface, raised, text, muted, outline, primary, onPrimary, accent, onAccent;
    final int panelStart, panelEnd, key;

    FrostColors(Context context) {
        var prefs = context.getSharedPreferences("settings", 0);
        glass = prefs.getBoolean("theme_glass", true);
        borders = prefs.getBoolean("theme_border", true);
        fillKeys = prefs.getBoolean("theme_fill", true);
        fillSymbols = prefs.getBoolean("theme_symbols_fill", fillKeys);
        fillDelete = prefs.getBoolean("theme_delete_fill", fillKeys);
        fillLanguage = prefs.getBoolean("theme_language_fill", fillKeys);
        fillEnter = prefs.getBoolean("theme_enter_fill", fillKeys);
        fillSuggestions = prefs.getBoolean("theme_suggestion_fill", true);
        boolean keyboard = context instanceof FrostInputService;
        String mode = keyboard ? prefs.getString("theme_mode", "auto") : "auto";
        dark = mode.equals("dark") || mode.equals("auto") && (context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        keyboardPalette = Palette.valueOf(prefs.getString("palette", Palette.SYSTEM.name()));
        keyboardSeed = keyboardPalette == Palette.CUSTOM
                ? prefs.getInt("theme_color", keyboardPalette.color) : keyboardPalette.color;
        // The editor displays the saved swatch but uses Android colors for its own controls.
        Palette palette = keyboard ? keyboardPalette : Palette.SYSTEM;
        int seed = keyboardSeed;
        surface = palette != Palette.SYSTEM
                ? mix(dark ? 0xff16161a : 0xfffcfcfe, seed, 0.06f)
                : dynamic(context, dark ? android.R.color.system_neutral1_900
                : android.R.color.system_neutral1_10, dark ? 0xff16141d : 0xfffaf7ff);
        raised = palette != Palette.SYSTEM ? mix(surface, dark ? Color.WHITE : seed, 0.07f) : dynamic(context, dark ? android.R.color.system_neutral2_800
                : android.R.color.system_neutral2_50, dark ? 0xff292633 : 0xffeee8f6);
        text = palette != Palette.SYSTEM ? (dark ? 0xfff6f5fb : 0xff1a1921) : dynamic(context, dark ? android.R.color.system_neutral1_50
                : android.R.color.system_neutral1_900, dark ? 0xfff0eafa : 0xff201a2a);
        muted = dark ? 0xffccc4d9 : 0xff51495e;
        outline = dark ? 0xff514960 : 0xffd9cfe5;
        primary = palette == Palette.CUSTOM ? seed
                : palette != Palette.SYSTEM
                ? (dark ? mix(seed, Color.WHITE, 0.66f) : seed)
                : dynamic(context, dark ? android.R.color.system_accent1_200
                : android.R.color.system_accent1_600, dark ? 0xffd3bcff : 0xff634496);
        onPrimary = palette == Palette.CUSTOM ? (Color.luminance(primary) > 0.18f ? Color.BLACK : Color.WHITE)
                : dark ? 0xff23163c : Color.WHITE;
        accent = palette != Palette.SYSTEM
                ? mix(surface, primary, dark ? 0.27f : 0.18f)
                : dynamic(context, dark ? android.R.color.system_accent2_700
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

    Drawable glassKey(Context context, int color, int ink, float radius, boolean filled) {
        // Borderless keys share one flat surface, including action keys.
        if (!borders) return ripple(context, filled ? (glass ? key : withAlpha(key, 255))
                : Color.TRANSPARENT, ink, radius, 64);
        int alpha = Color.alpha(color);
        int highlight = withAlpha(mix(color, Color.WHITE, dark ? 0.07f : 0.14f),
                Math.min(255, alpha + 16));
        int shade = withAlpha(mix(color, panelEnd, 0.14f), alpha - 10);
        GradientDrawable face = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[] {highlight, color, shade});
        if (!glass) face.setColor(withAlpha(color, 255));
        if (!filled) face.setColor(Color.TRANSPARENT);
        face.setCornerRadius(dp(context, radius));
        int border = dark ? withAlpha(Color.WHITE, 32) : withAlpha(text, 104);
        face.setStroke(Math.max(1, dp(context, dark ? 0.5f : 1f)), border);
        if (!animations(context)) return face;
        return new RippleDrawable(ColorStateList.valueOf(withAlpha(ink, 64)),
                face, shape(context, Color.WHITE, radius));
    }

    static Drawable ripple(Context context, int color, int ink, float radius) {
        return ripple(context, color, ink, radius, 36);
    }

    static Drawable ripple(Context context, int color, int ink, float radius, int rippleAlpha) {
        if (!animations(context)) return shape(context, color, radius);
        return new RippleDrawable(ColorStateList.valueOf(withAlpha(ink, rippleAlpha)),
                shape(context, color, radius), shape(context, Color.WHITE, radius));
    }
}
