package com.jcarr.sleepwake;

import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.provider.Settings;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Which apps Power Nap may close, and which ones the user picked. */
final class Apps {

    static final String NAP = "force_stop_nap";
    static final String REBOOT = "force_stop_reboot";
    private static final String QUIET = "quiet_close";
    private static final String OVERRIDE = "allow_protected";
    /** Protected apps the user picked. Force stopping one switches off the very
     *  accessibility service that marked it, so they are remembered here. */
    private static final String KEPT = "picked_protected";

    private Apps() {
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("settings", Context.MODE_PRIVATE);
    }

    static boolean quiet(Context context) {
        return prefs(context).getBoolean(QUIET, false);
    }

    static void setQuiet(Context context, boolean on) {
        prefs(context).edit().putBoolean(QUIET, on).apply();
    }

    static boolean override(Context context) {
        return prefs(context).getBoolean(OVERRIDE, false);
    }

    /** Protected apps always start unpicked, and are unpicked again when this is turned off. */
    static void setOverride(Context context, boolean on) {
        Set<String> pkgs = protectedApps(context).keySet();
        SharedPreferences.Editor edit = prefs(context).edit();
        for (String list : new String[] {NAP, REBOOT}) {
            Set<String> picked = new HashSet<>(prefs(context).getStringSet(list, new HashSet<>()));
            picked.removeAll(pkgs);
            edit.putStringSet(list, picked);
        }
        edit.remove(KEPT).putBoolean(OVERRIDE, on).apply();
    }

    static void setProtectedPicked(Context context, String list, String pkg, boolean on) {
        setPicked(context, list, pkg, on);
        Set<String> kept = new HashSet<>(prefs(context).getStringSet(KEPT, new HashSet<>()));
        if (isPicked(context, NAP, pkg) || isPicked(context, REBOOT, pkg)) {
            kept.add(pkg);
        } else {
            kept.remove(pkg);
        }
        prefs(context).edit().putStringSet(KEPT, kept).apply();
    }

    static boolean isPicked(Context context, String list, String pkg) {
        return prefs(context).getStringSet(list, new HashSet<>()).contains(pkg);
    }

    static void setPicked(Context context, String list, String pkg, boolean on) {
        Set<String> picked = new HashSet<>(prefs(context).getStringSet(list, new HashSet<>()));
        if (on) {
            picked.add(pkg);
        } else {
            picked.remove(pkg);
        }
        prefs(context).edit().putStringSet(list, picked).apply();
    }

    /** Picked apps that may be closed. */
    static List<String> picked(Context context, String list) {
        List<String> result = new ArrayList<>();
        List<String> pkgs = closable(context);
        if (override(context)) {
            pkgs.addAll(protectedApps(context).keySet());
        }
        for (String pkg : pkgs) {
            if (isPicked(context, list, pkg)) {
                result.add(pkg);
            }
        }
        return result;
    }

    static boolean isStopped(Context context, String pkg) {
        try {
            return (context.getPackageManager().getApplicationInfo(pkg, 0).flags
                    & ApplicationInfo.FLAG_STOPPED) != 0;
        } catch (PackageManager.NameNotFoundException e) {
            return true; // Uninstalled: nothing left to stop.
        }
    }

    static String label(Context context, String pkg) {
        PackageManager pm = context.getPackageManager();
        try {
            return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
        } catch (PackageManager.NameNotFoundException e) {
            return pkg;
        }
    }

    /** Unprotected third-party apps. These may be closed, and are tidied during a nap. */
    static List<String> closable(Context context) {
        Set<String> skip = new HashSet<>(neverListed(context));
        skip.addAll(protectedApps(context).keySet());
        List<String> result = new ArrayList<>();
        for (String pkg : thirdParty(context)) {
            if (!skip.contains(pkg)) {
                result.add(pkg);
            }
        }
        return result;
    }

    /**
     * Third-party apps that lose something when force stopped, with the reason:
     * their accessibility service is switched off, their VPN disconnects, or
     * Android switches to another keyboard. Every keyboard counts, in use or not.
     * Found by looking at the device, never by name.
     */
    static Map<String, String> protectedApps(Context context) {
        PackageManager pm = context.getPackageManager();
        Set<String> helpers = new HashSet<>();
        String enabled = Settings.Secure.getString(context.getContentResolver(),
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (enabled != null) {
            for (String component : enabled.split(":")) {
                int slash = component.indexOf('/');
                if (slash > 0) {
                    helpers.add(component.substring(0, slash));
                }
            }
        }
        Set<String> vpns = new HashSet<>();
        for (ResolveInfo ri : pm.queryIntentServices(new Intent("android.net.VpnService"), 0)) {
            if (ri.serviceInfo != null) {
                vpns.add(ri.serviceInfo.packageName);
            }
        }
        String keyboard = Settings.Secure.getString(context.getContentResolver(),
                Settings.Secure.DEFAULT_INPUT_METHOD);
        keyboard = keyboard == null ? "" : keyboard.split("/")[0];
        Set<String> keyboards = new HashSet<>();
        for (ResolveInfo ri : pm.queryIntentServices(new Intent("android.view.InputMethod"), 0)) {
            if (ri.serviceInfo != null) {
                keyboards.add(ri.serviceInfo.packageName);
            }
        }
        Set<String> kept = prefs(context).getStringSet(KEPT, new HashSet<>());
        Set<String> skip = neverListed(context);

        Map<String, String> result = new HashMap<>();
        for (String pkg : thirdParty(context)) {
            if (skip.contains(pkg)) {
                continue;
            }
            if (vpns.contains(pkg)) {
                result.put(pkg, "VPN");
            } else if (helpers.contains(pkg)) {
                result.put(pkg, "accessibility helper");
            } else if (keyboards.contains(pkg)) {
                result.put(pkg, pkg.equals(keyboard) ? "keyboard, in use" : "keyboard");
            } else if (kept.contains(pkg)) {
                result.put(pkg, "accessibility helper, now off");
            }
        }
        return result;
    }

    /** This app, Home launchers in use, and active device admins (which Android won't stop). */
    private static Set<String> neverListed(Context context) {
        PackageManager pm = context.getPackageManager();
        Set<String> result = new HashSet<>();
        result.add(context.getPackageName());

        Intent homeIntent = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        ResolveInfo home = pm.resolveActivity(homeIntent, 0);
        if (home != null && home.activityInfo != null) {
            result.add(home.activityInfo.packageName);
        }
        // On Android TV a launcher can take over through its accessibility service instead.
        String enabled = Settings.Secure.getString(context.getContentResolver(),
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        for (ResolveInfo ri : pm.queryIntentActivities(homeIntent, 0)) {
            if (enabled != null && (":" + enabled).contains(":" + ri.activityInfo.packageName + "/")) {
                result.add(ri.activityInfo.packageName);
            }
        }

        DevicePolicyManager dpm =
                (DevicePolicyManager) context.getSystemService(Context.DEVICE_POLICY_SERVICE);
        List<ComponentName> admins = dpm == null ? null : dpm.getActiveAdmins();
        if (admins != null) {
            for (ComponentName admin : admins) {
                result.add(admin.getPackageName());
            }
        }
        return result;
    }

    private static List<String> thirdParty(Context context) {
        List<String> result = new ArrayList<>();
        for (ApplicationInfo app : context.getPackageManager().getInstalledApplications(0)) {
            if ((app.flags & (ApplicationInfo.FLAG_SYSTEM
                    | ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) == 0) {
                result.add(app.packageName);
            }
        }
        return result;
    }
}
