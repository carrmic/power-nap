package com.jcarr.sleepwake;

import android.content.Context;
import android.text.TextUtils;
import android.util.Log;

import java.util.ArrayList;
import java.util.List;

/**
 * Force stops apps, quietly through ADB when chosen, else on screen. The quiet
 * way also removes their recent-apps cards. Call off the main thread.
 */
final class Closer {

    interface Progress {
        void show(String text);

        boolean cancelled();
    }

    /** What happened, for the message shown afterwards. */
    static final class Result {
        boolean adbFailed;
        boolean usedScreen;
        final List<String> notStopped = new ArrayList<>();
    }

    private Closer() {
    }

    static Result stop(Context context, List<String> pkgs, Progress progress) {
        Result result = new Result();
        if (pkgs.isEmpty()) {
            return result;
        }
        List<String> left = running(context, pkgs);
        if (Apps.quiet(context)) {
            progress.show("Closing apps...");
            try (AdbClient adb = AdbClient.connect(context, false)) {
                for (String pkg : left) {
                    if (progress.cancelled()) {
                        return result;
                    }
                    adb.shell("am force-stop " + pkg);
                }
                left = stillRunning(context, left);
                List<String> stopped = new ArrayList<>(pkgs);
                stopped.removeAll(left);
                removeCards(context, adb, stopped);
            } catch (Exception e) {
                Log.w("PowerNap", "Network debugging: " + e);
                result.adbFailed = true;
                left = running(context, left);
                if (!left.isEmpty()) {
                    progress.show("Network debugging isn't available.\nClosing apps on screen instead...");
                    pause(1_800);
                }
            }
        }
        for (String pkg : left) {
            if (progress.cancelled()) {
                return result;
            }
            result.usedScreen = true;
            if (!SleepAccessibilityService.forceStopOnScreen(pkg)) {
                result.notStopped.add(pkg);
            }
        }
        return result;
    }

    /** Restarts through ADB. Returns false if that was not possible. */
    static boolean quietReboot(Context context) {
        try (AdbClient adb = AdbClient.connect(context, false)) {
            // A normal, clean restart, which also saves which apps are stopped.
            String output = adb.shell("svc power reboot");
            return output.trim().isEmpty();
        } catch (java.io.EOFException | java.net.SocketException e) {
            return !(e instanceof java.net.ConnectException); // Connection dropped: it is restarting.
        } catch (Exception e) {
            return false;
        }
    }

    /** Only tidies the recent-apps list, so a failure here changes nothing else. */
    private static void removeCards(Context context, AdbClient adb, List<String> pkgs) {
        if (pkgs.isEmpty()) {
            return;
        }
        try {
            Log.i("PowerNap", "Cards: " + adb.shell("CLASSPATH='" + context.getPackageCodePath()
                    + "' app_process / " + CardCleaner.class.getName()
                    + " " + TextUtils.join(" ", pkgs) + " 2>&1").trim());
        } catch (Exception e) {
            Log.w("PowerNap", "Cards: " + e);
        }
    }

    private static List<String> running(Context context, List<String> pkgs) {
        List<String> result = new ArrayList<>();
        for (String pkg : pkgs) {
            if (!Apps.isStopped(context, pkg)) {
                result.add(pkg);
            }
        }
        return result;
    }

    /** Gives Android up to a second to mark the apps as stopped. */
    private static List<String> stillRunning(Context context, List<String> pkgs) {
        List<String> result = running(context, pkgs);
        for (int i = 0; i < 10 && !result.isEmpty(); i++) {
            pause(100);
            result = running(context, pkgs);
        }
        return result;
    }

    static void pause(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException ignored) {
        }
    }
}
