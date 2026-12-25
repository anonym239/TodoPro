package com.todopro.basic;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.util.Base64;
import android.webkit.*;
import java.io.IOException;
import java.lang.ref.WeakReference;
import java.nio.charset.StandardCharsets;
import org.json.JSONArray;

/** Zeigt die Oberfläche aus dem Ordner web an, komplett offline. */
public class MainActivity extends Activity {
    private static final String HOST = "appassets.androidplatform.net";
    private static WeakReference<MainActivity> live = new WeakReference<>(null);
    private WebView web;
    private boolean ready, asked;
    private JSONArray pending;

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        live = new WeakReference<>(this);
        web = new WebView(this);
        setContentView(web);
        web.setBackgroundColor(getColor(R.color.bg));
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setTextZoom(100);
        web.addJavascriptInterface(new Bridge(), "TodoNative");
        web.setWebViewClient(new WebViewClient() {
            @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                if (!HOST.equals(u.getHost())) return null;
                String p = u.getPath() == null ? "" : u.getPath().substring(1);
                if (p.isEmpty()) p = "index.html";
                String type = p.endsWith(".html") ? "text/html" : p.endsWith(".svg") ? "image/svg+xml" : p.endsWith(".woff2") ? "font/woff2" : "text/plain";
                try { return new WebResourceResponse(type, type.startsWith("text") ? "utf-8" : null, getAssets().open(p)); }
                catch (IOException e) { return new WebResourceResponse("text/plain", "utf-8", 404, "Not Found", null, null); }
            }
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                if (HOST.equals(r.getUrl().getHost())) return false;
                try { startActivity(new Intent(Intent.ACTION_VIEW, r.getUrl())); } catch (Exception ignored) { }
                return true;
            }
            @Override public void onPageFinished(WebView v, String url) { ready = true; deliver(); }
        });
        web.loadUrl("https://" + HOST + "/index.html");
        if (state == null) readImport(getIntent());
    }

    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); readImport(i); }

    @Override protected void onResume() { super.onResume(); js("window.todoEvents&&(todoEvents(),todoStatus())"); }

    /** Kommt keine Frage mehr, weil sie abgelehnt wurde, führt der Knopf direkt in die Handy-Einstellungen. */
    @Override public void onRequestPermissionsResult(int code, String[] p, int[] r) {
        super.onRequestPermissionsResult(code, p, r);
        if (code == 2 && !Reminders.allowed(this)) openSettings();
        js("todoStatus()");
    }

    private void openSettings() {
        startActivity(new Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, getPackageName()));
    }

    @Override protected void onDestroy() {
        if (live.get() == this) live = new WeakReference<>(null);
        web.destroy();
        super.onDestroy();
    }

    @SuppressWarnings("deprecation")
    @Override public void onBackPressed() {
        web.evaluateJavascript("!!(window.todoBack&&todoBack())", r -> { if (!"true".equals(r)) moveTaskToBack(true); });
    }

    private void js(String code) { if (ready) web.evaluateJavascript(code, null); }

    /** Die Liste soll sofort reagieren, wenn in der Nachricht getippt wurde. */
    static void refresh() {
        MainActivity a = live.get();
        if (a != null) a.runOnUiThread(() -> a.js("window.todoEvents&&todoEvents()"));
    }

    /** Aufgaben, die die Webseite über todopro://import schickt. Fragt immer erst nach. */
    private void readImport(Intent i) {
        Uri u = i == null ? null : i.getData();
        if (u == null || !"todopro".equals(u.getScheme()) || (i.getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) return;
        try {
            String d = u.getQueryParameter("d");
            JSONArray a = new JSONArray(new String(Base64.decode(d, Base64.URL_SAFE), StandardCharsets.UTF_8));
            if (a.length() == 0) return;
            new AlertDialog.Builder(this)
                .setTitle("Aufgaben übernehmen?")
                .setMessage(a.length() == 1 ? "Eine Aufgabe von der Webseite in die App holen." : a.length() + " Aufgaben von der Webseite in die App holen.")
                .setPositiveButton("Übernehmen", (x, y) -> { pending = a; deliver(); })
                .setNegativeButton("Abbrechen", null).show();
        } catch (Exception ignored) { }
    }

    private void deliver() {
        if (!ready || pending == null) return;
        js("todoImport(" + pending + ")");
        pending = null;
    }

    private class Bridge {
        @JavascriptInterface public void sync(String json) {
            Reminders.sync(getApplicationContext(), json);
            if (json.length() > 2) runOnUiThread(() -> {
                if (asked || Build.VERSION.SDK_INT < 33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return;
                asked = true;
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
            });
        }
        @JavascriptInterface public boolean canNotify() { return Reminders.allowed(getApplicationContext()); }
        @JavascriptInterface public void test() { Reminders.test(getApplicationContext()); }
        @JavascriptInterface public void enable() {
            runOnUiThread(() -> {
                if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
                    requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 2);
                else openSettings();
            });
        }
        @JavascriptInterface public String takeEvents() { return Reminders.takeEvents(getApplicationContext()); }
    }
}
