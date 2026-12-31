package dev.frostkeys.ime;

import android.animation.LayoutTransition;
import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.animation.StateListAnimator;
import android.animation.ValueAnimator;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.os.Build;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.GridView;
import android.widget.BaseAdapter;
import android.view.ViewConfiguration;
import android.view.WindowInsets;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.animation.PathInterpolator;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

final class KeyboardView extends LinearLayout {
    private enum Panel { KEYS, CLIPBOARD, EMOJI, VOICE }
    private Panel currentPanel;
    private LinearLayout toolbar;
    private View outgoingToolbar;
    private final List<View> typingRows = new ArrayList<>();
    private final List<View> fadingRows = new ArrayList<>();
    private static final String EXTRA_SYMBOLS = "№§€£¥₽×÷±°";
    private static final PathInterpolator TOOLBAR_EASING = new PathInterpolator(0.25f, 0f, 0.2f, 1f);

    enum Motion { NONE, SYMBOLS, SHIFT, LANGUAGE }
    enum Icon {LEFT, RIGHT, SETTINGS, CLIPBOARD, MIC, SMILE, LANGUAGE, SHIFT, CAPS, DELETE, SEARCH, CHECK, ENTER}

    private static final PathInterpolator PRESS_EASING = new PathInterpolator(0.15f, 0.65f, 0.3f, 1f);
    private static final PathInterpolator RELEASE_EASING = new PathInterpolator(0.05f, 0.7f, 0.1f, 1f);

    private final FrostInputService ime;
    private FrostColors colors;
    private int keyHeight;
    private int sideMargin, verticalMargin, fontSize;
    private float cornerScale;
    private PopupWindow alternatePopup;
    private LinearLayout suggestionRow;
    private HorizontalScrollView suggestionsScroll;
    private String shownPrefix;
    private boolean showingPaste;
    private List<String> shownSuggestions;
    private boolean keyVibration;

    KeyboardView(FrostInputService ime) {
        super(ime);
        this.ime = ime;
        setOrientation(VERTICAL);
        setLayoutDirection(LAYOUT_DIRECTION_LTR);
        setMotionEventSplittingEnabled(true);
        setPadding(dp(6), dp(4), dp(6), dp(7));
        if (Build.VERSION.SDK_INT >= 30) {
            setOnApplyWindowInsetsListener((view, insets) -> {
                applyNavigationPadding(insets);
                return insets;
            });
        }
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (Build.VERSION.SDK_INT >= 30) applyNavigationPadding(null);
        requestApplyInsets();
    }

    @Override protected void onDetachedFromWindow() {
        dismissAlternate();
        currentPanel = null;
        clearFadingRows();
        clearOutgoingToolbar();
        if (toolbar != null) toolbar.animate().cancel();
        super.onDetachedFromWindow();
    }

    private void applyNavigationPadding(WindowInsets insets) {
        int bottom = Math.max(bottomNavigationInset(insets), bottomNavigationInset(getRootWindowInsets()));
        if (bottom == 0) {
            // Some IME windows receive consumed insets while navigation controls are visible.
            var manager = getContext().getSystemService(android.view.WindowManager.class);
            bottom = bottomNavigationInset(manager.getMaximumWindowMetrics().getWindowInsets());
            if (bottom == 0 && Build.VERSION.SDK_INT >= 35
                    && getResources().getConfiguration().orientation
                    == Configuration.ORIENTATION_PORTRAIT) {
                bottom = dp(24);
            }
        }
        int padding = dp(7) + bottom;
        if (getPaddingBottom() != padding) {
            setPadding(getPaddingLeft(), getPaddingTop(), getPaddingRight(), padding);
        }
    }

    private static int bottomNavigationInset(WindowInsets insets) {
        if (insets == null) return 0;
        int navigation = insets.getInsetsIgnoringVisibility(WindowInsets.Type.navigationBars()).bottom;
        int gestures = insets.getInsets(WindowInsets.Type.mandatorySystemGestures()).bottom;
        return Math.max(navigation, gestures);
    }

    private void clearFadingRows() {
        for (View row : fadingRows) {
            row.animate().cancel();
            getOverlay().remove(row);
        }
        fadingRows.clear();
    }

    private void fadePreviousRows() {
        // Detached rows are visual only. New keys accept taps immediately.
        for (View row : typingRows) {
            if (row.getWidth() == 0) continue;
            row.animate().cancel();
            fadingRows.add(row);
            getOverlay().add(row);
            row.animate().alpha(0f).setDuration(150).withEndAction(() -> {
                getOverlay().remove(row);
                fadingRows.remove(row);
            }).start();
        }
    }

    private void clearOutgoingToolbar() {
        if (outgoingToolbar == null) return;
        outgoingToolbar.animate().cancel();
        getOverlay().remove(outgoingToolbar);
        outgoingToolbar = null;
    }

    private void openSettings() {
        if (currentPanel != Panel.KEYS || !FrostColors.animations(getContext())) {
            ime.openSettings();
            return;
        }
        LinearLayout bar = toolbar;
        bar.animate().translationX(getWidth()).alpha(0f).setDuration(160)
                .setInterpolator(TOOLBAR_EASING).withEndAction(() -> {
                    if (toolbar != bar || !isShown()) return;
                    bar.setTranslationX(0);
                    bar.setAlpha(1);
                    ime.openSettings();
                }).start();
    }

