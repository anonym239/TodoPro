package com.todopro.basic;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.os.*;
import android.text.format.DateFormat;
import org.json.JSONObject;

/** Läuft nur, solange eine Erinnerung ansteht. So kann das Handy die App vorher nicht abwürgen. */
public class Keep extends Service {
    private final Handler clock = new Handler(Looper.getMainLooper());
    // Zweites Netz: feuert, falls das Handy den Wecker verschluckt
    private final Runnable check = () -> { Reminders.fireDue(getApplicationContext()); plan(); };

    private static Keep live;
    @Override public void onCreate() { super.onCreate(); live = this; }

    static void update(Context c) {
        try {
            Intent i = new Intent(c, Keep.class);
            if (Reminders.keepOn(c) && Reminders.next(c) != null) c.startForegroundService(i);
            else if (live != null) live.stopSelf();
        } catch (RuntimeException ignored) { /* aus dem Hintergrund nicht immer erlaubt, der Wecker steht trotzdem */ }
    }

    @Override public int onStartCommand(Intent i, int flags, int id) {
        JSONObject n = Reminders.next(this);
        NotificationChannel ch = new NotificationChannel("wache", "Nächste Erinnerung", NotificationManager.IMPORTANCE_MIN);
        ch.setShowBadge(false);
        getSystemService(NotificationManager.class).createNotificationChannel(ch);
        String time = n == null ? "" : DateFormat.format("dd.MM. HH:mm", n.optLong("r")).toString();
        Notification note = new Notification.Builder(this, "wache").setSmallIcon(R.drawable.ic_stat).setColor(0xff1f3fd6)
            .setContentTitle("Nächste Erinnerung: " + time).setContentText(n == null ? "" : n.optString("t"))
            .setOngoing(true).setShowWhen(false).setContentIntent(Reminders.openApp(this)).build();
        if (Build.VERSION.SDK_INT >= 34) startForeground(2, note, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        else startForeground(2, note);
        if (n == null) stopSelf(); else plan();
        return START_STICKY;
    }

    private void plan() {
        clock.removeCallbacks(check);
        JSONObject n = Reminders.next(this);
        if (n != null) clock.postDelayed(check, Math.max(1500, Math.min(n.optLong("r") - System.currentTimeMillis() + 1500, 60_000)));
    }

    @Override public void onDestroy() { live = null; clock.removeCallbacks(check); super.onDestroy(); }
    @Override public IBinder onBind(Intent i) { return null; }
}
