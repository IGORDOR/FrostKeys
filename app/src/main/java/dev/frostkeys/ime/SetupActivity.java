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

public final class SetupActivity extends Activity {
    private FrostColors colors;
    private InputMethodManager keyboardManager;
    private TextView status;
    private TextView enableButton;
    private TextView pickerButton;

    @Override public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        colors = new FrostColors(this);
        keyboardManager = getSystemService(InputMethodManager.class);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.setBackgroundColor(colors.surface);

        LinearLayout shell = column();
        shell.setGravity(Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        shell.setPadding(dp(20), dp(18), dp(20), dp(32));
        scroll.addView(shell);

        LinearLayout page = column();
        int maxWidth = Math.max(dp(240), getResources().getDisplayMetrics().widthPixels - dp(40));
        shell.addView(page, new LinearLayout.LayoutParams(Math.min(dp(540), maxWidth), -2));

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

        LinearLayout setup = section(page, getResources().getString(R.string.setup));
        enableButton = button(getResources().getString(R.string.enable_in_android), false, view ->
                startActivity(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)));
        pickerButton = button(getResources().getString(R.string.select_frost_keys), true, view -> keyboardManager.showInputMethodPicker());
        add(setup, enableButton, 11);
        add(setup, pickerButton, 8);

        LinearLayout appearance = section(page, getResources().getString(R.string.appearance));
        MaterialPreferenceSwitch blur = preferenceSwitch(getResources().getString(R.string.background_blur), "blur", true);
        blur.setEnabled(Build.VERSION.SDK_INT >= 31);
        add(appearance, blur, 2);
        add(appearance, text(Build.VERSION.SDK_INT >= 31
                ? getResources().getString(R.string.blur_adds_a_frosted_effect_to_the_tr)
                : getResources().getString(R.string.the_keyboard_uses_a_translucent_back),
                13, colors.muted, false), 0);
        addSlider(appearance, getResources().getString(R.string.background_transparency), FrostColors.TRANSPARENCY_PREF,
                0, 100, FrostColors.DEFAULT_TRANSPARENCY, "%");

        LinearLayout keys = section(page, getResources().getString(R.string.key_size));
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

        LinearLayout feedback = section(page, getResources().getString(R.string.haptic_feedback));
        add(feedback, preferenceSwitch(getResources().getString(R.string.vibrate_on_keypress), "key_vibration", false), 2);

        LinearLayout practice = section(page, getResources().getString(R.string.typing_test));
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
        page.setFocusableInTouchMode(true);
        page.requestFocus();
        setContentView(scroll);
        configureInsets(scroll);
        scroll.requestApplyInsets();
    }

    @SuppressWarnings("deprecation")
    private void configureInsets(ScrollView scroll) {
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
            scroll.setOnApplyWindowInsetsListener((view, insets) -> {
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
        refreshStatus();
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused && status != null) refreshStatus();
    }

    private void refreshStatus() {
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
        status.setText(selected ? getResources().getString(R.string.active) : enabled ? getResources().getString(R.string.ready_to_select) : getResources().getString(R.string.setup_required));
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

    private LinearLayout section(LinearLayout page, String title) {
        LinearLayout card = column();
        card.setPadding(dp(17), dp(14), dp(17), dp(16));
        card.setBackground(FrostColors.shape(this, colors.raised, 24));
        add(page, card, 12);
        TextView heading = text(title, 18, colors.text, true);
        if (Build.VERSION.SDK_INT >= 28) heading.setAccessibilityHeading(true);
        add(card, heading, 0);
        return card;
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
