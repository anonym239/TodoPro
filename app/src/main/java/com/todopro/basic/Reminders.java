package com.todopro.basic;

import android.app.*;
import android.content.*;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.media.AudioAttributes;
import android.net.Uri;
import android.os.Build;
import android.os.PowerManager;
import android.os.VibrationAttributes;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;
import java.util.*;
import org.json.*;

/** Speichert die Erinnerungen, stellt die Wecker und zeigt die Nachrichten. */
final class Reminders {
    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("reminders", Context.MODE_PRIVATE); }
    private static JSONObject store(Context c) { try { return new JSONObject(prefs(c).getString("store", "{}")); } catch (JSONException e) { return new JSONObject(); } }
    private static JSONArray events(Context c) { try { return new JSONArray(prefs(c).getString("events", "[]")); } catch (JSONException e) { return new JSONArray(); } }
    private static void put(Context c, String k, Object v) { prefs(c).edit().putString(k, v.toString()).commit(); }

    static synchronized void sync(Context c, String json) {
        try {
            JSONArray list = new JSONArray(json);
            JSONObject old = store(c), now = new JSONObject();
            // Was die Liste noch nicht abgeholt hat, bleibt unverändert
            Set<String> open = new HashSet<>();
            JSONArray ev = events(c);
            for (int i = 0; i < ev.length(); i++) open.add(ev.getJSONObject(i).getString("id"));
            for (String id : open) if (old.has(id)) now.put(id, old.get(id));
            for (int i = 0; i < list.length(); i++) {
                JSONObject o = list.getJSONObject(i);
                if (!open.contains(o.getString("id"))) now.put(o.getString("id"), o);
            }
            for (Iterator<String> k = old.keys(); k.hasNext(); ) { String id = k.next(); if (!now.has(id)) manager(c).cancel(intent(c, "fire", id, null)); }
            put(c, "store", now);
            scheduleAll(c);
            Keep.update(c);
        } catch (JSONException ignored) { }
    }

    /** Erlaubt das Handy Nachrichten, und ist keine der beiden Arten abgeschaltet? */
    static boolean allowed(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (!nm.areNotificationsEnabled()) return false;
        for (String id : new String[]{"erinnerung2", "alarm2"}) {
            NotificationChannel n = nm.getNotificationChannel(id);
            if (n != null && n.getImportance() == NotificationManager.IMPORTANCE_NONE) return false;
        }
        return true;
    }

    /** Genau eine Testnachricht. Sie liegt nie bei den echten Erinnerungen. */
    static synchronized void test(Context c) {
        long at = System.currentTimeMillis() + 10_000;
        prefs(c).edit().putLong("testAt", at).commit();
        manager(c).cancel(intent(c, "test", "test", null));
        if (Build.VERSION.SDK_INT < 31 || manager(c).canScheduleExactAlarms()) manager(c).setAlarmClock(new AlarmManager.AlarmClockInfo(at, openApp(c)), intent(c, "test", "test", null));
        else manager(c).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent(c, "test", "test", null));
        Keep.update(c);
    }

    /** Wecker und Wache können beide auslösen: Wer zuerst kommt, löscht den Termin, der andere tut nichts. */
    private static void fireTest(Context c) {
        synchronized (Reminders.class) {
            long at = prefs(c).getLong("testAt", 0);
            if (at == 0 || at > System.currentTimeMillis() + 500) return;
            prefs(c).edit().remove("testAt").commit();
            manager(c).cancel(intent(c, "test", "test", null));
        }
        try { show(c, c.getSystemService(NotificationManager.class), new JSONObject().put("id", "test").put("t", "Es klappt!").put("b", "So kommen deine Erinnerungen an.")); }
        catch (JSONException ignored) { }
        Keep.update(c);
    }

    /** Reste der Testnachricht aus älteren Versionen wegräumen. */
    static synchronized void cleanTest(Context c) {
        JSONObject s = store(c);
        if (s.remove("test") != null) put(c, "store", s);
        manager(c).cancel(intent(c, "fire", "test", null));
    }

    static boolean keepOn(Context c) { return prefs(c).getBoolean("keep", true); }
    static void setKeep(Context c, boolean on) { prefs(c).edit().putBoolean("keep", on).commit(); Keep.update(c); }

    static synchronized JSONObject next(Context c) {
        JSONObject s = store(c), best = null;
        for (Iterator<String> k = s.keys(); k.hasNext(); ) {
            JSONObject o = s.optJSONObject(k.next());
            if (o != null && (best == null || o.optLong("r") < best.optLong("r"))) best = o;
        }
        long at = prefs(c).getLong("testAt", 0);
        if (at > 0 && (best == null || at < best.optLong("r"))) try { return new JSONObject().put("id", "test").put("t", "Testnachricht").put("r", at); } catch (JSONException ignored) { }
        return best;
    }

    /** Holt alles nach, was schon dran gewesen wäre. */
    static void fireDue(Context c) {
        fireTest(c);
        List<String> due = new ArrayList<>();
        synchronized (Reminders.class) {
            JSONObject s = store(c);
            for (Iterator<String> k = s.keys(); k.hasNext(); ) { String id = k.next(); if (s.optJSONObject(id) != null && s.optJSONObject(id).optLong("r") <= System.currentTimeMillis()) due.add(id); }
        }
        for (String id : due) {
            manager(c).cancel(intent(c, "fire", id, null));
            handle(c, new Intent("fire").setData(Uri.fromParts("todo", id, null)));
        }
    }

    static String status(Context c) {
        try {
            JSONObject n = next(c);
            return new JSONObject().put("notify", allowed(c))
                .put("exact", Build.VERSION.SDK_INT < 31 || manager(c).canScheduleExactAlarms())
                .put("battery", c.getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(c.getPackageName()))
                .put("maker", Build.MANUFACTURER).put("model", Build.MODEL).put("sdk", Build.VERSION.SDK_INT)
                .put("keep", keepOn(c)).put("next", n == null ? 0 : n.optLong("r"))
                .put("lastDue", prefs(c).getLong("lastDue", 0)).put("lastAt", prefs(c).getLong("lastAt", 0)).toString();
        } catch (JSONException e) { return "{}"; }
    }

    static synchronized String takeEvents(Context c) {
        String e = events(c).toString();
        put(c, "events", "[]");
        return e;
    }

    static synchronized void scheduleAll(Context c) {
        JSONObject s = store(c);
        for (Iterator<String> k = s.keys(); k.hasNext(); ) schedule(c, s.optJSONObject(k.next()));
    }

    private static AlarmManager manager(Context c) { return c.getSystemService(AlarmManager.class); }

    private static void schedule(Context c, JSONObject o) {
        if (o == null) return;
        PendingIntent p = intent(c, "fire", o.optString("id"), null);
        if (Build.VERSION.SDK_INT < 31 || manager(c).canScheduleExactAlarms()) // Wie ein echter Wecker: Stromsparen darf ihn nicht verschieben
            manager(c).setAlarmClock(new AlarmManager.AlarmClockInfo(o.optLong("r"), openApp(c)), p);
        else manager(c).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, o.optLong("r"), p);
    }

    static PendingIntent openApp(Context c) {
        return PendingIntent.getActivity(c, 0, new Intent(c, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
    }

    private static PendingIntent intent(Context c, String action, String id, JSONObject o) {
        Intent i = new Intent(c, Alarm.class).setAction(action).setData(Uri.fromParts("todo", id, null)).addFlags(Intent.FLAG_RECEIVER_FOREGROUND);
        if (o != null) i.putExtra("o", o.toString());
        return PendingIntent.getBroadcast(c, 0, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static synchronized void handle(Context c, Intent i) {
        if (i.getData() == null) return;
        String id = i.getData().getSchemeSpecificPart(), a = i.getAction();
        if (!"fire".equals(a) && !"test".equals(a)) quiet();
        if ("still".equals(a)) return;
        if ("test".equals(id)) {
            if ("test".equals(a)) fireTest(c); else { cleanTest(c); c.getSystemService(NotificationManager.class).cancel("test", 1); }
            return;
        }
        try {
            JSONObject s = store(c), e = new JSONObject().put("id", id), shown = null;
            NotificationManager nm = c.getSystemService(NotificationManager.class);
            if ("fire".equals(a)) {
                JSONObject o = s.optJSONObject(id);
                if (o == null) return;
                s.remove(id);
                prefs(c).edit().putLong("lastDue", o.optLong("r")).putLong("lastAt", System.currentTimeMillis()).commit();
                e.put("a", "fired");
                shown = o;
            } else if ("later".equals(a)) {
                JSONObject o = new JSONObject(i.getStringExtra("o")).put("r", System.currentTimeMillis() + 600_000);
                s.put(id, o);
                schedule(c, o);
                e.put("a", "later").put("r", o.getLong("r"));
                nm.cancel(id, 1);
            } else {
                s.remove(id);
                e.put("a", "done");
                nm.cancel(id, 1);
            }
            put(c, "store", s);
            put(c, "events", events(c).put(e));
            // Erst merken, dann zeigen: So kann dieselbe Nachricht nie zweimal kommen
            if (shown != null) show(c, nm, shown);
        } catch (JSONException ignored) { }
        Keep.update(c);
        MainActivity.refresh();
    }

    private static void show(Context c, NotificationManager nm, JSONObject o) {
        boolean pri = o.optBoolean("p");
        String id = o.optString("id"), ch = pri ? "alarm2" : "erinnerung2";
        boolean test = "test".equals(id);
        NotificationChannel n = new NotificationChannel(ch, pri ? "Wichtige Erinnerungen" : "Erinnerungen", NotificationManager.IMPORTANCE_HIGH);
        n.enableVibration(false); // macht buzz() selbst, sonst nehmen viele Handys ihr Standard-Brummen
        n.setSound(Uri.parse("android.resource://" + c.getPackageName() + "/" + (pri ? R.raw.ton_wichtig : R.raw.ton)),
            new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
        n.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        nm.deleteNotificationChannel("normal");
        nm.deleteNotificationChannel("wichtig");
        nm.deleteNotificationChannel("erinnerung");
        nm.deleteNotificationChannel("alarm");
        if (!test) nm.cancel("test", 1);
        nm.createNotificationChannel(n);
        Drawable d = c.getDrawable(R.mipmap.ic_launcher);
        Bitmap b = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888);
        d.setBounds(0, 0, 192, 192);
        d.draw(new Canvas(b));
        Notification.Builder m = new Notification.Builder(c, ch)
            .setSmallIcon(R.drawable.ic_stat).setLargeIcon(b).setColor(pri ? 0xffd92d20 : 0xff1f3fd6)
            .setContentTitle(o.optString("t")).setContentText(o.optString("b"))
            .setStyle(new Notification.BigTextStyle().bigText(o.optString("b")))
            .setCategory(Notification.CATEGORY_REMINDER).setAutoCancel(true).setContentIntent(openApp(c)).setDeleteIntent(intent(c, "still", id, null))
            .setShowWhen(true).setGroup("todo-" + id); // jede Aufgabe steht für sich
        if (test) m.setTimeoutAfter(30_000);
        else m.addAction(new Notification.Action.Builder(null, "Erledigt", intent(c, "done", id, o)).build())
            .addAction(new Notification.Action.Builder(null, "In 10 Min", intent(c, "later", id, o)).build());
        nm.notify(id, 1, m.build());
        if (nm.areNotificationsEnabled() && nm.getCurrentInterruptionFilter() <= NotificationManager.INTERRUPTION_FILTER_ALL) buzz(c, pri);
    }

    private static Vibrator motor, finger;

    /** Rückmeldung beim Tippen, getrennt vom Erinnerungs-Vibrieren */
    static void feel(Context c, long[] times, int[] power) {
        if (finger == null) finger = Build.VERSION.SDK_INT >= 31 ? c.getSystemService(VibratorManager.class).getDefaultVibrator() : (Vibrator) c.getSystemService(Context.VIBRATOR_SERVICE);
        if (finger == null || !finger.hasVibrator()) return;
        boolean fine = finger.hasAmplitudeControl();
        // Einfache Motoren brauchen etwas länger, bis man sie spürt
        if (!fine) for (int k = 1; k < times.length; k += 2) times[k] = Math.max(22, times[k]);
        VibrationEffect e = fine ? VibrationEffect.createWaveform(times, power, -1) : VibrationEffect.createWaveform(times, -1);
        if (Build.VERSION.SDK_INT >= 33) finger.vibrate(e, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_MEDIA));
        else finger.vibrate(e, new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).build());
    }


    /** Genau einmal "bum bum BUUUUM" mit voller Kraft, gut 2 Sekunden, bei Wichtig knapp 3. Danach ist von selbst Ruhe. */
    private static void buzz(Context c, boolean pri) {
        quiet();
        motor = Build.VERSION.SDK_INT >= 31 ? c.getSystemService(VibratorManager.class).getDefaultVibrator() : (Vibrator) c.getSystemService(Context.VIBRATOR_SERVICE);
        if (motor == null || !motor.hasVibrator()) return;
        // Lange Stöße, weil der Motor erst nach etwa 100 ms seine volle Kraft hat
        long[] times = {0, 220, 90, 220, 90, pri ? 2200 : 1500};
        int[] power = {0, 255, 0, 255, 0, 255};
        VibrationEffect e = motor.hasAmplitudeControl() ? VibrationEffect.createWaveform(times, power, -1) : VibrationEffect.createWaveform(times, -1);
        if (Build.VERSION.SDK_INT >= 33) motor.vibrate(e, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM));
        else motor.vibrate(e, new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build());
    }

    /** Sofort still, wenn auf die Nachricht reagiert wird. */
    static void quiet() { if (motor != null) motor.cancel(); }
}
