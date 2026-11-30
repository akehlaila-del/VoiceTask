package com.voicetask.app.reminder;

import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import com.voicetask.app.R;
import com.voicetask.app.util.TaskFormatter;

import android.Manifest;
import android.content.pm.PackageManager;

/**
 * Crée le canal de notifications et affiche les rappels de tâches.
 */
public final class NotificationHelper {

    public static final String CHANNEL_ID = "voicetask_reminders";

    private NotificationHelper() {
    }

    public static void ensureChannel(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return;
        }
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null) {
            return;
        }
        if (manager.getNotificationChannel(CHANNEL_ID) != null) {
            return;
        }
        android.app.NotificationChannel channel = new android.app.NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.reminder_channel_name),
                NotificationManager.IMPORTANCE_HIGH);
        channel.setDescription(context.getString(R.string.reminder_channel_description));
        channel.enableVibration(true);
        manager.createNotificationChannel(channel);
    }

    public static void showTaskReminder(Context context, long taskId, String title, long dueAt) {
        ensureChannel(context);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            return;
        }

        String taskTitle = title == null || title.trim().isEmpty() ? "Tâche VoiceTask" : title.trim();
        Intent openIntent = new Intent(context, com.voicetask.app.MainActivity.class);
        openIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        openIntent.putExtra("extra_task_id", taskId);

        int flags = android.app.PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flags |= android.app.PendingIntent.FLAG_IMMUTABLE;
        }
        android.app.PendingIntent contentIntent = android.app.PendingIntent.getActivity(
                context, requestCode(taskId), openIntent, flags);
        android.app.PendingIntent doneIntent = android.app.PendingIntent.getBroadcast(
                context, requestCode(taskId) + 11, ReminderReceiver.doneIntent(context, taskId, taskTitle, dueAt), flags);
        android.app.PendingIntent snoozeIntent = android.app.PendingIntent.getBroadcast(
                context, requestCode(taskId) + 22, ReminderReceiver.snoozeIntent(context, taskId, taskTitle, dueAt), flags);

        String text = dueAt > 0
                ? "Prévue " + TaskFormatter.fullLabel(dueAt)
                : "C'est l'heure de votre tâche";

        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(taskTitle)
                .setContentText(text)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(text))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setAutoCancel(true)
                .setContentIntent(contentIntent)
                .addAction(R.drawable.ic_check_circle, "Terminer", doneIntent)
                .addAction(R.drawable.ic_clock, "Reporter 10 min", snoozeIntent);

        NotificationManagerCompat.from(context).notify(requestCode(taskId), builder.build());
    }

    public static void cancel(Context context, long taskId) {
        NotificationManagerCompat.from(context).cancel(requestCode(taskId));
    }

    private static int requestCode(long taskId) {
        return (int) (taskId % 100000L);
    }
}
