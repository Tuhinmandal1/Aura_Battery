package com.aura.battery;

import android.app.*;
import android.content.*;
import android.os.*;

/** Foreground service: records history, raises alerts, refreshes the widget. */
public class MonitorService extends Service {
    private Stats.Sample last;
    private boolean highSent, lowSent, hotSent;

    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { onBattery(i); }
    };

    static void start(Context c) {
        Intent i = new Intent(c, MonitorService.class);
        try {
            if (Build.VERSION.SDK_INT >= 26) // reflection: compiled against the API 23 jar
                Context.class.getMethod("startForegroundService", Intent.class).invoke(c, i);
            else c.startService(i);
        } catch (Exception e) { android.util.Log.w("Aura", "could not start monitoring", e); }
    }

    @Override public void onCreate() {
        super.onCreate();
        startForeground(1, note("status", "Aura Battery is monitoring", "Recording charge history", 2));
        Battery.trim(this);
        registerReceiver(receiver, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
    }

    private void onBattery(Intent i) {
        Stats.Sample s = Battery.read(this, i);
        boolean changed = last == null || s.level != last.level || s.plugged != last.plugged;
        if (changed || s.time - last.time >= 60000) { Battery.append(this, s); last = s; }
        BatteryWidget.update(this);

        SharedPreferences p = Battery.prefs(this);
        int high = p.getInt("high", 80), low = p.getInt("low", 20), hot = p.getInt("hot", 42);
        boolean isHigh = s.plugged && s.level >= high, isLow = !s.plugged && s.level <= low;
        boolean isHot = s.tempTenths >= hot * 10;
        if (isHigh && !highSent) alert(2, "Charged to " + s.level + "%", "Unplug to reduce time spent at high charge.");
        if (isLow && !lowSent) alert(3, "Battery at " + s.level + "%", "Time to plug in.");
        if (isHot && !hotSent) alert(4, "Battery is hot: " + s.tempTenths / 10f + " °C", "Let the phone cool down.");
        highSent = isHigh;
        lowSent = isLow;
        hotSent = isHot || (hotSent && s.tempTenths >= hot * 10 - 20); // 2 degree hysteresis
    }

    private void alert(int id, String title, String text) {
        ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).notify(id, note("alerts", title, text, 4));
    }

    private Notification note(String channel, String title, String text, int importance) {
        Notification.Builder b = new Notification.Builder(this)
                .setSmallIcon(R.drawable.icon).setContentTitle(title).setContentText(text)
                .setPriority(importance >= 4 ? Notification.PRIORITY_HIGH : Notification.PRIORITY_LOW)
                .setContentIntent(PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class),
                        0x04000000 /* FLAG_IMMUTABLE */));
        if (importance >= 4) b.setDefaults(Notification.DEFAULT_ALL);
        if (Build.VERSION.SDK_INT >= 26) try { // notification channels, via reflection
            Class<?> type = Class.forName("android.app.NotificationChannel");
            Object ch = type.getConstructor(String.class, CharSequence.class, int.class).newInstance(
                    channel, importance >= 4 ? "Battery alerts" : "Monitoring status", importance);
            NotificationManager.class.getMethod("createNotificationChannel", type)
                    .invoke(getSystemService(NOTIFICATION_SERVICE), ch);
            Notification.Builder.class.getMethod("setChannelId", String.class).invoke(b, channel);
        } catch (Exception e) { android.util.Log.w("Aura", "channel setup failed", e); }
        return b.build();
    }

    @Override public int onStartCommand(Intent i, int flags, int id) { return START_STICKY; }
    @Override public IBinder onBind(Intent i) { return null; }
    @Override public void onDestroy() { unregisterReceiver(receiver); super.onDestroy(); }
}
