package com.voicetask.app.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import androidx.annotation.NonNull;

import com.voicetask.app.model.Task;
import com.voicetask.app.util.TaskFormatter;

import java.util.ArrayList;
import java.util.List;

/**
 * Accès SQLite aux tâches : création, lecture, mise à jour et suppression.
 */
public class DatabaseHelper extends SQLiteOpenHelper {

    private static final String DATABASE_NAME = "voicetask.db";
    private static final int DATABASE_VERSION = 1;

    public static final String TABLE_TASKS = "tasks";
    public static final String COL_ID = "_id";
    public static final String COL_TITLE = "title";
    public static final String COL_DUE_AT = "due_at";
    public static final String COL_CREATED_AT = "created_at";
    public static final String COL_DONE = "is_done";
    public static final String COL_REMINDER = "reminder";
    public static final String COL_NOTES = "notes";

    private static final String ORDER_PENDING =
            COL_DONE + " ASC, CASE WHEN " + COL_DUE_AT + " = 0 THEN 1 ELSE 0 END, " + COL_DUE_AT + " ASC, " + COL_ID + " DESC";

    private static volatile DatabaseHelper instance;

    public static synchronized DatabaseHelper getInstance(Context context) {
        if (instance == null) {
            instance = new DatabaseHelper(context.getApplicationContext());
        }
        return instance;
    }

    private DatabaseHelper(Context context) {
        super(context, DATABASE_NAME, null, DATABASE_VERSION);
    }

    @Override
    public void onCreate(@NonNull SQLiteDatabase db) {
        String create = "CREATE TABLE " + TABLE_TASKS + " ("
                + COL_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, "
                + COL_TITLE + " TEXT NOT NULL, "
                + COL_DUE_AT + " INTEGER NOT NULL DEFAULT 0, "
                + COL_CREATED_AT + " INTEGER NOT NULL DEFAULT 0, "
                + COL_DONE + " INTEGER NOT NULL DEFAULT 0, "
                + COL_REMINDER + " INTEGER NOT NULL DEFAULT 0, "
                + COL_NOTES + " TEXT)";
        db.execSQL(create);
        db.execSQL("CREATE INDEX idx_tasks_due ON " + TABLE_TASKS + "(" + COL_DUE_AT + ")");
    }

    @Override
    public void onUpgrade(@NonNull SQLiteDatabase db, int oldVersion, int newVersion) {
        db.execSQL("DROP TABLE IF EXISTS " + TABLE_TASKS);
        onCreate(db);
    }

    // ------------------------------------------------------------------ écriture

