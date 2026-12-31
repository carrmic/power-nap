package com.jcarr.sleepwake;

import android.content.Intent;
import android.os.Build;
import android.os.IBinder;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Removes the recent-apps cards of the packages named on its command line.
 * Not used inside the app itself: Closer starts it through ADB, because
 * Android lets ADB remove cards but not a normal app.
 */
public final class CardCleaner {

    private static final int MAX_CARDS = 200;
    private static final int WITH_EXCLUDED = 1; // ActivityManager.RECENT_WITH_EXCLUDED

    private CardCleaner() {
    }

    public static void main(String[] args) throws Exception {
        Set<String> pkgs = new HashSet<>(Arrays.asList(args));
        boolean taskService = Build.VERSION.SDK_INT >= 29;
        IBinder binder = (IBinder) Class.forName("android.os.ServiceManager")
                .getMethod("getService", String.class)
                .invoke(null, taskService ? "activity_task" : "activity");
        Class<?> type = Class.forName(taskService
                ? "android.app.IActivityTaskManager" : "android.app.IActivityManager");
        Object service = Class.forName(type.getName() + "$Stub")
                .getMethod("asInterface", IBinder.class).invoke(null, binder);

        Object slice = type.getMethod("getRecentTasks", int.class, int.class, int.class)
                .invoke(service, MAX_CARDS, WITH_EXCLUDED, 0);
        List<?> tasks = (List<?>) slice.getClass().getMethod("getList").invoke(slice);
        Method remove = type.getMethod("removeTask", int.class);
        int removed = 0;
        for (Object task : tasks) {
            Intent intent = (Intent) task.getClass().getField("baseIntent").get(task);
            if (intent != null && intent.getComponent() != null
                    && pkgs.contains(intent.getComponent().getPackageName())
                    && Boolean.TRUE.equals(remove.invoke(service, taskId(task)))) {
                removed++;
            }
        }
        System.out.println("removed " + removed);
    }

    /** The lasting id; the plain one is -1 for a card whose app is not running. */
    private static int taskId(Object task) throws Exception {
        try {
            return task.getClass().getField("persistentId").getInt(task);
        } catch (NoSuchFieldException e) {
            return task.getClass().getField("taskId").getInt(task);
        }
    }
}
