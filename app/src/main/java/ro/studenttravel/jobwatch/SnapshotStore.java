package ro.studenttravel.jobwatch;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class SnapshotStore {
    static final class ChangeSet {
        final boolean firstRun;
        final List<SheetReader.JobRow> added = new ArrayList<>();
        final List<String> changed = new ArrayList<>();
        ChangeSet(boolean firstRun) { this.firstRun = firstRun; }
        boolean hasChanges() { return !added.isEmpty() || !changed.isEmpty(); }
        String notificationText() {
            StringBuilder text = new StringBuilder();
            for (SheetReader.JobRow row : added) text.append("• Nou: ").append(row.shortDescription()).append('\n');
            for (String item : changed) text.append("• Modificat: ").append(item).append('\n');
            return text.toString().trim();
        }
    }

    static synchronized ChangeSet saveAndCompare(Context context, List<SheetReader.JobRow> rows) throws Exception {
        SharedPreferences prefs = context.getSharedPreferences("snapshot", Context.MODE_PRIVATE);
        boolean initialized = prefs.getBoolean("initialized", false);
        Map<String, SheetReader.JobRow> current = new LinkedHashMap<>();
        for (SheetReader.JobRow row : rows) current.put(row.key, row);
        ChangeSet result = new ChangeSet(!initialized);
        if (initialized) {
            String saved = prefs.getString("rows", "{}");
            JSONObject old = new JSONObject(saved);
            for (Map.Entry<String, SheetReader.JobRow> entry : current.entrySet()) {
                if (!old.has(entry.getKey())) {
                    result.added.add(entry.getValue());
                    continue;
                }
                JSONArray oldCells = old.getJSONArray(entry.getKey());
                String[] previous = new String[oldCells.length()];
                for (int i = 0; i < oldCells.length(); i++) previous[i] = oldCells.optString(i, "");
                List<String> changedColumns = new SheetReader.JobRow(previous).differences(entry.getValue());
                if (!changedColumns.isEmpty()) {
                    StringBuilder summary = new StringBuilder(entry.getValue().employer());
                    if (!entry.getValue().cell(2).isEmpty()) summary.append(" (" ).append(entry.getValue().cell(2)).append(")");
                    summary.append(": ").append(String.join(", ", changedColumns));
                    result.changed.add(summary.toString());
                }
            }
        }

        JSONObject next = new JSONObject();
        for (Map.Entry<String, SheetReader.JobRow> entry : current.entrySet()) {
            next.put(entry.getKey(), new JSONArray(entry.getValue().cells));
        }
        boolean saved = prefs.edit()
                .putBoolean("initialized", true)
                .putString("rows", next.toString())
                .putLong("last_check", System.currentTimeMillis())
                .commit();
        if (!saved) throw new Exception("Nu am putut salva copia locală a foii.");
        return result;
    }

    static long lastCheck(Context context) {
        return context.getSharedPreferences("snapshot", Context.MODE_PRIVATE).getLong("last_check", 0L);
    }

    private SnapshotStore() {}
}
