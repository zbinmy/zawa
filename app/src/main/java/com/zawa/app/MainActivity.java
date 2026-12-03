package com.zawa.app;

import android.app.Activity;
import android.content.Intent;
import android.database.Cursor;
import android.database.sqlite.*;
import android.content.ContentValues;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.webkit.*;
import android.view.Gravity;
import android.widget.*;
import org.json.JSONTokener;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.*;

public class MainActivity extends Activity {
    private static final int EXPORT = 41;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Store store;
    private WebView web;
    private EditText contact;
    private CheckBox consent;
    private TextView status, history;
    private boolean running;
    private String selected = "", lastKey = "";
    private final Runnable poll = new Runnable() {
        @Override public void run() {
            if (!running || web == null) return;
            web.evaluateJavascript("(function(){var h=document.querySelector('header');return h?h.innerText:'';})()", value -> {
                if (!running || value == null) return;
                try { Object decoded = new JSONTokener(value).nextValue(); inspectHeader(decoded == null ? "" : decoded.toString()); }
                catch (Exception e) { status.setText("Waiting for WhatsApp chat header…"); }
            });
            handler.postDelayed(this, 3000);
        }
    };

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        store = new Store();
        CookieManager.getInstance().setAcceptCookie(true);
        buildUi();
        refresh();
    }

    private int dp(int n) { return (int)(n * getResources().getDisplayMetrics().density); }
    private TextView heading(String s, int size) {
        TextView t = new TextView(this); t.setText(s); t.setTextSize(size);
        t.setTextColor(Color.rgb(25,35,45)); t.setPadding(0,dp(10),0,dp(5)); return t;
    }
    private Button button(String s, Runnable r) {
        Button b = new Button(this); b.setText(s); b.setOnClickListener(v -> r.run()); return b;
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this); root.setOrientation(1);
        root.setPadding(dp(14),dp(10),dp(14),dp(16)); root.setBackgroundColor(Color.WHITE); scroll.addView(root);
        root.addView(heading("Zawa Presence Monitor",24));
        TextView intro = new TextView(this);
        intro.setText("Visible WhatsApp Web presence observations • local session history • CSV export");
        intro.setTextSize(13); intro.setTextColor(Color.DKGRAY); root.addView(intro);
        root.addView(heading("Consent and contact",18));
        consent = new CheckBox(this);
        consent.setText("I have explicit permission from this contact to record their WhatsApp presence.");
        root.addView(consent);
        contact = new EditText(this); contact.setSingleLine(true);
        contact.setHint("Exact contact name shown in the open WhatsApp chat"); root.addView(contact);
        root.addView(button("Start monitoring this open chat",this::start));
        root.addView(button("Stop monitoring",this::stop));
        status = new TextView(this);
        status.setText("Stopped. Log in to WhatsApp Web, open the permitted contact's chat, then start monitoring.");
        status.setTextSize(13); status.setTextColor(Color.DKGRAY); status.setPadding(0,dp(8),0,dp(8)); root.addView(status);
        root.addView(heading("Recorded history",18));
        root.addView(button("Refresh history",this::refresh));
        root.addView(button("Export sessions and presence as CSV",this::export));
        history = new TextView(this); history.setTextSize(12); history.setTextColor(Color.DKGRAY);
        history.setPadding(0,dp(6),0,dp(10)); root.addView(history);
        root.addView(heading("WhatsApp Web",18));
        TextView note = new TextView(this);
        note.setText("Reads only the open chat header's visible status text. It does not read message bodies, contacts, media, or typing content. WhatsApp may block embedded WebViews or change its page structure. Monitoring runs only while this screen is open; it is not a hidden background service.");
        note.setTextSize(12); note.setTextColor(Color.DKGRAY); root.addView(note);
        web = new WebView(this);
        WebSettings ws = web.getSettings(); ws.setJavaScriptEnabled(true); ws.setDomStorageEnabled(true);
        ws.setDatabaseEnabled(true); ws.setLoadsImagesAutomatically(true);
        ws.setJavaScriptCanOpenWindowsAutomatically(false); ws.setSupportMultipleWindows(false);
        ws.setUserAgentString("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/125.0.0.0 Safari/537.36");
        web.setWebViewClient(new WebViewClient()); web.setWebChromeClient(new WebChromeClient());
        root.addView(web,new LinearLayout.LayoutParams(-1,dp(520)));
        root.addView(button("Reload WhatsApp Web",() -> web.reload()));
        setContentView(scroll); web.loadUrl("https://web.whatsapp.com/");
    }

    private void start() {
        String name = contact.getText().toString().trim();
        if (!consent.isChecked()) { toast("Explicit permission is required before monitoring."); return; }
        if (name.isEmpty()) { toast("Enter the exact contact name shown in the open chat."); return; }
        selected = name; lastKey = ""; running = true;
        status.setText("Monitoring " + selected + " while this screen remains open. Open the matching chat.");
        handler.removeCallbacks(poll); handler.post(poll);
    }
    private void stop() {
        running = false; handler.removeCallbacks(poll);
        if (status != null) status.setText("Monitoring stopped. Recorded observations remain in local history.");
    }

    private void inspectHeader(String header) {
        if (header == null || !header.toLowerCase(Locale.ROOT).contains(selected.toLowerCase(Locale.ROOT))) {
            status.setText("Waiting for the open chat to match: " + selected); return;
        }
        String found = "";
        for (String line : header.split("\\r?\\n")) {
            String s = line.trim(), l = s.toLowerCase(Locale.ROOT);
            if (l.equals("online") || l.contains("last seen") || l.contains("typing") ||
                l.contains("recording") || l.equals("en línea") || l.equals("en ligne") ||
                l.equals("in linea") || l.equals("çevrimiçi")) { found = s; break; }
        }
        if (found.isEmpty()) { status.setText("Chat matched; no recognized status is visible in its header."); return; }
        String l = found.toLowerCase(Locale.ROOT);
        String kind = (l.equals("online") || l.equals("en línea") || l.equals("en ligne") ||
            l.equals("in linea") || l.equals("çevrimiçi")) ? "online" :
            (l.contains("last seen") ? "last_seen" :
            (l.contains("typing") || l.contains("recording") ? "activity" : "other"));
        String key = selected + "|" + kind + "|" + found;
        if (!key.equals(lastKey)) {
            lastKey = key; savePresence(selected,kind,found);
            if (kind.equals("online")) openSession(selected);
            if (kind.equals("last_seen")) closeSession(selected);
            refresh();
        }
        status.setText("Monitoring " + selected + " — " + found + " (visible header observation)");
    }

    private void savePresence(String who,String kind,String text) {
        ContentValues v = new ContentValues(); v.put("contact",who); v.put("status_kind",kind);
        v.put("status_text",text); v.put("observed_at",System.currentTimeMillis());
        store.getWritableDatabase().insert("presence",null,v);
    }
    private void openSession(String who) {
        Cursor c = store.getReadableDatabase().rawQuery(
            "SELECT id FROM sessions WHERE contact=? AND ended_at IS NULL LIMIT 1",new String[]{who});
        boolean exists = c.moveToFirst(); c.close();
        if (!exists) {
            ContentValues v = new ContentValues(); v.put("contact",who); v.put("started_at",System.currentTimeMillis());
            store.getWritableDatabase().insert("sessions",null,v);
        }
    }
    private void closeSession(String who) {
        ContentValues v = new ContentValues(); v.put("ended_at",System.currentTimeMillis());
        store.getWritableDatabase().update("sessions",v,"contact=? AND ended_at IS NULL",new String[]{who});
    }

    private void refresh() {
        if (history == null) return;
        SQLiteDatabase db = store.getReadableDatabase();
        Cursor a = db.rawQuery("SELECT COUNT(*) FROM sessions",null); int sc = a.moveToFirst()?a.getInt(0):0; a.close();
        Cursor b = db.rawQuery("SELECT COUNT(*) FROM presence",null); int pc = b.moveToFirst()?b.getInt(0):0; b.close();
        StringBuilder out = new StringBuilder("Sessions: "+sc+"   Presence observations: "+pc+"\n\nRecent observations:\n");
        Cursor c = db.rawQuery("SELECT contact,status_kind,status_text,observed_at FROM presence ORDER BY observed_at DESC LIMIT 25",null);
        while(c.moveToNext()) out.append(date(c.getLong(3))).append("  ").append(c.getString(0))
            .append(" — ").append(c.getString(2)).append(" [").append(c.getString(1)).append("]\n");
        c.close(); history.setText(out.toString());
    }

    private void export() {
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT); i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("text/csv"); i.putExtra(Intent.EXTRA_TITLE,"zawa-presence-history.csv");
        startActivityForResult(i,EXPORT);
    }
    @Override protected void onActivityResult(int req,int result,Intent data) {
        super.onActivityResult(req,result,data);
        if(req!=EXPORT || result!=RESULT_OK || data==null) return;
        try(OutputStream os=getContentResolver().openOutputStream(data.getData());
            OutputStreamWriter w=new OutputStreamWriter(os,StandardCharsets.UTF_8)) {
            w.write("record_type,contact,status_kind,status_text,started_at,ended_at,duration_seconds,observed_at\r\n");
            Cursor s=store.getReadableDatabase().rawQuery("SELECT contact,started_at,ended_at FROM sessions ORDER BY started_at",null);
            while(s.moveToNext()) {
                long st=s.getLong(1), en=s.isNull(2)?0:s.getLong(2);
                w.write("session,"+csv(s.getString(0))+",,,"+csv(date(st))+","+(en==0?"":csv(date(en)))+","+(en==0?"":String.valueOf((en-st)/1000))+",\r\n");
            } s.close();
            Cursor p=store.getReadableDatabase().rawQuery("SELECT contact,status_kind,status_text,observed_at FROM presence ORDER BY observed_at",null);
            while(p.moveToNext()) w.write("presence,"+csv(p.getString(0))+","+csv(p.getString(1))+","+csv(p.getString(2))+",,,,"+csv(date(p.getLong(3)))+"\r\n");
            p.close(); w.flush(); toast("CSV export saved.");
        } catch(Exception e) { toast("Export failed: "+e.getMessage()); }
    }

    private String date(long t) { return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss",Locale.US).format(new Date(t)); }
    private String csv(String s) { return s==null?"":"\""+s.replace("\"","\"\"")+"\""; }
    private void toast(String s) { Toast.makeText(this,s,Toast.LENGTH_LONG).show(); }
    @Override protected void onPause() { super.onPause(); stop(); }
    @Override public void onBackPressed() { if(web!=null && web.canGoBack()) web.goBack(); else super.onBackPressed(); }
    @Override protected void onDestroy() { stop(); if(web!=null){web.stopLoading();web.destroy();} if(store!=null)store.close(); super.onDestroy(); }

    private class Store extends SQLiteOpenHelper {
        Store() { super(MainActivity.this,"zawa-presence.db",null,1); }
        @Override public void onCreate(SQLiteDatabase db) {
            db.execSQL("CREATE TABLE sessions(id INTEGER PRIMARY KEY AUTOINCREMENT,contact TEXT NOT NULL,started_at INTEGER NOT NULL,ended_at INTEGER)");
            db.execSQL("CREATE TABLE presence(id INTEGER PRIMARY KEY AUTOINCREMENT,contact TEXT NOT NULL,status_kind TEXT NOT NULL,status_text TEXT NOT NULL,observed_at INTEGER NOT NULL)");
            db.execSQL("CREATE INDEX idx_presence_contact_time ON presence(contact,observed_at)");
            db.execSQL("CREATE INDEX idx_sessions_contact_time ON sessions(contact,started_at)");
        }
        @Override public void onUpgrade(SQLiteDatabase db,int oldVersion,int newVersion) { }
    }
}
