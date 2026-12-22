package com.focusbreak.poc;

import android.content.Context;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.widget.HorizontalScrollView;
import java.util.function.IntConsumer;

public final class WeekScrollView extends HorizontalScrollView {
    private float downX;
    private float downY;
    private boolean atStart;
    private boolean atEnd;
    private IntConsumer onSwipe;

    public WeekScrollView(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    void setOnWeekSwipe(IntConsumer listener) {
        onSwipe = listener;
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            downX = event.getX();
            downY = event.getY();
            // Let narrow screens scroll to the first/last bar before changing weeks.
            atStart = !canScrollHorizontally(-1);
            atEnd = !canScrollHorizontally(1);
        } else if (event.getActionMasked() == MotionEvent.ACTION_UP && onSwipe != null) {
            float dx = event.getX() - downX;
            float dy = event.getY() - downY;
            if ((dx > 0 ? atStart : atEnd) && Math.abs(dx) > 48 * getResources().getDisplayMetrics().density
                    && Math.abs(dx) > 1.5f * Math.abs(dy)) {
                MotionEvent cancel = MotionEvent.obtain(event);
                cancel.setAction(MotionEvent.ACTION_CANCEL);
                super.dispatchTouchEvent(cancel);
                cancel.recycle();
                onSwipe.accept(dx > 0 ? -7 : 7);
                return true;
            }
        }
        return super.dispatchTouchEvent(event);
    }
}
