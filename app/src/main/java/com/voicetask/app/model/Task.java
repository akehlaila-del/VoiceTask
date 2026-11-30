package com.voicetask.app.model;

import java.io.Serializable;

/**
 * Représente une tâche enregistrée par l'utilisateur.
 */
public class Task implements Serializable {

    /** Valeur de {@link #dueAt} lorsqu'aucune date n'a été précisée. */
    public static final long NO_DATE = 0L;

    private long id;
    private String title;
    private long dueAt;
    private long createdAt;
    private boolean done;
    private boolean reminderEnabled;
    private String notes;

    public Task() {
        this.createdAt = System.currentTimeMillis();
        this.reminderEnabled = false;
    }

    public Task(String title, long dueAt) {
        this();
        this.title = title;
        this.dueAt = dueAt;
        this.reminderEnabled = dueAt > 0;
    }

    public long getId() {
        return id;
    }

    public void setId(long id) {
        this.id = id;
    }

    public String getTitle() {
        return title == null ? "" : title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public long getDueAt() {
        return dueAt;
    }

    public void setDueAt(long dueAt) {
        this.dueAt = dueAt;
    }

    public long getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(long createdAt) {
        this.createdAt = createdAt;
    }

    public boolean isDone() {
        return done;
    }

    public void setDone(boolean done) {
        this.done = done;
    }

    public boolean isReminderEnabled() {
        return reminderEnabled;
    }

    public void setReminderEnabled(boolean reminderEnabled) {
        this.reminderEnabled = reminderEnabled;
    }

    public String getNotes() {
        return notes == null ? "" : notes;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }

    public boolean hasDueDate() {
        return dueAt > NO_DATE;
    }

    public boolean isOverdue() {
        return !done && hasDueDate() && dueAt < System.currentTimeMillis();
    }

    @Override
    public String toString() {
        return "Task{" + id + ", '" + getTitle() + "', due=" + dueAt + ", done=" + done + '}';
    }
}
