package com.zawa.app;

import android.app.Activity;
import android.content.Intent;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Local reports for observations explicitly collected in the foreground monitor. */
public class DashboardActivity extends Activity {
    private static final int EXPORT_JSON = 71;
    private static final int EXPORT_EXCEL = 72;
    private Store store;
    private TextView summary;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        store = new Store(this);
        buildUi();
        refresh();
    }

    private int dp(int n) { return (int)(n * getResources().getDisplayMetrics().density); }

    private TextView text(String value, int size, int color) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setPadding(0, dp(6), 0, dp(6));
        return t;
    }

    private Button button(String label, View.OnClickListener listener) {
        Button b = new Button(this);
        b.setText(label);
        b.setOnClickListener(listener);
        return b;
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(12), dp(16), dp(20));
        content.setBackgroundColor(Color.WHITE);
        scroll.addView(content);
        content.addView(text("Zawa activity reports", 25, Color.rgb(25, 35, 45)));
        content.addView(text("Reports include only presence observations recorded while the monitor is open in the foreground. WhatsApp privacy settings and interface changes can limit what is visible.", 14, Color.DKGRAY));
        content.addView(button("Open foreground monitor", v -> startActivity(new Intent(this, MainActivity.class))));
        content.addView(button("Refresh reports", v -> refresh()));
        content.addView(button("Export all data as JSON", v -> chooseExport(EXPORT_JSON)));
        content.addView(button("Export Excel-compatible workbook (.xls)", v -> chooseExport(EXPORT_EXCEL)));
        summary = text("", 15, Color.rgb(25, 35, 45));
        content.addView(summary);
        setContentView(scroll);
    }

    private void refresh() {
        SQLiteDatabase db = store.getReadableDatabase();
        Cursor counts = db.rawQuery("SELECT (SELECT COUNT(*) FROM sessions), (SELECT COUNT(*) FROM presence), (SELECT COUNT(DISTINCT contact) FROM (SELECT contact FROM sessions UNION SELECT contact FROM presence))", null);
        int sessions = 0, observations = 0, contacts = 0;
        if (counts.moveToFirst()) { sessions = counts.getInt(0); observations = counts.getInt(1); contacts = counts.getInt(2); }
        counts.close();

        long totalMs = 0;
        Cursor durations = db.rawQuery("SELECT started_at, ended_at FROM sessions", null);
        long now = System.currentTimeMillis();
        while (durations.moveToNext()) {
            long end = durations.isNull(1) ? now : durations.getLong(1);
            totalMs += Math.max(0, end - durations.getLong(0));
        }
        durations.close();

        StringBuilder report = new StringBuilder();
        report.append("OVERVIEW\nContacts with records: ").append(contacts)
            .append("\nSessions: ").append(sessions)
            .append("\nVisible status observations: ").append(observations)
            .append("\nRecorded session time: ").append(duration(totalMs))
            .append("\n\nPER-CONTACT SUMMARY\n");
        Cursor perContact = db.rawQuery("SELECT contact, COUNT(*), SUM((CASE WHEN ended_at IS NULL THEN ? ELSE ended_at END) - started_at) FROM sessions GROUP BY contact ORDER BY contact COLLATE NOCASE", new String[]{String.valueOf(now)});
        if (!perContact.moveToFirst()) report.append("No session records yet.\n");
        else do {
            report.append("\n").append(perContact.getString(0)).append("\n  Sessions: ").append(perContact.getInt(1))
                .append("\n  Total observed online time: ").append(duration(Math.max(0, perContact.getLong(2)))).append("\n");
        } while (perContact.moveToNext());
        perContact.close();

        report.append("\nRECENT VISIBLE OBSERVATIONS\n");
        Cursor recent = db.rawQuery("SELECT contact, status_text, observed_at FROM presence ORDER BY observed_at DESC LIMIT 30", null);
        if (!recent.moveToFirst()) report.append("No observations recorded yet.\n");
        else do {
            report.append(date(recent.getLong(2))).append("  ").append(recent.getString(0)).append(" — ").append(recent.getString(1)).append("\n");
        } while (recent.moveToNext());
        recent.close();
        summary.setText(report.toString());
    }

    private String duration(long millis) {
        long seconds = millis / 1000;
        return String.format(Locale.US, "%dh %02dm %02ds", seconds / 3600, (seconds / 60) % 60, seconds % 60);
    }

    private String date(long millis) {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date(millis));
    }

    private String isoDate(long millis) {
        return new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSXXX", Locale.US).format(new Date(millis));
    }

    private void chooseExport(int kind) {
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        if (kind == EXPORT_JSON) {
            i.setType("application/json");
            i.putExtra(Intent.EXTRA_TITLE, "zawa-activity-history.json");
        } else {
            i.setType("application/vnd.ms-excel");
            i.putExtra(Intent.EXTRA_TITLE, "zawa-activity-history.xls");
        }
        startActivityForResult(i, kind);
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if ((request != EXPORT_JSON && request != EXPORT_EXCEL) || result != RESULT_OK || data == null || data.getData() == null) return;
        try (OutputStream out = getContentResolver().openOutputStream(data.getData())) {
            if (out == null) throw new IllegalStateException("Could not open the selected destination.");
            String payload = request == EXPORT_JSON ? jsonExport() : excelXmlExport();
            out.write(payload.getBytes(StandardCharsets.UTF_8));
            out.flush();
            Toast.makeText(this, request == EXPORT_JSON ? "JSON export saved." : "Excel-compatible workbook saved.", Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Toast.makeText(this, "Export failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private String jsonExport() {
        SQLiteDatabase db = store.getReadableDatabase();
        JSONObject root = new JSONObject();
        JSONArray sessions = new JSONArray();
        Cursor s = db.rawQuery("SELECT contact, started_at, ended_at FROM sessions ORDER BY started_at", null);
        long now = System.currentTimeMillis();
        try {
            root.put("format", "zawa-presence-history-v1");
            root.put("generatedAt", isoDate(now));
            root.put("collectionMode", "foreground-visible-observations");
            while (s.moveToNext()) {
                JSONObject row = new JSONObject();
                long start = s.getLong(1);
                long end = s.isNull(2) ? 0 : s.getLong(2);
                row.put("contact", s.getString(0));
                row.put("startedAt", isoDate(start));
                row.put("endedAt", end == 0 ? JSONObject.NULL : isoDate(end));
                row.put("durationSeconds", Math.max(0, ((end == 0 ? now : end) - start) / 1000));
                sessions.put(row);
            }
            root.put("sessions", sessions);

            JSONArray observations = new JSONArray();
            Cursor p = db.rawQuery("SELECT contact, status_kind, status_text, observed_at FROM presence ORDER BY observed_at", null);
            try {
                while (p.moveToNext()) {
                    JSONObject row = new JSONObject();
                    row.put("contact", p.getString(0));
                    row.put("statusKind", p.getString(1));
                    row.put("visibleStatusText", p.getString(2));
                    row.put("observedAt", isoDate(p.getLong(3)));
                    observations.put(row);
                }
            } finally {
                p.close();
            }
            root.put("observations", observations);
        } catch (Exception e) {
            throw new RuntimeException(e);
        } finally {
            s.close();
        }
        return root.toString();
    }

    /** SpreadsheetML 2003 is a real Excel-readable workbook and needs no external libraries. */
    private String excelXmlExport() {
        SQLiteDatabase db = store.getReadableDatabase();
        StringBuilder x = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
            .append("<?mso-application progid=\"Excel.Sheet\"?>\n")
            .append("<Workbook xmlns=\"urn:schemas-microsoft-com:office:spreadsheet\" xmlns:ss=\"urn:schemas-microsoft-com:office:spreadsheet\">");
        x.append("<Worksheet ss:Name=\"Sessions\"><Table><Row>");
        for (String h : new String[]{"Contact", "Started at", "Ended at", "Duration seconds", "Currently open"}) cell(x, h);
        x.append("</Row>");
        Cursor s = db.rawQuery("SELECT contact, started_at, ended_at FROM sessions ORDER BY started_at", null);
        long now = System.currentTimeMillis();
        while (s.moveToNext()) {
            long start = s.getLong(1), end = s.isNull(2) ? 0 : s.getLong(2);
            x.append("<Row>"); cell(x, s.getString(0)); cell(x, isoDate(start)); cell(x, end == 0 ? "" : isoDate(end));
            cell(x, String.valueOf(Math.max(0, ((end == 0 ? now : end) - start) / 1000))); cell(x, end == 0 ? "Yes" : "No"); x.append("</Row>");
        }
        s.close(); x.append("</Table></Worksheet><Worksheet ss:Name=\"Observations\"><Table><Row>");
        for (String h : new String[]{"Contact", "Status kind", "Visible status text", "Observed at"}) cell(x, h);
        x.append("</Row>");
        Cursor p = db.rawQuery("SELECT contact, status_kind, status_text, observed_at FROM presence ORDER BY observed_at", null);
        while (p.moveToNext()) {
            x.append("<Row>"); cell(x, p.getString(0)); cell(x, p.getString(1)); cell(x, p.getString(2)); cell(x, isoDate(p.getLong(3))); x.append("</Row>");
        }
        p.close();
        return x.append("</Table></Worksheet></Workbook>").toString();
    }

    private void cell(StringBuilder x, String value) {
        x.append("<Cell><Data ss:Type=\"String\">").append(xml(value)).append("</Data></Cell>");
    }

    private String xml(String value) {
        if (value == null) return "";
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
            .replace("\"", "&quot;").replace("'", "&apos;");
    }

    @Override protected void onResume() { super.onResume(); if (store != null && summary != null) refresh(); }
    @Override protected void onDestroy() { if (store != null) store.close(); super.onDestroy(); }

    private static class Store extends SQLiteOpenHelper {
        Store(Activity activity) { super(activity, "zawa-presence.db", null, 1); }
        @Override public void onCreate(SQLiteDatabase db) {
            db.execSQL("CREATE TABLE sessions(id INTEGER PRIMARY KEY AUTOINCREMENT,contact TEXT NOT NULL,started_at INTEGER NOT NULL,ended_at INTEGER)");
            db.execSQL("CREATE TABLE presence(id INTEGER PRIMARY KEY AUTOINCREMENT,contact TEXT NOT NULL,status_kind TEXT NOT NULL,status_text TEXT NOT NULL,observed_at INTEGER NOT NULL)");
            db.execSQL("CREATE INDEX idx_presence_contact_time ON presence(contact,observed_at)");
            db.execSQL("CREATE INDEX idx_sessions_contact_time ON sessions(contact,started_at)");
        }
        @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) { }
    }
}
