package dev.frostkeys.ime;

import android.Manifest;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.widget.Toast;
import android.content.ClipData;
import android.content.ClipDescription;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.inputmethodservice.InputMethodService;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.text.TextUtils;
import android.view.KeyEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.InputMethodManager;
import android.view.inputmethod.SurroundingText;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

public final class FrostInputService extends InputMethodService {
    private static final String[] ENGLISH = {"qwertyuiop", "asdfghjkl", "zxcvbnm"};
    private static final String[] RUSSIAN = {"йцукенгшщзхъ", "фывапролджэ", "ячсмитьбю"};
    private static final String[][] SYMBOLS = {
        {"1234567890", "@#$%&-+()", "/:;'\"!?"},
        {"~`|•√π÷×¶∆", "£¢€¥^°={}", "_©®™[]\\"}
    };
    private static final String[] DIAL_PAD = {"123", "456", "789"};
    private static final int PREFIX_WINDOW = WordSuggestions.MAX_LENGTH + 1;
    private static final int MAX_CLIPS = 8;
    private static final int MAX_CLIP_LENGTH = 8192;

    private SharedPreferences settings;
    private final SharedPreferences.OnSharedPreferenceChangeListener appearanceListener = (prefs, key) -> {
        if (WordSuggestions.PERSONAL_WORDS.equals(key)) {
            updatePersonalWords();
        } else if ("palette".equals(key) || "disable_motion".equals(key)
                || (key != null && key.startsWith("theme_"))) {
            colors = new FrostColors(this);
            if (isInputViewShown()) {
                updateGlass();
                drawKeys();
            }
        } else if (isInputViewShown() && key != null && key.startsWith("keys_")) {
            drawKeys();
        }
    };
    private WindowManager windowManager;
    private final Consumer<Boolean> blurListener = enabled -> {
        crossWindowBlur = enabled;
        updateGlass();
    };
    private KeyboardView keyboard;
    private FrostColors colors;
    private EditorInfo editor;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable updateSuggestions = this::refreshSuggestions;
    private WordSuggestions dictionary;
    private boolean destroyed;
    private ClipboardManager clipboard;
    private final ClipboardManager.OnPrimaryClipChangedListener clipboardListener = this::captureClipboard;
    private final List<String> clips = new ArrayList<>();
    private boolean clipboardListening;
    private boolean clipboardOpen;
    private boolean emojiOpen;
    private static final String CLEARED_THROUGH = "clipboard_cleared_through";
    private static final String USED_CLIP = "clipboard_used_timestamp";
    private long clearedThrough;
    private String pendingClip;
    private long clipTimestamp = -1;
    private long usedClip;
    private boolean crossWindowBlur;
    private boolean russian;
    private boolean shifted;
    private boolean capsLock;
    private int symbolPage;
    private boolean symbols;
    private boolean symbolBeforeSpace;
    private boolean numberPad;
    private boolean phonePad;
    private long lastShift;

    @Override public void onCreate() {
        setTheme(R.style.Theme_MaterialKeyboard_Ime);
        super.onCreate();
        settings = getSharedPreferences("settings", MODE_PRIVATE);
        clearedThrough = settings.getLong(CLEARED_THROUGH, -1);
        usedClip = settings.getLong(USED_CLIP, -1);
        if (clearedThrough < 0) {
            // Older versions lost the clear marker on update. Migrate once.
            try {
                clearedThrough = getPackageManager().getPackageInfo(getPackageName(), 0).lastUpdateTime;
            } catch (android.content.pm.PackageManager.NameNotFoundException unavailable) {
                clearedThrough = System.currentTimeMillis();
            }
            settings.edit().putLong(CLEARED_THROUGH, clearedThrough).apply();
        }
        settings.registerOnSharedPreferenceChangeListener(appearanceListener);
        russian = settings.getBoolean("russian", true);
        colors = new FrostColors(this);
        clipboard = getSystemService(ClipboardManager.class);
        var resources = getResources();
        new Thread(() -> {
            WordSuggestions loaded = new WordSuggestions(resources);
            main.post(() -> {
                if (destroyed) return;
                dictionary = loaded;
                updatePersonalWords();
            });
        }, "MaterialKeyboardDictionary").start();
        if (Build.VERSION.SDK_INT >= 31) {
            windowManager = getSystemService(WindowManager.class);
            crossWindowBlur = windowManager.isCrossWindowBlurEnabled();
            windowManager.addCrossWindowBlurEnabledListener(getMainExecutor(), blurListener);
        }
    }

