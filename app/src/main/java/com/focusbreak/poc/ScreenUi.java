package com.focusbreak.poc;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.Activity;
import android.content.Context;
import android.graphics.Insets;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.accessibility.AccessibilityManager;
import android.widget.LinearLayout;
import android.widget.TextView;

final class ScreenUi {
    private ScreenUi() {}

    static void prepare(Activity activity, int pageId) {
        View page = activity.findViewById(pageId);
        page.setOnApplyWindowInsetsListener((view, insets) -> {
            Insets bars = insets.getInsets(WindowInsets.Type.systemBars()
                    | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });
        adaptRows(page);
    }

    static void adaptRows(View view) {
        var configuration = view.getResources().getConfiguration();
        if (view.getId() == R.id.main_root
                && (configuration.screenWidthDp < 360 || configuration.fontScale > 1.1f)) {
            View date = view.findViewById(R.id.date_navigation);
            ((ViewGroup.MarginLayoutParams) date.getLayoutParams()).topMargin =
                    Math.round(52 * view.getResources().getDisplayMetrics().density);
        }
        if (configuration.screenWidthDp >= 360 && configuration.fontScale <= 1.3f) {
            return;
        }
        if (view instanceof LinearLayout row && ("adaptive_row".equals(row.getTag())
                || "adaptive_actions".equals(row.getTag()))) {
            row.setOrientation(LinearLayout.VERTICAL);
            for (int index = 0; index < row.getChildCount(); index++) {
                View child = row.getChildAt(index);
                if (child.getId() == R.id.usage_dot) {
                    child.setVisibility(View.GONE);
                    continue;
                }
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                params.topMargin = index == 0 ? 0 : Math.round(6 * view.getResources().getDisplayMetrics().density);
                child.setLayoutParams(params);
                if (child instanceof TextView text && "adaptive_row".equals(row.getTag())) {
                    text.setGravity(Gravity.START);
                }
            }
        }
        if (view instanceof ViewGroup group) {
            for (int index = 0; index < group.getChildCount(); index++) {
                adaptRows(group.getChildAt(index));
            }
        }
    }

    static boolean monitoringEnabled(Context context) {
        AccessibilityManager manager = context.getSystemService(AccessibilityManager.class);
        return manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
                .stream().anyMatch(info -> FocusAccessibilityService.class.getName()
                        .equals(info.getResolveInfo().serviceInfo.name)
                        && context.getPackageName().equals(info.getResolveInfo().serviceInfo.packageName));
    }
}
