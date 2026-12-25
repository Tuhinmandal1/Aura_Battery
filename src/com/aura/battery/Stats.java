package com.aura.battery;

import java.util.ArrayList;
import java.util.List;

/** Calculations on recorded samples. No Android imports, so it runs in a plain JVM test. */
public final class Stats {
    static final long MAX_GAP = 30 * 60000L; // a longer silence means we were not watching

    public static final class Sample {
        public final long time; public final int level, tempTenths, millivolts, milliamps; public final boolean plugged;
        public Sample(long time, int level, int tempTenths, int millivolts, int milliamps, boolean plugged) {
            this.time = time; this.level = level; this.tempTenths = tempTenths;
            this.millivolts = millivolts; this.milliamps = milliamps; this.plugged = plugged;
        }
        public String toCsv() {
            return time + "," + level + "," + tempTenths + "," + millivolts + "," + milliamps + "," + (plugged ? 1 : 0);
        }
        /** Returns null for a damaged line, e.g. one cut off when the phone died. */
        public static Sample parse(String line) {
            String[] p = line.split(",");
            if (p.length != 6) return null;
            try {
                return new Sample(Long.parseLong(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2]),
                        Integer.parseInt(p[3]), Integer.parseInt(p[4]), p[5].equals("1"));
            } catch (NumberFormatException e) { return null; }
        }
    }

    public static final class Session {
        public final Sample start, end; public final int peakTemp;
        Session(Sample start, Sample end, int peakTemp) { this.start = start; this.end = end; this.peakTemp = peakTemp; }
    }

    /** Charging sessions, oldest first. Sessions under one minute are ignored. */
    public static List<Session> sessions(List<Sample> samples) {
        List<Session> out = new ArrayList<Session>();
        Sample start = null, last = null; int peak = 0;
        for (Sample s : samples) {
            if (start != null && (!s.plugged || s.time - last.time > MAX_GAP)) {
                add(out, start, last, peak); start = null;
            }
            if (s.plugged) {
                if (start == null) { start = s; peak = s.tempTenths; }
                peak = Math.max(peak, s.tempTenths); last = s;
            }
        }
        if (start != null) add(out, start, last, peak);
        return out;
    }

    private static void add(List<Session> out, Sample a, Sample b, int peak) {
        if (b.time - a.time >= 60000) out.add(new Session(a, b, peak));
    }

    /** Percent per hour over the latest unbroken run (up to 1 hour); NaN if there is too little data. */
    public static double ratePerHour(List<Sample> samples) {
        if (samples.isEmpty()) return Double.NaN;
        Sample end = samples.get(samples.size() - 1), first = end, previous = end;
        for (int i = samples.size() - 2; i >= 0; i--) {
            Sample s = samples.get(i);
            if (s.plugged != end.plugged || previous.time - s.time > MAX_GAP || end.time - s.time > 3600000) break;
            first = previous = s;
        }
        if (end.time - first.time < 5 * 60000 || end.level == first.level) return Double.NaN;
        return (end.level - first.level) * 3600000.0 / (end.time - first.time);
    }
}
