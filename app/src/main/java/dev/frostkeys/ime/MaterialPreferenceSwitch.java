package dev.frostkeys.ime;

import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.Gravity;
import android.view.animation.PathInterpolator;
import android.widget.CompoundButton;

final class MaterialPreferenceSwitch extends CompoundButton {
    private static final PathInterpolator EASING = new PathInterpolator(0.2f, 0f, 0f, 1f);
    private static final ArgbEvaluator COLORS = new ArgbEvaluator();

    private final FrostColors palette;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path check = new Path();
    private ValueAnimator motion;
    private float checkedFraction;

    MaterialPreferenceSwitch(Context context, FrostColors palette) {
        super(context);
        this.palette = palette;
        setButtonDrawable(0);
        setBackground(FrostColors.ripple(context, Color.TRANSPARENT, palette.text, 16));
        setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        setMinHeight(dp(52));
        setPaddingRelative(dp(8), dp(6), dp(68), dp(6));
        setTextSize(15);
        setAllCaps(false);
        setTextColor(new ColorStateList(
                new int[][] {{-android.R.attr.state_enabled}, {}},
                new int[] {FrostColors.withAlpha(palette.text, 116), palette.text}));
        setFocusable(true);
        setClickable(true);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
    }

    @Override public CharSequence getAccessibilityClassName() {
        return "android.widget.Switch";
    }

    @Override public void setChecked(boolean checked) {
        boolean changed = checked != isChecked();
        super.setChecked(checked);
        if (!changed) return;

        if (motion != null) motion.cancel();
        float target = isChecked() ? 1f : 0f;
        if (!isAttachedToWindow() || !isLaidOut() || !FrostColors.animations(getContext())) {
            checkedFraction = target;
            invalidate();
            return;
        }

        motion = ValueAnimator.ofFloat(checkedFraction, target);
        motion.setDuration(190);
        motion.setInterpolator(EASING);
        motion.addUpdateListener(animation -> {
            checkedFraction = (float) animation.getAnimatedValue();
            invalidate();
        });
        motion.start();
    }

    @Override protected void onDetachedFromWindow() {
        if (motion != null) motion.cancel();
        checkedFraction = isChecked() ? 1f : 0f;
        super.onDetachedFromWindow();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float fraction = checkedFraction;
        boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
        float width = dp(52);
        float height = dp(32);
        float left = rtl ? dp(8) : getWidth() - dp(8) - width;
        float top = (getHeight() - height) / 2f;
        float centerY = top + height / 2f;
        float edge = dp(1);

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(tone(palette.surface, palette.primary));
        canvas.drawRoundRect(left, top, left + width, top + height, height / 2f, height / 2f, paint);

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2 * edge);
        paint.setColor(tone(palette.muted, palette.primary));
        float corner = height / 2f - edge;
        canvas.drawRoundRect(left + edge, top + edge, left + width - edge, top + height - edge,
                corner, corner, paint);

        float offset = dp(16) + (width - dp(32)) * fraction;
        float centerX = rtl ? left + width - offset : left + offset;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(tone(palette.muted, palette.onPrimary));
        canvas.drawCircle(centerX, centerY, dp(8) + dp(4) * fraction, paint);

        if (fraction > 0) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(2));
            paint.setColor(FrostColors.withAlpha(palette.primary,
                    Math.round((isEnabled() ? 255 : 110) * fraction)));
            check.rewind();
            check.moveTo(centerX - dp(4), centerY);
            check.lineTo(centerX - dp(1), centerY + dp(3));
            check.lineTo(centerX + dp(5), centerY - dp(3));
            canvas.drawPath(check, paint);
        }
    }

    private int tone(int off, int on) {
        int color = (Integer) COLORS.evaluate(checkedFraction, off, on);
        return isEnabled() ? color : FrostColors.withAlpha(color, 110);
    }

    private int dp(float value) {
        return FrostColors.dp(getContext(), value);
    }
}
