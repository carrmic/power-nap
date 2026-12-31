package com.jcarr.sleepwake;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.AlarmManager;
import android.app.PendingIntent;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * One screen, two choices:
 *  - Power Nap (default): gently tidy idle third-party apps (list computed
 *    on the spot, with automatic protections), then a quick sleep/self-wake.
 *  - Full Reboot: hands off to the device Quick Settings reboot.
 * If the accessibility helper is off, the first screen walks the user
 * through turning it on.
 */
public class MainActivity extends Activity {

    static final long SLEEP_MS = 7_000L;

    private boolean showingSetup;
    private boolean mainVisible;
    private boolean manualFallback;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        showCurrentScreen();
    }

    @Override
    protected void onResume() {
        super.onResume();
        showCurrentScreen();
    }

    private void showCurrentScreen() {
        if (helperIsOn()) {
            if (!mainVisible) {
                showMainScreen();
            }
        } else if (!showingSetup) {
            showSetupScreen();
        }
    }

    @Override
    public void onConfigurationChanged(android.content.res.Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        showingSetup = false;
        mainVisible = false;
        showCurrentScreen();
    }

    private void showMainScreen() {
        showingSetup = false;
        mainVisible = true;
        float d = getResources().getDisplayMetrics().density;

        LinearLayout root = newRoot(d);

        TextView title = new TextView(this);
        title.setText("Power Nap");
        title.setTextColor(Color.WHITE);
        title.setTextSize(40);
        title.setGravity(Gravity.CENTER);
        root.addView(title);

        boolean canReboot = tvRebootAvailable();
        TextView msg = new TextView(this);
        if (canReboot) {
            msg.setText("Takes a quick nap, and wakes up fresh.\nPress DOWN for a full Reboot.");
        } else {
            msg.setText("Takes a quick nap, and wakes up fresh.");
        }
        msg.setTextColor(Color.rgb(190, 200, 220));
        msg.setTextSize(22);
        msg.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams msgLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        msgLp.topMargin = (int) (16 * d);
        msg.setLayoutParams(msgLp);
        root.addView(msg);

        Button napBtn = makeButton("Power Nap", 26, d);
        LinearLayout.LayoutParams napLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        napLp.topMargin = (int) (40 * d);
        napBtn.setLayoutParams(napLp);
        napBtn.setOnClickListener(v -> startPowerNap());
        root.addView(napBtn);

        if (canReboot) {
            Button rebootBtn = makeButton("Full Reboot", 22, d);
            LinearLayout.LayoutParams rebootLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            rebootLp.topMargin = (int) (18 * d);
            rebootBtn.setLayoutParams(rebootLp);
            rebootBtn.setOnClickListener(v -> startReboot());
            root.addView(rebootBtn);
        }

        TextView hint = new TextView(this);
        hint.setText("Press BACK to cancel");
        hint.setTextColor(Color.rgb(120, 130, 150));
        hint.setTextSize(16);
        hint.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams hintLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        hintLp.topMargin = (int) (28 * d);
        hint.setLayoutParams(hintLp);
        root.addView(hint);

        setContentView(root);
        napBtn.requestFocus();
    }

    private void showSetupScreen() {
        showingSetup = true;
        mainVisible = false;
        float d = getResources().getDisplayMetrics().density;

        LinearLayout root = newRoot(d);

        TextView title = new TextView(this);
        title.setText("One setting needed");
        title.setTextColor(Color.WHITE);
        title.setTextSize(36);
        title.setGravity(Gravity.CENTER);
        root.addView(title);

        TextView msg = new TextView(this);
        if (!manualFallback) {
            msg.setText(tvRebootAvailable()
                    ? "Power Nap needs its helper turned on before it can sleep or reboot.\n\n"
                    : "Power Nap needs its helper turned on before it can sleep.\n\n");
            msg.append("1. Choose Open Accessibility.\n"
                    + "2. Turn on Power Nap.\n"
                    + "3. Press Back to return here.");
        } else {
            msg.setText("This device could not open Accessibility directly.\n\n"
                    + "1. Choose Open Settings.\n"
                    + "2. Open Device Preferences, then Accessibility.\n"
                    + "3. Turn on Power Nap.\n"
                    + "4. Press Back until you return here.");
        }
        msg.setTextColor(Color.rgb(190, 200, 220));
        msg.setTextSize(22);
        msg.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams msgLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        msgLp.topMargin = (int) (20 * d);
        msg.setLayoutParams(msgLp);
        root.addView(msg);

        Button openBtn = makeButton(manualFallback ? "Open Settings" : "Open Accessibility", 24, d);
        LinearLayout.LayoutParams openLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        openLp.topMargin = (int) (32 * d);
        openBtn.setLayoutParams(openLp);
        openBtn.setOnClickListener(v -> openAccessibilitySettings());
        root.addView(openBtn);

        setContentView(root);
        openBtn.requestFocus();
    }

    private LinearLayout newRoot(float d) {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setBackgroundColor(Color.rgb(8, 12, 24));
        int pad = (int) (48 * d);
        root.setPadding(pad, pad, pad, pad);
        return root;
    }

    private void openAccessibilitySettings() {
        if (!manualFallback) {
            if (tryOpenAccessibilityDirectly()) {
                return;
            }
            manualFallback = true;
            showSetupScreen();
            return;
        }
        try {
            startActivity(new Intent(Settings.ACTION_SETTINGS));
        } catch (Exception ignored) {
            Toast.makeText(this,
                    "Open Settings, then Device Preferences, then Accessibility, and turn on Power Nap.",
                    Toast.LENGTH_LONG).show();
        }
    }

    /** Opens Accessibility when this device has a real screen for it. */
    private boolean tryOpenAccessibilityDirectly() {
        Intent intent = new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS);
        ResolveInfo info = getPackageManager().resolveActivity(intent, 0);
        if (info == null || info.activityInfo == null) {
            return false;
        }
        String pkg = info.activityInfo.packageName;
        if (pkg == null || pkg.equals("com.google.android.tv.frameworkpackagestubs")) {
            return false;
        }
        try {
            startActivity(intent);
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    /** True when this app's helper is switched on in Accessibility settings. */
    private boolean helperIsOn() {
        String enabled = Settings.Secure.getString(getContentResolver(),
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (enabled == null || enabled.isEmpty()) {
            return false;
        }
        String expected = new ComponentName(this, SleepAccessibilityService.class)
                .flattenToString();
        for (String component : enabled.split(":")) {
            if (expected.equalsIgnoreCase(component)) {
                return true;
            }
            ComponentName name = ComponentName.unflattenFromString(component);
            if (name != null
                    && getPackageName().equals(name.getPackageName())
                    && SleepAccessibilityService.class.getName().equals(name.getClassName())) {
                return true;
            }
        }
        return false;
    }

    private Button makeButton(String text, int textSizeSp, float d) {
        Button btn = new Button(this);
        btn.setText(text);
        btn.setTextSize(textSizeSp);
        btn.setAllCaps(false);
        btn.setFocusable(true);
        btn.setFocusableInTouchMode(true);
        btn.setBackground(makeButtonBackground(d, false));
        btn.setPadding((int) (30 * d), (int) (14 * d), (int) (30 * d), (int) (14 * d));
        btn.setOnFocusChangeListener((v, hasFocus) ->
                v.setBackground(makeButtonBackground(d, hasFocus)));
        return btn;
    }

    /** Dark button normally; thick amber outline while it holds focus, including on a touch screen. */
    private static GradientDrawable makeButtonBackground(float d, boolean focused) {
        int corner = (int) (10 * d);
        GradientDrawable background = new GradientDrawable();
        background.setCornerRadius(corner);
        if (focused) {
            background.setColor(Color.rgb(52, 60, 82));
            background.setStroke((int) (4 * d), Color.rgb(255, 196, 0));
        } else {
            background.setColor(Color.rgb(34, 40, 56));
            background.setStroke((int) (1 * d), Color.rgb(96, 106, 128));
        }
        return background;
    }

    /** Tidy idle apps first (best effort), then the quick sleep/self-wake. */
    private void startPowerNap() {
        if (!helperIsOn()) {
            showSetupScreen();
            return;
        }
        List<String> pkgs = computeTidyList();
        ActivityManager amgr = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
        if (amgr != null) {
            for (String pkg : pkgs) {
                try {
                    amgr.killBackgroundProcesses(pkg);
                } catch (Exception ignored) {
                }
            }
        }
        scheduleWakeAndSleep("Tidying up, then napping...");
    }

    /**
     * Schedules the single wake-up alarm FIRST, then asks the accessibility
     * service to put the device to sleep.
     */
    private void scheduleWakeAndSleep(String toastText) {
        AlarmManager am = (AlarmManager) getSystemService(Context.ALARM_SERVICE);
        long triggerAt = System.currentTimeMillis() + SLEEP_MS;
        Intent intent = new Intent(this, WakeReceiver.class).setPackage(getPackageName());
        if (am != null) {
            PendingIntent wakeUp = PendingIntent.getBroadcast(
                    this, 1, intent, PendingIntent.FLAG_UPDATE_CURRENT);
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, wakeUp);
        }

        Toast.makeText(this, toastText, Toast.LENGTH_SHORT).show();

        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            boolean ok = SleepAccessibilityService.sleepNow();
            if (!ok) {
                Toast.makeText(this, "Power Nap is still starting. Try again in a moment.",
                        Toast.LENGTH_LONG).show();
            }
            finish();
        }, 900);
    }

    /**
     * Computes the tidy list on the spot: all third-party apps, minus
     * automatic protections (this app, the current Home launcher, apps with
     * an enabled accessibility service, apps declaring a VPN service, and
     * active device admins). No package names are hard-coded.
     */
    private List<String> computeTidyList() {
        PackageManager pm = getPackageManager();
        Set<String> excluded = new HashSet<>();
        excluded.add(getPackageName());

        // Current Home launcher
        Intent homeIntent = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        ResolveInfo home = pm.resolveActivity(homeIntent, 0);
        if (home != null && home.activityInfo != null) {
            excluded.add(home.activityInfo.packageName);
        }

        // Apps with an enabled accessibility service
        String enabled = Settings.Secure.getString(getContentResolver(),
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
        List<ResolveInfo> vpnServices =
                pm.queryIntentServices(new Intent("android.net.VpnService"), 0);
        for (ResolveInfo ri : vpnServices) {
            if (ri.serviceInfo != null) {
                excluded.add(ri.serviceInfo.packageName);
            }
        }

        // Active device admins
        DevicePolicyManager dpm =
                (DevicePolicyManager) getSystemService(Context.DEVICE_POLICY_SERVICE);
        if (dpm != null) {
            List<ComponentName> admins = dpm.getActiveAdmins();
            if (admins != null) {
                for (ComponentName admin : admins) {
                    excluded.add(admin.getPackageName());
                }
            }
        }

        List<String> targets = new ArrayList<>();
        List<ApplicationInfo> apps = pm.getInstalledApplications(0);
        for (ApplicationInfo app : apps) {
            boolean system = (app.flags & (ApplicationInfo.FLAG_SYSTEM
                    | ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0;
            if (system) {
                continue;
            }
            if (excluded.contains(app.packageName)) {
                continue;
            }
            targets.add(app.packageName);
        }
        return targets;
    }

    /**
     * A normal app may not reboot the device, so this opens the device
     * Quick Settings panel and lets the accessibility helper press
     * "Reboot" and then "Reboot" again on the confirmation dialog.
     */
    /** Full Reboot is offered only when the Android TV Settings app is present. */
    private boolean tvRebootAvailable() {
        try {
            getPackageManager().getPackageInfo("com.android.tv.settings", 0);
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    private void startReboot() {
        if (!tvRebootAvailable()) {
            return;
        }
        if (!helperIsOn() || !SleepAccessibilityService.armReboot()) {
            showSetupScreen();
            return;
        }
        Toast.makeText(this, "Rebooting...", Toast.LENGTH_SHORT).show();
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            try {
                startActivity(new Intent(Settings.ACTION_SETTINGS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (Exception ignored) {
            }
            finish();
        }, 600);
    }
}