    @Override public View onCreateInputView() {
        keyboard = new KeyboardView(this);
        drawKeys();
        return keyboard;
    }

    @Override public boolean onEvaluateFullscreenMode() {
        return false;
    }

    @Override public void onStartInput(EditorInfo info, boolean restarting) {
        releaseVoice();
        super.onStartInput(info, restarting);
        if (keyboard != null) keyboard.showSuggestions("", Collections.emptyList(), false);
        editor = info;
        emojiOpen = false;
        clipboardOpen = false;
        lastShift = 0;
        int kind = info == null ? 0 : info.inputType & InputType.TYPE_MASK_CLASS;
        phonePad = kind == InputType.TYPE_CLASS_PHONE;
        numberPad = kind == InputType.TYPE_CLASS_NUMBER || phonePad;
        symbols = kind == InputType.TYPE_CLASS_DATETIME;
        symbolPage = 0;
        symbolBeforeSpace = false;
        capsLock = false;
        updateShiftFromEditor();
        drawKeys();
    }

    @Override public void onStartInputView(EditorInfo info, boolean restarting) {
        super.onStartInputView(info, restarting);
        if (clipboard != null && !clipboardListening) {
            clipboard.addPrimaryClipChangedListener(clipboardListener);
            clipboardListening = true;
        }
        pendingClip = null;
        if (hasSuggestionStrip()) rememberCurrentClip();
        updateGlass();
        drawKeys();
    }

    @Override public void onWindowShown() {
        super.onWindowShown();
        updateGlass();
    }

    @Override public void onConfigurationChanged(Configuration configuration) {
        colors = new FrostColors(this);
        super.onConfigurationChanged(configuration);
        updateGlass();
        drawKeys();
    }

    @Override public void onUpdateSelection(int oldStart, int oldEnd, int newStart, int newEnd,
            int candidatesStart, int candidatesEnd) {
        super.onUpdateSelection(oldStart, oldEnd, newStart, newEnd, candidatesStart, candidatesEnd);
        if (lastShift == 0 && !capsLock && !emojiOpen && !symbols && !numberPad && updateShiftFromEditor()) {
            drawKeys();
        } else {
            scheduleSuggestions();
        }
    }

    @Override public void onFinishInputView(boolean finishingInput) {
        releaseVoice();
        if (keyboard != null) keyboard.dismissAlternate();
        stopClipboardListener();
        emojiOpen = false;
        clipboardOpen = false;
        main.removeCallbacks(updateSuggestions);
        super.onFinishInputView(finishingInput);
    }

    @Override public void onDestroy() {
        releaseVoice();
        destroyed = true;
        settings.unregisterOnSharedPreferenceChangeListener(appearanceListener);
        stopClipboardListener();
        main.removeCallbacks(updateSuggestions);
        if (Build.VERSION.SDK_INT >= 31 && windowManager != null) {
            windowManager.removeCrossWindowBlurEnabledListener(blurListener);
        }
        super.onDestroy();
    }

    private boolean updateShiftFromEditor() {
        InputConnection input = getCurrentInputConnection();
        boolean wasShifted = shifted;
        shifted = !symbols && !numberPad && editor != null && input != null
                && (editor.inputType & InputType.TYPE_MASK_CLASS) == InputType.TYPE_CLASS_TEXT
                && input.getCursorCapsMode(editor.inputType) != 0;
        return wasShifted != shifted;
    }

