package com.aura.battery;

import android.app.PendingIntent;
import android.appwidget.*;
import android.content.*;
import android.widget.RemoteViews;

public class BatteryWidget extends AppWidgetProvider {
    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) { update(c); }

    static void update(Context c) {
        Intent i = Battery.state(c);
        if (i == null) return;
        Stats.Sample s = Battery.read(c, i);
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget);
        v.setTextViewText(R.id.level, s.level + "%");
        v.setTextViewText(R.id.detail, (s.plugged ? "Plugged in · " : "") + s.tempTenths / 10f + " °C");
        v.setOnClickPendingIntent(R.id.root, PendingIntent.getActivity(c, 0, new Intent(c, MainActivity.class),
                0x04000000 /* FLAG_IMMUTABLE */));
        AppWidgetManager.getInstance(c).updateAppWidget(new ComponentName(c, BatteryWidget.class), v);
    }
}
