package dev.frostkeys.ime;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Build;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

final class KeyboardThemes {
    static final String ACTIVE = "theme_active";
    static final String AUTO = "auto";
    static final String[] MODES = {AUTO, "light", "dark"};
    // Existing preset IDs retain their frosted appearance on upgrade.
    private static final List<String> PRESETS = Arrays.asList(
            "plain_auto", "plain_light", "plain_dark", AUTO, "light", "dark");

    private static String mode(String id) {
        return id.startsWith("plain_") ? id.substring(6) : id;
    }

    private static final String[] KEYS = {"palette", "theme_color", "keys_width", "keys_height", "keys_gap",
            "keys_font", "keys_corners", "theme_mode", "theme_glass", "theme_border",
            "theme_photo", "theme_shade", "theme_fill", "theme_enter_fill", "theme_language_fill", "theme_delete_fill", "theme_symbols_fill", "theme_suggestion_fill"};
    private final SharedPreferences prefs;
    private final Context context;

    KeyboardThemes(Context context) {
        this.context = context.getApplicationContext();
        prefs = context.getSharedPreferences("settings", 0);
        if (!prefs.contains(ACTIVE)) {
            boolean changed = !"SYSTEM".equals(prefs.getString("palette", "SYSTEM"))
                    || prefs.getInt("keys_width", 4) != 4 || prefs.getInt("keys_height", 100) != 100
                    || prefs.getInt("keys_gap", 6) != 6 || prefs.getInt("keys_font", 21) != 21
                    || prefs.getInt("keys_corners", 100) != 100;
            var edit = prefs.edit().putString(ACTIVE, changed ? "legacy" : AUTO);
            if (changed) edit.putString("name.legacy", context.getString(R.string.my_theme));
            edit.apply();
        }
    }

    String active() { return prefs.getString(ACTIVE, AUTO); }
    boolean custom(String id) { return prefs.contains("name." + id); }
    String name(String id) {
        int i = PRESETS.indexOf(id);
        return i >= 0 ? context.getResources().getStringArray(R.array.theme_presets)[i]
                : prefs.getString("name." + id, "");
    }

    List<String> ids() {
        List<String> ids = new ArrayList<>(PRESETS);
        for (String key : prefs.getAll().keySet()) if (key.startsWith("name.")) ids.add(key.substring(5));
        ids.subList(PRESETS.size(), ids.size()).sort((a,b) -> name(a).compareToIgnoreCase(name(b)));
        return ids;
    }

    private static void copy(SharedPreferences.Editor edit, String key, Object value) {
        if (value instanceof Integer i) edit.putInt(key, i);
        else if (value instanceof Boolean b) edit.putBoolean(key, b);
        else if (value instanceof String s) edit.putString(key, s);
        else edit.remove(key);
    }

    // Only the active theme occupies the original settings keys. Switch in one edit.
    void select(String id) {
        String old = active();
        if (id.equals(old)) return;
        var all = prefs.getAll();
        var edit = prefs.edit();
        for (String key : KEYS) {
            if (custom(old)) copy(edit, old + "." + key, all.get(key));
            copy(edit, key, all.get(id + "." + key));
        }
        if (PRESETS.contains(id)) {
            edit.putString("theme_mode", mode(id));
            edit.putBoolean("theme_glass", !id.startsWith("plain_"));
        }
        edit.putString(ACTIVE, id).apply();
    }

    int swatch(String id, int system) {
        String prefix = active().equals(id) ? "" : id + ".";
        var palette = FrostColors.Palette.valueOf(prefs.getString(prefix + "palette", "SYSTEM"));
        if (palette == FrostColors.Palette.CUSTOM) return prefs.getInt(prefix + "theme_color", palette.color);
        if (palette != FrostColors.Palette.SYSTEM) return palette.color;
        return switch (prefs.getString(prefix + "theme_mode", mode(id))) {
            case "dark" -> 0xff24232b;
            case "light" -> 0xfffaf8ff;
            default -> system;
        };
    }

    void create(String name) {
        String id = UUID.randomUUID().toString();
        var edit = prefs.edit().putString("name." + id, name);
        var all = prefs.getAll();
        for (String key : KEYS) {
            if (!key.equals("theme_photo")) copy(edit, id + "." + key, all.get(key));
        }
        edit.apply();
        select(id);
    }

    void rename(String id, String name) {
        if (custom(id)) prefs.edit().putString("name." + id, name).apply();
    }

    void delete(String id) {
        if (!custom(id)) return;
        if (active().equals(id)) select(AUTO);
        String photo = prefs.getString(id + ".theme_photo", "");
        var edit = prefs.edit().remove("name." + id);
        for (String key : KEYS) edit.remove(id + "." + key);
        edit.apply();
        if (!photo.isEmpty()) context.deleteFile(photo);
    }

    void setPhoto(String id, String file) {
        if (!custom(id)) {
            if (!file.isEmpty()) context.deleteFile(file);
            return;
        }
        String key = active().equals(id) ? "theme_photo" : id + ".theme_photo";
        String old = prefs.getString(key, "");
        prefs.edit().putString(key, file).apply();
        if (!old.isEmpty() && !old.equals(file)) context.deleteFile(old);
    }

    String importPhoto(Uri uri) throws IOException {
        var resolver = context.getContentResolver();
        Bitmap image;
        if (Build.VERSION.SDK_INT >= 28) {
            image = android.graphics.ImageDecoder.decodeBitmap(
                    android.graphics.ImageDecoder.createSource(resolver, uri), (decoder, info, source) -> {
                int w = info.getSize().getWidth(), h = info.getSize().getHeight();
                float scale = Math.min(1f, 1600f / Math.max(w, h));
                decoder.setTargetSize(Math.max(1, Math.round(w * scale)), Math.max(1, Math.round(h * scale)));
                decoder.setAllocator(android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE);
            });
        } else {
            var options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            try (var stream = resolver.openInputStream(uri)) { BitmapFactory.decodeStream(stream, null, options); }
            options.inJustDecodeBounds = false;
            options.inSampleSize = 1;
            while (Math.max(options.outWidth, options.outHeight) / options.inSampleSize > 1600)
                options.inSampleSize *= 2;
            try (var stream = resolver.openInputStream(uri)) { image = BitmapFactory.decodeStream(stream, null, options); }
        }
        if (image == null) throw new IOException();
        File file = File.createTempFile("theme", ".jpg", context.getFilesDir());
        try (FileOutputStream out = new FileOutputStream(file)) {
            if (!image.compress(Bitmap.CompressFormat.JPEG, 92, out)) throw new IOException();
        } catch (IOException error) {
            file.delete();
            throw error;
        } finally { image.recycle(); }
        return file.getName();
    }
}
