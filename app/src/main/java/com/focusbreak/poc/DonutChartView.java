package com.focusbreak.poc;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.interpolator.view.animation.FastOutSlowInInterpolator;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class DonutChartView extends View {
    public record Segment(String label, float value, String detailText, int color, int glowColor) {}

    public interface OnSegmentSelectedListener {
        void onSegmentSelected(int index);
    }

    private static final float START_ANGLE = -90f;
    private static final float GAP_DEGREES = 5.5f;
    private static final long ENTRANCE_MS = 640L;
    private static final long TRANSITION_MS = 480L;
    private static final long SELECT_MS = 320L;

    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint segmentPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final android.text.TextPaint centerLabelPaint = new android.text.TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint centerValuePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint centerDetailPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF arcBounds = new RectF();
    private final RectF expandedBounds = new RectF();

    private final float baseStrokePx;
    private final float selectedExtraStrokePx;
    private final float selectedExpandRadiusPx;
    private final float density;

    private List<Segment> segments = List.of();
    private float[] displayedValues = new float[0];
    private float[] targetValues = new float[0];
    private float[] expandLevels = new float[0];
    private float[] arcStarts = new float[0];
    private float[] arcSweeps = new float[0];

    private float revealProgress = 0f;
    private int selectedIndex = -1;
    private float displayedCenterPct = 0f;
    private boolean hasRenderedData = false;
    private ValueAnimator dataAnimator;
    private ValueAnimator selectAnimator;
    private OnSegmentSelectedListener listener;

    private float lastCenterX;
    private float lastCenterY;
    private float lastBaseRadius;

    public DonutChartView(Context context) {
        this(context, null);
    }

    public DonutChartView(Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public DonutChartView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        density = getResources().getDisplayMetrics().density;
        float scaledDensity = getResources().getDisplayMetrics().scaledDensity;

        baseStrokePx = 20f * density;
        selectedExtraStrokePx = 6f * density;
        selectedExpandRadiusPx = 4.5f * density;

        trackPaint.setStyle(Paint.Style.STROKE);
        trackPaint.setStrokeWidth(baseStrokePx);
        trackPaint.setColor(context.getColor(R.color.donut_track));

        segmentPaint.setStyle(Paint.Style.STROKE);
        segmentPaint.setStrokeCap(Paint.Cap.ROUND);

        glowPaint.setStyle(Paint.Style.STROKE);
        glowPaint.setStrokeCap(Paint.Cap.ROUND);

        centerLabelPaint.setTextAlign(Paint.Align.CENTER);
        centerLabelPaint.setColor(context.getColor(R.color.text_secondary));
        centerLabelPaint.setTextSize(13f * scaledDensity);
        centerLabelPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));

        centerValuePaint.setTextAlign(Paint.Align.CENTER);
        centerValuePaint.setColor(context.getColor(R.color.text_primary));
        centerValuePaint.setTextSize(30f * scaledDensity);
        centerValuePaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        centerValuePaint.setFontFeatureSettings("tnum");

        centerDetailPaint.setTextAlign(Paint.Align.CENTER);
        centerDetailPaint.setColor(context.getColor(R.color.text_secondary));
        centerDetailPaint.setTextSize(12.5f * scaledDensity);
        centerDetailPaint.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        centerDetailPaint.setFontFeatureSettings("tnum");
    }

    public void setOnSegmentSelectedListener(@Nullable OnSegmentSelectedListener listener) {
        this.listener = listener;
    }

    public int selectedIndex() {
        return selectedIndex;
    }

    public void setSegments(List<Segment> nextSegments, boolean resetMode) {
        List<Segment> incoming = new ArrayList<>(nextSegments);
        if (!resetMode && hasRenderedData && sameSegments(segments, incoming)) {
            return;
        }

        boolean structureChanged = !hasRenderedData || resetMode || incoming.size() != segments.size();
        float[] startValues = new float[incoming.size()];
        if (!structureChanged) {
            System.arraycopy(displayedValues, 0, startValues, 0, Math.min(displayedValues.length, startValues.length));
        }

        segments = incoming;
        targetValues = new float[incoming.size()];
        for (int i = 0; i < incoming.size(); i++) {
            targetValues[i] = Math.max(0f, incoming.get(i).value());
        }

        if (structureChanged) {
            displayedValues = new float[incoming.size()];
            System.arraycopy(targetValues, 0, displayedValues, 0, targetValues.length);
            expandLevels = new float[incoming.size()];
            arcStarts = new float[incoming.size()];
            arcSweeps = new float[incoming.size()];
            selectedIndex = dominantIndex(targetValues);
            if (selectedIndex >= 0) {
                expandLevels[selectedIndex] = 1f;
            }
        } else {
            if (selectedIndex < 0 || selectedIndex >= targetValues.length || targetValues[selectedIndex] <= 0f) {
                selectedIndex = dominantIndex(targetValues);
            }
        }

        hasRenderedData = true;
        float targetPct = percentageFor(selectedIndex, targetValues);
        float startPct = structureChanged ? 0f : displayedCenterPct;

        cancelDataAnimator();
        cancelSelectAnimator();
        if (!ValueAnimator.areAnimatorsEnabled()) {
            System.arraycopy(targetValues, 0, displayedValues, 0, targetValues.length);
            revealProgress = 1f;
            displayedCenterPct = targetPct;
            for (int i = 0; i < expandLevels.length; i++) {
                expandLevels[i] = i == selectedIndex ? 1f : 0f;
            }
            invalidate();
            notifyListener();
            return;
        }

        if (structureChanged) {
            revealProgress = 0f;
            dataAnimator = ValueAnimator.ofFloat(0f, 1f);
            dataAnimator.setDuration(ENTRANCE_MS);
            dataAnimator.setInterpolator(new FastOutSlowInInterpolator());
            dataAnimator.addUpdateListener(anim -> {
                float t = (float) anim.getAnimatedValue();
                revealProgress = t;
                displayedCenterPct = startPct + (targetPct - startPct) * t;
                invalidate();
            });
            dataAnimator.start();
        } else {
            revealProgress = 1f;
            float[] startExpands = expandLevels.clone();
            dataAnimator = ValueAnimator.ofFloat(0f, 1f);
            dataAnimator.setDuration(TRANSITION_MS);
            dataAnimator.setInterpolator(new FastOutSlowInInterpolator());
            dataAnimator.addUpdateListener(anim -> {
                float t = (float) anim.getAnimatedValue();
                for (int i = 0; i < targetValues.length; i++) {
                    displayedValues[i] = startValues[i] + (targetValues[i] - startValues[i]) * t;
                    float goalExpand = i == selectedIndex ? 1f : 0f;
                    expandLevels[i] = startExpands[i] + (goalExpand - startExpands[i]) * t;
                }
                displayedCenterPct = startPct + (targetPct - startPct) * t;
                invalidate();
            });
            dataAnimator.start();
        }
        notifyListener();
    }

    public void selectSegment(int index, boolean notify) {
        if (index < 0 || index >= segments.size() || targetValues[index] <= 0f) {
            return;
        }
        if (index == selectedIndex) {
            return;
        }
        if (dataAnimator != null && dataAnimator.isRunning()) dataAnimator.end();
        selectedIndex = index;
        float[] startExpands = expandLevels.clone();
        float startPct = displayedCenterPct;
        float targetPct = percentageFor(selectedIndex, targetValues);

        cancelSelectAnimator();
        if (!ValueAnimator.areAnimatorsEnabled()) {
            for (int i = 0; i < expandLevels.length; i++) {
                expandLevels[i] = i == selectedIndex ? 1f : 0f;
            }
            displayedCenterPct = targetPct;
            invalidate();
        } else {
            selectAnimator = ValueAnimator.ofFloat(0f, 1f);
            selectAnimator.setDuration(SELECT_MS);
            selectAnimator.setInterpolator(new FastOutSlowInInterpolator());
            selectAnimator.addUpdateListener(anim -> {
                float t = (float) anim.getAnimatedValue();
                for (int i = 0; i < expandLevels.length; i++) {
                    float goal = i == selectedIndex ? 1f : 0f;
                    expandLevels[i] = startExpands[i] + (goal - startExpands[i]) * t;
                }
                displayedCenterPct = startPct + (targetPct - startPct) * t;
                invalidate();
            });
            selectAnimator.start();
        }
        if (notify) {
            notifyListener();
        }
    }

    public void replayEntrance() {
        if (!hasRenderedData || segments.isEmpty()) {
            return;
        }
        cancelDataAnimator();
        float targetPct = percentageFor(selectedIndex, targetValues);
        if (!ValueAnimator.areAnimatorsEnabled()) {
            revealProgress = 1f;
            displayedCenterPct = targetPct;
            invalidate();
            return;
        }
        revealProgress = 0f;
        dataAnimator = ValueAnimator.ofFloat(0f, 1f);
        dataAnimator.setDuration(ENTRANCE_MS);
        dataAnimator.setInterpolator(new FastOutSlowInInterpolator());
        dataAnimator.addUpdateListener(anim -> {
            float t = (float) anim.getAnimatedValue();
            revealProgress = t;
            displayedCenterPct = targetPct * t;
            invalidate();
        });
        dataAnimator.start();
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            return hitTestSegment(event.getX(), event.getY()) >= 0;
        }
        if (event.getActionMasked() == MotionEvent.ACTION_UP) {
            int hit = hitTestSegment(event.getX(), event.getY());
            if (hit >= 0) {
                selectSegment(hit, true);
                performClick();
                return true;
            }
        }
        return super.onTouchEvent(event);
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    private int hitTestSegment(float x, float y) {
        if (segments.isEmpty() || lastBaseRadius <= 0f) {
            return -1;
        }
        float dx = x - lastCenterX;
        float dy = y - lastCenterY;
        float dist = (float) Math.hypot(dx, dy);
        float minR = lastBaseRadius - baseStrokePx * 1.15f;
        float maxR = lastBaseRadius + baseStrokePx * 1.35f;
        if (dist < minR || dist > maxR) {
            return -1;
        }
        float angle = (float) Math.toDegrees(Math.atan2(dy, dx)) - START_ANGLE;
        while (angle < 0f) angle += 360f;
        while (angle >= 360f) angle -= 360f;

        for (int i = 0; i < segments.size(); i++) {
            if (targetValues[i] <= 0f || arcSweeps[i] <= 0f) {
                continue;
            }
            float start = arcStarts[i] - START_ANGLE;
            while (start < 0f) start += 360f;
            float end = start + arcSweeps[i];
            if (angle >= start - 4f && angle <= end + 4f) {
                return i;
            }
        }
        return -1;
    }

    @Override
    protected void onDetachedFromWindow() {
        cancelDataAnimator();
        cancelSelectAnimator();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        float width = getWidth();
        float height = getHeight();
        float size = Math.min(width, height);
        if (size <= 0f) {
            return;
        }

        float maxExtra = (baseStrokePx + selectedExtraStrokePx) / 2f + selectedExpandRadiusPx + 6f * density;
        float left = (width - size) / 2f + maxExtra;
        float top = (height - size) / 2f + maxExtra;
        float right = (width + size) / 2f - maxExtra;
        float bottom = (height + size) / 2f - maxExtra;
        arcBounds.set(left, top, right, bottom);

        lastCenterX = width / 2f;
        lastCenterY = height / 2f;
        lastBaseRadius = (right - left) / 2f;

        canvas.drawCircle(lastCenterX, lastCenterY, lastBaseRadius, trackPaint);

        float sum = sumValues(displayedValues);
        int activeCount = 0;
        for (float v : displayedValues) {
            if (v > 0.001f) activeCount++;
        }

        if (sum > 0.001f && revealProgress > 0f) {
            float totalSweep = 360f * revealProgress;
            float capAngle = (float) Math.toDegrees((baseStrokePx / 2f) / Math.max(lastBaseRadius, 1f));
            float cursor = START_ANGLE;

            for (int i = 0; i < segments.size(); i++) {
                float share = displayedValues[i] / sum;
                if (share <= 0.001f) {
                    arcStarts[i] = cursor;
                    arcSweeps[i] = 0f;
                    continue;
                }
                float rawSweep = totalSweep * share;
                float insetAngle = activeCount > 1 ? Math.min(rawSweep * 0.36f, GAP_DEGREES + capAngle * 1.15f) : 0f;
                float drawStart = cursor + insetAngle / 2f;
                float drawSweep = Math.max(0.8f, rawSweep - insetAngle);
                arcStarts[i] = cursor;
                arcSweeps[i] = rawSweep;
                cursor += rawSweep;

                float expand = expandLevels[i];
                Segment seg = segments.get(i);

                float radiusOffset = expand * selectedExpandRadiusPx;
                expandedBounds.set(
                        arcBounds.left - radiusOffset,
                        arcBounds.top - radiusOffset,
                        arcBounds.right + radiusOffset,
                        arcBounds.bottom + radiusOffset);

                float stroke = baseStrokePx - (1f - expand) * density + expand * selectedExtraStrokePx;
                int alpha = selectedIndex < 0 ? 255 : Math.round(146 + 109 * expand);

                if (expand > 0.05f) {
                    glowPaint.setStrokeWidth(stroke + 8f * density);
                    int glowAlpha = Math.round(Color.alpha(seg.glowColor()) * expand);
                    glowPaint.setColor(Color.argb(glowAlpha, Color.red(seg.glowColor()),
                            Color.green(seg.glowColor()), Color.blue(seg.glowColor())));
                    canvas.save();
                    canvas.translate(0f, 2.5f * density * expand);
                    canvas.drawArc(expandedBounds, drawStart, drawSweep, false, glowPaint);
                    canvas.restore();
                }

                segmentPaint.setStrokeWidth(stroke);
                segmentPaint.setColor(Color.argb(alpha, Color.red(seg.color()),
                        Color.green(seg.color()), Color.blue(seg.color())));
                canvas.drawArc(expandedBounds, drawStart, drawSweep, false, segmentPaint);
            }
        }

        drawCenterSummary(canvas, lastCenterX, lastCenterY, sum);
    }

    private void drawCenterSummary(Canvas canvas, float cx, float cy, float sum) {
        String labelText;
        String valueText;
        String detailText;
        int labelColor;

        if (sum <= 0.001f || selectedIndex < 0 || selectedIndex >= segments.size()) {
            labelText = getContext().getString(R.string.donut_empty_label);
            valueText = "0%";
            detailText = "";
            labelColor = getContext().getColor(R.color.text_secondary);
        } else {
            Segment active = segments.get(selectedIndex);
            labelText = active.label();
            valueText = String.format(Locale.getDefault(), "%.1f%%", displayedCenterPct);
            detailText = active.detailText();
            labelColor = getContext().getColor(R.color.text_primary);
        }

        labelText = android.text.TextUtils.ellipsize(labelText, centerLabelPaint,
                128f * density, android.text.TextUtils.TruncateAt.END).toString();
        float fit = Math.min(1f, 132f * density / Math.max(centerLabelPaint.measureText(labelText),
                Math.max(centerValuePaint.measureText(valueText), centerDetailPaint.measureText(detailText))));
        canvas.save();
        canvas.scale(fit, fit, cx, cy);
        Paint.FontMetrics lm = centerLabelPaint.getFontMetrics();
        Paint.FontMetrics vm = centerValuePaint.getFontMetrics();
        Paint.FontMetrics dm = centerDetailPaint.getFontMetrics();

        float labelH = lm.descent - lm.ascent;
        float valueH = vm.descent - vm.ascent;
        float detailH = detailText.isEmpty() ? 0f : (dm.descent - dm.ascent);
        float gap1 = 3f * density;
        float gap2 = detailText.isEmpty() ? 0f : 4f * density;
        float totalH = labelH + gap1 + valueH + gap2 + detailH;

        float labelBase = cy - totalH / 2f - lm.ascent;
        float valueBase = labelBase + lm.descent + gap1 - vm.ascent;
        float detailBase = valueBase + vm.descent + gap2 - dm.ascent;

        centerLabelPaint.setColor(labelColor);
        canvas.drawText(labelText, cx, labelBase, centerLabelPaint);
        canvas.drawText(valueText, cx, valueBase, centerValuePaint);
        if (!detailText.isEmpty()) {
            canvas.drawText(detailText, cx, detailBase, centerDetailPaint);
        }
        canvas.restore();
    }

    private void notifyListener() {
        if (listener != null) {
            listener.onSegmentSelected(selectedIndex);
        }
    }

    private void cancelDataAnimator() {
        if (dataAnimator != null) {
            dataAnimator.cancel();
            dataAnimator = null;
        }
    }

    private void cancelSelectAnimator() {
        if (selectAnimator != null) {
            selectAnimator.cancel();
            selectAnimator = null;
        }
    }

    private static int dominantIndex(float[] values) {
        int best = -1;
        float bestVal = 0f;
        for (int i = 0; i < values.length; i++) {
            if (values[i] > bestVal) {
                bestVal = values[i];
                best = i;
            }
        }
        return best;
    }

    private static float sumValues(float[] values) {
        float sum = 0f;
        for (float v : values) sum += v;
        return sum;
    }

    private static float percentageFor(int index, float[] values) {
        float sum = sumValues(values);
        if (sum <= 0.001f || index < 0 || index >= values.length) {
            return 0f;
        }
        return (values[index] / sum) * 100f;
    }

    private static boolean sameSegments(List<Segment> a, List<Segment> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) {
            Segment sa = a.get(i);
            Segment sb = b.get(i);
            if (!sa.label().equals(sb.label())
                    || !sa.detailText().equals(sb.detailText())
                    || sa.color() != sb.color()
                    || Math.abs(sa.value() - sb.value()) > 0.5f) {
                return false;
            }
        }
        return true;
    }
}
