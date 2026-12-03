package com.zawa.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.graphics.Color;
import android.content.Intent;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.view.Gravity;
import android.view.View;
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.*;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.content.ContentValues;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class MainActivity extends Activity {
    private static final int EXPORT_REQUEST = 41;
    private Store store;
    private EditText contactName, phoneInput, messageInput, apiKey, promptInput;
    private TextView historyView, statusView;
    private WebView webView;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        store = new Store();
        CookieManager.getInstance().setAcceptCookie(true);
        buildScreen();
        refreshHistory();
    }

    private int dp(int n) { return (int)(n * getResources().getDisplayMetrics().density); }

    private TextView heading(String value, int size) {
        TextView t = new TextView(this);
        t.setText(value); t.setTextSize(size); t.setTextColor(Color.rgb(25,35,45));
        t.setPadding(0, dp(12), 0, dp(5));
        return t;
    }

    private Button button(String label, Runnable action) {
        Button b = new Button(this); b.setText(label);
        b.setOnClickListener(v -> action.run()); return b;
    }

    private void buildScreen() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(12), dp(16), dp(18));
        root.setBackgroundColor(Color.WHITE);
        scroll.addView(root);

        root.addView(heading("Zawa", 26));
        TextView intro = new TextView(this);
        intro.setText("WhatsApp companion • private local contact notes • message drafting");
        intro.setTextSize(13); intro.setTextColor(Color.DKGRAY); root.addView(intro);

        root.addView(heading("Contact", 18));
        contactName = new EditText(this); contactName.setSingleLine(true);
        contactName.setHint("Contact name / label"); root.addView(contactName);
        phoneInput = new EditText(this); phoneInput.setSingleLine(true);
        phoneInput.setHint("International number, e.g. 9715XXXXXXXX");
        phoneInput.setInputType(3); root.addView(phoneInput);
        root.addView(button("Save contact", () -> saveContact()));

        root.addView(heading("Message composer", 18));
        messageInput = new EditText(this); messageInput.setHint("Write or edit your message");
        messageInput.setMinLines(3); messageInput.setGravity(Gravity.TOP); root.addView(messageInput);
        root.addView(button("Open draft in WhatsApp", () -> openDraft()));

        root.addView(heading("AI drafting (optional)", 18));
        apiKey = new EditText(this); apiKey.setSingleLine(true);
        apiKey.setHint("OpenAI API key (used for this request only)");
        apiKey.setInputType(129); root.addView(apiKey);
        promptInput = new EditText(this); promptInput.setHint("Instruction, e.g. Make this shorter and natural");
        promptInput.setMinLines(2); promptInput.setGravity(Gravity.TOP); root.addView(promptInput);
        root.addView(button("Generate draft", () -> generateDraft()));

        root.addView(heading("Private activity notes", 18));
        TextView disclaimer = new TextView(this);
        disclaimer.setText("Events are recorded only when you enter them. Zawa does not secretly track contacts or claim to read WhatsApp presence in the background.");
        disclaimer.setTextSize(12); disclaimer.setTextColor(Color.DKGRAY); root.addView(disclaimer);
        root.addView(button("Record a note / event", () -> recordEvent()));
        root.addView(button("Export history as CSV (Excel-compatible)", () -> exportHistory()));
        historyView = new TextView(this); historyView.setTextSize(13);
        historyView.setTextColor(Color.DKGRAY); historyView.setPadding(0,dp(8),0,dp(8));
        root.addView(historyView);
        statusView = new TextView(this); statusView.setTextSize(12);
        statusView.setTextColor(Color.GRAY); root.addView(statusView);

        root.addView(heading("WhatsApp Web (if supported by your device)", 18));
        TextView webNote = new TextView(this);
        webNote.setText("WhatsApp may block embedded WebViews. If login does not load, use the WhatsApp app or open web.whatsapp.com in Chrome. Message drafts use the official wa.me link.");
        webNote.setTextSize(12); webNote.setTextColor(Color.DKGRAY); root.addView(webNote);
        webView = new WebView(this);
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true); settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true); settings.setLoadsImagesAutomatically(true);
        settings.setJavaScriptCanOpenWindowsAutomatically(false);
        settings.setSupportMultipleWindows(false);
        settings.setUserAgentString("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/125.0.0.0 Safari/537.36");
        webView.setWebViewClient(new WebViewClient());
        webView.setWebChromeClient(new WebChromeClient());
        root.addView(webView, new LinearLayout.LayoutParams(-1, dp(480)));
        root.addView(button("Reload WhatsApp Web", () -> webView.reload()));
        setContentView(scroll);
        webView.loadUrl("https://web.whatsapp.com/");
    }

    private String cleanPhone() { return phoneInput.getText().toString().replaceAll("[^0-9]", ""); }

    private void saveContact() {
        String phone = cleanPhone();
        if (phone.length() < 7) { toast("Enter a valid international number."); return; }
        ContentValues v = new ContentValues();
        v.put("phone", phone); v.put("name", contactName.getText().toString().trim());
        v.put("created_at", System.currentTimeMillis());
        store.getWritableDatabase().insertWithOnConflict("contacts", null, v, SQLiteDatabase.CONFLICT_REPLACE);
        toast("Contact saved locally."); refreshHistory();
    }

    private void openDraft() {
        String phone = cleanPhone();
        if (phone.length() < 7) { toast("Enter a valid international number."); return; }
        try {
            String url = "https://wa.me/" + phone + "?text=" +
                URLEncoder.encode(messageInput.getText().toString(), "UTF-8");
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            try { i.setPackage("com.whatsapp"); startActivity(i); }
            catch (Exception e) { i.setPackage(null); startActivity(i); }
        } catch (Exception e) { toast("Could not open WhatsApp."); }
    }

    private void generateDraft() {
        String key = apiKey.getText().toString().trim();
        String prompt = promptInput.getText().toString().trim();
        String current = messageInput.getText().toString();
        if (key.isEmpty() || prompt.isEmpty()) { toast("Enter your API key and drafting instruction."); return; }
        statusView.setText("Generating draft…");
        new Thread(() -> {
            HttpURLConnection c = null;
            try {
                URL u = new URL("https://api.openai.com/v1/chat/completions");
                c = (HttpURLConnection)u.openConnection();
                c.setRequestMethod("POST"); c.setConnectTimeout(20000); c.setReadTimeout(30000);
                c.setDoOutput(true); c.setRequestProperty("Authorization", "Bearer " + key);
                c.setRequestProperty("Content-Type", "application/json");
                JSONObject body = new JSONObject(); body.put("model", "gpt-4o-mini");
                JSONArray messages = new JSONArray();
                messages.put(new JSONObject().put("role","system").put("content","You help draft concise, natural messages. Return only the proposed message. Never send messages."));
                messages.put(new JSONObject().put("role","user").put("content", prompt + "\n\nCurrent draft:\n" + current));
                body.put("messages", messages);
                byte[] bytes = body.toString().getBytes(StandardCharsets.UTF_8);
                try (OutputStream os = c.getOutputStream()) { os.write(bytes); }
                int code = c.getResponseCode();
                java.io.InputStream in = code >= 200 && code < 300 ? c.getInputStream() : c.getErrorStream();
                java.util.Scanner scanner = new java.util.Scanner(in, "UTF-8").useDelimiter("\\A");
                String response = scanner.hasNext() ? scanner.next() : "";
                if (code < 200 || code >= 300) throw new Exception("API error " + code + ": " + response);
                JSONObject parsed = new JSONObject(response);
                String result = parsed.getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content").trim();
                runOnUiThread(() -> { messageInput.setText(result); statusView.setText("Draft generated. Review and edit it before opening WhatsApp."); });
            } catch (Exception e) {
                String error = e.getMessage() == null ? "Unknown error" : e.getMessage();
                runOnUiThread(() -> statusView.setText("Draft failed: " + error));
            } finally { if (c != null) c.disconnect(); }
        }).start();
    }

    private void recordEvent() {
        String phone = cleanPhone();
        if (phone.length() < 7) { toast("Enter a contact number first."); return; }
        final EditText note = new EditText(this); note.setHint("Event / note (e.g. called, met, message sent)");
        new AlertDialog.Builder(this).setTitle("Record a private note")
            .setView(note).setNegativeButton("Cancel", null)
            .setPositiveButton("Save", (d,w) -> {
                ContentValues v = new ContentValues(); v.put("phone", phone);
                v.put("event", note.getText().toString().trim());
                v.put("created_at", System.currentTimeMillis());
                store.getWritableDatabase().insert("events", null, v);
                refreshHistory();
            }).show();
    }

    private void refreshHistory() {
        if (historyView == null) return;
        StringBuilder out = new StringBuilder("Saved contacts and recent notes:\n");
        Cursor contacts = store.getReadableDatabase().rawQuery("SELECT phone,name FROM contacts ORDER BY created_at DESC", null);
        while (contacts.moveToNext()) out.append("• ").append(contacts.getString(1)).append("  ").append(contacts.getString(0)).append("\n");
        contacts.close();
        Cursor events = store.getReadableDatabase().rawQuery("SELECT phone,event,created_at FROM events ORDER BY created_at DESC LIMIT 30", null);
        while (events.moveToNext()) out.append(new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(new Date(events.getLong(2))))
            .append("  ").append(events.getString(0)).append(" — ").append(events.getString(1)).append("\n");
        events.close(); historyView.setText(out.toString());
    }

    private void exportHistory() {
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE); i.setType("text/csv");
        i.putExtra(Intent.EXTRA_TITLE, "zawa-history.csv");
        startActivityForResult(i, EXPORT_REQUEST);
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == EXPORT_REQUEST && resultCode == RESULT_OK && data != null) {
            try (OutputStream os = getContentResolver().openOutputStream(data.getData());
                 OutputStreamWriter w = new OutputStreamWriter(os, StandardCharsets.UTF_8)) {
                w.write("type,phone,name_or_event,timestamp\r\n");
                Cursor c = store.getReadableDatabase().rawQuery("SELECT phone,name,created_at FROM contacts", null);
                while (c.moveToNext()) w.write("contact," + csv(c.getString(0)) + "," + csv(c.getString(1)) + "," + csv(date(c.getLong(2))) + "\r\n");
                c.close();
                Cursor e = store.getReadableDatabase().rawQuery("SELECT phone,event,created_at FROM events ORDER BY created_at", null);
                while (e.moveToNext()) w.write("event," + csv(e.getString(0)) + "," + csv(e.getString(1)) + "," + csv(date(e.getLong(2))) + "\r\n");
                e.close(); w.flush(); toast("CSV export saved.");
            } catch (Exception ex) { toast("Export failed: " + ex.getMessage()); }
        }
    }

    private String date(long t) { return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date(t)); }
    private String csv(String s) { if (s == null) return ""; return "\"" + s.replace("\"", "\"\"") + "\""; }
    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }

    @Override public void onBackPressed() {
        if (webView != null && webView.canGoBack()) webView.goBack(); else super.onBackPressed();
    }

    @Override protected void onDestroy() {
        if (webView != null) { webView.stopLoading(); webView.destroy(); }
        if (store != null) store.close();
        super.onDestroy();
    }

    private class Store extends SQLiteOpenHelper {
        Store() { super(MainActivity.this, "zawa-local.db", null, 1); }
        @Override public void onCreate(SQLiteDatabase db) {
            db.execSQL("CREATE TABLE contacts(phone TEXT PRIMARY KEY, name TEXT, created_at INTEGER)");
            db.execSQL("CREATE TABLE events(id INTEGER PRIMARY KEY AUTOINCREMENT, phone TEXT, event TEXT, created_at INTEGER)");
        }
        @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) { }
    }
}
