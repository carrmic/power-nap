package com.jcarr.sleepwake;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.content.res.Resources;
import android.net.Uri;
import android.provider.Settings;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

/**
 * Three jobs, all only ever triggered by the user pressing a button in the app:
 *  1. Sleep: perform the global "lock screen" action.
 *  2. Restart: open Android's own power menu and press "Restart", again if
 *     the device asks to confirm.
 *  3. Force stop: open the info page of an app the user picked, press
 *     "Force stop", then "OK" on its confirmation.
 * It changes nothing else and acts only while one of these is running.
 */
public class SleepAccessibilityService extends AccessibilityService {

    private static final String SETTINGS_PACKAGE = "com.android.tv.settings";
    private static final String PHONE_SETTINGS_PACKAGE = "com.android.settings";
    private static final long RESTART_MS = 10_000L;
    private static final long FORCE_STOP_MS = 7_000L;

    private static SleepAccessibilityService instance;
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
        // Nothing to watch for: each job looks at the screen itself while it runs.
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

    /**
     * Restarts through Android's power menu, which every brand has. Call off the
     * main thread. Returns false, leaving any menu open, if it has no Restart button.
     */
    public static boolean restartOnScreen() {
        SleepAccessibilityService service = instance;
        if (service == null || !service.performGlobalAction(GLOBAL_ACTION_POWER_DIALOG)) {
            return false;
        }
        String[] names = {service.androidText("global_action_restart", "Restart"), "Restart", "Reboot"};
        long end = System.currentTimeMillis() + RESTART_MS;
        long pressedAt = 0;
        int presses = 0;
        while (System.currentTimeMillis() < end) {
            Closer.pause(200);
            if (System.currentTimeMillis() - pressedAt < 1_500) {
                continue; // Let the device react, or show its confirmation.
            }
            AccessibilityNodeInfo root = service.getRootInActiveWindow();
            CharSequence shown = root == null ? null : root.getPackageName();
            if (shown == null || !("android".contentEquals(shown)
                    || "com.android.systemui".contentEquals(shown))) {
                continue;
            }
            for (String name : names) {
                AccessibilityNodeInfo button = exact(root, name);
                if (button != null && presses < 3 && service.click(button)) {
                    pressedAt = System.currentTimeMillis();
                    presses++;
                    break;
                }
            }
        }
        return presses > 0;
    }

    /** Android's own wording, in the device's language. */
    private String androidText(String name, String fallback) {
        int id = Resources.getSystem().getIdentifier(name, "string", "android");
        return id == 0 ? fallback : getString(id);
    }

    /** Leaves the last app info page. */
    public static void goHome() {
        SleepAccessibilityService service = instance;
        if (service != null) {
            service.performGlobalAction(GLOBAL_ACTION_HOME);
        }
    }

    /**
     * Force stops one app through its info page. Call off the main thread.
     * Presses only on a page that names this app, and "OK" only on the
     * confirmation that follows. Returns true once the app is stopped.
     */
    public static boolean forceStopOnScreen(String pkg) {
        SleepAccessibilityService service = instance;
        if (service == null) {
            return false;
        }
        try {
            service.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", pkg, null))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        } catch (Exception e) {
            return false;
        }
        String label = Apps.label(service, pkg);
        long end = System.currentTimeMillis() + FORCE_STOP_MS;
        long pressedAt = 0;
        while (System.currentTimeMillis() < end) {
            if (Apps.isStopped(service, pkg)) {
                return true;
            }
            AccessibilityNodeInfo root = service.getRootInActiveWindow();
            CharSequence shown = root == null ? null : root.getPackageName();
            if (shown != null && (SETTINGS_PACKAGE.contentEquals(shown)
                    || PHONE_SETTINGS_PACKAGE.contentEquals(shown))) {
                String forceStop = service.settingsText(shown.toString(), "Force stop",
                        "device_apps_app_management_force_stop", "force_stop");
                AccessibilityNodeInfo stop = exact(root, forceStop);
                AccessibilityNodeInfo ok = exact(root, service.getString(android.R.string.ok));
                boolean mayPress = System.currentTimeMillis() - pressedAt > 1_000;
                if (ok != null && pressedAt > 0) {
                    if (stop != null || exact(root, service.getString(android.R.string.cancel)) != null) {
                        service.click(ok);
                    }
                } else if (stop != null && ok == null && mayPress && exact(root, label) != null) {
                    if (service.click(stop)) {
                        pressedAt = System.currentTimeMillis();
                    }
                }
            }
            Closer.pause(150);
        }
        return Apps.isStopped(service, pkg);
    }

    /** The settings app's own wording for a button, so other languages work too. */
    private String settingsText(String settingsPackage, String fallback, String... names) {
        try {
            Resources resources = getPackageManager().getResourcesForApplication(settingsPackage);
            for (String name : names) {
                int id = resources.getIdentifier(name, "string", settingsPackage);
                if (id != 0) {
                    return resources.getString(id);
                }
            }
        } catch (Exception ignored) {
        }
        return fallback;
    }

    private static AccessibilityNodeInfo exact(AccessibilityNodeInfo root, String text) {
        for (AccessibilityNodeInfo node : root.findAccessibilityNodeInfosByText(text)) {
            CharSequence value = node.getText();
            if (value == null) {
                value = node.getContentDescription();
            }
            if (value != null && text.equalsIgnoreCase(value.toString().trim())) {
                return node;
            }
        }
        return null;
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
