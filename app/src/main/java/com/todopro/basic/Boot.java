package com.todopro.basic;

import android.content.*;

/** Nach Neustart oder Update die Wecker neu stellen. */
public class Boot extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) { Reminders.cleanTest(c.getApplicationContext()); Reminders.scheduleAll(c.getApplicationContext()); Keep.update(c.getApplicationContext()); }
}