    void render(FrostColors palette, String[] rows, boolean russian, boolean uppercase,
            boolean caps, boolean symbols, boolean numeric, boolean phone, int page, Icon enter,
            String enterLabel, Motion motion) {
        Panel previous = currentPanel;
        currentPanel = ime.voiceStatus() != 0 ? Panel.VOICE : ime.isEmojiOpen() ? Panel.EMOJI
                : ime.isClipboardOpen() ? Panel.CLIPBOARD : Panel.KEYS;
        boolean transition = previous != null && previous != currentPanel
                && isShown() && FrostColors.animations(getContext());
        LinearLayout old = toolbar;
        if (old != null) old.animate().cancel();
        toolbar = null;
        if (previous != currentPanel) clearOutgoingToolbar();
        buildPanel(palette, rows, russian, uppercase, caps, symbols, numeric, phone, page,
                enter, enterLabel, motion);
        if (!transition) return;

        boolean slideToolbar = previous == Panel.KEYS || currentPanel == Panel.KEYS;
        int direction = currentPanel == Panel.KEYS ? -1 : 1;
        // The detached bar is visual only. New controls handle taps immediately.
        if (slideToolbar && old != null && old.getWidth() > 0) {
            outgoingToolbar = old;
            getOverlay().add(old);
            old.animate().translationX(direction * getWidth()).alpha(0f).setDuration(210)
                    .setInterpolator(TOOLBAR_EASING).withEndAction(() -> {
                        getOverlay().remove(old);
                        if (outgoingToolbar == old) outgoingToolbar = null;
                    }).start();
        }
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            if (child == toolbar) {
                if (!slideToolbar) continue;
                child.setTranslationX(-direction * getWidth());
                child.setAlpha(0f);
                child.animate().translationX(0).alpha(1f).setDuration(210)
                        .setInterpolator(TOOLBAR_EASING).start();
            } else {
                child.setTranslationY(direction * dp(10));
                child.setAlpha(0.18f);
                child.animate().translationY(0).alpha(1f).setDuration(190)
                        .setInterpolator(RELEASE_EASING).start();
            }
        }
    }

    private void buildPanel(FrostColors palette, String[] rows, boolean russian, boolean uppercase,
            boolean caps, boolean symbols, boolean numeric, boolean phone, int page, Icon enter,
            String enterLabel, Motion motion) {
        clearFadingRows();
        if (!FrostColors.animations(getContext()) || !isShown()) motion = Motion.NONE;
        boolean clipboardOpen = ime.isClipboardOpen();
        boolean showSuggestions = !clipboardOpen && ime.hasSuggestionStrip();
        boolean vibration = ime.isKeyVibrationEnabled();
        if (!showSuggestions || palette != colors || vibration != keyVibration) {
            suggestionsScroll = null;
            suggestionRow = null;
            shownPrefix = null;
            shownSuggestions = null;
        }
        colors = palette;
        keyVibration = vibration;
        dismissAlternate();
        // Updating the keys must not detach the suggestion strip or reset its animations.
        for (int i = getChildCount() - 1; i >= 0; i--) {
            if (getChildAt(i) != suggestionsScroll) removeViewAt(i);
        }
        if (motion == Motion.SYMBOLS) fadePreviousRows();
        typingRows.clear();
        boolean compact = getResources().getConfiguration().orientation
                == Configuration.ORIENTATION_LANDSCAPE;
        var prefs = ime.getSharedPreferences("settings", 0);
        keyHeight = Math.round((compact ? 40 : 52) * prefs.getInt("keys_height", 100) / 100f);
        sideMargin = dp((8 - prefs.getInt("keys_width", 4)) / 2f);
        verticalMargin = dp(prefs.getInt("keys_gap", 6) / 2f);
        fontSize = prefs.getInt("keys_font", 21);
        cornerScale = prefs.getInt("keys_corners", 100) / 100f;

        boolean numberRow = !numeric && prefs.getBoolean("keys_number_row", false);
        int digitHeight = numberRow ? Math.round(keyHeight * 0.85f) : 0;
        int extraHeight = digitHeight + (ime.reservesSuggestionSpace() ? (compact ? 30 : 36) : 0);
        int status = ime.voiceStatus();
        boolean emojiOpen = ime.isEmojiOpen();
        if (status != 0) {
            int height = 4 * keyHeight + (compact ? 35 : 42) + extraHeight;
            renderVoice(status, height);
            return;
        }
        toolbar = row(this, compact ? 35 : 42, 0);
        boolean clipboardAllowed = ime.canUseClipboard();
        boolean textAllowed = ime.canUseTextTools();
        for (ToolbarItem item : ToolbarItem.order(prefs.getString(ToolbarItem.ORDER, ""))) {
            if (!item.available(clipboardAllowed, textAllowed, emojiOpen || clipboardOpen)) continue;
            boolean active = (item == ToolbarItem.SMILE && emojiOpen)
                    || (item == ToolbarItem.CLIPBOARD && clipboardOpen);
            // Keep the way back to letters available while a panel is open.
            if (!active && !prefs.getBoolean(item.preference, true)) continue;
            Runnable action = switch (item) {
                case SETTINGS -> this::openSettings;
                case CLIPBOARD -> ime::toggleClipboard;
                case MIC -> ime::startVoiceInput;
                case SMILE -> ime::toggleEmoji;
                case LEFT -> () -> ime.cursor(KeyEvent.KEYCODE_DPAD_LEFT);
                case RIGHT -> () -> ime.cursor(KeyEvent.KEYCODE_DPAD_RIGHT);
            };
            icon(toolbar, Icon.valueOf(item.name()),
                    getResources().getString(active ? R.string.back_to_keys : item.label),
                    0, true, active, action);
        }
        if (toolbar.getChildCount() == 0) toolbar.setVisibility(GONE);
        if (emojiOpen) {
            renderEmoji(extraHeight, russian);
            return;
        }
        if (clipboardOpen) {
            renderClipboard(4 * keyHeight + extraHeight);
            return;
        }
        if (showSuggestions && suggestionsScroll == null) addSuggestionStrip(compact ? 30 : 36);

        // Keep the IME height stable when symbol pages hide word suggestions.
        if (symbols && ime.reservesSuggestionSpace()) {
            addView(new android.widget.Space(getContext()),
                    new LayoutParams(LayoutParams.MATCH_PARENT, dp(compact ? 30 : 36)));
        }

        if (numberRow) {
            LinearLayout digits = row(digitHeight);
            for (char digit : "1234567890".toCharArray()) {
                String value = String.valueOf(digit);
                label(digits, value, value, 1, false, 21, () -> ime.type(value));
            }
        }

        List<KeyLabel> rising = motion == Motion.SHIFT ? new ArrayList<>() : null;
        for (int i = 0; i < rows.length; i++) {
            LinearLayout letters = row(keyHeight);
            typingRows.add(letters);
            if (motion == Motion.SYMBOLS) {
                letters.setAlpha(0f);
                letters.animate().alpha(1f).setDuration(190).setInterpolator(RELEASE_EASING).start();
            }
            if (motion == Motion.LANGUAGE && !symbols && !numeric) {
                letters.setAlpha(0.45f);
                letters.setTranslationX(dp(10) * (russian ? -1 : 1));
                letters.animate().alpha(1f).translationX(0f).setDuration(170)
                        .setInterpolator(RELEASE_EASING).start();
            }
            if (!numeric && i == 2) {
                if (symbols) {
                    label(letters, page == 0 ? "=\\<" : "?123", getResources().getString(R.string.next_page_of_symbols),
                            1.28f, true, 14, colors.fillSymbols, ime::shift);
                } else {
                    Icon shiftIcon = caps ? Icon.CAPS : Icon.SHIFT;
                    String shiftLabel = caps ? getResources().getString(R.string.turn_off_caps_lock)
                            : uppercase ? getResources().getString(R.string.lowercase) : getResources().getString(R.string.uppercase);
                    icon(letters, shiftIcon, shiftLabel, 1.28f, !uppercase, uppercase, ime::shift);
                }
            }

            // The fixed number row already provides all ten digits on the first page.
            String values = numberRow && symbols && page == 0 && i == 0 ? EXTRA_SYMBOLS : rows[i];
            if (i == 1 && !russian && !symbols && !numeric) {
                letters.setPadding(dp(14), 0, dp(14), 0);
            }
            for (int j = 0; j < values.length(); j++) {
                String value = ime.keyLabel(String.valueOf(values.charAt(j)), uppercase);
                KeyLabel key = label(letters, value, value, 1, false, 21, () -> ime.type(value));
                if (rising != null) rising.add(key);
                if (values.charAt(j) == 'е') {
                    String alternate = ime.keyLabel("ё", uppercase);
                    AlternateGesture gesture = new AlternateGesture(alternate);
                    key.setContentDescription(getResources().getString(R.string.hold_for, value, alternate));
                    key.setOnTouchListener(gesture);
                    key.setOnLongClickListener(gesture);
                }
            }

            if (i == 2 && !numeric) {
                repeatDelete(icon(letters, Icon.DELETE, getResources().getString(R.string.delete), 1.28f, true, false, ime::delete));
            }
        }

        if (rising != null) liftLetters(rising);
        LinearLayout bottom = row(keyHeight);
        if (numeric) {
            label(bottom, phone ? "*" : "−", phone ? getResources().getString(R.string.asterisk) : getResources().getString(R.string.minus), 0.75f,
                    true, 21, () -> ime.type(phone ? "*" : "-"));
            View zero = label(bottom, "0", phone ? getResources().getString(R.string.zero_hold_plus) : "0",
                    1, false, 21, () -> ime.type("0"));
            if (phone) {
                zero.setOnLongClickListener(view -> {
                    ime.type("+");
                    return true;
                });
            }
            label(bottom, phone ? "#" : ".", phone ? getResources().getString(R.string.number_sign) : getResources().getString(R.string.period), 0.75f,
                    true, 21, () -> ime.type(phone ? "#" : "."));
            repeatDelete(icon(bottom, Icon.DELETE, getResources().getString(R.string.delete), 0.75f, true, false, ime::delete));
        } else {
            label(bottom, symbols ? (russian ? "АБВ" : "ABC") : "?123",
                    symbols ? getResources().getString(R.string.letters) : getResources().getString(R.string.numbers_and_symbols), 1.27f, true, 14, colors.fillSymbols, ime::toggleSymbols);
            View language = icon(bottom, Icon.LANGUAGE, getResources().getString(R.string.switch_language), 1, true, false,
                    ime::switchLanguage);
            language.setOnLongClickListener(view -> {
                ime.showSystemKeyboards();
                return true;
            });
            label(bottom, ",", getResources().getString(R.string.comma), 0.8f, false, 21, () -> ime.type(","));
            TextView space = label(bottom, russian ? "Русский" : "English", getResources().getString(R.string.space), 3.8f, false, 14,
                    () -> ime.type(" "));
            if (motion == Motion.LANGUAGE) fadeLabel(space);
            label(bottom, ".", getResources().getString(R.string.period), 0.8f, false, 21, () -> ime.type("."));
        }
        icon(bottom, enter, enterLabel, 1.45f, false, true, ime::enter);
    }

    private void renderVoice(int status, int height) {
        LinearLayout panel = new LinearLayout(getContext());
        panel.setOrientation(VERTICAL);
        panel.setGravity(Gravity.CENTER);
        addView(panel, new LayoutParams(LayoutParams.MATCH_PARENT, dp(height - keyHeight)));
        IconView mic = new IconView(Icon.MIC, colors.primary);
        mic.setBackground(FrostColors.shape(getContext(), colors.accent, 28));
        panel.addView(mic, new LayoutParams(dp(56), dp(56)));
        if (FrostColors.animations(getContext())) {
            ObjectAnimator pulse = ObjectAnimator.ofPropertyValuesHolder(mic,
                    PropertyValuesHolder.ofFloat(View.SCALE_X, 0.88f, 1.08f),
                    PropertyValuesHolder.ofFloat(View.SCALE_Y, 0.88f, 1.08f));
            pulse.setDuration(600);
            pulse.setRepeatMode(ValueAnimator.REVERSE);
            pulse.setRepeatCount(ValueAnimator.INFINITE);
            mic.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                @Override public void onViewAttachedToWindow(View v) { pulse.start(); }
                @Override public void onViewDetachedFromWindow(View v) { pulse.cancel(); }
            });
        }
        TextView message = new TextView(getContext());
        message.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
        message.setText(status);
        message.setTextSize(18);
        message.setTextColor(colors.text);
        message.setPadding(0, dp(12), 0, 0);
        panel.addView(message);
        LinearLayout actions = row(keyHeight);
        String cancel = getResources().getString(android.R.string.cancel);
        label(actions, cancel, cancel, 1, true, 16, ime::cancelVoice);
        if (status == R.string.voice_listening) {
            String done = getResources().getString(R.string.done);
            label(actions, done, done, 1, true, 16, ime::finishVoice);
        }
    }

    private static final String[] EMOJI = (
            "😀 😃 😄 😁 😆 😅 😂 🤣 😊 😇 🙂 🙃 😉 😌 😍 😘 😋 😜 🤪 😎 🤩 🤗 🤔 🤫 🤭 😏 😐 😑 😒 🙄 "
            + "😬 😴 😔 😢 😭 😤 😠 😡 🤬 😳 😱 😨 😰 😓 😥 🤯 🤤 🤢 🤧 🤒 😷 🤡 👻 💀 👽 🤖 💩 😺 😹 😻 "
            + "❤️ 🧡 💛 💚 💙 💜 🖤 💔 💕 💖 💯 🔥 ✨ 🎉 🎊 🎁 🎂 🎈 🌹 🌸 👍 👎 👏 🙌 🙏 👋 🤝 👌 ✌️ 🤞 "
            + "🤟 🤘 💪 👊 👀 💋 🐶 🐱 🐭 🐰 🦊 🐻 🐼 🐨 🐯 🦁 🐸 🐵 🐧 🦄 🐝 🦋 🐬 🌲 🌵 🌻 🌞 🌙 ⭐ 🌈 "
            + "☀️ ☁️ ⚡ ❄️ 🌊 🍎 🍒 🍉 🍓 🍌 🍔 🍕 🍟 🍣 🍦 🍰 ☕ 🍺 🥂 ⚽ 🏀 🏆 🎮 🎵 🎧 📷 📱 💻 🚗 ✈️ "
            + "🚀 🏠 🌍 ⏰ 💡 💰 📌 🔑 🔔 ✅ ❌ ❗ ❓ 💬 💭").split(" ");

    private void renderEmoji(int extraHeight, boolean russian) {
        GridView grid = new GridView(getContext());
        grid.setNumColumns(GridView.AUTO_FIT);
        grid.setColumnWidth(dp(46));
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setAdapter(new BaseAdapter() {
            @Override public int getCount() { return EMOJI.length; }
            @Override public String getItem(int position) { return EMOJI[position]; }
            @Override public long getItemId(int position) { return position; }
            @Override public View getView(int position, View recycled, ViewGroup parent) {
                TextView cell = (TextView) recycled;
                if (cell == null) {
                    cell = new TextView(getContext());
                    cell.setGravity(Gravity.CENTER);
                    cell.setHeight(dp(46));
                    cell.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 25);
                    cell.setTextColor(colors.text);
                }
                cell.setText(getItem(position));
                return cell;
            }
        });
        grid.setSoundEffectsEnabled(false);
        grid.setOnItemClickListener((parent, cell, position, id) -> {
            ime.playKeySound();
            if (keyVibration) cell.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            ime.type(EMOJI[position]);
        });
        addView(grid, new LayoutParams(LayoutParams.MATCH_PARENT, dp(3 * keyHeight + extraHeight)));
        LinearLayout actions = row(keyHeight);
        label(actions, russian ? "АБВ" : "ABC", getResources().getString(R.string.back_to_keys),
                1, true, 16, ime::toggleEmoji);
        label(actions, getResources().getString(R.string.space), getResources().getString(R.string.space),
                3, false, 14, () -> ime.type(" "));
        repeatDelete(icon(actions, Icon.DELETE, getResources().getString(R.string.delete),
                1, true, false, ime::delete));
    }

    private static void fadeLabel(TextView key) {
        // Leave the key surface and press animation untouched.
        int ink = key.getCurrentTextColor();
        int start = FrostColors.withAlpha(ink, 65);
        key.setTextColor(start);
        ObjectAnimator fade = ObjectAnimator.ofArgb(key, "textColor", start, ink);
        fade.setDuration(140);
        fade.setInterpolator(RELEASE_EASING);
        fade.start();
    }

    private LinearLayout row(int height) {
        return row(this, height);
    }

    private LinearLayout row(LinearLayout parent, int height) {
        return row(parent, height, -1);
    }

    private LinearLayout row(LinearLayout parent, int height, int index) {
        LinearLayout row = new LinearLayout(getContext());
        row.setOrientation(HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        parent.addView(row, index, new LayoutParams(LayoutParams.MATCH_PARENT, dp(height)));
        return row;
    }

    private void addSuggestionStrip(int height) {
        suggestionsScroll = new HorizontalScrollView(getContext());
        suggestionsScroll.setFillViewport(true);
        suggestionsScroll.setHorizontalScrollBarEnabled(false);
        suggestionsScroll.setHorizontalFadingEdgeEnabled(true);
        addView(suggestionsScroll, new LayoutParams(LayoutParams.MATCH_PARENT, dp(height)));

        suggestionRow = new LinearLayout(getContext());
        suggestionRow.setOrientation(HORIZONTAL);
        suggestionRow.setGravity(Gravity.CENTER_VERTICAL);
        if (FrostColors.animations(getContext())) suggestionRow.setLayoutTransition(suggestionMotion());
        suggestionsScroll.addView(suggestionRow, new HorizontalScrollView.LayoutParams(
                LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT));
    }

    private LayoutTransition suggestionMotion() {
        LayoutTransition motion = new LayoutTransition();
        motion.setAnimateParentHierarchy(false);
        motion.disableTransitionType(LayoutTransition.CHANGE_APPEARING);
        motion.disableTransitionType(LayoutTransition.CHANGE_DISAPPEARING);

        ObjectAnimator appear = new ObjectAnimator();
        appear.setValues(PropertyValuesHolder.ofFloat(View.ALPHA, 0f, 1f),
                PropertyValuesHolder.ofFloat(View.TRANSLATION_Y, dp(4), 0f));
        motion.setAnimator(LayoutTransition.APPEARING, appear);
        motion.setDuration(LayoutTransition.APPEARING, 150);
        motion.setStartDelay(LayoutTransition.APPEARING, 0);
        motion.setInterpolator(LayoutTransition.APPEARING, RELEASE_EASING);

        ObjectAnimator disappear = ObjectAnimator.ofFloat(null, View.ALPHA, 1f, 0f);
        motion.setAnimator(LayoutTransition.DISAPPEARING, disappear);
        motion.setDuration(LayoutTransition.DISAPPEARING, 95);
        motion.setInterpolator(LayoutTransition.DISAPPEARING, PRESS_EASING);
        return motion;
    }

    void showPasteSuggestion(String text, boolean animate) {
        showSuggestions("", java.util.Collections.singletonList(text), animate, true);
    }

    void showSuggestions(String prefix, List<String> words, boolean animate) {
        showSuggestions(prefix, words, animate, false);
    }

    private void showSuggestions(String prefix, List<String> words, boolean animate, boolean paste) {
        if (suggestionRow == null) return;
        boolean changedMode = showingPaste != paste;
        showingPaste = paste;
        if (changedMode) shownSuggestions = null;
        boolean prefixChanged = changedMode || !prefix.equals(shownPrefix);
        shownPrefix = prefix;
        if (words.equals(shownSuggestions)) return;

        int retained = 0;
        if (shownSuggestions != null) {
            int shared = Math.min(shownSuggestions.size(), words.size());
            while (retained < shared && shownSuggestions.get(retained).equals(words.get(retained))) {
                retained++;
            }
        }
        shownSuggestions = words;
        LayoutTransition transition = suggestionRow.getLayoutTransition();
        if (!animate) {
            suggestionRow.setLayoutTransition(null);
            for (int i = 0; i < retained; i++) {
                View chip = suggestionRow.getChildAt(i);
                chip.setAlpha(1f);
                chip.setTranslationY(0f);
            }
        }
        try {
            suggestionRow.removeViews(retained, suggestionRow.getChildCount() - retained);
            if (prefixChanged) suggestionsScroll.scrollTo(0, 0);
            for (int i = retained; i < words.size(); i++) {
                String word = words.get(i);
                String preview = paste ? word.substring(0, Math.min(120, word.length()))
                        .replace('\n', ' ').replace('\r', ' ') : word;
                String title = paste ? getResources().getString(R.string.paste) + " · " + preview : word;
                TextView suggestion = label(suggestionRow, title, title, 1, true, 14,
                        paste ? () -> ime.pasteSuggestion(word) : () -> ime.pickSuggestion(shownPrefix, word));
                suggestion.setEllipsize(TextUtils.TruncateAt.END);
                suggestion.setPadding(dp(6), 0, dp(6), 0);
                LayoutParams params = (LayoutParams) suggestion.getLayoutParams();
                int textWidth = Math.round(suggestion.getPaint().measureText(word));
                params.width = Math.max(dp(100), Math.min(dp(164), textWidth + dp(20)));
                if (paste) params.width = Math.max(dp(100), getWidth() - getPaddingLeft() - getPaddingRight() - dp(4));
                params.weight = 0;
                suggestion.setLayoutParams(params);
            }
        } finally {
            if (!animate) suggestionRow.setLayoutTransition(transition);
        }
    }

    private void renderClipboard(int height) {
        LinearLayout panel = new LinearLayout(getContext());
        panel.setOrientation(VERTICAL);
        addView(panel, new LayoutParams(LayoutParams.MATCH_PARENT, dp(height)));

        List<String> entries = ime.clipboardEntries();
        LinearLayout actions = row(panel, 42);
        label(actions, getResources().getString(R.string.paste), getResources().getString(R.string.paste_from_system_clipboard), 2, true, 14,
                ime::pasteSystemClipboard);
        if (!entries.isEmpty()) {
            label(actions, getResources().getString(R.string.clear), getResources().getString(R.string.clear_clipboard_history), 1, true, 14, ime::clearClipHistory);
        }

        ScrollView scroll = new ScrollView(getContext());
        panel.addView(scroll, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1));
        LinearLayout list = new LinearLayout(getContext());
        list.setOrientation(VERTICAL);
        scroll.addView(list);
        if (entries.isEmpty()) {
            TextView empty = new TextView(getContext());
            empty.setText(getResources().getString(R.string.clipboard_history_is_empty));
            empty.setTextColor(colors.muted);
            empty.setGravity(Gravity.CENTER);
            list.addView(empty, new LayoutParams(LayoutParams.MATCH_PARENT, dp(48)));
            return;
        }
        for (String entry : entries) {
            String preview = entry.replace('\r', ' ').replace('\n', ' ');
            if (preview.length() > 96) preview = preview.substring(0, 96) + "…";
            TextView clip = label(row(list, 46), preview, preview, 1, false, 15,
                    () -> ime.pasteSavedClip(entry));
            clip.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
            clip.setEllipsize(TextUtils.TruncateAt.END);
            clip.setPadding(dp(14), 0, dp(14), 0);
        }
    }

    private TextView showAlternate(View anchor, String value, boolean drag) {
        dismissAlternate();
        int width = dp(52);
        int height = dp(48);
        TextView choice = new TextView(getContext());
        choice.setGravity(Gravity.CENTER);
        choice.setText(value);
        choice.setTextColor(colors.onAccent);
        choice.setTextSize(24);
        choice.setBackground(FrostColors.ripple(getContext(), colors.accent, colors.onAccent, 16, 64));
        if (drag) {
            choice.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        } else {
            choice.setFocusable(true);
            choice.setSoundEffectsEnabled(false);
            choice.setOnClickListener(view -> {
                dismissAlternate();
                ime.playKeySound();
                ime.type(value);
            });
        }

        alternatePopup = new PopupWindow(choice, width, height, false);
        if (!FrostColors.animations(getContext())) alternatePopup.setAnimationStyle(0);
        alternatePopup.setBackgroundDrawable(FrostColors.shape(getContext(), colors.accent, 16));
        alternatePopup.setTouchable(!drag);
        alternatePopup.setOutsideTouchable(!drag);
        alternatePopup.setElevation(dp(6));
        alternatePopup.setOnDismissListener(() -> alternatePopup = null);
        alternatePopup.showAsDropDown(anchor, (anchor.getWidth() - width) / 2,
                -anchor.getHeight() - height - dp(4));
        return choice;
    }

    void dismissAlternate() {
        if (alternatePopup != null) alternatePopup.dismiss();
    }

    private final class AlternateGesture implements View.OnTouchListener, View.OnLongClickListener {
        private final String value;
        private final int[] choiceLocation = new int[2];
        private int pointerId = -1;
        private TextView choice;

        AlternateGesture(String value) {
            this.value = value;
        }

        @Override public boolean onLongClick(View anchor) {
            boolean drag = pointerId != -1;
            TextView shown = showAlternate(anchor, value, drag);
            if (drag) choice = shown;
            return true;
        }

        @Override public boolean onTouch(View anchor, MotionEvent event) {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                dismissAlternate();
                choice = null;
                pointerId = event.getPointerId(0);
                return false;
            }
            if (pointerId == -1) return false;

            int index = event.findPointerIndex(pointerId);
            boolean released = action == MotionEvent.ACTION_UP
                    || (action == MotionEvent.ACTION_POINTER_UP
                        && event.getPointerId(event.getActionIndex()) == pointerId);
            boolean finished = released || action == MotionEvent.ACTION_CANCEL || index == -1;
            if (choice == null) {
                if (finished) pointerId = -1;
                return false;
            }

            boolean overChoice = index != -1 && pointOverChoice(event, index);
            if (!finished) {
                choice.setPressed(overChoice);
                return true;
            }

            // End the native press without allowing the original letter to click.
            MotionEvent cancel = MotionEvent.obtain(event);
            cancel.setAction(MotionEvent.ACTION_CANCEL);
            anchor.onTouchEvent(cancel);
            cancel.recycle();
            choice = null;
            pointerId = -1;
            dismissAlternate();
            if (released && overChoice) {
                ime.playKeySound();
                ime.type(value);
            }
            return true;
        }

        private boolean pointOverChoice(MotionEvent event, int index) {
            if (!choice.isAttachedToWindow() || !choice.isLaidOut()) return false;
            choice.getLocationOnScreen(choiceLocation);
            // getRawX(index) and getRawY(index) arrived in API 29.
            float x = Build.VERSION.SDK_INT >= 29 ? event.getRawX(index)
                    : event.getRawX() + event.getX(index) - event.getX();
            float y = Build.VERSION.SDK_INT >= 29 ? event.getRawY(index)
                    : event.getRawY() + event.getY(index) - event.getY();
            x -= choiceLocation[0];
            y -= choiceLocation[1];
            return x >= 0 && x < choice.getWidth() && y >= 0 && y < choice.getHeight();
        }
    }

    private static final class KeyLabel extends TextView {
        private float offset;

        KeyLabel(android.content.Context context) {
            super(context);
        }

        @Override protected void onDraw(Canvas canvas) {
            if (offset == 0f) {
                super.onDraw(canvas);
                return;
            }
            // Move just the glyph, leaving the surface, ripple and touch target fixed.
            int save = canvas.save();
            canvas.translate(0, offset);
            super.onDraw(canvas);
            canvas.restoreToCount(save);
        }
    }

    private void liftLetters(List<KeyLabel> keys) {
        float distance = Math.min(dp(8), (dp(keyHeight) - 2 * verticalMargin) * 0.2f);
        int ink = colors.text;
        ValueAnimator lift = ValueAnimator.ofFloat(0f, 1f);
        lift.setDuration(190);
        lift.setInterpolator(new PathInterpolator(0.22f, 0.55f, 0.28f, 1f));
        lift.addUpdateListener(animation -> {
            float progress = animation.getAnimatedFraction();
            float offset = distance * (1f - progress);
            int color = FrostColors.withAlpha(ink, Math.round(48 + (Color.alpha(ink) - 48) * progress));
            for (KeyLabel key : keys) {
                key.offset = offset;
                key.setTextColor(color);
                key.invalidate();
            }
        });
        lift.start();
    }

    private KeyLabel label(LinearLayout row, String text, String description, float weight,
            boolean tonal, int size, Runnable action) {
        return label(row, text, description, weight, tonal, size, colors.fillKeys, action);
    }

    private KeyLabel label(LinearLayout row, String text, String description, float weight,
            boolean tonal, int size, boolean filled, Runnable action) {
        KeyLabel key = new KeyLabel(getContext());
        key.setText(text);
        int sp = size == 21 ? fontSize : size;
        key.setTextSize(sp);
        key.setSingleLine();
        if (row.getParent() == this) {
            key.setHorizontallyScrolling(false);
            key.setAutoSizeTextTypeUniformWithConfiguration(8, sp, 1,
                    android.util.TypedValue.COMPLEX_UNIT_SP);
        }
        boolean clearSuggestion = row == suggestionRow && !colors.fillSuggestions;
        if (clearSuggestion) tonal = false;
        if (row.getParent() == this && (!colors.borders || !filled)) tonal = false;
        key.setTextColor(tonal ? colors.onAccent : colors.text);
        key.setTypeface(Typeface.create(size < 18 ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL));
        key.setGravity(Gravity.CENTER);
        key.setIncludeFontPadding(false);
        if (text.equals("Русский") || text.equals("English")) {
            key.setTextColor(colors.muted);
        }
        addKey(row, key, description, weight, clearSuggestion ? Color.TRANSPARENT : tonal ? FrostColors.withAlpha(colors.accent, 188) : colors.key,
                tonal ? colors.onAccent : colors.text, tonal ? 17 : 12, filled, action);
        return key;
    }

    private View icon(LinearLayout row, Icon icon, String description, float weight,
            boolean tonal, boolean primary, Runnable action) {
        int ink = primary ? colors.onPrimary : tonal ? colors.onAccent : colors.text;
        int fill = primary ? FrostColors.withAlpha(colors.primary, 218)
                : tonal ? FrostColors.withAlpha(colors.accent, 188) : colors.key;
        if (weight == 0 && !primary) {
            fill = Color.TRANSPARENT;
            ink = colors.muted;
        }
        boolean filled = switch (icon) {
            case ENTER, SEARCH, CHECK -> colors.fillEnter;
            case LANGUAGE -> colors.fillLanguage;
            case DELETE -> colors.fillDelete;
            default -> colors.fillKeys;
        };
        boolean plain = weight > 0 && row.getParent() == this && (!colors.borders || !filled);
        if (plain) ink = colors.text;
        IconView key = new IconView(icon, ink);
        if (plain && primary && (icon == Icon.SHIFT || icon == Icon.CAPS)) {
            key.paint.setStyle(Paint.Style.FILL_AND_STROKE);
        }
        addKey(row, key, description, weight, fill, ink, primary ? 21 : 18, filled, action);
        return key;
    }

    private void addKey(LinearLayout row, View key, String description, float weight, int fill,
            int ink, int radius, boolean filled, Runnable action) {
        LayoutParams params = new LayoutParams(0, LayoutParams.MATCH_PARENT, weight == 0 ? 1f : weight);
        if (weight == 0 || row.getParent() != this) {
            params.setMargins(dp(2), dp(3), dp(2), dp(3));
        } else {
            params.setMargins(sideMargin, verticalMargin, sideMargin, verticalMargin);
            radius = Math.round(radius * cornerScale);
        }
        row.addView(key, params);
        key.setBackground(weight > 0 && row.getParent() == this
                ? colors.glassKey(getContext(), fill, ink, radius, filled)
                : FrostColors.ripple(getContext(), fill, ink, radius, 64));
        if (FrostColors.animations(getContext())) key.setStateListAnimator(keyPressMotion());
        key.setSoundEffectsEnabled(false);
        key.setContentDescription(description);
        key.setFocusable(true);
        key.setHapticFeedbackEnabled(keyVibration);
        key.setOnClickListener(view -> {
            if (view instanceof IconView icon && icon.icon == Icon.DELETE) {
                ime.playKeySound(android.media.AudioManager.FX_KEYPRESS_DELETE);
            } else {
                ime.playKeySound();
            }
            if (keyVibration) view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            action.run();
        });
        key.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName("android.widget.Button");
            }
        });
    }

    private static StateListAnimator keyPressMotion() {
        StateListAnimator motion = new StateListAnimator();

        ObjectAnimator press = keyScale(0.83f);
        press.setDuration(55);
        press.setInterpolator(PRESS_EASING);
        motion.addState(new int[] {android.R.attr.state_pressed, android.R.attr.state_enabled}, press);

        ObjectAnimator release = keyScale(1f);
        release.setDuration(190);
        release.setInterpolator(RELEASE_EASING);
        motion.addState(new int[0], release);
        return motion;
    }

    private static ObjectAnimator keyScale(float scale) {
        ObjectAnimator animator = new ObjectAnimator();
        animator.setValues(
                PropertyValuesHolder.ofFloat(View.SCALE_X, scale),
                PropertyValuesHolder.ofFloat(View.SCALE_Y, scale));
        return animator;
    }

    private void repeatDelete(View key) {
        key.setOnTouchListener(new View.OnTouchListener() {
            private boolean repeated;
            private final Runnable repeat = new Runnable() {
                @Override public void run() {
                    if (!key.isAttachedToWindow() || !key.isPressed()) return;
                    repeated = true;
                    if (keyVibration) key.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                    ime.delete();
                    key.postDelayed(this, 55);
                }
            };

            @Override public boolean onTouch(View view, MotionEvent event) {
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        repeated = false;
                        key.postDelayed(repeat, ViewConfiguration.getLongPressTimeout());
                        break;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        key.removeCallbacks(repeat);
                        if (repeated) {
                            key.setPressed(false);
                            return true;
                        }
                        break;
                    default:
                        break;
                }
                return false;
            }
        });
    }

    private int dp(float value) {
        return FrostColors.dp(getContext(), value);
    }

    private final class IconView extends View {
        private final Icon icon;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();

        IconView(Icon icon, int color) {
            super(KeyboardView.this.getContext());
            this.icon = icon;
            paint.setColor(color);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.7f);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float size = Math.min(dp(23), Math.min(getWidth(), getHeight()));
            canvas.save();
            canvas.translate((getWidth() - size) / 2, (getHeight() - size) / 2);
            canvas.scale(size / 24, size / 24);
            switch (icon) {
                case LEFT -> line(canvas, 14, 6, 8, 12, 14, 18);
                case RIGHT -> line(canvas, 10, 5, 17, 12, 10, 19);
                case CHECK -> line(canvas, 4, 12, 9, 17, 20, 6);
                case ENTER -> {
                    line(canvas, 20, 5, 20, 13, 5, 13);
                    line(canvas, 10, 8, 5, 13, 10, 18);
                }
                case SEARCH -> {
                    canvas.drawCircle(10, 10, 5.5f, paint);
                    line(canvas, 14, 14, 20, 20);
                }
                case MIC -> {
                    canvas.drawRoundRect(9, 2, 15, 14, 3, 3, paint);
                    canvas.drawArc(5, 4, 19, 18, 0, 180, false, paint);
                    line(canvas, 12, 18, 12, 22);
                }
                case SMILE -> {
                    canvas.drawCircle(12, 12, 9, paint);
                    canvas.drawPoint(9, 10, paint);
                    canvas.drawPoint(15, 10, paint);
                    canvas.drawArc(7, 8, 17, 17, 25, 130, false, paint);
                }
                case LANGUAGE -> {
                    canvas.drawCircle(12, 12, 8.5f, paint);
                    canvas.drawOval(8.5f, 3.5f, 15.5f, 20.5f, paint);
                    line(canvas, 4, 12, 20, 12);
                }
                case SHIFT, CAPS -> {
                    line(canvas, 12, 3, 21, 12, 16, 12, 16, 18, 8, 18, 8, 12, 3, 12, 12, 3);
                    if (icon == Icon.CAPS) line(canvas, 8, 21, 16, 21);
                }
                case DELETE -> {
                    line(canvas, 3, 12, 9, 6, 21, 6, 21, 18, 9, 18, 3, 12);
                    line(canvas, 12, 9.5f, 17, 14.5f);
                    line(canvas, 17, 9.5f, 12, 14.5f);
                }
                case CLIPBOARD -> {
                    line(canvas, 8, 5, 5, 5, 5, 21, 19, 21, 19, 5, 16, 5);
                    canvas.drawRoundRect(8, 3, 16, 7.5f, 1.5f, 1.5f, paint);
                    line(canvas, 9, 12, 15, 12);
                    line(canvas, 9, 16, 15, 16);
                }
                case SETTINGS -> {
                    canvas.drawCircle(12, 12, 2.8f, paint);
                    line(canvas, 10, 3, 14, 3, 15, 6.2f, 18.3f, 6.4f, 20.3f, 9.9f,
                            18.5f, 12, 20.3f, 14.1f, 18.3f, 17.6f, 15, 17.8f, 14, 21,
                            10, 21, 9, 17.8f, 5.7f, 17.6f, 3.7f, 14.1f, 5.5f, 12,
                            3.7f, 9.9f, 5.7f, 6.4f, 9, 6.2f, 10, 3);
                }
            }
            canvas.restore();
        }

        private void line(Canvas canvas, float... points) {
            path.rewind();
            path.moveTo(points[0], points[1]);
            for (int i = 2; i < points.length; i += 2) {
                path.lineTo(points[i], points[i + 1]);
            }
            canvas.drawPath(path, paint);
        }
    }
}