    @SuppressWarnings("deprecation")
    private void updateGlass() {
        if (colors == null || settings == null || getWindow() == null) return;
        Window window = getWindow().getWindow();
        if (window == null) return;

        var photo = ThemePhoto.load(this, settings.getString("theme_photo", ""));
        boolean blur = colors.glass && photo == null && Build.VERSION.SDK_INT >= 31 && crossWindowBlur;
        window.setBackgroundDrawable(colors.glass ? colors.frostedPanel(this, blur)
                : new android.graphics.drawable.ColorDrawable(colors.surface));
        if (keyboard != null) {
            int shade = settings.getInt("theme_shade", 45);
            keyboard.setBackground(photo == null ? null : new ThemePhoto(photo,
                    FrostColors.withAlpha(colors.surface, Math.round(shade * 2.55f))));
        }
        if (window.getAttributes().format != PixelFormat.TRANSLUCENT) {
            window.setFormat(PixelFormat.TRANSLUCENT);
        }
        window.setNavigationBarColor(Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= 29) window.setNavigationBarContrastEnforced(false);
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController controller = window.getInsetsController();
            if (controller != null) {
                int lightNav = WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                controller.setSystemBarsAppearance(colors.dark ? 0 : lightNav, lightNav);
            }
        } else {
            View decor = window.getDecorView();
            int flags = decor.getSystemUiVisibility();
            decor.setSystemUiVisibility(colors.dark ? flags & ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
                    : flags | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        }
        if (Build.VERSION.SDK_INT >= 31) {
            window.setBackgroundBlurRadius(blur ? Math.min(180, FrostColors.dp(this, 76)) : 0);
        }
    }

    private void drawKeys() {
        drawKeys(KeyboardView.Motion.NONE);
    }

    private void drawKeys(KeyboardView.Motion motion) {
        if (keyboard == null || colors == null) return;
        String[] rows = numberPad ? DIAL_PAD : symbols ? SYMBOLS[symbolPage]
                : russian ? RUSSIAN : ENGLISH;
        boolean uppercase = !symbols && !numberPad && (shifted || capsLock);
        keyboard.render(colors, rows, russian, uppercase, capsLock, symbols, numberPad,
                phonePad, symbolPage, actionIcon(), actionLabel(), motion);
        scheduleSuggestions();
    }

    boolean canUseTextTools() {
        return editor != null && (editor.inputType & InputType.TYPE_MASK_CLASS)
                == InputType.TYPE_CLASS_TEXT && !isPassword();
    }

    boolean isEmojiOpen() {
        return emojiOpen && canUseTextTools();
    }

    void toggleEmoji() {
        if (!canUseTextTools()) return;
        clipboardOpen = false;
        emojiOpen = !emojiOpen;
        if (!emojiOpen && !capsLock) updateShiftFromEditor();
        drawKeys();
    }

    private Dictation voice;

    int voiceStatus() {
        return voice == null ? 0 : voice.status;
    }

    void startVoiceInput() {
        if (voice != null || !canUseTextTools() || !isInputViewShown()) return;
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            Toast.makeText(this, R.string.enable_voice, Toast.LENGTH_LONG).show();
            return;
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            startActivity(new Intent(this, MicPermissionActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return;
        }
        InputConnection target = getCurrentInputConnection();
        if (target == null) return;
        clipboardOpen = emojiOpen = false;
        try {
            voice = new Dictation(target);
            voice.start();
        } catch (RuntimeException unavailable) {
            cancelVoice();
            Toast.makeText(this, R.string.enable_voice, Toast.LENGTH_LONG).show();
        }
    }

    void finishVoice() {
        if (voice == null || voice.status != R.string.voice_listening) return;
        voice.onEndOfSpeech();
        voice.recognizer.stopListening();
    }

    void cancelVoice() {
        releaseVoice();
        drawKeys();
    }

    @Override public void onWindowHidden() {
        releaseVoice();
        super.onWindowHidden();
    }

    private void releaseVoice() {
        Dictation old = voice;
        voice = null;
        if (old == null) return;
        main.removeCallbacks(old.timeout);
        old.recognizer.cancel();
        old.recognizer.destroy();
    }

    private final class Dictation implements RecognitionListener {
        final SpeechRecognizer recognizer = SpeechRecognizer.createSpeechRecognizer(FrostInputService.this);
        final InputConnection target;
        final Runnable timeout = () -> onError(SpeechRecognizer.ERROR_SPEECH_TIMEOUT);
        int status = R.string.voice_starting;

        Dictation(InputConnection target) { this.target = target; }

        void start() {
            recognizer.setRecognitionListener(this);
            drawKeys();
            main.postDelayed(timeout, 60000);
            recognizer.startListening(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE, russian ? "ru-RU" : "en-US")
                    .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1));
        }

