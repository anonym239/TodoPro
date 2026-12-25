package com.todopro.basic;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.webkit.*;
import java.io.*;
import java.lang.ref.WeakReference;
import java.nio.charset.StandardCharsets;
import org.json.JSONObject;

/** Zeigt die Oberfläche aus dem Ordner web an, komplett offline. */
public class MainActivity extends Activity {
    private static final String HOST = "appassets.androidplatform.net";
    private static WeakReference<MainActivity> live = new WeakReference<>(null);
    private WebView web;
    private boolean ready, asked;
    private String pending, source = "file";
    private ValueCallback<Uri[]> picker;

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
        web.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (picker != null) picker.onReceiveValue(null);
                picker = cb;
                try { startActivityForResult(new Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), 7); }
                catch (Exception e) { picker = null; return false; }
                return true;
            }
        });
        web.loadUrl("https://" + HOST + "/index.html");
        if (state == null) readImport(getIntent());
        checkWebView();
    }

    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); readImport(i); }

    @Override protected void onResume() { super.onResume(); Reminders.quiet(); Reminders.cleanTest(getApplicationContext()); Reminders.fireDue(getApplicationContext()); Keep.update(getApplicationContext()); js("window.todoEvents&&(todoEvents(),todoStatus())"); }

    /** Kommt keine Frage mehr, weil sie abgelehnt wurde, führt der Knopf direkt in die Handy-Einstellungen. */
    @Override public void onRequestPermissionsResult(int code, String[] p, int[] r) {
        super.onRequestPermissionsResult(code, p, r);
        if (Reminders.allowed(this)) askBattery(false);
        else if (code == 2) openSettings();
        js("todoStatus()");
    }

    /** Auf älteren Handys braucht die Oberfläche einen aktuellen System-Browser. */
    private void checkWebView() {
        android.content.pm.PackageInfo p = WebView.getCurrentWebViewPackage();
        int v = 0;
        try { if (p != null) v = Integer.parseInt(p.versionName.split("\\.")[0]); } catch (Exception ignored) { }
        if (v == 0 || v >= 86) return;
        String pkg = p.packageName;
        new android.app.AlertDialog.Builder(this).setTitle("Bitte einmal aktualisieren")
            .setMessage("Damit TodoPro richtig läuft, braucht dein Handy eine neuere Version von „Android System WebView“.")
            .setPositiveButton("Aktualisieren", (d, w) -> {
                try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=" + pkg))); } catch (Exception ignored) { }
            }).setNegativeButton("Später", null).show();
    }

    /** Android fragt selbst nach. Von allein nur ein einziges Mal, danach nur über den Knopf. */
    @SuppressLint("BatteryLife")
    private void askBattery(boolean button) {
        android.content.SharedPreferences p = getSharedPreferences("app", MODE_PRIVATE);
        if (getSystemService(android.os.PowerManager.class).isIgnoringBatteryOptimizations(getPackageName()) || !button && p.getBoolean("battery", false)) return;
        p.edit().putBoolean("battery", true).apply();
        try { startActivity(new Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + getPackageName()))); }
        catch (Exception e) { openDetails(); }
    }

    private void openDetails() {
        startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())));
    }

    /** Manche Hersteller haben eine eigene Autostart-Liste. */
    private void openAutostart() {
        String[][] pages = {
            {"com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"},
            {"com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"},
            {"com.hihonor.systemmanager", "com.hihonor.systemmanager.startupmgr.ui.StartupNormalAppListActivity"},
            {"com.coloros.safecenter", "com.coloros.safecenter.startupapp.StartupAppListActivity"},
            {"com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"}};
        for (String[] p : pages) try { startActivity(new Intent().setClassName(p[0], p[1])); return; } catch (Exception ignored) { }
        openDetails();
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

    @Override protected void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code, result, data);
        if (code != 7 || picker == null) return;
        picker.onReceiveValue(result == RESULT_OK && data != null && data.getData() != null ? new Uri[]{data.getData()} : null);
        picker = null;
    }

    /** Aufgaben aus einem Link oder einer JSON-Datei. Die Oberfläche fragt immer erst nach. */
    private void readImport(Intent i) {
        if (i == null || (i.getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) return;
        Uri u = Intent.ACTION_SEND.equals(i.getAction()) ? (Uri) i.getParcelableExtra(Intent.EXTRA_STREAM) : i.getData();
        if (u == null || u.getScheme() == null) return;
        // Links zum Übernehmen kommen aus der WhatsApp-Nachricht, todopro:// ist die eigene Webseite
        boolean whatsapp = "https".equals(u.getScheme()) || String.valueOf(u.getAuthority()).contains("whatsapp") || String.valueOf(getReferrer()).contains("whatsapp");
        source = "todopro".equals(u.getScheme()) ? "" : whatsapp ? "wa" : "file";
        try {
            switch (u.getScheme()) {
                case "todopro": pending = u.getQueryParameter("d"); break;
                case "https": pending = u.getFragment() == null ? null : u.getFragment().replaceFirst("^d=", ""); break;
                case "content":
                    try (InputStream in = getContentResolver().openInputStream(u)) {
                        ByteArrayOutputStream out = new ByteArrayOutputStream();
                        byte[] b = new byte[8192];
                        for (int n; (n = in.read(b)) > 0 && out.size() < 2_000_000; ) out.write(b, 0, n);
                        pending = new String(out.toByteArray(), StandardCharsets.UTF_8);
                    }
                    break;
                default: return;
            }
        } catch (Exception e) { pending = null; }
        deliver();
    }

    private void deliver() {
        if (!ready || pending == null) return;
        js("todoOffer(" + JSONObject.quote(pending) + ",'" + source + "')");
        pending = null;
    }

    private class Bridge {
        @JavascriptInterface public void sync(String json) {
            Reminders.sync(getApplicationContext(), json);
            if (json.length() > 2) runOnUiThread(() -> {
                if (Build.VERSION.SDK_INT < 33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) { askBattery(false); return; }
                if (asked) return;
                asked = true;
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
            });
        }
        @JavascriptInterface public void shareFile(String name, String json) {
            try {
                Uri u = Files.write(getApplicationContext(), name, json);
                Intent i = new Intent(Intent.ACTION_SEND).setType("application/json").putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                i.setClipData(android.content.ClipData.newRawUri(name, u));
                runOnUiThread(() -> startActivity(Intent.createChooser(i, "Liste schicken")));
            } catch (IOException ignored) { }
        }
        @JavascriptInterface public boolean canNotify() { return Reminders.allowed(getApplicationContext()); }
        /** Kurze fühlbare Rückmeldung: Pausen und Stöße im Wechsel, dazu die Stärken. */
        @JavascriptInterface public void feel(String times, String power) {
            try {
                String[] a = times.split(","), b = power.split(",");
                long[] t = new long[a.length];
                int[] p = new int[a.length];
                long sum = 0;
                for (int k = 0; k < a.length; k++) { sum += t[k] = Math.max(0, Long.parseLong(a[k])); p[k] = Math.max(0, Math.min(255, Integer.parseInt(b[k]))); }
                if (sum > 0 && sum < 2000) Reminders.feel(getApplicationContext(), t, p);
            } catch (RuntimeException ignored) { }
        }
        /** Statusleiste in der Farbe des Himmels */
        @JavascriptInterface public void bar(String hex) {
            runOnUiThread(() -> { try { getWindow().setStatusBarColor(android.graphics.Color.parseColor(hex)); } catch (IllegalArgumentException ignored) { } });
        }
        @JavascriptInterface public String status() { return Reminders.status(getApplicationContext()); }
        @JavascriptInterface public void keep(boolean on) { Reminders.setKeep(getApplicationContext(), on); }
        @JavascriptInterface public void fix(String what) {
            runOnUiThread(() -> { if ("battery".equals(what)) askBattery(true); else if ("autostart".equals(what)) openAutostart(); else openDetails(); });
        }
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
