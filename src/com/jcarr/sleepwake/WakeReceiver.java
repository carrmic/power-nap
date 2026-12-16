package com.jcarr.sleepwake;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.PowerManager;

/**
 * Fired by the single wake-up alarm while the device is suspended.
 * Turns the screen on with a wake lock and shows the brief
 * "awake again" screen, which closes itself. Nothing else.
 */
public class WakeReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        PowerManager pm = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
        if (pm != null) {
            PowerManager.WakeLock wakeLock = pm.newWakeLock(
                    PowerManager.FULL_WAKE_LOCK
                            | PowerManager.ACQUIRE_CAUSES_WAKEUP
                            | PowerManager.ON_AFTER_RELEASE,
                    "sleepwake:wake");
            wakeLock.acquire(10_000L);
        }

        Intent activityIntent = new Intent(context, WakeActivity.class);
        activityIntent.setPackage(context.getPackageName());
        activityIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            context.startActivity(activityIntent);
        } catch (Exception ignored) {
            // The wake lock alone still turns the screen on.
        }
    }
}
