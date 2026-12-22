package com.focusbreak.poc;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.Gravity;
import android.widget.LinearLayout;
import androidx.appcompat.widget.AppCompatButton;
import androidx.interpolator.view.animation.FastOutSlowInInterpolator;
import java.time.LocalDate;
import java.time.format.TextStyle;
import java.util.Locale;
import java.util.function.IntConsumer;

public final class WeeklyBarChartView extends LinearLayout {
    private final float density = getResources().getDisplayMetrics().density;
    private final DayButton[] bars = new DayButton[7];
    private ValueAnimator animation;
    private IntConsumer onSelected;

    public WeeklyBarChartView(Context context, AttributeSet attrs) {
        super(context, attrs);
        setOrientation(HORIZONTAL);
        setLayoutDirection(LAYOUT_DIRECTION_LTR);
        for (int i = 0; i < bars.length; i++) {
            int index = i;
            bars[i] = new DayButton(context);
            bars[i].setOnClickListener(view -> select(index));
            addView(bars[i], new LayoutParams(Math.round(48 * density), LayoutParams.WRAP_CONTENT, 1));
        }
    }

    void bind(WeeklyUsage week, String[] descriptions, int selected, IntConsumer listener) {
        if (animation != null) animation.cancel();
        onSelected = listener;
        long max = 1;
        for (HybridDailyUsage day : week.days) max = Math.max(max, day.totalMs());
        for (int i = 0; i < bars.length; i++) {
            DayButton bar = bars[i];
            HybridDailyUsage day = week.days.get(i);
            LocalDate date = LocalDate.parse(day.room.day);
            bar.setText(date.getDayOfWeek().getDisplayName(TextStyle.SHORT, Locale.KOREAN));
            bar.setContentDescription(descriptions[i]);
            bar.bind(day, max);
        }
        select(selected);
        if (!Motion.enabled()) {
            drawFrame(1f);
            return;
        }
        animation = ValueAnimator.ofFloat(0f, 1f);
        animation.setDuration(560);
        animation.setInterpolator(new FastOutSlowInInterpolator());
        animation.addUpdateListener(value -> drawFrame((float) value.getAnimatedValue()));
        animation.start();
    }

    private void select(int index) {
        for (int i = 0; i < bars.length; i++) {
            bars[i].setSelected(i == index);
            bars[i].setTextColor(getContext().getColor(i == index ? R.color.accent : R.color.text_secondary));
        }
        if (onSelected != null) onSelected.accept(index);
    }

    private void drawFrame(float fraction) {
        for (DayButton bar : bars) bar.drawFrame(fraction);
    }

    @Override
    protected void onDetachedFromWindow() {
        if (animation != null) animation.cancel();
        super.onDetachedFromWindow();
    }

    private final class DayButton extends AppCompatButton {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path mask = new Path();
        private final int[] colors = {R.color.category_productive, R.color.category_wasteful,
                R.color.category_unclassified};
        private final float[] current = new float[3];
        private final float[] from = new float[3];
        private final float[] target = new float[3];

        DayButton(Context context) {
            super(context, null, 0);
            setGravity(Gravity.CENTER_HORIZONTAL | Gravity.BOTTOM);
            setTextSize(14);
            setPadding(0, Math.round(130 * density), 0, Math.round(8 * density));
            setFocusable(true);
            Motion.attachPressFeedback(this);
        }

        void bind(HybridDailyUsage day, long max) {
            System.arraycopy(current, 0, from, 0, current.length);
            float unit = 108 * density / max;
            target[0] = day.productiveMs * unit;
            target[1] = day.wastefulMs * unit;
            target[2] = day.unclassifiedMs * unit;
        }

        void drawFrame(float fraction) {
            for (int i = 0; i < current.length; i++) {
                current[i] = from[i] + (target[i] - from[i]) * fraction;
            }
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float x = getWidth() / 2f;
            float bottom = 120 * density;
            float top = bottom - (current[0] + current[1] + current[2]);
            float radius = 6 * density;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(getContext().getColor(R.color.page_background));
            canvas.drawRoundRect(x - 11 * density, 12 * density, x + 11 * density, bottom, radius, radius, paint);
            mask.reset();
            mask.addRoundRect(x - 11 * density, top, x + 11 * density, bottom, radius, radius, Path.Direction.CW);
            canvas.save();
            canvas.clipPath(mask);
            for (int i = 0; i < current.length; i++) {
                paint.setColor(getContext().getColor(colors[i]));
                canvas.drawRect(0, bottom - current[i], getWidth(), bottom, paint);
                bottom -= current[i];
            }
            canvas.restore();
            if (isSelected() || isFocused()) {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(2 * density);
                paint.setColor(getContext().getColor(isFocused() ? R.color.text_primary : R.color.accent));
                canvas.drawRoundRect(3 * density, 2 * density, getWidth() - 3 * density,
                        getHeight() - 2 * density, 12 * density, 12 * density, paint);
            }
            super.onDraw(canvas);
        }
    }
}