    public long insertTask(@NonNull Task task) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues values = toValues(task);
        long id = db.insert(TABLE_TASKS, null, values);
        task.setId(id);
        return id;
    }

    public int updateTask(@NonNull Task task) {
        SQLiteDatabase db = getWritableDatabase();
        return db.update(TABLE_TASKS, toValues(task), COL_ID + " = ?",
                new String[]{String.valueOf(task.getId())});
    }

    public void deleteTask(long taskId) {
        getWritableDatabase().delete(TABLE_TASKS, COL_ID + " = ?",
                new String[]{String.valueOf(taskId)});
    }

    public void setDone(long taskId, boolean done) {
        ContentValues values = new ContentValues();
        values.put(COL_DONE, done ? 1 : 0);
        getWritableDatabase().update(TABLE_TASKS, values, COL_ID + " = ?",
                new String[]{String.valueOf(taskId)});
    }

    public void updateDueAt(long taskId, long dueAt) {
        ContentValues values = new ContentValues();
        values.put(COL_DUE_AT, dueAt);
        getWritableDatabase().update(TABLE_TASKS, values, COL_ID + " = ?",
                new String[]{String.valueOf(taskId)});
    }

    private ContentValues toValues(Task task) {
        ContentValues values = new ContentValues();
        values.put(COL_TITLE, task.getTitle());
        values.put(COL_DUE_AT, task.getDueAt());
        values.put(COL_CREATED_AT, task.getCreatedAt());
        values.put(COL_DONE, task.isDone() ? 1 : 0);
        values.put(COL_REMINDER, task.isReminderEnabled() ? 1 : 0);
        values.put(COL_NOTES, task.getNotes());
        return values;
    }

    // ------------------------------------------------------------------- lecture

    public Task getTask(long taskId) {
        Cursor cursor = getReadableDatabase().query(TABLE_TASKS, null, COL_ID + " = ?",
                new String[]{String.valueOf(taskId)}, null, null, null);
        Task task = null;
        if (cursor.moveToFirst()) {
            task = fromCursor(cursor);
        }
        cursor.close();
        return task;
    }

    public List<Task> getAllTasks() {
        return query(null, null, ORDER_PENDING);
    }

    public List<Task> getTodayTasks() {
        long now = System.currentTimeMillis();
        String selection = COL_DONE + " = 0 AND " + COL_DUE_AT + " > 0 AND " + COL_DUE_AT + " BETWEEN ? AND ?";
        String[] args = {String.valueOf(TaskFormatter.startOfDay(now)), String.valueOf(TaskFormatter.endOfDay(now))};
        return query(selection, args, COL_DUE_AT + " ASC");
    }

    public List<Task> getUpcomingTasks() {
        long now = System.currentTimeMillis();
        String selection = COL_DONE + " = 0 AND " + COL_DUE_AT + " > ?";
        String[] args = {String.valueOf(TaskFormatter.endOfDay(now))};
        return query(selection, args, COL_DUE_AT + " ASC");
    }

    public List<Task> getOverdueTasks() {
        long now = System.currentTimeMillis();
        String selection = COL_DONE + " = 0 AND " + COL_DUE_AT + " > 0 AND " + COL_DUE_AT + " < ?";
        String[] args = {String.valueOf(now)};
        return query(selection, args, COL_DUE_AT + " ASC");
    }

    public List<Task> getDoneTasks() {
        return query(COL_DONE + " = 1", null, COL_DUE_AT + " DESC");
    }

    /** Tâches à venir dont le rappel est activé : utilisé par le planificateur. */
    public List<Task> getPendingReminders() {
        long now = System.currentTimeMillis();
        String selection = COL_DONE + " = 0 AND " + COL_REMINDER + " = 1 AND " + COL_DUE_AT + " > ?";
        String[] args = {String.valueOf(now)};
        return query(selection, args, COL_DUE_AT + " ASC");
    }

    public List<Task> getNotifications() {
        long now = System.currentTimeMillis();
        String selection = COL_DONE + " = 0 AND " + COL_REMINDER + " = 1 AND " + COL_DUE_AT + " > ?";
        String[] args = {String.valueOf(now)};
        return query(selection, args, COL_DUE_AT + " ASC");
    }

    public int countAll() {
        return count(null, null);
    }

    public int countPending() {
        return count(COL_DONE + " = 0", null);
    }

    public int countDone() {
        return count(COL_DONE + " = 1", null);
    }

    public int countToday() {
        long now = System.currentTimeMillis();
        String selection = COL_DONE + " = 0 AND " + COL_DUE_AT + " BETWEEN ? AND ?";
        String[] args = {String.valueOf(TaskFormatter.startOfDay(now)), String.valueOf(TaskFormatter.endOfDay(now))};
        return count(selection, args);
    }

    public int countOverdue() {
        long now = System.currentTimeMillis();
        String selection = COL_DONE + " = 0 AND " + COL_DUE_AT + " > 0 AND " + COL_DUE_AT + " < ?";
        return count(selection, new String[]{String.valueOf(now)});
    }

    private int count(String selection, String[] args) {
        SQLiteDatabase db = getReadableDatabase();
        String sql = "SELECT COUNT(*) FROM " + TABLE_TASKS
                + (selection == null ? "" : " WHERE " + selection);
        Cursor cursor = db.rawQuery(sql, args);
        int total = 0;
        if (cursor.moveToFirst()) {
            total = cursor.getInt(0);
        }
        cursor.close();
        return total;
    }

    private List<Task> query(String selection, String[] args, String orderBy) {
        Cursor cursor = getReadableDatabase().query(TABLE_TASKS, null, selection, args,
                null, null, orderBy);
        List<Task> tasks = new ArrayList<>();
        while (cursor.moveToNext()) {
            tasks.add(fromCursor(cursor));
        }
        cursor.close();
        return tasks;
    }

    private Task fromCursor(Cursor cursor) {
        Task task = new Task();
        task.setId(cursor.getLong(cursor.getColumnIndexOrThrow(COL_ID)));
        task.setTitle(cursor.getString(cursor.getColumnIndexOrThrow(COL_TITLE)));
        task.setDueAt(cursor.getLong(cursor.getColumnIndexOrThrow(COL_DUE_AT)));
        task.setCreatedAt(cursor.getLong(cursor.getColumnIndexOrThrow(COL_CREATED_AT)));
        task.setDone(cursor.getInt(cursor.getColumnIndexOrThrow(COL_DONE)) == 1);
        task.setReminderEnabled(cursor.getInt(cursor.getColumnIndexOrThrow(COL_REMINDER)) == 1);
        task.setNotes(cursor.getString(cursor.getColumnIndexOrThrow(COL_NOTES)));
        return task;
    }
}