package com.voicetask.app;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.speech.RecognizerIntent;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.MenuItem;
import android.view.View;
import android.widget.ImageButton;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;
import com.voicetask.app.adapter.TaskAdapter;
import com.voicetask.app.data.DatabaseHelper;
import com.voicetask.app.model.Task;
import com.voicetask.app.parser.TaskParser;
import com.voicetask.app.reminder.NotificationHelper;
import com.voicetask.app.reminder.ReminderManager;
import com.voicetask.app.speech.SpeechManager;
import com.voicetask.app.util.NavigationHelper;

import java.util.ArrayList;
import java.util.List;

/**
 * Écran d'accueil : commande vocale et aperçu des tâches du jour et à venir.
 */
public class MainActivity extends AppCompatActivity
        implements SpeechManager.Listener, TaskAdapter.Listener {

    private DatabaseHelper database;
    private SpeechManager speechManager;
    private TaskAdapter todayAdapter;
    private TaskAdapter upcomingAdapter;

    private RecyclerView todayList;
    private RecyclerView upcomingList;
    private TextView todayEmpty;
    private TextView upcomingEmpty;
    private TextView micStatus;
    private TextView speakButton;
    private BottomNavigationView bottomNav;

    private ActivityResultLauncher<String> audioPermissionLauncher;
    private ActivityResultLauncher<String> notificationPermissionLauncher;
    private ActivityResultLauncher<Intent> recognizerLauncher;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        database = DatabaseHelper.getInstance(this);
        NotificationHelper.ensureChannel(this);

        bindViews();
        setupLaunchers();
        setupLists();

        speechManager = new SpeechManager(this, this);
        micButtonClickListener();
        askNotificationPermission();

        handleIntent(getIntent());
    }

    private void bindViews() {
        todayList = findViewById(R.id.rvToday);
        upcomingList = findViewById(R.id.rvUpcoming);
        todayEmpty = findViewById(R.id.tvTodayEmpty);
        upcomingEmpty = findViewById(R.id.tvUpcomingEmpty);
        micStatus = findViewById(R.id.tvMicStatus);
        speakButton = findViewById(R.id.btnSpeak);
        bottomNav = findViewById(R.id.bottomNav);

        findViewById(R.id.btnSettings).setOnClickListener(v ->
                startActivity(new Intent(MainActivity.this, SettingsActivity.class)));
        findViewById(R.id.linkToday).setOnClickListener(v -> openTasks());
        findViewById(R.id.linkUpcoming).setOnClickListener(v -> openTasks());

        NavigationHelper.bind(this, bottomNav, R.id.nav_home);
    }

    private void micButtonClickListener() {
        findViewById(R.id.btnMic).setOnClickListener(v -> startVoiceInput());
        speakButton.setOnClickListener(v -> startVoiceInput());
    }

    private void setupLaunchers() {
        audioPermissionLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestPermission(),
                granted -> {
                    if (granted) {
                        startVoiceInput();
                    } else {
                        Toast.makeText(this, R.string.recording_permission, Toast.LENGTH_LONG).show();
                    }
                });

        notificationPermissionLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestPermission(),
                granted -> {
                    // rien à faire : le rappel sera simplement invisible si refusé
                });

        recognizerLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() != RESULT_OK || result.getData() == null) {
                        return;
                    }
                    ArrayList<String> matches = result.getData()
                            .getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
                    if (matches != null && !matches.isEmpty()) {
                        handleRecognizedText(matches.get(0));
                    } else {
                        Toast.makeText(this, "Aucune parole détectée.", Toast.LENGTH_SHORT).show();
                    }
                });
    }

    private void setupLists() {
        todayAdapter = new TaskAdapter(this);
        upcomingAdapter = new TaskAdapter(this);

        todayList.setLayoutManager(new LinearLayoutManager(this));
        todayList.setAdapter(todayAdapter);
        todayList.setNestedScrollingEnabled(false);

        upcomingList.setLayoutManager(new LinearLayoutManager(this));
        upcomingList.setAdapter(upcomingAdapter);
        upcomingList.setNestedScrollingEnabled(false);
    }

    @Override
    protected void onNewIntent(@NonNull Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIntent(intent);
    }

    private void handleIntent(Intent intent) {
        if (intent == null) {
            return;
        }
        long taskId = intent.getLongExtra(TaskDetailActivity.EXTRA_TASK_ID, -1L);
        if (taskId > 0) {
            intent.removeExtra(TaskDetailActivity.EXTRA_TASK_ID);
            openTaskDetail(taskId);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshDashboard();
    }

    @Override
    protected void onDestroy() {
        if (speechManager != null) {
            speechManager.destroy();
        }
        super.onDestroy();
    }

    // --------------------------------------------------------------- commande vocale

    private void startVoiceInput() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO);
            return;
        }
        if (!SpeechManager.isSpeechRecognitionAvailable(this)) {
            launchSystemRecognizer();
            return;
        }
        micStatus.setText(R.string.listening);
        micStatus.setTextColor(ContextCompat.getColor(this, R.color.primary));
        speechManager.startListening();
    }

    private void launchSystemRecognizer() {
        try {
            recognizerLauncher.launch(SpeechManager.createRecognizerIntent(this));
        } catch (Exception exception) {
            Toast.makeText(this, "Aucune application de reconnaissance vocale n'est installée.",
                    Toast.LENGTH_LONG).show();
        }
    }

    private void askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
        }
    }

    @Override
    public void onListeningStarted() {
        micStatus.setText(R.string.listening);
        micStatus.setTextColor(ContextCompat.getColor(this, R.color.primary));
    }

    @Override
    public void onPartialResult(String text) {
        if (!TextUtils.isEmpty(text)) {
            micStatus.setText("« " + text + " »");
        }
    }

    @Override
    public void onFinalResult(String text) {
        handleRecognizedText(text);
    }

    @Override
    public void onSpeechError(String message) {
        micStatus.setText(message);
        micStatus.setTextColor(ContextCompat.getColor(this, R.color.red));
    }

    @Override
    public void onListeningEnded() {
        // le message reste affiché jusqu'à la prochaine commande
    }

    private void handleRecognizedText(String text) {
        if (TextUtils.isEmpty(text)) {
            return;
        }
        TaskParser.ParsedTask parsed = TaskParser.parse(text);
        showConfirmation(parsed);
    }

    // --------------------------------------------------------- création d'une tâche

    private void showConfirmation(final TaskParser.ParsedTask parsed) {
        View content = LayoutInflater.from(this).inflate(R.layout.dialog_task_confirm, null, false);
        TextView title = content.findViewById(R.id.dialogTitle);
        TextView date = content.findViewById(R.id.dialogDate);
        TextView time = content.findViewById(R.id.dialogTime);
        TextView raw = content.findViewById(R.id.dialogRaw);

        title.setText(parsed.title);
        date.setText(parsed.hasDate ? parsed.dateLabel : "Non précisée");
        time.setText(parsed.hasTime ? parsed.timeLabel : "Non précisée");
        raw.setText("« " + parsed.rawText + " »");

        new MaterialAlertDialogBuilder(this)
                .setTitle("Tâche détectée")
                .setView(content)
                .setPositiveButton("Enregistrer", (dialog, which) ->
                        saveTask(parsed.title, parsed.dueAt))
                .setNeutralButton("Modifier", (dialog, which) ->
                        openTaskForm(parsed.title, parsed.dueAt))
                .setNegativeButton("Annuler", null)
                .show();
    }

    private void saveTask(final String title, final long dueAt) {
        if (TextUtils.isEmpty(title)) {
            Toast.makeText(this, "Le titre de la tâche est vide.", Toast.LENGTH_SHORT).show();
            return;
        }
        Task task = new Task(title, dueAt);
        task.setReminderEnabled(dueAt > System.currentTimeMillis());
        database.insertTask(task);
        ReminderManager.schedule(this, task);
        refreshDashboard();

        String message = task.hasDueDate()
                ? "Tâche enregistrée pour " + com.voicetask.app.util.TaskFormatter.fullLabel(dueAt)
                : getString(R.string.task_saved);
        Snackbar.make(findViewById(R.id.rootLayout), message, Snackbar.LENGTH_LONG).show();
        micStatus.setText("");
    }

    private void openTaskForm(String title, long dueAt) {
        Intent intent = new Intent(this, TaskDetailActivity.class);
        intent.putExtra(TaskDetailActivity.EXTRA_PREFILL_TITLE, title);
        intent.putExtra(TaskDetailActivity.EXTRA_PREFILL_DUE, dueAt);
        startActivity(intent);
    }

    // ------------------------------------------------------------------- affichage

    private void refreshDashboard() {
        todayAdapter.submit(database.getTodayTasks());
        upcomingAdapter.submit(database.getUpcomingTasks());

        todayEmpty.setVisibility(todayAdapter.getItemCount() == 0 ? View.VISIBLE : View.GONE);
        upcomingEmpty.setVisibility(upcomingAdapter.getItemCount() == 0 ? View.VISIBLE : View.GONE);

        List<Task> reminders = database.getNotifications();
        NavigationHelper.updateNotificationBadge(bottomNav, reminders.size());
    }

    private void openTasks() {
        startActivity(new Intent(this, MyTasksActivity.class));
    }

    private void openTaskDetail(long taskId) {
        Intent intent = new Intent(this, TaskDetailActivity.class);
        intent.putExtra(TaskDetailActivity.EXTRA_TASK_ID, taskId);
        startActivity(intent);
    }

    // ---------------------------------------------------------- TaskAdapter.Listener

    @Override
    public void onTaskClick(Task task) {
        openTaskDetail(task.getId());
    }

    @Override
    public void onTaskChecked(Task task, boolean checked) {
        database.setDone(task.getId(), checked);
        task.setDone(checked);
        if (checked) {
            ReminderManager.cancel(this, task.getId());
            NotificationHelper.cancel(this, task.getId());
        } else {
            ReminderManager.schedule(this, task);
        }
        refreshDashboard();
    }

    @Override
    public void onTaskMenu(final Task task, View anchor) {
        PopupMenu popup = new PopupMenu(this, anchor);
        popup.getMenu().add(0, 1, 0, "Modifier");
        popup.getMenu().add(0, 2, 1, task.isDone() ? "Marquer à faire" : "Marquer terminée");
        popup.getMenu().add(0, 3, 2, "Supprimer");
        popup.setOnMenuItemClickListener(new PopupMenu.OnMenuItemClickListener() {
            @Override
            public boolean onMenuItemClick(MenuItem item) {
                switch (item.getItemId()) {
                    case 1:
                        openTaskDetail(task.getId());
                        return true;
                    case 2:
                        onTaskChecked(task, !task.isDone());
                        return true;
                    case 3:
                        confirmDelete(task);
                        return true;
                    default:
                        return false;
                }
            }
        });
        popup.show();
    }

    private void confirmDelete(final Task task) {
        new MaterialAlertDialogBuilder(this)
                .setTitle("Supprimer la tâche ?")
                .setMessage(task.getTitle())
                .setPositiveButton("Supprimer", (dialog, which) -> {
                    database.deleteTask(task.getId());
                    ReminderManager.cancel(this, task.getId());
                    NotificationHelper.cancel(this, task.getId());
                    refreshDashboard();
                    Snackbar.make(findViewById(R.id.rootLayout), R.string.task_deleted,
                            Snackbar.LENGTH_SHORT).show();
                })
                .setNegativeButton("Annuler", null)
                .show();
    }
}
