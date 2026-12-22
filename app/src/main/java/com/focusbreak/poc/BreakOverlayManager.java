package com.focusbreak.poc;

import android.content.Context;
import android.content.Intent;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.view.ContextThemeWrapper;
import android.view.Display;
import android.view.LayoutInflater;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.TextView;
import androidx.interpolator.view.animation.FastOutSlowInInterpolator;

final class BreakOverlayManager {
    // This window belongs to the application, never an Activity or Service.
    @android.annotation.SuppressLint("StaticFieldLeak")
    private static BreakOverlayManager current;
    private final WindowManager windows;
    private final View root;
    private final View card;
    private final FocusMascotView mascot;
    private final int id;

    static boolean show(Context context, Intent data, String message, int delay) {
        clear();
        Context app = context.getApplicationContext();
        Display screen = app.getSystemService(DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY);
        if (screen == null) return false;
        try {
            Context window = app.createWindowContext(screen, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null);
            current = new BreakOverlayManager(new ContextThemeWrapper(window, R.style.FocusTheme), data, message, delay);
            return true;
        } catch (WindowManager.BadTokenException | WindowManager.InvalidDisplayException | SecurityException ignored) {
            return false;
        }
    }

    private BreakOverlayManager(Context context, Intent data, String message, int delay) {
        windows = context.getSystemService(WindowManager.class);
        id = data.getIntExtra("id", 0);
        FrameLayout container = new FrameLayout(context);
        container.setBackgroundResource(R.color.overlay_scrim);
        root = LayoutInflater.from(context).inflate(R.layout.break_overlay, container, true);
        card = root.findViewById(R.id.break_card);
        mascot = root.findViewById(R.id.break_mascot);
        ((TextView) root.findViewById(R.id.break_body)).setText(message);
        View rest = root.findViewById(R.id.break_rest);
        TextView later = root.findViewById(R.id.break_delay);
        later.setText(delay);
        Motion.attachPressFeedback(rest);
        Motion.attachPressFeedback(later);
        View.OnClickListener choose = button -> {
            rest.setEnabled(false);
            later.setEnabled(false);
            if (button == rest) {
                context.startActivity(new Intent(data).setClass(context, RestActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } else {
                context.sendBroadcast(new Intent(data).setClass(context, BreakActionReceiver.class)
                        .setAction("SNOOZED"));
            }
        };
        rest.setOnClickListener(choose);
        later.setOnClickListener(choose);
        windows.addView(root, new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT));
        if (Motion.enabled()) {
            root.setAlpha(0f);
            card.setScaleX(.94f);
            card.setScaleY(.94f);
            root.animate().alpha(1f).setDuration(230).start();
            card.animate().scaleX(1f).scaleY(1f).setDuration(230)
                    .setInterpolator(new FastOutSlowInInterpolator()).start();
            mascot.scheduleBlink();
        }
    }

    static void dismiss(int id) {
        BreakOverlayManager overlay = current;
        if (overlay == null || overlay.id != id) return;
        if (!Motion.enabled()) {
            clear();
            return;
        }
        overlay.card.animate().scaleX(.96f).scaleY(.96f).setDuration(160).start();
        overlay.root.animate().alpha(0f).setDuration(160).withEndAction(() -> {
            if (current == overlay) clear();
        }).start();
    }

    static void clear() {
        BreakOverlayManager overlay = current;
        current = null;
        if (overlay == null) return;
        overlay.root.animate().cancel();
        overlay.card.animate().cancel();
        overlay.mascot.stopAnimation();
        if (overlay.root.getParent() != null) overlay.windows.removeViewImmediate(overlay.root);
    }
}
