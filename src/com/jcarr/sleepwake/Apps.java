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
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Which apps Power Nap may close, and which ones the user picked. */
final class Apps {

    static final String NAP = "force_stop_nap";
    static final String REBOOT = "force_stop_reboot";
    private static final String QUIET = "quiet_close";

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
        for (String pkg : closable(context)) {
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

    /**
     * All third-party apps, minus automatic protections (this app, the
     * current Home launcher, apps with an enabled accessibility service,
     * apps declaring a VPN service, and active device admins). No package
     * names are hard-coded.
     */
    static List<String> closable(Context context) {
        PackageManager pm = context.getPackageManager();
        Set<String> excluded = new HashSet<>();
        excluded.add(context.getPackageName());

        // Current Home launcher
        Intent homeIntent = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        ResolveInfo home = pm.resolveActivity(homeIntent, 0);
        if (home != null && home.activityInfo != null) {
            excluded.add(home.activityInfo.packageName);
        }

        // Apps with an enabled accessibility service
        String enabled = Settings.Secure.getString(context.getContentResolver(),
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (enabled != null) {
            for (String component : enabled.split(":")) {
                int slash = component.indexOf('/');
                if (slash > 0) {
                    excluded.add(component.substring(0, slash));
                }
            }
        }

        // Apps declaring a VPN service
        for (ResolveInfo ri : pm.queryIntentServices(new Intent("android.net.VpnService"), 0)) {
            if (ri.serviceInfo != null) {
                excluded.add(ri.serviceInfo.packageName);
            }
        }

        // Active device admins
        DevicePolicyManager dpm =
                (DevicePolicyManager) context.getSystemService(Context.DEVICE_POLICY_SERVICE);
        List<ComponentName> admins = dpm == null ? null : dpm.getActiveAdmins();
        if (admins != null) {
            for (ComponentName admin : admins) {
                excluded.add(admin.getPackageName());
            }
        }

        List<String> result = new ArrayList<>();
        for (ApplicationInfo app : pm.getInstalledApplications(0)) {
            boolean system = (app.flags & (ApplicationInfo.FLAG_SYSTEM
                    | ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0;
            if (!system && !excluded.contains(app.packageName)) {
                result.add(app.packageName);
            }
        }
        return result;
    }
}
