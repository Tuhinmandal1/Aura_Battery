import com.aura.battery.Stats;
import java.util.*;

public class StatsTest {
    static Stats.Sample s(int min, int level, boolean plugged) {
        return new Stats.Sample(min * 60000L, level, 300 + level, 4000, 0, plugged);
    }
    static void check(boolean ok, String what) { if (!ok) throw new AssertionError(what); }

    public static void main(String[] args) {
        List<Stats.Sample> h = Arrays.asList(s(0, 50, false), s(10, 48, false), s(20, 48, true),
                s(50, 78, true), s(60, 77, false), s(200, 60, true), s(210, 70, true), s(300, 90, true));
        List<Stats.Session> x = Stats.sessions(h);
        check(x.size() == 2, "two sessions, the lone sample after a gap is dropped: " + x.size());
        check(x.get(0).start.level == 48 && x.get(0).end.level == 78 && x.get(0).peakTemp == 378, "first session");
        check(x.get(1).end.level == 70, "gap ends a session");
        check(Math.abs(Stats.ratePerHour(Arrays.asList(s(0, 80, false), s(30, 75, false))) + 10) < 1e-9, "drain");
        check(Math.abs(Stats.ratePerHour(h.subList(0, 4)) - 60) < 1e-9, "charge rate ignores unplugged samples");
        check(Double.isNaN(Stats.ratePerHour(new ArrayList<Stats.Sample>())), "empty");
        check(Double.isNaN(Stats.ratePerHour(h)), "too little recent data");
        check(Stats.Sample.parse("123,4") == null && Stats.Sample.parse("a,b,c,d,e,f") == null, "damaged lines");
        check(Stats.Sample.parse(h.get(3).toCsv()).level == 78, "round trip");
        System.out.println("StatsTest passed");
    }
}
