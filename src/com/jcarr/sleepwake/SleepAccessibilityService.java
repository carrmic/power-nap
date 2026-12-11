package com.jcarr.sleepwake;

import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.List;

/**
 * Two jobs, both only ever triggered by the user pressing a button in the app:
 *  1. Sleep: perform the global "lock screen" action.
 *  2. Reboot: after the app opens the Shield's Quick Settings panel, press
 *     "Reboot" there and "Reboot" again on its confirmation dialog.
 * It changes nothing else and acts only while "armed" (25 s after the button).
 */
public class SleepAccessibilityService extends AccessibilityService {

    private static final String SETTINGS_PACKAGE = "com.android.tv.settings";
    private static final long ARM_WINDOW_MS = 25_000L;

    private static SleepAccessibilityService instance;
    private static volatile boolean rebootArmed;
    private static volatile long armedAtMs;
    private static volatile int rebootStage; // 0 = press panel row, 1 = press dialog button

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
    }

    @Override
    public boolean onUnbind(android.content.Intent intent) {
        instance = null;
        return super.onUnbind(intent);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (!rebootArmed) {
            return;
        }
        if (System.currentTimeMillis() - armedAtMs > ARM_WINDOW_MS) {
            rebootArmed = false;
            return;
        }
        CharSequence pkg = event.getPackageName();
        if (pkg == null || !SETTINGS_PACKAGE.contentEquals(pkg)) {
            return;
        }
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) {
            return;
        }
        try {
            if (rebootStage == 0) {
                // If the confirmation dialog is already up, jump to stage 1 logic.
                if (!root.findAccessibilityNodeInfosByText("Reboot SHIELD").isEmpty()) {
                    rebootStage = 1;
                } else if (clickFirstWithText(root, "Reboot")) {
                    rebootStage = 1;
                    return;
                }
            }
            if (rebootStage == 1
                    && !root.findAccessibilityNodeInfosByText("Reboot SHIELD").isEmpty()) {
                if (clickFirstWithText(root, "Reboot")) {
                    rebootArmed = false; // Done: the Shield is rebooting.
                }
            }
        } finally {
            root.recycle();
        }
    }

    @Override
    public void onInterrupt() {
        // Intentionally empty.
    }

    /** Returns true if the lock-screen (sleep) action was performed. */
    public static boolean sleepNow() {
        SleepAccessibilityService service = instance;
        if (service == null) {
            return false;
        }
        return service.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN);
    }

    /** Arms the one-shot reboot sequence. Returns false if the service is off. */
    public static boolean armReboot() {
        if (instance == null) {
            return false;
        }
        rebootStage = 0;
        armedAtMs = System.currentTimeMillis();
        rebootArmed = true;
        return true;
    }

    private boolean clickFirstWithText(AccessibilityNodeInfo root, String text) {
        List<AccessibilityNodeInfo> nodes = root.findAccessibilityNodeInfosByText(text);
        for (AccessibilityNodeInfo node : nodes) {
            if (click(node)) {
                return true;
            }
        }
        return false;
    }

    /** Clicks the node if clickable, otherwise walks up to a clickable ancestor. */
    private boolean click(AccessibilityNodeInfo node) {
        AccessibilityNodeInfo current = node;
        while (current != null) {
            if (current.isClickable()) {
                boolean done = current.performAction(AccessibilityNodeInfo.ACTION_CLICK);
                current.recycle();
                return done;
            }
            AccessibilityNodeInfo parent = current.getParent();
            if (current != node) {
                current.recycle();
            }
            current = parent;
        }
        return false;
    }
}
