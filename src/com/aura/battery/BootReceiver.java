package com.aura.battery;

import android.content.*;

public class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        if (Battery.prefs(c).getBoolean("monitor", false)) MonitorService.start(c);
    }
}
