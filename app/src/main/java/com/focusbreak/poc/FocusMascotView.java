package com.focusbreak.poc;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.animation.LinearInterpolator;
import android.widget.Button;
import java.util.function.IntFunction;

public final class FocusMascotView extends View {
    private static final int IDLE_INTERVAL_MS = 4000;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int green;
    private final int ivory;
    private final int coral;
    private final float inset;
    private final Runnable greeting = this::playBlink;
    private final Runnable idle = this::playIdle;
    private int idleStep;
    private boolean visible;
    private final ValueAnimator.DurationScaleChangeListener scaleListener = scale -> {
        if (Motion.enabled()) scheduleIdle(IDLE_INTERVAL_MS);
        else stopAnimation();
    };
    private final ValueAnimator animator = new ValueAnimator();
    private MascotPose pose = MascotPose.REST;
    private MascotPose.Reaction next = MascotPose.Reaction.RIGHT;

    public FocusMascotView(Context context, AttributeSet attrs) {
        super(context, attrs);
        green = context.getColor(R.color.accent);
        ivory = context.getColor(R.color.page_background);
        coral = context.getColor(R.color.focus_coral);
        float density = getResources().getDisplayMetrics().density;
        inset = 4 * density;
        setMinimumWidth(Math.round(48 * density));
        setMinimumHeight(Math.round(48 * density));
        setFocusable(true);
        setContentDescription(context.getString(R.string.focus_mascot));
        setOnClickListener(view -> playInteraction());
        paint.setStrokeCap(Paint.Cap.ROUND);
        animator.setInterpolator(new LinearInterpolator());
    }

    @Override
    public CharSequence getAccessibilityClassName() {
        return Button.class.getName();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float unit = (Math.min(getWidth(), getHeight()) - 2 * inset) / 72 * pose.scale();
        if (unit <= 0) return;
        canvas.save();
        canvas.translate(getWidth() / 2f, getHeight() / 2f);
        canvas.scale(unit, unit);
        paint.setColor(green);
        paint.setStyle(Paint.Style.FILL);
        canvas.drawCircle(0, 0, 36, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(8);
        paint.setColor(ivory);
        canvas.drawArc(-26.5f, -26.5f, 26.5f, 26.5f, -16, 302, false, paint);
        paint.setStyle(Paint.Style.FILL);
        drawEye(canvas, pose.x() - 6, pose.leftEye());
        drawEye(canvas, pose.x() + 6, pose.rightEye());
        paint.setColor(coral);
        canvas.drawCircle(18.74f, -18.74f + pose.dotY(), 4.6f, paint);
        canvas.restore();
    }

    private void drawEye(Canvas canvas, float x, float openness) {
        float half = 10.5f * openness;
        canvas.drawRoundRect(x - 3, pose.y() - half, x + 3, pose.y() + half, 3, 3, paint);
    }

    public void playInteraction() {
        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        if (!canAnimate()) {
            stopAnimation();
            return;
        }
        MascotPose.Reaction reaction = next;
        next = next.next();
        MascotPose start = pose;
        play(MascotPose.TAP_MS, ms -> start.interact(reaction, ms), IDLE_INTERVAL_MS);
    }

    void scheduleBlink() {
        removeCallbacks(greeting);
        if (Motion.enabled() && !animator.isStarted()) postDelayed(greeting, 240);
    }

    public void playBlink() {
        removeCallbacks(greeting);
        if (!canAnimate()) {
            stopAnimation();
        } else if (!animator.isStarted()) {
            play(MascotPose.BLINK_MS, MascotPose::blink, IDLE_INTERVAL_MS);
        }
    }

    private boolean canAnimate() {
        return visible && isAttachedToWindow() && isShown() && Motion.enabled();
    }

    private void scheduleIdle(int delay) {
        removeCallbacks(idle);
        if (canAnimate() && !animator.isStarted()) postDelayed(idle, delay);
    }

    private void playIdle() {
        if (!canAnimate() || animator.isStarted()) return;
        int step = idleStep;
        idleStep = (idleStep + 1) % 5;
        if (step == 2 || step == 4) {
            play(MascotPose.IDLE_GLANCE_MS, ms -> MascotPose.idleGlance(step == 2, ms),
                    IDLE_INTERVAL_MS - MascotPose.IDLE_GLANCE_MS);
        } else {
            play(MascotPose.BLINK_MS, MascotPose::blink, IDLE_INTERVAL_MS - MascotPose.BLINK_MS);
        }
    }

    private void play(int duration, IntFunction<MascotPose> frame, int nextDelay) {
        cancelPlayback();
        animator.setIntValues(0, duration);
        animator.setDuration(duration);
        animator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                scheduleIdle(nextDelay);
            }
        });
        animator.addUpdateListener(animation -> {
            pose = frame.apply((int) animation.getAnimatedValue());
            invalidate();
        });
        animator.start();
    }

    private void cancelPlayback() {
        removeCallbacks(greeting);
        removeCallbacks(idle);
        animator.removeAllListeners();
        animator.removeAllUpdateListeners();
        animator.cancel();
    }

    void stopAnimation() {
        cancelPlayback();
        pose = MascotPose.REST;
        invalidate();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        ValueAnimator.registerDurationScaleChangeListener(scaleListener);
    }

    @Override
    public void onVisibilityAggregated(boolean isVisible) {
        super.onVisibilityAggregated(isVisible);
        visible = isVisible;
        if (visible) scheduleIdle(IDLE_INTERVAL_MS);
        else stopAnimation();
    }

    @Override
    public void setVisibility(int visibility) {
        super.setVisibility(visibility);
        if (visibility != VISIBLE) stopAnimation();
    }

    @Override
    protected void onDetachedFromWindow() {
        ValueAnimator.unregisterDurationScaleChangeListener(scaleListener);
        visible = false;
        stopAnimation();
        super.onDetachedFromWindow();
    }

    boolean isAnimating() {
        return animator.isStarted();
    }

    MascotPose.Reaction nextReaction() {
        return next;
    }
}
