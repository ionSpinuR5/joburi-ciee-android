package ro.studenttravel.jobwatch;

import android.app.job.JobParameters;
import android.app.job.JobService;
import android.content.Context;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class DailyCheckJob extends JobService {
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    @Override
    public boolean onStartJob(JobParameters params) {
        executor.execute(() -> {
            try {
                Context context = getApplicationContext();
                String link = context.getSharedPreferences("settings", MODE_PRIVATE)
                        .getString("sheet_url", SheetReader.DEFAULT_SHEET_URL);
                SnapshotStore.ChangeSet changes = SnapshotStore.saveAndCompare(context, SheetReader.fetch(link));
                context.getSharedPreferences("snapshot", MODE_PRIVATE).edit().remove("last_error").apply();
                if (!changes.firstRun && changes.hasChanges()) Notifications.post(context, changes);
                jobFinished(params, false);
            } catch (Exception error) {
                getSharedPreferences("snapshot", MODE_PRIVATE).edit()
                        .putString("last_error", error.getMessage() == null ? "Nu s-a putut citi foaia." : error.getMessage())
                        .apply();
                jobFinished(params, true);
            }
        });
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        return true;
    }
}
