package com.todopro.basic;

import android.content.*;

public class Alarm extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) { Reminders.handle(c.getApplicationContext(), i); }
}
