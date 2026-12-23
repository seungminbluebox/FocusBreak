package com.focusbreak.poc;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.AdaptiveIconDrawable;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class FocusMascotViewTest {
    @Test
    public void adaptiveAndNotificationIconsShareRingDotAndPause() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        int ivory = context.getColor(R.color.page_background);
        int coral = context.getColor(R.color.focus_coral);
        for (int id : new int[] {R.mipmap.ic_launcher, R.mipmap.ic_launcher_round}) {
            AdaptiveIconDrawable launcher = (AdaptiveIconDrawable) context.getDrawable(id);
            assertEquals(context.getColor(R.color.accent), render(launcher.getBackground(), 108).getPixel(54, 54));
            checkMark(launcher.getForeground(), 108, ivory, coral, Color.TRANSPARENT);
            checkMark(launcher.getMonochrome(), 108, Color.WHITE, Color.WHITE, Color.TRANSPARENT);
        }
        checkMark(context.getDrawable(R.drawable.ic_launcher_focus), 72, ivory, coral, context.getColor(R.color.accent));
        checkMark(context.getDrawable(R.drawable.ic_focusbreak), 72, Color.WHITE, Color.WHITE, Color.TRANSPARENT);
    }

    private static Bitmap render(Drawable drawable, int size) {
        Bitmap image = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        drawable.setBounds(0, 0, size, size);
        drawable.draw(new Canvas(image));
        return image;
    }

    private static void checkMark(Drawable drawable, int size, int ink, int dot, int background) {
        Bitmap image = render(drawable, size);
        int mid = size / 2;
        assertEquals(ink, image.getPixel(mid - 26, mid));
        assertEquals(ink, image.getPixel(mid - 6, mid));
        assertEquals(ink, image.getPixel(mid + 6, mid));
        assertEquals(background, image.getPixel(mid, mid));
        assertEquals(dot, image.getPixel(mid + 19, mid - 19));
        assertEquals(background, image.getPixel(mid + 13, mid - 23));
    }

    @Test
    public void tapReplacesGreetingAndDetachStopsAnimation() {
        try (ActivityScenario<MainActivity> screen = ActivityScenario.launch(MainActivity.class)) {
            screen.onActivity(activity -> {
                FocusMascotView mascot = activity.findViewById(R.id.focus_mascot);
                assertAccessible(mascot, 48);
                MascotPose.Reaction next = MascotPose.Reaction.RIGHT;
                mascot.playBlink();
                assertEquals(Motion.enabled(), mascot.isAnimating());
                assertEquals(next, mascot.nextReaction());
                for (int i = 0; i < 3; i++) {
                    assertTrue(mascot.performClick());
                    if (Motion.enabled()) next = next.next();
                    assertEquals(next, mascot.nextReaction());
                    assertEquals(Motion.enabled(), mascot.isAnimating());
                }
                assertTrue(mascot.isAttachedToWindow());
                mascot.setVisibility(View.INVISIBLE);
                assertFalse(mascot.isAnimating());
                mascot.setVisibility(View.VISIBLE);
                mascot.playBlink();
                assertEquals(Motion.enabled(), mascot.isAnimating());
                ViewGroup row = (ViewGroup) mascot.getParent();
                row.removeView(mascot);
                assertFalse(mascot.isAnimating());
                row.addView(mascot);
            });
        }
    }

    @Test
    public void totalKeepsItsOwnWidthAndOverlayBadgePrecedesTitle() {
        try (ActivityScenario<MainActivity> screen = ActivityScenario.launch(MainActivity.class)) {
            screen.onActivity(activity -> {
                TextView total = activity.findViewById(R.id.stats_total);
                LinearLayout row = (LinearLayout) total.getParent();
                FocusMascotView mascot = row.findViewById(R.id.focus_mascot);
                View slot = row.findViewById(R.id.total_right_slot);
                View today = row.findViewById(R.id.stats_today);
                float density = activity.getResources().getDisplayMetrics().density;
                total.setText(activity.getString(R.string.hours_minutes, 23, 59));
                int width = View.MeasureSpec.makeMeasureSpec(Math.round(276 * density), View.MeasureSpec.EXACTLY);
                int height = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED);
                row.measure(width, height);
                row.layout(0, 0, row.getMeasuredWidth(), row.getMeasuredHeight());
                assertTrue(total.getWidth() > 0);
                assertTrue(total.getRight() <= slot.getLeft() || slot.getRight() <= total.getLeft());
                assertEquals(total.length(), total.getLayout().getLineEnd(total.getLineCount() - 1));
                int totalWidth = total.getWidth();
                int rowHeight = row.getHeight();
                mascot.setVisibility(View.GONE);
                today.setVisibility(View.VISIBLE);
                row.measure(width, height);
                row.layout(0, 0, row.getMeasuredWidth(), row.getMeasuredHeight());
                assertEquals(totalWidth, total.getWidth());
                assertEquals(rowHeight, row.getHeight());
                assertTrue(today.getHeight() >= Math.round(48 * density));

                View overlay = activity.getLayoutInflater().inflate(R.layout.break_overlay, null);
                ViewGroup card = overlay.findViewById(R.id.break_card);
                FocusMascotView badge = overlay.findViewById(R.id.break_mascot);
                assertEquals(badge, card.getChildAt(0));
                assertAccessible(badge, 56);
                badge.performClick();
                assertFalse(badge.isAnimating());
                activity.addContentView(overlay, new ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                badge.performClick();
                assertEquals(Motion.enabled(), badge.isAnimating());
                badge.stopAnimation();
                assertFalse(badge.isAnimating());
            });
        }
    }

    private static void assertAccessible(FocusMascotView view, int dp) {
        assertTrue(view.isClickable());
        assertTrue(view.isFocusable());
        assertEquals(view.getContext().getString(R.string.focus_mascot), view.getContentDescription());
        int pixels = Math.round(dp * view.getResources().getDisplayMetrics().density);
        assertEquals(pixels, view.getLayoutParams().width);
        assertEquals(pixels, view.getLayoutParams().height);
    }
}
