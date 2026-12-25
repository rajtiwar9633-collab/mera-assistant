package com.mera.assistant;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.Intent;
import android.graphics.Path;
import android.os.Bundle;
import android.util.DisplayMetrics;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

public class ControlService extends AccessibilityService {
    static ControlService me;

    @Override
    protected void onServiceConnected() {
        me = this;
    }

    @Override
    public boolean onUnbind(Intent intent) {
        me = null;
        return false;
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {}

    @Override
    public void onInterrupt() {}

    void scroll(boolean down) {
        DisplayMetrics metrics = getResources().getDisplayMetrics();
        float x = metrics.widthPixels / 2f;
        float height = metrics.heightPixels;
        Path path = new Path();
        path.moveTo(x, down ? height * 0.75f : height * 0.3f);
        path.lineTo(x, down ? height * 0.3f : height * 0.75f);
        dispatchGesture(new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(path, 0, 300))
                .build(), null, null);
    }

    boolean type(String text) {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return false;
        AccessibilityNodeInfo box = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
        if (box == null) return false;
        Bundle arguments = new Bundle();
        arguments.putCharSequence(
                AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text);
        return box.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, arguments);
    }

    boolean press() {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return false;
        for (AccessibilityNodeInfo button
                : root.findAccessibilityNodeInfosByViewId("com.whatsapp:id/send")) {
            if (button.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true;
        }
        for (AccessibilityNodeInfo button : root.findAccessibilityNodeInfosByText("Send")) {
            if (button.isClickable()
                    && "send".equalsIgnoreCase(String.valueOf(button.getContentDescription()))) {
                return button.performAction(AccessibilityNodeInfo.ACTION_CLICK);
            }
        }
        return false;
    }
}
