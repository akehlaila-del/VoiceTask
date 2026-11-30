package com.voicetask.app.reminder;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import com.voicetask.app.data.DatabaseHelper;
import com.voicetask.app.model.Task;

/**
 * Reçoit les alarmes des tâches et affiche le rappel correspondant.
 */
public class ReminderReceiver extends BroadcastReceiver {

    public static final String ACTION_FIRE = "com.voicetask.app.action.REMIND";
    public static final String ACTION_DONE = "com.voicetask.app.action.MARK_DONE";
    public static final String ACTION_SNOOZE = "com.voicetask.app.action.SNOOZE";

    public static final String EXTRA_TASK_ID = "extra_task_id";
    public static final String EXTRA_TITLE = "extra_task_title";
    public static final String EXTRA_DUE_AT = "extra_due_at";

    private static final long SNOOZE_DELAY_MS = 10L * 60L * 1000L;

    public static Intent fireIntent(Context context, long taskId, String title, long dueAt) {
        Intent intent = new Intent(context, ReminderReceiver.class);
        intent.setAction(ACTION_FIRE);
        intent.putExtra(EXTRA_TASK_ID, taskId);
        intent.putExtra(EXTRA_TITLE, title);
        intent.putExtra(EXTRA_DUE_AT, dueAt);
        return intent;
    }

    public static Intent doneIntent(Context context, long taskId, String title, long dueAt) {
        Intent intent = new Intent(context, ReminderReceiver.class);
        intent.setAction(ACTION_DONE);
        intent.putExtra(EXTRA_TASK_ID, taskId);
        intent.putExtra(EXTRA_TITLE, title);
        intent.putExtra(EXTRA_DUE_AT, dueAt);
        return intent;
    }

    public static Intent snoozeIntent(Context context, long taskId, String title, long dueAt) {
        Intent intent = new Intent(context, ReminderReceiver.class);
        intent.setAction(ACTION_SNOOZE);
        intent.putExtra(EXTRA_TASK_ID, taskId);
        intent.putExtra(EXTRA_TITLE, title);
        intent.putExtra(EXTRA_DUE_AT, dueAt);
        return intent;
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null) {
            return;
        }
        String action = intent.getAction();
        long taskId = intent.getLongExtra(EXTRA_TASK_ID, -1L);
        String title = intent.getStringExtra(EXTRA_TITLE);
        long dueAt = intent.getLongExtra(EXTRA_DUE_AT, 0L);

        DatabaseHelper database = DatabaseHelper.getInstance(context);

        if (ACTION_DONE.equals(action)) {
            if (taskId > 0) {
                database.setDone(taskId, true);
                ReminderManager.cancel(context, taskId);
            }
            NotificationHelper.cancel(context, taskId);
            return;
        }

        if (ACTION_SNOOZE.equals(action)) {
            long newDueAt = System.currentTimeMillis() + SNOOZE_DELAY_MS;
            if (taskId > 0) {
                database.updateDueAt(taskId, newDueAt);
                Task task = database.getTask(taskId);
                if (task != null) {
                    task.setReminderEnabled(true);
                    database.updateTask(task);
                    ReminderManager.schedule(context, task);
                }
            }
            NotificationHelper.cancel(context, taskId);
            return;
        }

        NotificationHelper.showTaskReminder(context, taskId, title, dueAt);
    }
}
