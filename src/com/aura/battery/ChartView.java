package com.aura.battery;

import android.content.Context;
import android.graphics.*;
import android.view.View;
import java.util.List;

/** Battery level over the last 24 hours. Gaps in recording are left blank. */
final class ChartView extends View {
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG), text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private List<Stats.Sample> samples;

    ChartView(Context c) { super(c); }

    void set(List<Stats.Sample> s) {
        samples = s;
        setContentDescription("Chart of battery level over the last 24 hours");
        invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        float d = getResources().getDisplayMetrics().density, left = 34 * d, top = 6 * d;
        float w = getWidth() - left - 4 * d, h = getHeight() - top - 20 * d;
        text.setColor(0xFF93A1AD);
        text.setTextSize(11 * getResources().getDisplayMetrics().scaledDensity);
        line.setStrokeWidth(d);
        line.setColor(0xFF2A333C);
        for (int pct = 0; pct <= 100; pct += 25) {
            float y = top + h - h * pct / 100;
            canvas.drawLine(left, y, left + w, y, line);
            if (pct % 50 == 0) canvas.drawText(pct + "%", 0, y + 4 * d, text);
        }
        canvas.drawText("24 h ago", left, getHeight() - 4 * d, text);
        canvas.drawText("now", left + w - text.measureText("now"), getHeight() - 4 * d, text);
        if (samples == null) return;

        long now = System.currentTimeMillis(), from = now - 24 * 3600000L;
        line.setStrokeWidth(2.5f * d);
        Stats.Sample prev = null;
        for (Stats.Sample s : samples) {
            if (s.time < from) continue;
            float x = left + w * (s.time - from) / (now - from), y = top + h - h * s.level / 100;
            line.setColor(s.plugged ? 0xFFDCC6A0 : 0xFF39C6A3);
            if (prev != null && s.time - prev.time <= Stats.MAX_GAP) {
                canvas.drawLine(left + w * (prev.time - from) / (now - from), top + h - h * prev.level / 100, x, y, line);
            } else canvas.drawCircle(x, y, 2 * d, line);
            prev = s;
        }
    }
}
