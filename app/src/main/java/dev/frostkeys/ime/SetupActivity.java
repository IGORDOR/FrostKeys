package dev.frostkeys.ime;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

public class SetupActivity extends Activity {
    private FrostColors colors;
    private static final int[] SECTIONS = {R.string.setup, R.string.appearance,
            R.string.sound_settings, R.string.accessibility, R.string.about, R.string.typing_test};

    public static final class Section extends SetupActivity {}
    private InputMethodManager keyboardManager;
    private TextView status;
    private TextView enableButton;
    private TextView pickerButton;

    @Override public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        colors = new FrostColors(this);
        keyboardManager = getSystemService(InputMethodManager.class);

        LinearLayout root = column();
        root.setBackgroundColor(colors.surface);
        root.setGravity(Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        int width = Math.min(dp(540), getResources().getDisplayMetrics().widthPixels - dp(40));
        LinearLayout page = column();
        ScrollView scroll = new ScrollView(this);
        scroll.setId(android.R.id.list);
        scroll.setFillViewport(true);
        page.setPadding(0, this instanceof Section ? 0 : dp(18), 0, dp(32));
        scroll.addView(page);

        if (this instanceof Section) {
            int index = getIntent().getIntExtra("section", -1);
            if (index < 0 || index >= SECTIONS.length) {
                finish();
                return;
            }
            String title = getString(SECTIONS[index]);
            setTitle(title);
            android.widget.ImageButton back = new android.widget.ImageButton(this);
            back.setImageResource(R.drawable.ic_back);
            back.setColorFilter(colors.text);
            back.setContentDescription(getString(R.string.navigate_back));
            back.setBackground(FrostColors.ripple(this, colors.raised, colors.text, 24));
            back.setOnClickListener(v -> finish());
            // The navigation bar stays outside the scrolling settings viewport.
            LinearLayout header = column();
            header.setPadding(0, dp(18), 0, dp(12));
            header.addView(back, new LinearLayout.LayoutParams(dp(48), dp(48)));
            root.addView(header, new LinearLayout.LayoutParams(width, -2));
            TextView heading = text(title, 28, colors.text, true);
            if (Build.VERSION.SDK_INT >= 28) heading.setAccessibilityHeading(true);
            add(page, heading, 0);
            int section = SECTIONS[index];
            if (section == R.string.setup) buildSetup(page);
            else if (section == R.string.appearance) buildKeys(page);
            else if (section == R.string.sound_settings) buildFeedback(page);
            else if (section == R.string.accessibility) buildAccess(page);
            else if (section == R.string.about) buildAbout(page);
            else buildPractice(page);
        } else {
            buildMenu(page);
        }
        page.setFocusableInTouchMode(true);
        page.requestFocus();
        root.addView(scroll, new LinearLayout.LayoutParams(width, 0, 1));
        setContentView(root);
        configureInsets(root);
        root.requestApplyInsets();
    }

