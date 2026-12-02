package ro.studenttravel.jobwatch;

import android.Manifest;
import android.app.Activity;
import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.DateFormat;
import java.util.Date;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private static final int JOB_ID = 781204;
    private static final int NOTIFICATION_REQUEST = 51;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private EditText linkField;
    private TextView status;
    private TextView lastCheck;
    private Button checkButton;
    private boolean checking;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Notifications.ensureChannel(this);
        buildScreen();
        loadSavedSettings();
        ensureDailyCheckScheduled();
        refreshLastCheck();
        requestNotificationPermissionIfNeeded();
    }

    private void buildScreen() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(Color.rgb(244, 247, 246));
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(22), dp(28), dp(22), dp(28));
        scroll.addView(page);

        TextView eyebrow = text("STUDENT TRAVEL ROMANIA", 12, 0xFF167C74, true);
        eyebrow.setLetterSpacing(0.08f);
        page.addView(eyebrow);
        TextView title = text("Joburi CIEE", 30, 0xFF172321, true);
        title.setPadding(0, dp(8), 0, dp(4));
        page.addView(title);
        page.addView(text("Urmăresc lista pentru tine și te anunț când apar oferte noi sau se schimbă detaliile.",
                16, 0xFF52615E, false));

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(18), dp(18), dp(18), dp(18));
        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setColor(Color.WHITE);
        cardBg.setCornerRadius(dp(18));
        card.setBackground(cardBg);
        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(-1, -2);
        cardParams.topMargin = dp(24);
        page.addView(card, cardParams);

        card.addView(text("Foaia Google Sheets", 17, 0xFF172321, true));
        TextView linkHint = text("Linkul trebuie să poată fi deschis de oricine are linkul.", 13, 0xFF63716E, false);
        linkHint.setPadding(0, dp(5), 0, dp(10));
        card.addView(linkHint);
        linkField = new EditText(this);
        linkField.setSingleLine(true);
        linkField.setTextSize(13);
        linkField.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_URI);
        linkField.setHint("https://docs.google.com/spreadsheets/…");
        linkField.setPadding(dp(12), dp(12), dp(12), dp(12));
        linkField.setBackground(roundBackground(Color.rgb(245, 248, 247), dp(10)));
        card.addView(linkField, new LinearLayout.LayoutParams(-1, -2));

        Button save = button("Salvează linkul", false);
        LinearLayout.LayoutParams saveParams = new LinearLayout.LayoutParams(-1, dp(48));
        saveParams.topMargin = dp(12);
        card.addView(save, saveParams);
        save.setOnClickListener(v -> saveLink());

        status = text("Se pregătește verificarea…", 15, 0xFF52615E, false);
        status.setPadding(0, dp(18), 0, dp(4));
        card.addView(status);
        lastCheck = text("", 13, 0xFF75817E, false);
        card.addView(lastCheck);

        checkButton = button("Verifică acum", true);
        LinearLayout.LayoutParams checkParams = new LinearLayout.LayoutParams(-1, dp(52));
        checkParams.topMargin = dp(16);
        card.addView(checkButton, checkParams);
        checkButton.setOnClickListener(v -> checkNow());

        LinearLayout note = new LinearLayout(this);
        note.setOrientation(LinearLayout.VERTICAL);
        note.setPadding(dp(16), dp(15), dp(16), dp(15));
        note.setBackground(roundBackground(Color.rgb(224, 240, 236), dp(14)));
        LinearLayout.LayoutParams noteParams = new LinearLayout.LayoutParams(-1, -2);
        noteParams.topMargin = dp(18);
        page.addView(note, noteParams);
        note.addView(text("Prima verificare", 15, 0xFF145D56, true));
        TextView noteText = text("Salvează situația actuală ca punct de plecare. Notificările pentru modificări noi încep după aceea.",
                14, 0xFF3D625D, false);
        noteText.setPadding(0, dp(5), 0, 0);
        note.addView(noteText);

        TextView scheduleNote = text("Verificare automată aproximativ o dată pe zi. Android poate amâna verificarea pentru a economisi bateria.",
                13, 0xFF75817E, false);
        scheduleNote.setPadding(dp(3), dp(16), dp(3), 0);
        page.addView(scheduleNote);
        setContentView(scroll);
    }

    private void loadSavedSettings() {
        String saved = getSharedPreferences("settings", MODE_PRIVATE)
                .getString("sheet_url", SheetReader.DEFAULT_SHEET_URL);
        linkField.setText(saved);
        String error = getSharedPreferences("snapshot", MODE_PRIVATE).getString("last_error", null);
        if (!TextUtils.isEmpty(error)) status.setText("Ultima verificare: " + error);
        else status.setText("Verificarea zilnică este activă.");
    }

    private void saveLink() {
        String value = linkField.getText().toString().trim();
        if (!value.startsWith("https://docs.google.com/spreadsheets/")) {
            status.setText("Lipește un link valid Google Sheets.");
            return;
        }
        String oldValue = getSharedPreferences("settings", MODE_PRIVATE)
                .getString("sheet_url", SheetReader.DEFAULT_SHEET_URL);
        getSharedPreferences("settings", MODE_PRIVATE).edit().putString("sheet_url", value).apply();
        if (!value.equals(oldValue)) {
            getSharedPreferences("snapshot", MODE_PRIVATE).edit().putBoolean("initialized", false).apply();
        }
        ensureDailyCheckScheduled();
        status.setText("Link salvat. Verifică acum pentru a porni monitorizarea.");
        hideKeyboard();
    }

    private void checkNow() {
        if (checking) return;
        saveLinkForCheck();
        checking = true;
        checkButton.setEnabled(false);
        checkButton.setText("Se verifică…");
        status.setText("Citesc foaia Google Sheets…");
        String link = linkField.getText().toString().trim();
        executor.execute(() -> {
            try {
                List<SheetReader.JobRow> rows = SheetReader.fetch(link);
                SnapshotStore.ChangeSet changes = SnapshotStore.saveAndCompare(this, rows);
                getSharedPreferences("snapshot", MODE_PRIVATE).edit().remove("last_error").apply();
                if (!changes.firstRun && changes.hasChanges()) Notifications.post(this, changes);
                runOnUiThread(() -> {
                    if (changes.firstRun) status.setText("Gata. Am salvat " + rows.size() + " oferte ca reper inițial.");
                    else if (changes.hasChanges()) status.setText("Am găsit actualizări:\n" + changes.notificationText());
                    else status.setText("Nu sunt modificări față de ultima verificare.");
                    refreshLastCheck();
                    finishCheckButton();
                });
            } catch (Exception error) {
                String message = error.getMessage() == null ? "Nu am putut citi foaia." : error.getMessage();
                getSharedPreferences("snapshot", MODE_PRIVATE).edit().putString("last_error", message).apply();
                runOnUiThread(() -> {
                    status.setText("Verificarea nu a reușit: " + message);
                    finishCheckButton();
                });
            }
        });
    }

    private void saveLinkForCheck() {
        String value = linkField.getText().toString().trim();
        String oldValue = getSharedPreferences("settings", MODE_PRIVATE)
                .getString("sheet_url", SheetReader.DEFAULT_SHEET_URL);
        getSharedPreferences("settings", MODE_PRIVATE).edit().putString("sheet_url", value).apply();
        if (!value.equals(oldValue)) {
            getSharedPreferences("snapshot", MODE_PRIVATE).edit().putBoolean("initialized", false).apply();
        }
        ensureDailyCheckScheduled();
    }

    private void finishCheckButton() {
        checking = false;
        checkButton.setEnabled(true);
        checkButton.setText("Verifică acum");
    }

    private void refreshLastCheck() {
        long time = SnapshotStore.lastCheck(this);
        lastCheck.setText(time == 0 ? "Nicio verificare încă" : "Ultima verificare: " + DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(new Date(time)));
    }

    private void ensureDailyCheckScheduled() {
        try {
            JobScheduler scheduler = (JobScheduler) getSystemService(Context.JOB_SCHEDULER_SERVICE);
            if (scheduler == null || scheduler.getPendingJob(JOB_ID) != null) return;
            ComponentName service = new ComponentName(this, DailyCheckJob.class);
            JobInfo job = new JobInfo.Builder(JOB_ID, service)
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPeriodic(24L * 60L * 60L * 1000L, 2L * 60L * 60L * 1000L)
                    .setPersisted(true)
                    .setBackoffCriteria(30L * 60L * 1000L, JobInfo.BACKOFF_POLICY_EXPONENTIAL)
                    .build();
            if (scheduler.schedule(job) != JobScheduler.RESULT_SUCCESS) {
                status.setText("Android nu a putut programa verificarea zilnică. Deschide aplicația și apasă «Verifică acum».");
            }
        } catch (RuntimeException error) {
            if (status != null) status.setText("Verificarea automată nu a putut fi programată. Poți verifica manual din aplicație.");
        }
    }

    private void requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, NOTIFICATION_REQUEST);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == NOTIFICATION_REQUEST && results.length > 0 && results[0] != PackageManager.PERMISSION_GRANTED) {
            status.setText("Pentru alerte, permite notificările pentru Joburi CIEE în setările telefonului.");
        }
    }

    private Button button(String label, boolean primary) {
        Button button = new Button(this);
        button.setText(label);
        button.setAllCaps(false);
        button.setTextSize(15);
        button.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        button.setTextColor(primary ? Color.WHITE : 0xFF176D64);
        button.setBackground(roundBackground(primary ? 0xFF167C74 : 0xFFE7F2EF, dp(12)));
        return button;
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        if (bold) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return view;
    }

    private GradientDrawable roundBackground(int color, int radius) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(radius);
        return bg;
    }

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }

    private void hideKeyboard() {
        View focus = getCurrentFocus();
        if (focus != null) ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(focus.getWindowToken(), 0);
    }
}
