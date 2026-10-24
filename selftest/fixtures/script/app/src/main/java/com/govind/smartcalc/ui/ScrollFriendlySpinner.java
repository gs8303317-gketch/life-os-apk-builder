package com.govind.smartcalc.ui;

import android.content.Context;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.widget.Spinner;

/**
 * A Spinner that opens only after a completed tap.
 *
 * Native Spinner touch forwarding can open the popup while the user is
 * beginning a drag inside a parent ScrollView. Keeping the gesture here until
 * ACTION_UP lets the parent intercept real scrolls while preserving normal tap
 * and accessibility click behaviour.
 */
public final class ScrollFriendlySpinner extends Spinner {
    private final int touchSlop;
    private float downX;
    private float downY;
    private boolean dragged;

    public ScrollFriendlySpinner(Context context) {
        super(context);
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if (!isEnabled()) return false;

        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = event.getX();
                downY = event.getY();
                dragged = false;
                setPressed(true);
                return true;

            case MotionEvent.ACTION_MOVE:
                float dx = event.getX() - downX;
                float dy = event.getY() - downY;
                if ((dx * dx) + (dy * dy) > touchSlop * touchSlop) {
                    dragged = true;
                    setPressed(false);
                }
                return true;

            case MotionEvent.ACTION_UP:
                setPressed(false);
                if (!dragged) performClick();
                return true;

            case MotionEvent.ACTION_CANCEL:
                dragged = true;
                setPressed(false);
                return true;

            default:
                return true;
        }
    }

    @Override public boolean performClick() {
        return super.performClick();
    }
}
