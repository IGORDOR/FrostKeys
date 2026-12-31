package dev.frostkeys.ime;

import android.app.Activity;
import android.app.Dialog;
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
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import java.util.Collections;
import java.util.Set;
import java.util.TreeSet;

public class SetupActivity extends Activity {
    private FrostColors colors;
    private static final int[] SECTIONS = {R.string.appearance,
            R.string.sound_settings, R.string.dictionary, R.string.accessibility, R.string.about};

    public static final class Section extends SetupActivity {}
    private InputMethodManager keyboardManager;
    private TextView status;
    private ImageButton previewButton;
    private LinearLayout home;
    private int displayedStep = -1;
    private static final String SETUP_COMPLETE = "setup_complete";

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
        page.setPadding(0, this instanceof Section ? 0 : dp(18), 0, dp(96));
        scroll.addView(page);
        previewButton = createPreviewButton();

        if (this instanceof Section) {
            int index = getIntent().getIntExtra("section", -1);
            boolean toolbar = getIntent().getBooleanExtra("toolbar", false);
            if (!toolbar && (index < 0 || index >= SECTIONS.length)) {
                finish();
                return;
            }
            int section = toolbar ? R.string.toolbar_title : SECTIONS[index];
            String title = getString(section);
            setTitle(title);
            ImageButton back = new ImageButton(this);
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
            if (toolbar) buildToolbarEditor(page);
            else if (section == R.string.appearance) buildKeys(page);
            else if (section == R.string.sound_settings) buildFeedback(page);
            else if (section == R.string.accessibility) buildAccess(page);
            else if (section == R.string.about) buildAbout(page);
            else if (section == R.string.dictionary) buildDictionary(page);
        } else {
            home = page;
            refreshStatus();
        }
        page.setFocusableInTouchMode(true);
        page.requestFocus();
        FrameLayout viewport = new FrameLayout(this);
        viewport.addView(scroll, new FrameLayout.LayoutParams(-1, -1));
        FrameLayout.LayoutParams floating = new FrameLayout.LayoutParams(
                dp(56), dp(56), Gravity.BOTTOM | Gravity.END);
        floating.bottomMargin = dp(20);
        floating.setMarginEnd(dp(8));
        viewport.addView(previewButton, floating);
        root.addView(viewport, new LinearLayout.LayoutParams(width, 0, 1));
        setContentView(root);
        configureInsets(root);
        root.requestApplyInsets();
    }

    private ImageButton createPreviewButton() {
        ImageButton button = new ImageButton(this);
        button.setImageResource(R.drawable.ic_keyboard);
        button.setColorFilter(colors.onPrimary);
        button.setBackground(FrostColors.ripple(this, colors.primary, colors.onPrimary, 18));
        button.setElevation(dp(6));
        button.setContentDescription(getString(R.string.preview_keyboard));
        button.setTooltipText(button.getContentDescription());
        button.setOnClickListener(v -> showKeyboardPreview());
        return button;
    }

    private void showKeyboardPreview() {
        Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setTitle(R.string.preview_keyboard);
        LinearLayout panel = column();
        panel.setPadding(dp(16), dp(12), dp(16), dp(12));
        EditText input = new EditText(this);
        input.setHint(R.string.preview_hint);
        input.setTextColor(colors.text);
        input.setHintTextColor(colors.muted);
        input.setTextSize(17);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        input.setImeOptions(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        input.setSaveEnabled(false);
        input.setMaxLines(3);
        input.setMinHeight(dp(52));
        add(panel, input, 0);
        if (!isSelected(new ComponentName(this, FrostInputService.class))) {
            add(panel, button(getString(R.string.switch_keyboard), false,
                    v -> keyboardManager.showInputMethodPicker()), 8);
        }
        add(panel, button(getString(R.string.close_preview), true, v -> dialog.dismiss()), 8);
        dialog.setContentView(panel);
        dialog.setCanceledOnTouchOutside(true);
        Window window = dialog.getWindow();
        window.setGravity(Gravity.BOTTOM);
        window.setBackgroundDrawable(FrostColors.shape(this, colors.surface, 24));
        window.setLayout(Math.min(dp(540), getResources().getDisplayMetrics().widthPixels - dp(24)), -2);
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE
                | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        input.requestFocus();
        dialog.show();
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
        TextView title = text(getString(R.string.app_name), 30, colors.text, true);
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

        int[] icons = {R.drawable.ic_palette, R.drawable.ic_speaker,
                R.drawable.ic_book, R.drawable.ic_access, R.drawable.ic_info};
        int[] tints = {0xffffc686, 0xffffafd6, 0xff99dbed, 0xffa4ebca, 0xffcbbaff};
        String[] summaries = getResources().getStringArray(R.array.section_summaries);
        for (int i = 0; i < SECTIONS.length; i++) {
            int index = i;
            boolean first = i % 2 == 0;
            LinearLayout item = new LinearLayout(this);
            item.setGravity(Gravity.CENTER_VERTICAL);
            item.setMinimumHeight(dp(74));
            item.setPaddingRelative(dp(14), dp(12), dp(12), dp(12));
            float top = dp(first ? 24 : 5);
            float bottom = dp(first && i != SECTIONS.length - 1 ? 5 : 24);
            GradientDrawable face = outlinedSurface(top, bottom);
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

    private GradientDrawable outlinedSurface(float top, float bottom) {
        GradientDrawable face = FrostColors.shape(this, colors.raised, 0);
        face.setCornerRadii(new float[]{top, top, top, top, bottom, bottom, bottom, bottom});
        face.setStroke(dp(1), FrostColors.withAlpha(colors.text, colors.dark ? 57 : 64));
        return face;
    }

    private LinearLayout settingsGroup(LinearLayout page) {
        LinearLayout group = column();
        group.setBackground(outlinedSurface(dp(24), dp(24)));
        group.setPadding(dp(14), dp(12), dp(14), dp(12));
        add(page, group, 14);
        return group;
    }

    private void showSetup(int step) {
        boolean first = step == 1;
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.ic_frost);
        home.addView(logo, new LinearLayout.LayoutParams(dp(72), dp(72)));
        add(home, text(getString(R.string.step_counter, step), 15, colors.primary, true), 24);
        LinearLayout progress = new LinearLayout(this);
        for (int i = 1; i <= 2; i++) {
            View bar = new View(this);
            bar.setBackground(FrostColors.shape(this, i <= step ? colors.primary : colors.raised, 4));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(6), 1);
            if (i == 2) params.setMarginStart(dp(6));
            progress.addView(bar, params);
        }
        add(home, progress, 10);
        TextView heading = text(getString(first ? R.string.enable_title : R.string.select_frost_keys),
                28, colors.text, true);
        if (Build.VERSION.SDK_INT >= 28) heading.setAccessibilityHeading(true);
        heading.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        add(home, heading, 24);
        add(home, text(getString(first ? R.string.enable_help : R.string.select_help),
                16, colors.muted, false), 12);
        add(home, button(getString(first ? R.string.enable_in_android : R.string.select_frost_keys),
                true, v -> {
                    if (first) startActivity(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS));
                    else keyboardManager.showInputMethodPicker();
                }), 28);
    }

    static int setupStep(boolean completed, boolean enabled, boolean selected) {
        if (completed || selected) return 0;
        return enabled ? 2 : 1;
    }

    private void buildToolbarEditor(LinearLayout page) {
        add(page, text(getString(R.string.toolbar_help), 15, colors.muted, false), 12);
        LinearLayout group = settingsGroup(page);
        populateToolbar(group);
        add(page, button(getString(R.string.toolbar_reset), false, v -> {
            var edit = getSharedPreferences("settings", MODE_PRIVATE).edit().remove(ToolbarItem.ORDER);
            for (ToolbarItem item : ToolbarItem.values()) edit.remove(item.preference);
            edit.apply();
            populateToolbar(group);
        }), 14);
    }

    private void populateToolbar(LinearLayout group) {
        group.removeAllViews();
        var prefs = getSharedPreferences("settings", MODE_PRIVATE);
        var order = ToolbarItem.order(prefs.getString(ToolbarItem.ORDER, ""));
        for (int i = 0; i < order.size(); i++) {
            int index = i;
            ToolbarItem item = order.get(i);
            String label = getString(item.label);
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.addView(preferenceSwitch(label, item.preference, true),
                    new LinearLayout.LayoutParams(0, -2, 1));
            for (int delta : new int[]{-1, 1}) {
                int target = index + delta;
                ImageButton arrow = new ImageButton(this);
                arrow.setImageResource(R.drawable.ic_forward);
                arrow.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
                arrow.setRotation(delta * 90f);
                arrow.setColorFilter(colors.primary);
                arrow.setBackground(FrostColors.ripple(this, Color.TRANSPARENT, colors.primary, 24));
                arrow.setContentDescription(getString(delta < 0
                        ? R.string.toolbar_up : R.string.toolbar_down, label));
                arrow.setEnabled(target >= 0 && target < order.size());
                arrow.setAlpha(arrow.isEnabled() ? 1f : 0.25f);
                arrow.setOnClickListener(v -> {
                    prefs.edit().putString(ToolbarItem.ORDER, ToolbarItem.move(order, index, target)).apply();
                    populateToolbar(group);
                });
                row.addView(arrow, new LinearLayout.LayoutParams(dp(48), dp(48)));
            }
            add(group, row, i == 0 ? 0 : 6);
        }
    }

    private void buildKeys(LinearLayout page) {
        LinearLayout entry = settingsGroup(page);
        entry.setOrientation(LinearLayout.HORIZONTAL);
        entry.setGravity(Gravity.CENTER_VERTICAL);
        entry.setMinimumHeight(dp(68));
        entry.setFocusable(true);
        entry.setOnClickListener(v -> startActivity(new Intent(this, Section.class)
                .putExtra("toolbar", true)));
        LinearLayout labels = column();
        labels.setPaddingRelative(dp(8), 0, dp(8), 0);
        add(labels, text(getString(R.string.toolbar_title), 16, colors.text, true), 0);
        add(labels, text(getString(R.string.toolbar_summary), 13, colors.muted, false), 3);
        entry.addView(labels, new LinearLayout.LayoutParams(0, -2, 1));
        ImageView arrow = new ImageView(this);
        arrow.setImageResource(R.drawable.ic_forward);
        arrow.setColorFilter(colors.text);
        entry.addView(arrow, new LinearLayout.LayoutParams(dp(24), dp(24)));

        add(settingsGroup(page), preferenceSwitch(getString(R.string.number_row), "keys_number_row", false), 0);

        LinearLayout palette = settingsGroup(page);
        add(palette, text(getString(R.string.color_theme), 16, colors.text, true), 0);
        addPalettes(palette);

        LinearLayout keys = settingsGroup(page);
        add(keys, text(getString(R.string.key_size), 16, colors.text, true), 0);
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

    private void buildFeedback(LinearLayout page) {
        LinearLayout feedback = settingsGroup(page);
        add(feedback, preferenceSwitch(getString(R.string.key_sound), "key_sound", false), 2);
        add(feedback, preferenceSwitch(getResources().getString(R.string.vibrate_on_keypress), "key_vibration", false), 2);
    }

    private void buildAccess(LinearLayout page) {
        LinearLayout access = settingsGroup(page);
        add(access, preferenceSwitch(getString(R.string.disable_motion), "disable_motion", false), 2);
    }

    private void buildAbout(LinearLayout page) {
        LinearLayout about = settingsGroup(page);
        try {
            String version = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
            add(about, text(getString(R.string.app_name) + " " + version, 17, colors.text, true), 0);
        } catch (android.content.pm.PackageManager.NameNotFoundException impossible) {
            throw new IllegalStateException(impossible);
        }
        add(about, text(getString(R.string.about_details), 15, colors.muted, false), 8);
        add(about, button("GitHub", false, v -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://github.com/IGORDOR/MaterialKeyboard")));
            } catch (android.content.ActivityNotFoundException ignored) {
                android.widget.Toast.makeText(this, "github.com/IGORDOR/MaterialKeyboard", android.widget.Toast.LENGTH_LONG).show();
            }
        }), 12);
    }

    private void buildDictionary(LinearLayout page) {
        LinearLayout form = settingsGroup(page);
        add(form, text(getString(R.string.dictionary_help), 15, colors.muted, false), 0);
        EditText field = new EditText(this);
        field.setId(android.R.id.edit);
        field.setTextColor(colors.text);
        field.setHintTextColor(colors.muted);
        field.setHint(R.string.new_word);
        field.setTextSize(16);
        field.setSingleLine(true);
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        field.setImeOptions(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
                | EditorInfo.IME_FLAG_NO_EXTRACT_UI | EditorInfo.IME_ACTION_DONE);
        field.setMinHeight(dp(56));
        add(form, field, 8);

        LinearLayout list = settingsGroup(page);
        Set<String> words = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        words.addAll(getSharedPreferences("settings", MODE_PRIVATE)
                .getStringSet(WordSuggestions.PERSONAL_WORDS, Collections.emptySet()));
        showWords(list, words);
        TextView save = button(getString(R.string.add_word), true, v -> {
            String word = field.getText().toString().trim().replace('’', '\'');
            if (!WordSuggestions.validEntry(word)) {
                field.setError(getString(R.string.invalid_word));
            } else if (!words.add(word)) {
                field.setError(getString(R.string.duplicate_word));
            } else {
                field.setText("");
                saveWords(list, words);
            }
        });
        add(form, save, 8);
        field.setOnEditorActionListener((v, action, event) ->
                action == EditorInfo.IME_ACTION_DONE && save.performClick());
    }

    private void saveWords(LinearLayout list, Set<String> words) {
        getSharedPreferences("settings", MODE_PRIVATE).edit()
                .putStringSet(WordSuggestions.PERSONAL_WORDS, new TreeSet<>(words)).apply();
        showWords(list, words);
    }

    private void showWords(LinearLayout list, Set<String> words) {
        list.removeAllViews();
        if (words.isEmpty()) {
            add(list, text(getString(R.string.empty_dictionary), 16, colors.muted, false), 0);
        }
        for (String word : words) {
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.addView(text(word, 16, colors.text, false), new LinearLayout.LayoutParams(0, -2, 1));
            TextView remove = button(getString(R.string.delete), false, v -> {
                words.remove(word);
                saveWords(list, words);
            });
            remove.setPadding(dp(16), 0, dp(16), 0);
            remove.setContentDescription(getString(R.string.delete_word, word));
            row.addView(remove, new LinearLayout.LayoutParams(-2, -2));
            add(list, row, list.getChildCount() == 0 ? 0 : 8);
        }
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
        if (home == null) return;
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
        var prefs = getSharedPreferences("settings", MODE_PRIVATE);
        boolean completed = prefs.getBoolean(SETUP_COMPLETE, false);
        if (selected && !completed) prefs.edit().putBoolean(SETUP_COMPLETE, true).apply();
        int step = setupStep(completed, enabled, selected);
        if (step != displayedStep) {
            displayedStep = step;
            previewButton.setVisibility(step == 0 ? View.VISIBLE : View.GONE);
            home.removeAllViews();
            if (step == 0) buildMenu(home);
            else showSetup(step);
        }
        if (step != 0) return;
        status.setText(selected ? R.string.active : enabled ? R.string.ready_to_select : R.string.setup_required);
        boolean canSelect = enabled;
        status.setOnClickListener(v -> {
            if (canSelect) keyboardManager.showInputMethodPicker();
            else startActivity(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS));
        });
        status.setClickable(!selected);
        status.setFocusable(!selected);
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