    private void buildMenu(LinearLayout page) {
        LinearLayout hero = column();
        hero.setPadding(dp(21), dp(19), dp(21), dp(22));
        GradientDrawable gradient = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[] {colors.panelStart, colors.panelEnd});
        gradient.setCornerRadius(dp(28));
        hero.setBackground(gradient);
        add(page, hero, 0);

        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.ic_frost);
        hero.addView(logo, new LinearLayout.LayoutParams(dp(54), dp(54)));
        TextView title = text(getString(R.string.app_name), 36, colors.text, true);
        if (Build.VERSION.SDK_INT >= 28) title.setAccessibilityHeading(true);
        add(hero, title, 8);
        add(hero, text(getResources().getString(R.string.a_keyboard_with_a_frosted_glass_back), 15, colors.muted, false), 3);
        status = text("", 13, colors.onAccent, true);
        status.setGravity(Gravity.CENTER);
        status.setPadding(dp(12), dp(6), dp(12), dp(6));
        status.setBackground(FrostColors.shape(this, colors.accent, 20));
        LinearLayout.LayoutParams statusParams = new LinearLayout.LayoutParams(-2, -2);
        statusParams.topMargin = dp(15);
        hero.addView(status, statusParams);

        int[] icons = {R.drawable.ic_keyboard, R.drawable.ic_palette, R.drawable.ic_speaker,
                R.drawable.ic_access, R.drawable.ic_info, R.drawable.ic_edit};
        int[] tints = {0xff96dcff, 0xffffc686, 0xffffafd6, 0xffa4ebca, 0xffcbbaff, 0xff99dbed};
        String[] summaries = getResources().getStringArray(R.array.section_summaries);
        for (int i = 0; i < SECTIONS.length; i++) {
            int index = i;
            boolean first = i % 2 == 0;
            LinearLayout item = new LinearLayout(this);
            item.setGravity(Gravity.CENTER_VERTICAL);
            item.setMinimumHeight(dp(74));
            item.setPaddingRelative(dp(14), dp(12), dp(12), dp(12));
            float top = dp(first ? 24 : 5);
            float bottom = dp(first ? 5 : 24);
            GradientDrawable face = FrostColors.shape(this, colors.raised, 0);
            face.setCornerRadii(new float[]{top, top, top, top, bottom, bottom, bottom, bottom});
            face.setStroke(dp(1), FrostColors.withAlpha(colors.text, colors.dark ? 57 : 64));
            item.setBackground(FrostColors.animations(this)
                    ? new android.graphics.drawable.RippleDrawable(
                            ColorStateList.valueOf(FrostColors.withAlpha(colors.text, 36)), face, null)
                    : face);

            ImageView icon = new ImageView(this);
            icon.setImageResource(icons[i]);
            icon.setColorFilter(0xff21232b);
            icon.setBackground(FrostColors.shape(this, tints[i], 20));
            icon.setScaleType(ImageView.ScaleType.CENTER);
            item.addView(icon, new LinearLayout.LayoutParams(dp(40), dp(40)));

            LinearLayout labels = column();
            labels.setPaddingRelative(dp(14), 0, dp(6), 0);
            add(labels, text(getString(SECTIONS[i]), 16, colors.text, true), 0);
            add(labels, text(summaries[i], 13, colors.muted, false), 3);
            item.addView(labels, new LinearLayout.LayoutParams(0, -2, 1));
            ImageView arrow = new ImageView(this);
            arrow.setImageResource(R.drawable.ic_forward);
            arrow.setColorFilter(colors.text);
            item.addView(arrow, new LinearLayout.LayoutParams(dp(22), dp(22)));
            item.setFocusable(true);
            item.setOnClickListener(v -> startActivity(new Intent(this, Section.class)
                    .putExtra("section", index)));
            add(page, item, first ? 14 : 3);
        }
    }

    private void buildSetup(LinearLayout setup) {
        enableButton = button(getResources().getString(R.string.enable_in_android), false, view ->
                startActivity(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)));
        pickerButton = button(getResources().getString(R.string.select_frost_keys), true, view -> keyboardManager.showInputMethodPicker());
        add(setup, enableButton, 11);
        add(setup, pickerButton, 8);
    }

    private void buildKeys(LinearLayout keys) {
        add(keys, preferenceSwitch(getString(R.string.number_row), "keys_number_row", false), 12);
        add(keys, text(getString(R.string.color_theme), 16, colors.text, true), 12);
        addPalettes(keys);
        add(keys, text(getString(R.string.key_size), 16, colors.text, true), 18);
        Runnable width = addSlider(keys, getResources().getString(R.string.key_width), "keys_width", 0, 8, 4, "/8");
        Runnable height = addSlider(keys, getResources().getString(R.string.row_height), "keys_height", 85, 125, 100, "%");
        Runnable gap = addSlider(keys, getResources().getString(R.string.row_spacing), "keys_gap", 0, 10, 6, " dp");
        Runnable font = addSlider(keys, getResources().getString(R.string.letter_and_number_size), "keys_font", 15, 27, 21, " sp");
        Runnable corners = addSlider(keys, getResources().getString(R.string.corner_radius), "keys_corners", 0, 180, 100, "%");
        add(keys, button(getResources().getString(R.string.reset_sizes), false, view -> {
            for (Runnable reset : new Runnable[]{width, height, gap, font, corners}) {
                reset.run();
            }
        }), 8);
    }

    private void buildFeedback(LinearLayout feedback) {
        add(feedback, preferenceSwitch(getString(R.string.key_sound), "key_sound", false), 2);
        add(feedback, preferenceSwitch(getResources().getString(R.string.vibrate_on_keypress), "key_vibration", false), 2);
    }

    private void buildAccess(LinearLayout access) {
        add(access, preferenceSwitch(getString(R.string.disable_motion), "disable_motion", false), 2);
    }

    private void buildAbout(LinearLayout about) {
        try {
            String version = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
            add(about, text("Frost Keys " + version, 17, colors.text, true), 12);
        } catch (android.content.pm.PackageManager.NameNotFoundException impossible) {
            throw new IllegalStateException(impossible);
        }
        add(about, text(getString(R.string.about_details), 15, colors.muted, false), 8);
        add(about, button("GitHub", false, v -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://github.com/IGORDOR/FrostKeys")));
            } catch (android.content.ActivityNotFoundException ignored) {
                android.widget.Toast.makeText(this, "github.com/IGORDOR/FrostKeys", android.widget.Toast.LENGTH_LONG).show();
            }
        }), 12);
    }

    private void buildPractice(LinearLayout practice) {
        EditText field = new EditText(this);
        field.setTextColor(colors.text);
        field.setHintTextColor(colors.muted);
        field.setHint(getResources().getString(R.string.type_something));
        field.setTextSize(16);
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        field.setImeOptions(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
                | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        field.setSaveEnabled(false);
        field.setMinHeight(dp(57));
        field.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        field.setPadding(dp(14), dp(10), dp(14), dp(10));
        GradientDrawable inputBackground = FrostColors.shape(this, colors.surface, 15);
        inputBackground.setStroke(dp(1), colors.outline);
        field.setBackground(inputBackground);
        add(practice, field, 12);
    }

    @SuppressWarnings("deprecation")
    private void configureInsets(View root) {
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            getWindow().setStatusBarColor(Color.TRANSPARENT);
            getWindow().setNavigationBarColor(Color.TRANSPARENT);
            getWindow().setNavigationBarContrastEnforced(false);
            var controller = getWindow().getInsetsController();
            if (controller != null) {
                int lightBars = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                        | android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                controller.setSystemBarsAppearance(colors.dark ? 0 : lightBars, lightBars);
            }
            root.setOnApplyWindowInsetsListener((view, insets) -> {
                var bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                var ime = insets.getInsets(WindowInsets.Type.ime());
                view.setPadding(bars.left, bars.top, bars.right, Math.max(bars.bottom, ime.bottom));
                return insets;
            });
        } else {
            getWindow().setStatusBarColor(colors.surface);
            getWindow().setNavigationBarColor(colors.surface);
            int flags = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            if (Build.VERSION.SDK_INT >= 26) flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            getWindow().getDecorView().setSystemUiVisibility(colors.dark ? 0 : flags);
        }
    }

    @Override public void onResume() {
        super.onResume();
        if (colors.palette != new FrostColors(this).palette) {
            recreate();
            return;
        }
        refreshStatus();
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused) refreshStatus();
    }

    private void refreshStatus() {
        if (status == null && enableButton == null) return;
        ComponentName service = new ComponentName(this, FrostInputService.class);
        boolean selected = isSelected(service);
        boolean enabled = false;
        for (InputMethodInfo input : keyboardManager.getEnabledInputMethodList()) {
            if (service.equals(input.getComponent())) {
                enabled = true;
                break;
            }
        }
        enabled |= selected;
        if (status != null) status.setText(selected ? getResources().getString(R.string.active) : enabled ? getResources().getString(R.string.ready_to_select) : getResources().getString(R.string.setup_required));
        if (enableButton == null) return;
        enableButton.setVisibility(enabled ? View.GONE : View.VISIBLE);
        pickerButton.setEnabled(enabled);
        pickerButton.setAlpha(enabled ? 1f : 0.53f);
        pickerButton.setText(selected ? getResources().getString(R.string.switch_keyboard) : getResources().getString(R.string.select_frost_keys));
    }

    private boolean isSelected(ComponentName service) {
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                InputMethodInfo current = keyboardManager.getCurrentInputMethodInfo();
                return current != null && service.equals(current.getComponent());
            }
            String id = Settings.Secure.getString(getContentResolver(), Settings.Secure.DEFAULT_INPUT_METHOD);
            return id != null && service.equals(ComponentName.unflattenFromString(id));
        } catch (SecurityException unavailable) {
            return false;
        }
    }

    private Runnable addSlider(LinearLayout appearance, String title, String key,
            int min, int max, int initial, String unit) {
        var preferences = getSharedPreferences("settings", MODE_PRIVATE);
        TextView value = text("", 15, colors.text, true);
        SeekBar slider = new SeekBar(this);
        slider.setMin(min);
        slider.setMax(max);
        slider.setProgress(preferences.getInt(key, initial));
        slider.setMinHeight(dp(44));
        slider.setContentDescription(title);
        slider.setThumbTintList(ColorStateList.valueOf(colors.primary));
        slider.setProgressTintList(ColorStateList.valueOf(colors.primary));
        slider.setProgressBackgroundTintList(ColorStateList.valueOf(colors.outline));
        value.setText(title + " · " + slider.getProgress() + unit);
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                value.setText(title + " · " + progress + unit);
                if (fromUser) preferences.edit().putInt(key, progress).apply();
            }

            @Override public void onStartTrackingTouch(SeekBar bar) {}

            @Override public void onStopTrackingTouch(SeekBar bar) {}
        });
        add(appearance, value, 14);
        add(appearance, slider, 1);
        return () -> {
            preferences.edit().remove(key).apply();
            slider.setProgress(initial);
        };
    }

    private MaterialPreferenceSwitch preferenceSwitch(String title, String key, boolean defaultValue) {
        MaterialPreferenceSwitch control = new MaterialPreferenceSwitch(this, colors);
        control.setText(title);
        var preferences = getSharedPreferences("settings", MODE_PRIVATE);
        control.setChecked(preferences.getBoolean(key, defaultValue));
        control.setOnCheckedChangeListener((view, enabled) ->
                preferences.edit().putBoolean(key, enabled).apply());
        return control;
    }

    private void addPalettes(LinearLayout parent) {
        String[] names = getResources().getStringArray(R.array.palette_names);
        for (FrostColors.Palette option : FrostColors.Palette.values()) {
            boolean selected = colors.palette == option;
            android.widget.RadioButton item = new android.widget.RadioButton(this);
            item.setChecked(selected);
            item.setText(names[option.ordinal()]);
            item.setTextColor(colors.text);
            item.setTextSize(15);
            item.setMinHeight(dp(48));
            item.setPaddingRelative(dp(8), 0, dp(12), 0);
            item.setButtonTintList(android.content.res.ColorStateList.valueOf(colors.primary));
            if (selected) item.setBackground(FrostColors.shape(this, colors.accent, 16));
            android.graphics.drawable.Drawable swatch;
            if (option == FrostColors.Palette.SYSTEM) {
                swatch = getDrawable(R.drawable.ic_android).mutate();
                swatch.setTint(colors.dark ? 0xff77e3ae : 0xff126442);
            } else {
                GradientDrawable dot = FrostColors.shape(this, option.color, 14);
                dot.setSize(dp(26), dp(26));
                dot.setStroke(dp(1), colors.outline);
                swatch = dot;
            }
            item.setCompoundDrawablesRelativeWithIntrinsicBounds(null, null, swatch, null);
            item.setOnClickListener(v -> {
                if (selected) return;
                getSharedPreferences("settings", MODE_PRIVATE).edit().putString("palette", option.name()).apply();
                recreate();
            });
            add(parent, item, 3);
        }
    }

    private TextView button(String title, boolean filled, View.OnClickListener action) {
        int ink = filled ? colors.onPrimary : colors.onAccent;
        TextView view = text(title, 15, ink, true);
        view.setGravity(Gravity.CENTER);
        view.setMinHeight(dp(48));
        view.setBackground(FrostColors.ripple(this, filled ? colors.primary : colors.accent, ink, 24));
        view.setFocusable(true);
        view.setOnClickListener(action);
        return view;
    }

    private TextView text(String value, int size, int color, boolean medium) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setTypeface(Typeface.create(medium ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL));
        return view;
    }

    private void add(LinearLayout parent, View child, int margin) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(margin);
        parent.addView(child, params);
    }

    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private int dp(float value) {
        return FrostColors.dp(this, value);
    }
}
