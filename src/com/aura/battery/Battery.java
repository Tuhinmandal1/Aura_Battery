package com.aura.battery;

import android.content.*;
import android.os.BatteryManager;
import java.io.*;
import java.util.ArrayList;
import java.util.List;

/** Reads the battery and stores history in a private CSV file. */
final class Battery {
    static final String FILE = "history.csv";
    static final long KEEP = 30L * 24 * 3600000;

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("settings", 0); }

    static Intent state(Context c) {
        return c.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
    }

    static Stats.Sample read(Context c, Intent i) {
        int scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        int level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100 / Math.max(1, scale);
        return new Stats.Sample(System.currentTimeMillis(), level,
                i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0),
                i.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0),
                milliamps(c), i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0);
    }

    /** Magnitude in mA, 0 if unsupported. Makers disagree on unit and sign, so large values are taken as microamps. */
    static int milliamps(Context c) {
        BatteryManager m = (BatteryManager) c.getSystemService(Context.BATTERY_SERVICE);
        int v = m.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);
        if (v == Integer.MIN_VALUE) return 0;
        v = Math.abs(v);
        return v > 20000 ? v / 1000 : v;
    }

    /** Estimated full capacity in mAh, 0 if the phone does not report a usable charge counter. */
    static int capacityMah(Context c, int level) {
        BatteryManager m = (BatteryManager) c.getSystemService(Context.BATTERY_SERVICE);
        int uah = m.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER);
        if (uah <= 0 || level < 15) return 0;
        int mah = (int) (uah / 10L / level);
        return mah > 500 && mah < 30000 ? mah : 0;
    }

    static synchronized void append(Context c, Stats.Sample s) {
        try {
            Writer w = new OutputStreamWriter(c.openFileOutput(FILE, Context.MODE_APPEND), "UTF-8");
            try { w.write(s.toCsv() + "\n"); } finally { w.close(); }
        } catch (IOException e) { android.util.Log.w("Aura", "could not save sample", e); }
    }

    static synchronized List<Stats.Sample> history(Context c) {
        List<Stats.Sample> out = new ArrayList<Stats.Sample>();
        long cutoff = System.currentTimeMillis() - KEEP;
        try {
            BufferedReader r = new BufferedReader(new InputStreamReader(c.openFileInput(FILE), "UTF-8"));
            try {
                for (String line; (line = r.readLine()) != null; ) {
                    Stats.Sample s = Stats.Sample.parse(line);
                    if (s != null && s.time >= cutoff) out.add(s);
                }
            } finally { r.close(); }
        } catch (FileNotFoundException e) { /* nothing recorded yet */ }
        catch (IOException e) { android.util.Log.w("Aura", "could not read history", e); }
        return out;
    }

    /** Drops samples older than 30 days. Writes a temp file first so a crash cannot lose history. */
    static synchronized void trim(Context c) {
        List<Stats.Sample> keep = history(c);
        if (keep.isEmpty()) return;
        try {
            File tmp = new File(c.getFilesDir(), FILE + ".tmp");
            Writer w = new OutputStreamWriter(new FileOutputStream(tmp), "UTF-8");
            try { for (Stats.Sample s : keep) w.write(s.toCsv() + "\n"); } finally { w.close(); }
            if (!tmp.renameTo(new File(c.getFilesDir(), FILE))) tmp.delete();
        } catch (IOException e) { android.util.Log.w("Aura", "could not trim history", e); }
    }
}
