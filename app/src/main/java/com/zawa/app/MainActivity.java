package com.zawa.app;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.content.Intent;
import android.net.Uri;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.content.Context;
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

public class MainActivity extends Activity {
    private WebView webView;
    private EditText phoneInput;
    private EditText messageInput;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        CookieManager.getInstance().setAcceptCookie(true);
        buildScreen();
    }

    private void buildScreen() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(24, 18, 24, 12);
        root.setBackgroundColor(Color.WHITE);

        TextView heading = new TextView(this);
        heading.setText("Zawa | WhatsApp Beacon");
        heading.setTextSize(22);
        heading.setTextColor(Color.BLACK);
        root.addView(heading);

        TextView note = new TextView(this);
        note.setText("Sign in to WhatsApp Web below. Messaging drafts are handed to WhatsApp for your review; this app does not auto-send.");
        note.setTextSize(13);
        note.setPadding(0, 8, 0, 12);
        root.addView(note);

        phoneInput = new EditText(this);
        phoneInput.setSingleLine(true);
        phoneInput.setHint("Contact number with country code, e.g. 9715XXXXXXXX");
        phoneInput.setInputType(3);
        root.addView(phoneInput, new LinearLayout.LayoutParams(-1, -2));

        messageInput = new EditText(this);
        messageInput.setHint("Write your message");
        messageInput.setMinLines(2);
        messageInput.setGravity(48);
        root.addView(messageInput, new LinearLayout.LayoutParams(-1, -2));

        Button openChat = new Button(this);
        openChat.setText("Review draft in WhatsApp");
        openChat.setOnClickListener(v -> openDraft());
        root.addView(openChat);

        Button reload = new Button(this);
        reload.setText("Reload WhatsApp Web");
        reload.setOnClickListener(v -> {
            if (webView != null) webView.reload();
        });
        root.addView(reload);

        webView = new WebView(this);
        webView.setBackgroundColor(Color.WHITE);
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setLoadsImagesAutomatically(true);
        settings.setJavaScriptCanOpenWindowsAutomatically(false);
        settings.setSupportMultipleWindows(false);
        settings.setUserAgentString("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/125.0.0.0 Safari/537.36");
        webView.setWebViewClient(new WebViewClient());
        webView.setWebChromeClient(new WebChromeClient());

        LinearLayout.LayoutParams webParams = new LinearLayout.LayoutParams(-1, 0, 1f);
        webParams.topMargin = 8;
        root.addView(webView, webParams);
        setContentView(root);
        webView.loadUrl("https://web.whatsapp.com/");
    }

    private void openDraft() {
        String phone = phoneInput.getText().toString().replaceAll("[^0-9]", "");
        String message = messageInput.getText().toString();
        if (phone.length() < 7) {
            Toast.makeText(this, "Enter a valid international phone number.", Toast.LENGTH_LONG).show();
            return;
        }
        try {
            String url = "https://wa.me/" + phone + "?text=" +
                URLEncoder.encode(message, StandardCharsets.UTF_8.name());
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            intent.setPackage("com.whatsapp");
            startActivity(intent);
        } catch (Exception e) {
            try {
                String url = "https://wa.me/" + phone + "?text=" +
                    URLEncoder.encode(message, StandardCharsets.UTF_8.name());
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
            } catch (Exception ignored) {
                Toast.makeText(this, "Could not open WhatsApp.", Toast.LENGTH_LONG).show();
            }
        }
    }

    @Override public void onBackPressed() {
        if (webView != null && webView.canGoBack()) webView.goBack();
        else super.onBackPressed();
    }

    @Override protected void onDestroy() {
        if (webView != null) {
            webView.stopLoading();
            webView.destroy();
        }
        super.onDestroy();
    }
}
