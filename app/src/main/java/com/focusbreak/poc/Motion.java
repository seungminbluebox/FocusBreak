package com.focusbreak.poc;

import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.TextView;
import androidx.interpolator.view.animation.FastOutSlowInInterpolator;
import java.util.function.LongFunction;

final class Motion {
    private static final FastOutSlowInInterpolator STANDARD = new FastOutSlowInInterpolator();
    private static final DecelerateInterpolator PRESS_DOWN = new DecelerateInterpolator();
    private static final long ENTRANCE_DURATION_MS = 380L;
    private static final long ENTRANCE_STAGGER_MS = 55L;
    private static final long TAB_DURATION_MS = 230L;
    private static final long VALUE_DURATION_MS = 520L;

    private Motion() {}

    static boolean enabled() {
        return ValueAnimator.areAnimatorsEnabled();
    }

    @SuppressLint("ClickableViewAccessibility")
    static void attachPressFeedback(View view) {
        if (view == null) {
            return;
        }
        view.setOnTouchListener((v, event) -> {
            if (!enabled() || !v.isEnabled()) {
                return false;
            }
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                v.animate().cancel();
                v.animate().scaleX(0.985f).scaleY(0.985f)
                        .setDuration(90L)
                        .setInterpolator(PRESS_DOWN)
                        .start();
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                v.animate().cancel();
                v.animate().scaleX(1f).scaleY(1f)
                        .setDuration(140L)
                        .setInterpolator(STANDARD)
                        .start();
            }
            return false;
        });
    }

    static void animateEntrance(View... views) {
        if (!enabled()) {
            for (View view : views) {
                if (view != null) {
                    view.setAlpha(1f);
                    view.setTranslationY(0f);
                }
            }
            return;
        }
        for (int i = 0; i < views.length; i++) {
            View view = views[i];
            if (view == null || view.getVisibility() != View.VISIBLE) {
                continue;
            }
            float offset = 14f * view.getResources().getDisplayMetrics().density;
            view.animate().cancel();
            view.setAlpha(0f);
            view.setTranslationY(offset);
            view.animate()
                    .alpha(1f)
                    .translationY(0f)
                    .setStartDelay(i * ENTRANCE_STAGGER_MS)
                    .setDuration(ENTRANCE_DURATION_MS)
                    .setInterpolator(STANDARD)
                    .start();
        }
    }

    static void switchPage(View from, View to, int direction) {
        if (to == null) {
            return;
        }
        if (from == to) {
            to.setVisibility(View.VISIBLE);
            to.setAlpha(1f);
            to.setTranslationX(0f);
            return;
        }
        if (from != null) {
            from.animate().cancel();
            from.setVisibility(View.GONE);
            from.setAlpha(1f);
            from.setTranslationX(0f);
        }
        to.animate().cancel();
        to.setVisibility(View.VISIBLE);
        if (!enabled()) {
            to.setAlpha(1f);
            to.setTranslationX(0f);
            return;
        }
        float slide = direction * 14f * to.getResources().getDisplayMetrics().density;
        to.setAlpha(0f);
        to.setTranslationX(slide);
        to.animate()
                .alpha(1f)
                .translationX(0f)
                .setDuration(TAB_DURATION_MS)
                .setInterpolator(STANDARD)
                .start();
    }

    static void revealView(View view) {
        if (view == null) {
            return;
        }
        view.animate().cancel();
        view.setVisibility(View.VISIBLE);
        if (!enabled()) {
            view.setAlpha(1f);
            view.setTranslationY(0f);
            return;
        }
        float offset = 8f * view.getResources().getDisplayMetrics().density;
        view.setAlpha(0f);
        view.setTranslationY(offset);
        view.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(240L)
                .setInterpolator(STANDARD)
                .start();
    }

    static void animateDuration(TextView view, long fromMs, long toMs,
            LongFunction<CharSequence> formatter) {
        Object existing = view.getTag(R.id.tag_value_animator);
        if (existing instanceof ValueAnimator running) {
            running.cancel();
        }
        if (!enabled() || fromMs == toMs || toMs == 0L) {
            view.setText(formatter.apply(toMs));
            view.setTag(R.id.tag_value_animator, null);
            return;
        }
        ValueAnimator animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(VALUE_DURATION_MS);
        animator.setInterpolator(STANDARD);
        animator.addUpdateListener(anim -> {
            float t = (float) anim.getAnimatedValue();
            long current = Math.round(fromMs + (toMs - fromMs) * t);
            view.setText(formatter.apply(current));
        });
        view.setTag(R.id.tag_value_animator, animator);
        animator.start();
    }

    static void cancelValueAnimator(View view) {
        if (view == null) {
            return;
        }
        Object existing = view.getTag(R.id.tag_value_animator);
        if (existing instanceof ValueAnimator running) {
            running.cancel();
            view.setTag(R.id.tag_value_animator, null);
        }
    }
}
