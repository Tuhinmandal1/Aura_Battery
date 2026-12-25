package com.aura.battery;

import android.app.Activity;
import android.content.*;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.view.View;
import android.widget.*;
import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;

public class MainActivity extends Activity {
    private static final int JADE = 0xFF39C6A3, PORCELAIN = 0xFFF4F5F2, SLATE = 0xFF93A1AD;
    private final Handler handler = new Handler();
    private TextView level, status, readings, estimates, sessions;
    private ChartView chart;
    private List<Stats.Sample> history;
    private long historySize = -1;

    private final Runnable tick = new Runnable() {
        @Override public void run() { refresh(); handler.postDelayed(this, 5000); }
    };

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        getWindow().setStatusBarColor(0xFF101419);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(16), dp(16), dp(16), dp(32));

        LinearLayout now = card(page, "Current battery");
        level = label(now, 56, JADE);
        level.setTypeface(Typeface.DEFAULT_BOLD);
        status = label(now, 16, PORCELAIN);
        readings = label(card(page, "Live readings"), 15, PORCELAIN);
        estimates = label(card(page, "Estimates (calculated, not measured)"), 15, PORCELAIN);

        LinearLayout history = card(page, "Level over time");
        chart = new ChartView(this);
        history.addView(chart, -1, dp(170));
        label(history, 12, SLATE).setText("Green: on battery. Gold: plugged in. Recorded only while monitoring is on.");

        sessions = label(card(page, "Recent charging sessions"), 14, PORCELAIN);

        LinearLayout settings = card(page, "Monitoring and alerts");
        Switch monitor = new Switch(this);
        monitor.setText("Monitor in background");
        monitor.setTextColor(PORCELAIN);
        monitor.setMinHeight(dp(48));
        monitor.setChecked(Battery.prefs(this).getBoolean("monitor", false));
        monitor.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton b, boolean on) { setMonitoring(on); }
        });
        settings.addView(monitor);
        slider(settings, "Charged alert at %d%%", "high", 50, 100, 80);
        slider(settings, "Low battery alert at %d%%", "low", 5, 50, 20);
        slider(settings, "Heat alert at %d °C", "hot", 35, 55, 42);

        LinearLayout care = card(page, "Battery care");
        label(care, 14, PORCELAIN).setText("• Heat ages a battery. Avoid charging under a pillow or in direct sun.\n"
                + "• Staying between about 20% and 80% reduces wear when it is convenient.\n"
                + "• If your phone has its own charge limit setting, use it. This app can only remind you.");

        Button export = new Button(this);
        export.setText("Export history (CSV)");
        export.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                        .setType("text/csv").putExtra(Intent.EXTRA_TITLE, "aura-battery.csv");
                try { startActivityForResult(i, 1); }
                catch (ActivityNotFoundException e) { toast("No file picker on this phone"); }
            }
        });
        page.addView(export);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(0xFF101419);
        scroll.addView(page);
        setContentView(scroll);

        if (monitor.isChecked()) MonitorService.start(this);
    }

    private void setMonitoring(boolean on) {
        Battery.prefs(this).edit().putBoolean("monitor", on).apply();
        if (!on) { stopService(new Intent(this, MonitorService.class)); return; }
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 2);
        MonitorService.start(this);
    }

    @Override public void onRequestPermissionsResult(int code, String[] p, int[] results) {
        if (code == 2 && results.length > 0 && results[0] != 0) toast("Alerts will not show until notifications are allowed");
    }

    @Override protected void onResume() { super.onResume(); tick.run(); }
    @Override protected void onPause() { handler.removeCallbacks(tick); super.onPause(); }

    private void refresh() {
        Intent i = Battery.state(this);
        if (i == null) return;
        Stats.Sample s = Battery.read(this, i);
        level.setText(s.level + "%");
        status.setText(s.plugged ? (s.level >= 100 ? "Full" : "Plugged in") : "On battery");

        readings.setText("Temperature   " + s.tempTenths / 10f + " °C"
                + "\nVoltage   " + String.format(Locale.US, "%.2f V", s.millivolts / 1000f)
                + "\nCurrent   " + (s.milliamps == 0 ? "not reported" : s.milliamps + " mA")
                + "\nHealth flag   " + health(i.getIntExtra(BatteryManager.EXTRA_HEALTH, 1))
                + "\nTechnology   " + i.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY));

        long size = new File(getFilesDir(), Battery.FILE).length();
        if (size != historySize) { history = Battery.history(this); historySize = size; }
        List<Stats.Sample> recent = new ArrayList<Stats.Sample>(history);
        recent.add(s);
        double rate = Stats.ratePerHour(recent);
        String est;
        if (s.plugged && rate > 0)
            est = "Charging speed   " + Math.round(rate) + "% per hour\nTime to full   " + duration((100 - s.level) / rate);
        else if (!s.plugged && rate < 0)
            est = "Drain   " + String.format(Locale.US, "%.1f", -rate) + "% per hour\nTime left   " + duration(s.level / -rate);
        else est = "Speed and time left appear after a few minutes of monitoring.";
        int mah = Battery.capacityMah(this, s.level);
        estimates.setText(est + "\nFull capacity   " + (mah == 0 ? "not available" : "about " + mah + " mAh"));

        chart.set(history);

        List<Stats.Session> all = Stats.sessions(history);
        SimpleDateFormat date = new SimpleDateFormat("d MMM, HH:mm", Locale.getDefault());
        StringBuilder b = new StringBuilder();
        for (int n = all.size() - 1; n >= 0 && n >= all.size() - 10; n--) {
            Stats.Session c = all.get(n);
            double hours = (c.end.time - c.start.time) / 3600000.0;
            b.append(date.format(new Date(c.start.time))).append("\n  ").append(c.start.level).append("% → ")
             .append(c.end.level).append("% in ").append(duration(hours)).append(", peak ")
             .append(c.peakTemp / 10f).append(" °C\n");
        }
        sessions.setText(b.length() == 0 ? "No sessions yet. Turn on monitoring, then charge." : b.toString().trim());
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        if (request != 1 || result != RESULT_OK || data == null) return;
        Uri uri = data.getData();
        try {
            Writer w = new OutputStreamWriter(getContentResolver().openOutputStream(uri), "UTF-8");
            try {
                w.write("time_ms,level_percent,temp_tenths_c,millivolts,milliamps,plugged\n");
                for (Stats.Sample s : Battery.history(this)) w.write(s.toCsv() + "\n");
            } finally { w.close(); }
            toast("History exported");
        } catch (Exception e) { toast("Export failed: " + e.getMessage()); }
    }

    private static String health(int h) {
        switch (h) {
            case BatteryManager.BATTERY_HEALTH_GOOD: return "Good";
            case BatteryManager.BATTERY_HEALTH_OVERHEAT: return "Overheating";
            case BatteryManager.BATTERY_HEALTH_DEAD: return "Dead";
            case BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE: return "Over voltage";
            case BatteryManager.BATTERY_HEALTH_COLD: return "Cold";
            default: return "Unknown";
        }
    }

    private static String duration(double hours) {
        long m = Math.round(hours * 60);
        return m < 60 ? m + " min" : m / 60 + " h " + m % 60 + " min";
    }

    private LinearLayout card(LinearLayout page, String title) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(16), dp(12), dp(16), dp(16));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFF1A2128);
        bg.setCornerRadius(dp(16));
        c.setBackground(bg);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.bottomMargin = dp(12);
        page.addView(c, p);
        label(c, 13, SLATE).setText(title);
        return c;
    }

    private TextView label(LinearLayout parent, int sp, int color) {
        TextView t = new TextView(this);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setPadding(0, dp(4), 0, 0);
        parent.addView(t);
        return t;
    }

    private void slider(LinearLayout parent, final String format, final String key, final int min, int max, int fallback) {
        final TextView t = label(parent, 14, PORCELAIN);
        SeekBar bar = new SeekBar(this);
        bar.setMax(max - min);
        int value = Battery.prefs(this).getInt(key, fallback);
        bar.setProgress(value - min);
        t.setText(String.format(format, value));
        bar.setContentDescription(key + " alert threshold");
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar b, int progress, boolean fromUser) {
                t.setText(String.format(format, progress + min));
                Battery.prefs(MainActivity.this).edit().putInt(key, progress + min).apply();
            }
            @Override public void onStartTrackingTouch(SeekBar b) { }
            @Override public void onStopTrackingTouch(SeekBar b) { }
        });
        parent.addView(bar, -1, dp(40));
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }
    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
}
