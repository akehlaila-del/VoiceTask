package com.voicetask.app.reminder;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import com.voicetask.app.data.DatabaseHelper;
import com.voicetask.app.model.Task;

import java.util.List;

/**
 * Programme et annule les rappels des tâches avec {@link AlarmManager}.
 */
public final class ReminderManager {

    private static final long MIN_DELAY_MS = 1000L;

    private ReminderManager() {
    }

    public static void schedule(Context context, Task task) {
        if (context == null || task == null) {
            return;
        }
        long taskId = task.getId();
        if (taskId <= 0) {
            return;
        }
        long dueAt = task.getDueAt();
        if (task.isDone() || !task.isReminderEnabled() || dueAt <= System.currentTimeMillis() + MIN_DELAY_MS) {
            cancel(context, taskId);
            return;
        }

        AlarmManager alarmManager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarmManager == null) {
            return;
        }
        PendingIntent pendingIntent = firePendingIntent(context, taskId, task.getTitle(), dueAt);
        boolean exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms();
        try {
            if (exact) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, dueAt, pendingIntent);
                } else {
                    alarmManager.setExact(AlarmManager.RTC_WAKEUP, dueAt, pendingIntent);
                }
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, dueAt, pendingIntent);
            }
        } catch (SecurityException exception) {
            // Alarmes exactes non autorisées : on programme un rappel approximatif.
            alarmManager.set(AlarmManager.RTC_WAKEUP, dueAt, pendingIntent);
        }
    }

    public static void cancel(Context context, long taskId) {
        AlarmManager alarmManager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarmManager == null) {
            return;
        }
        PendingIntent pendingIntent = firePendingIntent(context, taskId, "", 0L);
        alarmManager.cancel(pendingIntent);
        pendingIntent.cancel();
    }

    public static void rescheduleAll(Context context) {
        List<Task> tasks = DatabaseHelper.getInstance(context).getPendingReminders();
        for (Task task : tasks) {
            schedule(context, task);
        }
    }

    private static PendingIntent firePendingIntent(Context context, long taskId, String title, long dueAt) {
        Intent intent = ReminderReceiver.fireIntent(context, taskId, title, dueAt);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        return PendingIntent.getBroadcast(context, requestCode(taskId), intent, flags);
    }

    private static int requestCode(long taskId) {
        return (int) (taskId % 100000L);
    }
}