        @Override public void onReadyForSpeech(Bundle params) {
            if (voice != this || status != R.string.voice_starting) return;
            status = R.string.voice_listening;
            drawKeys();
        }

        @Override public void onEndOfSpeech() {
            if (voice != this || status == R.string.voice_processing) return;
            status = R.string.voice_processing;
            main.removeCallbacks(timeout);
            main.postDelayed(timeout, 15000);
            drawKeys();
        }

        @Override public void onResults(Bundle results) {
            if (voice != this) return;
            var matches = results == null ? null : results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
            if (matches == null || matches.isEmpty() || TextUtils.isEmpty(matches.get(0))) {
                onError(SpeechRecognizer.ERROR_NO_MATCH);
                return;
            }
            releaseVoice();
            if (isInputViewShown() && canUseTextTools() && target == getCurrentInputConnection()) {
                type(matches.get(0));
            }
            drawKeys();
        }

        @Override public void onError(int error) {
            if (voice != this) return;
            cancelVoice();
            int message = switch (error) {
                case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> R.string.voice_permission;
                case SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> R.string.voice_network;
                case SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> R.string.voice_silence;
                default -> R.string.enable_voice;
            };
            Toast.makeText(FrostInputService.this, message, Toast.LENGTH_LONG).show();
        }

        @Override public void onBeginningOfSpeech() {}
        @Override public void onRmsChanged(float rms) {}
        @Override public void onBufferReceived(byte[] data) {}
        @Override public void onPartialResults(Bundle partial) {}
        @Override public void onEvent(int type, Bundle params) {}
    }

    boolean canUseClipboard() {
        return clipboard != null && editor != null && editor.inputType != InputType.TYPE_NULL
                && !isPassword();
    }

    boolean isClipboardOpen() {
        return clipboardOpen && canUseClipboard();
    }

    void toggleClipboard() {
        if (!canUseClipboard()) return;
        emojiOpen = false;
        clipboardOpen = !clipboardOpen;
        if (clipboardOpen) rememberCurrentClip();
        drawKeys();
    }

    List<String> clipboardEntries() {
        return canKeepClipHistory() ? new ArrayList<>(clips) : Collections.emptyList();
    }

    void clearClipHistory() {
        clips.clear();
        pendingClip = null;
        ClipDescription current = clipboard.getPrimaryClipDescription();
        clearedThrough = Math.max(clipTimestamp, current == null
                ? System.currentTimeMillis() : current.getTimestamp());
        settings.edit().putLong(CLEARED_THROUGH, clearedThrough).apply();
        drawKeys();
    }

    void pasteSystemClipboard() {
        InputConnection input = getCurrentInputConnection();
        if (isClipboardOpen() && input != null && input.performContextMenuAction(android.R.id.paste)) {
            clipboardOpen = false;
            drawKeys();
        }
    }

    void pasteSavedClip(String text) {
        if (!isClipboardOpen() || !canKeepClipHistory() || !clips.contains(text)) return;
        InputConnection input = getCurrentInputConnection();
        if (input != null && input.commitText(text, 1)) {
            symbolBeforeSpace = false;
            lastShift = 0;
            clipboardOpen = false;
            if (!capsLock) updateShiftFromEditor();
            drawKeys();
        }
    }

    private boolean canKeepClipHistory() {
        return canUseClipboard()
                && (editor.imeOptions & EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) == 0;
    }

    private void captureClipboard() {
        if (!clipboardListening) return;
        if (rememberCurrentClip() && isClipboardOpen()) drawKeys();
        else scheduleSuggestions();
    }

    private boolean rememberCurrentClip() {
        pendingClip = null;
        if (!canKeepClipHistory()) return false;
        ClipDescription description = clipboard.getPrimaryClipDescription();
        if (description == null || !description.hasMimeType("text/*") || isSensitive(description)) {
            return false;
        }
        if (description.getTimestamp() <= clearedThrough) return false;
        ClipData clip = clipboard.getPrimaryClip();
        if (clip == null || clip.getItemCount() == 0 || isSensitive(clip.getDescription())) return false;
        CharSequence value = clip.getItemAt(0).getText();
        if (TextUtils.isEmpty(value) || value.length() > MAX_CLIP_LENGTH) return false;
        String text = value.toString();
        long timestamp = clip.getDescription().getTimestamp();
        boolean sameText = !clips.isEmpty() && clips.get(0).equals(text);
        if (timestamp <= clearedThrough) return false;
        clipTimestamp = timestamp;
        if (timestamp != usedClip && !text.trim().isEmpty()) pendingClip = text;
        if (sameText) return false;
        clips.remove(text);
        clips.add(0, text);
        if (clips.size() > MAX_CLIPS) clips.remove(MAX_CLIPS);
        return true;
    }

    private static boolean isSensitive(ClipDescription description) {
        var extras = description.getExtras();
        return extras != null && extras.getBoolean("android.content.extra.IS_SENSITIVE");
    }

    private void stopClipboardListener() {
        if (clipboardListening) {
            clipboard.removePrimaryClipChangedListener(clipboardListener);
            clipboardListening = false;
        }
    }

    private boolean isPassword() {
        int kind = editor.inputType & InputType.TYPE_MASK_CLASS;
        int variation = editor.inputType & InputType.TYPE_MASK_VARIATION;
        if (kind == InputType.TYPE_CLASS_NUMBER) {
            return variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD;
        }
        return kind == InputType.TYPE_CLASS_TEXT
                && (variation == InputType.TYPE_TEXT_VARIATION_PASSWORD
                    || variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                    || variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD);
    }

    boolean hasSuggestionStrip() {
        return voice == null && !emojiOpen && !symbols && reservesSuggestionSpace();
    }

    boolean reservesSuggestionSpace() {
        if (editor == null || isPassword() || numberPad) return false;
        int type = editor.inputType;
        if ((type & InputType.TYPE_MASK_CLASS) != InputType.TYPE_CLASS_TEXT
                || (type & (InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                         | InputType.TYPE_TEXT_FLAG_AUTO_COMPLETE)) != 0) return false;
        int variation = type & InputType.TYPE_MASK_VARIATION;
        return variation != InputType.TYPE_TEXT_VARIATION_URI
                && variation != InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
                && variation != InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS
                && variation != InputType.TYPE_TEXT_VARIATION_FILTER;
    }

    private void updatePersonalWords() {
        if (dictionary == null) return;
        dictionary.setPersonalWords(settings.getStringSet(WordSuggestions.PERSONAL_WORDS, Collections.emptySet()));
        scheduleSuggestions();
    }

    private void scheduleSuggestions() {
        main.removeCallbacks(updateSuggestions);
        if (keyboard != null && !isClipboardOpen() && hasSuggestionStrip()) {
            main.postDelayed(updateSuggestions, 55);
        }
    }

    private void refreshSuggestions() {
        refreshSuggestions(true);
    }

    private void refreshSuggestionsImmediately() {
        main.removeCallbacks(updateSuggestions);
        refreshSuggestions(false);
    }

    private void refreshSuggestions(boolean animate) {
        if (dictionary == null || !isInputViewShown() || keyboard == null
                || isClipboardOpen() || !hasSuggestionStrip()) return;
        WordContext current = readWordContext(getCurrentInputConnection());
        if (current != null && current.prefix.isEmpty() && pendingClip != null && canKeepClipHistory()) {
            keyboard.showPasteSuggestion(pendingClip, animate);
        } else if (current == null) {
            keyboard.showSuggestions("", Collections.emptyList(), animate);
        } else {
            keyboard.showSuggestions(current.prefix, dictionary.find(current.prefix, russian, capsLock), animate);
        }
    }

    void pasteSuggestion(String text) {
        if (!hasSuggestionStrip() || isClipboardOpen() || !canKeepClipHistory()) return;
        InputConnection input = getCurrentInputConnection();
        WordContext current = readWordContext(input);
        // Recheck the clipboard and cursor in case the visible chip is stale.
        rememberCurrentClip();
        if (current != null && current.prefix.isEmpty() && text.equals(pendingClip)
                && input.commitText(text, 1)) {
            usedClip = clipTimestamp;
            settings.edit().putLong(USED_CLIP, usedClip).apply();
            pendingClip = null;
            symbolBeforeSpace = false;
            afterTyping();
        }
        refreshSuggestionsImmediately();
    }

    void pickSuggestion(String shownPrefix, String word) {
        if (!hasSuggestionStrip() || isClipboardOpen()) return;
        InputConnection input = getCurrentInputConnection();
        WordContext current = readWordContext(input);
        if (current == null || !current.prefix.equals(shownPrefix)) {
            scheduleSuggestions();
            return;
        }
        String replacement = current.atEnd ? word + " " : word;
        int remove = current.prefix.length();
        if (remove == 0) {
            type(replacement);
        } else if (Build.VERSION.SDK_INT >= 34 && current.cursor >= remove
                && input.replaceText(current.cursor - remove, current.cursor, replacement, 1, null)) {
            afterTyping();
        } else {
            input.beginBatchEdit();
            try {
                if (input.deleteSurroundingText(remove, 0)) {
                    if (input.commitText(replacement, 1)) afterTyping();
                    else input.commitText(current.prefix, 1);
                }
            } finally {
                input.endBatchEdit();
            }
        }
    }

    private static WordContext readWordContext(InputConnection input) {
        if (input == null) return null;
        CharSequence before = null;
        CharSequence after = null;
        int cursor = -1;
        if (Build.VERSION.SDK_INT >= 31) {
            SurroundingText surrounding = input.getSurroundingText(PREFIX_WINDOW, 1, 0);
            if (surrounding != null) {
                int start = surrounding.getSelectionStart();
                if (start != surrounding.getSelectionEnd()) return null;
                CharSequence text = surrounding.getText();
                before = text.subSequence(0, start);
                after = text.subSequence(start, text.length());
                if (surrounding.getOffset() >= 0) cursor = surrounding.getOffset() + start;
            }
        }
        if (before == null) {
            if (!TextUtils.isEmpty(input.getSelectedText(0))) return null;
            before = input.getTextBeforeCursor(PREFIX_WINDOW, 0);
            after = input.getTextAfterCursor(1, 0);
        }
        if (before == null || after == null
                || (after.length() > 0 && WordSuggestions.isWordCharacter(after.charAt(0)))) {
            return null;
        }
        int start = before.length();
        while (start > 0 && WordSuggestions.isWordCharacter(before.charAt(start - 1))) start--;
        if (start == 0 && before.length() >= PREFIX_WINDOW) return null;
        return new WordContext(before.subSequence(start, before.length()).toString(),
                after.length() == 0, cursor);
    }

    private static final class WordContext {
        final String prefix;
        final boolean atEnd;
        final int cursor;

        WordContext(String prefix, boolean atEnd, int cursor) {
            this.prefix = prefix;
            this.atEnd = atEnd;
            this.cursor = cursor;
        }
    }

    void playKeySound() {
        playKeySound(android.media.AudioManager.FX_KEYPRESS_STANDARD);
    }

    void playKeySound(int effect) {
        if (!settings.getBoolean("key_sound", false)) return;
        android.media.AudioManager audio = getSystemService(android.media.AudioManager.class);
        if (audio != null && audio.getRingerMode() == android.media.AudioManager.RINGER_MODE_NORMAL) {
            audio.playSoundEffect(effect, 0.35f);
        }
    }

    boolean isKeyVibrationEnabled() {
        return settings.getBoolean("key_vibration", false);
    }

    private int action() {
        if (editor == null || (editor.imeOptions & EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0) {
            return EditorInfo.IME_ACTION_NONE;
        }
        return editor.imeOptions & EditorInfo.IME_MASK_ACTION;
    }

    private KeyboardView.Icon actionIcon() {
        return switch (action()) {
            case EditorInfo.IME_ACTION_SEARCH -> KeyboardView.Icon.SEARCH;
            case EditorInfo.IME_ACTION_DONE -> KeyboardView.Icon.CHECK;
            case EditorInfo.IME_ACTION_GO, EditorInfo.IME_ACTION_NEXT,
                 EditorInfo.IME_ACTION_SEND -> KeyboardView.Icon.RIGHT;
            case EditorInfo.IME_ACTION_PREVIOUS -> KeyboardView.Icon.LEFT;
            default -> KeyboardView.Icon.ENTER;
        };
    }

    private String actionLabel() {
        if (editor != null && !TextUtils.isEmpty(editor.actionLabel)) {
            return editor.actionLabel.toString();
        }
        return switch (action()) {
            case EditorInfo.IME_ACTION_SEARCH -> getResources().getString(R.string.search);
            case EditorInfo.IME_ACTION_DONE -> getResources().getString(R.string.done);
            case EditorInfo.IME_ACTION_GO -> getResources().getString(R.string.go);
            case EditorInfo.IME_ACTION_NEXT -> getResources().getString(R.string.next);
            case EditorInfo.IME_ACTION_PREVIOUS -> getResources().getString(R.string.previous);
            case EditorInfo.IME_ACTION_SEND -> getResources().getString(R.string.send);
            default -> getResources().getString(R.string.new_line);
        };
    }

    void type(String value) {
        InputConnection input = getCurrentInputConnection();
        if (input == null || !input.commitText(value, 1)) return;
        if (symbols && symbolBeforeSpace && " ".equals(value)
                && (editor == null || (editor.inputType & InputType.TYPE_MASK_CLASS) != InputType.TYPE_CLASS_DATETIME)) {
            toggleSymbols();
        }
        symbolBeforeSpace = symbols && value.length() == 1
                && !Character.isDigit(value.charAt(0)) && !" ".equals(value);
        afterTyping();
    }

    private void afterTyping() {
        lastShift = 0;
        if (!emojiOpen && !capsLock && updateShiftFromEditor()) drawKeys();
        else scheduleSuggestions();
    }

    void delete() {
        symbolBeforeSpace = false;
        InputConnection input = getCurrentInputConnection();
        if (input == null) return;
        // Let the editor handle selection and grapheme deletion.
        sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL);
        lastShift = 0;
        scheduleSuggestions();
    }

    void cursor(int keyCode) {
        symbolBeforeSpace = false;
        lastShift = 0;
        sendDownUpKeyEvents(keyCode);
        scheduleSuggestions();
    }

    void enter() {
        symbolBeforeSpace = false;
        InputConnection input = getCurrentInputConnection();
        if (input == null) return;
        if (editor != null && editor.actionId != 0 && !TextUtils.isEmpty(editor.actionLabel)
                && (editor.imeOptions & EditorInfo.IME_FLAG_NO_ENTER_ACTION) == 0) {
            if (input.performEditorAction(editor.actionId)) return;
        }
        if (!sendDefaultEditorAction(true)) sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER);
        lastShift = 0;
        scheduleSuggestions();
    }

    void shift() {
        boolean previousCapsLock = capsLock;
        if (symbols) {
            symbolPage = 1 - symbolPage;
        } else {
            long now = android.os.SystemClock.uptimeMillis();
            if (capsLock) {
                capsLock = false;
                shifted = false;
                lastShift = now;
            } else if (now - lastShift <= 350 && lastShift != 0) {
                capsLock = true;
                shifted = true;
                lastShift = now;
            } else {
                shifted = !shifted;
                lastShift = now;
            }
        }
        drawKeys(symbols ? KeyboardView.Motion.SYMBOLS : KeyboardView.Motion.SHIFT);
        if (previousCapsLock != capsLock) refreshSuggestionsImmediately();
    }

    void toggleSymbols() {
        symbols = !symbols;
        symbolPage = 0;
        symbolBeforeSpace = false;
        if (!capsLock) updateShiftFromEditor();
        drawKeys(KeyboardView.Motion.SYMBOLS);
    }

    void switchLanguage() {
        russian = !russian;
        settings.edit().putBoolean("russian", russian).apply();
        drawKeys(KeyboardView.Motion.LANGUAGE);
        refreshSuggestionsImmediately();
    }

    String keyLabel(String value, boolean uppercase) {
        if (!uppercase) return value;
        return value.toUpperCase(russian ? Locale.forLanguageTag("ru") : Locale.ENGLISH);
    }

    void showSystemKeyboards() {
        getSystemService(InputMethodManager.class).showInputMethodPicker();
    }

    void openSettings() {
        startActivity(new Intent(this, SetupActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP
                        | Intent.FLAG_ACTIVITY_SINGLE_TOP));
        requestHideSelf(0);
    }
}
