package ro.studenttravel.jobwatch;

import android.net.Uri;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

final class SheetReader {
    static final String DEFAULT_SHEET_URL =
            "https://docs.google.com/spreadsheets/d/1TjVkOU3ZACLfpgSkTGIom0F7ERj4gUBd/edit?gid=2124037354#gid=2124037354";

    static final String[] COLUMN_NAMES = {
            "Angajator", "Stat", "Oraș/zonă", "Job / salariu", "Data interviului",
            "Locuri", "Început", "Sfârșit", "Gen", "Comentarii",
            "Poze", "Hartă", "Ofertă"
    };

    static final class JobRow {
        String key;
        final String[] cells;

        JobRow(String[] cells) {
            this.cells = cells;
            this.key = normalize(cell(0)) + "|" + normalize(cell(1)) + "|"
                    + normalize(cell(2)) + "|" + normalize(cell(3));
        }

        String cell(int index) {
            return index < cells.length ? cells[index].trim() : "";
        }

        String employer() {
            return cell(0).replaceAll("(?i)\\s*\\(NEW\\)", "").trim();
        }

        String shortDescription() {
            StringBuilder out = new StringBuilder(employer());
            String location = cell(2);
            if (!cell(1).isEmpty()) location = location.isEmpty() ? cell(1) : location + ", " + cell(1);
            if (!location.isEmpty()) out.append(" — ").append(location);
            if (!cell(3).isEmpty()) out.append(" — ").append(cell(3));
            if (!cell(5).isEmpty()) out.append(" — ").append(cell(5)).append(" locuri");
            return out.toString();
        }

        List<String> differences(JobRow newer) {
            List<String> changes = new ArrayList<>();
            // Link-label columns are excluded because they usually contain only the same "Click/Tap" text.
            for (int i = 0; i < 10; i++) {
                if (!cell(i).equals(newer.cell(i))) {
                    changes.add(COLUMN_NAMES[i] + ": " + printable(newer.cell(i)));
                }
            }
            return changes;
        }
    }

    static List<JobRow> fetch(String sheetUrl) throws Exception {
        Uri input = Uri.parse(sheetUrl.trim());
        String path = input.getPath();
        if (path == null || !path.contains("/spreadsheets/d/")) {
            throw new IllegalArgumentException("Lipește linkul către foaia Google Sheets.");
        }
        String[] parts = path.split("/");
        String id = null;
        for (int i = 0; i < parts.length - 1; i++) {
            if ("d".equals(parts[i]) && i > 0 && "spreadsheets".equals(parts[i - 1])) {
                id = parts[i + 1];
                break;
            }
        }
        if (id == null || id.isEmpty()) throw new IllegalArgumentException("Nu am găsit ID-ul foii în link.");
        String gid = input.getQueryParameter("gid");
        if (gid == null && input.getFragment() != null) {
            for (String part : input.getFragment().split("&")) {
                if (part.startsWith("gid=")) gid = part.substring(4);
            }
        }
        if (gid == null || !gid.matches("\\d+")) gid = "0";
        // The legacy export endpoint may return a cookie-consent HTML page even for a
        // public sheet. The Visualization endpoint returns CSV; headers=0 is needed
        // here because the sheet contains title rows above its real column headers.
        String exportUrl = "https://docs.google.com/spreadsheets/d/" + id
                + "/gviz/tq?tqx=out:csv&gid=" + gid + "&headers=0";

        HttpURLConnection connection = (HttpURLConnection) new URL(exportUrl).openConnection();
        connection.setRequestMethod("GET");
        connection.setConnectTimeout(15000);
        connection.setReadTimeout(20000);
        connection.setRequestProperty("User-Agent", "JoburiCIEE/1.0 (Android)");
        connection.setInstanceFollowRedirects(true);
        try {
            int status = connection.getResponseCode();
            if (status < 200 || status >= 300) throw new Exception("Google Sheets a răspuns cu eroarea " + status + ".");
            String mime = connection.getContentType();
            if (mime != null && mime.toLowerCase(Locale.ROOT).contains("text/html")) {
                throw new Exception("Foaia nu poate fi citită ca CSV. Verifică dacă este vizibilă pentru oricine are linkul.");
            }
            String csv;
            try (InputStream stream = connection.getInputStream(); ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[8192];
                int count;
                while ((count = stream.read(buffer)) != -1) bytes.write(buffer, 0, count);
                csv = new String(bytes.toByteArray(), StandardCharsets.UTF_8);
            }
            if (csv.startsWith("\uFEFF")) csv = csv.substring(1);
            if (csv.trim().startsWith("<")) throw new Exception("Google a returnat o pagină web în locul foii CSV.");
            return parseJobs(csv);
        } finally {
            connection.disconnect();
        }
    }

    static List<JobRow> parseJobs(String csv) throws Exception {
        List<String[]> rows = parseCsv(csv);
        int headerIndex = -1;
        for (int i = 0; i < rows.size(); i++) {
            if (rows.get(i).length > 0 && rows.get(i)[0].toUpperCase(Locale.ROOT).contains("NUMELE ANGAJATORULUI")) {
                headerIndex = i;
                break;
            }
        }
        if (headerIndex < 0) throw new Exception("Nu am găsit rândul cu antetele angajatorilor. Verifică fila selectată.");
        List<JobRow> result = new ArrayList<>();
        Map<String, Integer> occurrences = new HashMap<>();
        for (int i = headerIndex + 1; i < rows.size(); i++) {
            String[] row = rows.get(i);
            String employer = row.length > 0 ? row[0].trim() : "";
            if (employer.isEmpty()) continue;
            int filled = 0;
            for (String value : row) if (!value.trim().isEmpty()) filled++;
            // Section titles such as "OFERTE PRIN SPONSORUL CIEE" occupy only column A.
            if (filled <= 1) continue;
            JobRow job = new JobRow(row);
            if (!job.employer().isEmpty()) {
                int occurrence = occurrences.getOrDefault(job.key, 0) + 1;
                occurrences.put(job.key, occurrence);
                job.key = job.key + "|" + occurrence;
                result.add(job);
            }
        }
        if (result.isEmpty()) throw new Exception("Am găsit antetele, dar nu și rânduri cu oferte.");
        return result;
    }

    private static List<String[]> parseCsv(String text) {
        List<String[]> rows = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (quoted) {
                if (c == '"' && i + 1 < text.length() && text.charAt(i + 1) == '"') {
                    cell.append('"'); i++;
                } else if (c == '"') {
                    quoted = false;
                } else {
                    cell.append(c);
                }
            } else if (c == '"' && cell.length() == 0) {
                quoted = true;
            } else if (c == ',') {
                row.add(cell.toString()); cell.setLength(0);
            } else if (c == '\n' || c == '\r') {
                if (c == '\r' && i + 1 < text.length() && text.charAt(i + 1) == '\n') i++;
                row.add(cell.toString()); cell.setLength(0);
                rows.add(row.toArray(new String[0])); row = new ArrayList<>();
            } else {
                cell.append(c);
            }
        }
        if (cell.length() > 0 || !row.isEmpty()) {
            row.add(cell.toString()); rows.add(row.toArray(new String[0]));
        }
        return rows;
    }

    private static String normalize(String value) {
        return value.replaceAll("(?i)\\s*\\(NEW\\)", "").trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    private static String printable(String value) {
        if (value.isEmpty()) return "(gol)";
        return value.length() > 100 ? value.substring(0, 97) + "…" : value;
    }

    private SheetReader() {}
}
