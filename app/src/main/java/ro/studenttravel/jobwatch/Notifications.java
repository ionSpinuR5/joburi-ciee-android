package ro.studenttravel.jobwatch;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

final class Notifications {
    static final String CHANNEL_ID = "job_updates";

    static void ensureChannel(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager manager = context.getSystemService(NotificationManager.class);
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                manager.createNotificationChannel(new NotificationChannel(
                        CHANNEL_ID, "Actualizări joburi CIEE", NotificationManager.IMPORTANCE_DEFAULT));
            }
        }
    }

    static boolean canNotify(Context context) {
        return Build.VERSION.SDK_INT < 33 || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED;
    }

    static void post(Context context, SnapshotStore.ChangeSet changes) {
        if (!canNotify(context)) return;
        ensureChannel(context);
        int added = changes.added.size();
        String title = added > 0
                ? (added == 1 ? "A apărut un job nou" : "Au apărut " + added + " joburi noi")
                : "Lista de joburi s-a schimbat";
        String content = changes.notificationText();
        Intent intent = new Intent(context, MainActivity.class);
        PendingIntent pending = PendingIntent.getActivity(context, 1, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        android.app.Notification.Builder builder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new android.app.Notification.Builder(context, CHANNEL_ID)
                : new android.app.Notification.Builder(context);
        builder.setSmallIcon(android.R.drawable.ic_popup_sync)
                .setContentTitle(title)
                .setContentText(content.length() > 120 ? content.substring(0, 117) + "…" : content)
                .setStyle(new android.app.Notification.BigTextStyle().bigText(content))
                .setContentIntent(pending)
                .setAutoCancel(true);
        context.getSystemService(NotificationManager.class).notify(1001, builder.build());
    }

    private Notifications() {}
}
