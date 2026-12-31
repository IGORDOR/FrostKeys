package dev.frostkeys.ime;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Locale;

final class ColorPicker extends LinearLayout {
    private final float[] hsv = new float[3];
    private final EditText[] fields = new EditText[4];
    private final View preview;
    private final TextView error;
    private final TextView save;
    private final FrostColors colors;
    private final Plane plane;
    private final Plane hue;
    private boolean syncing;
    private int color;

    ColorPicker(Context context, FrostColors colors, int initial, TextView save) {
        super(context);
        this.colors = colors;
        this.save = save;
        setOrientation(VERTICAL);
        setFocusableInTouchMode(true);
        plane = new Plane(false);
        hue = new Plane(true);
        addView(plane, new LayoutParams(-1, dp(166)));
        addView(hue, new LayoutParams(-1, dp(48)));
        LinearLayout rgb = new LinearLayout(context);
        LinearLayout hex = new LinearLayout(context);
        addView(rgb);
        addView(hex);
        preview = new View(context);
        preview.setContentDescription(context.getString(R.string.custom_color));
        hex.setGravity(Gravity.CENTER_VERTICAL);
        hex.addView(preview, new LayoutParams(dp(46), dp(46)));
        String[] labels = {"R", "G", "B", "HEX"};
        for (int i = 0; i < fields.length; i++) {
            LinearLayout box = new LinearLayout(context);
            box.setOrientation(VERTICAL);
            TextView label = new TextView(context);
            label.setText(labels[i]);
            label.setTextColor(colors.muted);
            label.setTextSize(13);
            EditText input = fields[i] = new EditText(context);
            input.setId(View.generateViewId());
            label.setLabelFor(input.getId());
            input.setTextColor(colors.text);
            input.setTextSize(16);
            input.setSingleLine();
            input.setSelectAllOnFocus(true);
            input.setInputType(i == 3 ? InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                    | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS : InputType.TYPE_CLASS_NUMBER);
            input.setImeOptions((i == 3 ? EditorInfo.IME_ACTION_DONE : EditorInfo.IME_ACTION_NEXT)
                    | EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
            input.setGravity(Gravity.CENTER);
            input.setBackground(FrostColors.shape(context, colors.surface, 12));
            input.setPadding(dp(4), 0, dp(4), 0);
            input.setMinHeight(dp(48));
            box.addView(label);
            box.addView(input);
            LayoutParams params = new LayoutParams(0, -2, 1);
            params.setMarginStart(i == 0 ? 0 : dp(8));
            params.topMargin = dp(6);
            (i == 3 ? hex : rgb).addView(box, params);
            int index = i;
            input.addTextChangedListener(new TextWatcher() {
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                public void onTextChanged(CharSequence s, int start, int before, int count) {}
                public void afterTextChanged(Editable s) { if (!syncing) read(index); }
            });
        }
        error = new TextView(context);
        error.setTextColor(colors.dark ? 0xffffb4ab : 0xffba1a1a);
        error.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
        addView(error);
        Color.colorToHSV(initial, hsv);
        display(initial, -1);
    }

    int value() { return color; }
    private int dp(int size) { return FrostColors.dp(getContext(), size); }

    static int parse(String hex, String r, String g, String b) {
        if (hex != null) {
            String digits = hex.trim();
            if (!digits.matches("#?[0-9a-fA-F]{6}")) throw new NumberFormatException();
            return 0xff000000 | Integer.parseInt(digits.substring(digits.length() - 6), 16);
        }
        int result = 0xff;
        for (String part : new String[]{r, g, b}) {
            if (!part.matches("[0-9]{1,3}")) throw new NumberFormatException();
            int channel = Integer.parseInt(part);
            if (channel > 255) throw new NumberFormatException();
            result = (result << 8) | channel;
        }
        return result;
    }

    private void read(int index) {
        try {
            int next = parse(index == 3 ? fields[3].getText().toString() : null,
                    fields[0].getText().toString(), fields[1].getText().toString(), fields[2].getText().toString());
            float lastHue = hsv[0];
            Color.colorToHSV(next, hsv);
            if (hsv[1] == 0) hsv[0] = lastHue;
            display(next, index);
        } catch (NumberFormatException invalid) {
            error.setText(index == 3 ? R.string.invalid_hex : R.string.invalid_rgb);
            error.setVisibility(VISIBLE);
            save.setEnabled(false);
            save.setAlpha(0.45f);
        }
    }

    private void display(int next, int source) {
        color = next;
        syncing = true;
        String[] values = {Integer.toString(Color.red(next)), Integer.toString(Color.green(next)),
                Integer.toString(Color.blue(next)), String.format(Locale.ROOT, "#%06X", next & 0xffffff)};
        for (int i = 0; i < fields.length; i++) {
            if (i != source && !values[i].contentEquals(fields[i].getText())) fields[i].setText(values[i]);
        }
        syncing = false;
        error.setVisibility(GONE);
        save.setEnabled(true);
        save.setAlpha(1f);
        var dot = FrostColors.shape(getContext(), next, 23);
        dot.setStroke(dp(1), colors.muted);
        preview.setBackground(dot);
        plane.invalidate();
        hue.invalidate();
    }

    private final class Plane extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final boolean rainbow;
        private final int pad = dp(10);
        private final int[] spectrum = {Color.RED, Color.YELLOW, Color.GREEN, Color.CYAN,
                Color.BLUE, Color.MAGENTA, Color.RED};

        Plane(boolean rainbow) {
            super(ColorPicker.this.getContext());
            this.rainbow = rainbow;
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        @Override protected void onDraw(Canvas canvas) {
            float right = getWidth() - pad;
            float top = rainbow ? getHeight()/2f - dp(9) : pad;
            float bottom = getHeight() - top;
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(rainbow
                    ? new LinearGradient(pad, 0, right, 0, spectrum, null, Shader.TileMode.CLAMP)
                    : new LinearGradient(pad, 0, right, 0, Color.WHITE,
                            Color.HSVToColor(new float[]{hsv[0], 1, 1}), Shader.TileMode.CLAMP));
            canvas.drawRoundRect(pad, top, right, bottom, pad, pad, paint);
            if (!rainbow) {
                paint.setShader(new LinearGradient(0, top, 0, bottom, Color.TRANSPARENT, Color.BLACK,
                        Shader.TileMode.CLAMP));
                canvas.drawRoundRect(pad, top, right, bottom, pad, pad, paint);
            }
            paint.setShader(null);
            float x = pad + (right - pad) * (rainbow ? hsv[0] / 360f : hsv[1]);
            float y = rainbow ? getHeight()/2f : top + (bottom - top) * (1 - hsv[2]);
            paint.setStyle(Paint.Style.STROKE);
            paint.setColor(0x99000000);
            paint.setStrokeWidth(dp(4));
            canvas.drawCircle(x, y, dp(8), paint);
            paint.setColor(Color.WHITE);
            paint.setStrokeWidth(dp(2));
            canvas.drawCircle(x, y, dp(8), paint);
        }

        private float fraction(float value, int size) {
            return Math.max(0, Math.min(1, (value - pad) / Math.max(1, size - 2 * pad)));
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_CANCEL) return true;
            if (action == MotionEvent.ACTION_DOWN) {
                getParent().requestDisallowInterceptTouchEvent(true);
                ColorPicker.this.requestFocus();
                getContext().getSystemService(android.view.inputmethod.InputMethodManager.class)
                        .hideSoftInputFromWindow(getWindowToken(), 0);
            }
            float x = fraction(event.getX(), getWidth());
            if (rainbow) hsv[0] = x * 359.999f;
            else {
                hsv[1] = x;
                hsv[2] = 1 - fraction(event.getY(), getHeight());
            }
            display(Color.HSVToColor(hsv), -1);
            if (action == MotionEvent.ACTION_UP) performClick();
            return true;
        }

        @Override public boolean performClick() { super.performClick(); return true; }
    }
}
