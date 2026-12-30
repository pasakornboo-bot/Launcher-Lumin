package io.github.homelouis.carops;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;
import android.view.animation.LinearInterpolator;

import java.util.Locale;

/**
 * Speedometer, 0 to 180 km/h. Styles: "ticks", "metal" and "glow" are dials over 270 degrees, "line" is a straight one.
 * "Bare" shows only the figures, for lying straight on a picture.
 */
final class GaugeView extends View {
    static final int MAX = 180;
    private final Look look;
    private final boolean bare;
    private final String style;
    private final Bitmap face;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF arc = new RectF(-160, -160, 160, 160);
    private float shown;
    private int speed = -1;
    private boolean over, lowBattery;
    private String fuel, fuelUnit, trip, tripName, drive, rpm;
    private String warmKinds = "";
    private String[] warm;
    private android.graphics.drawable.Drawable[] icons;
    private ValueAnimator anim;

    GaugeView(Context c, Look look, boolean bare, String style) {
        super(c);
        this.look = look;
        this.bare = bare;
        this.style = style;
        face = !bare && style.equals("metal") ? BitmapFactory.decodeResource(getResources(), look.dark ? R.drawable.dial_dark : R.drawable.dial_light) : null;
        setSpeed(-1, false);
    }

    /** speed below zero means there is no GPS fix. */
    void setSpeed(int speed, boolean over) {
        setContentDescription(speed < 0 ? Lang.t("ยังไม่มีสัญญาณ GPS", "No GPS signal yet") : Lang.t("ความเร็ว ", "Speed ") + speed + Lang.t(" กิโลเมตรต่อชั่วโมง", " kilometres per hour"));
        if (speed == this.speed && over == this.over) return;
        this.speed = speed;
        this.over = over;
        if (anim != null) anim.cancel();
        anim = ValueAnimator.ofFloat(shown, Math.min(MAX, Math.max(0, speed)));
        anim.setDuration(700);
        anim.setInterpolator(new LinearInterpolator());
        anim.addUpdateListener(a -> { shown = (float) a.getAnimatedValue(); invalidate(); });
        anim.start();
        invalidate();
    }

    /** Average use in km/l, and a distance with its name. Below zero or null hides one. */
    void setCar(float average, String distance, String name) {
        fuel = average < 0 ? null : String.format(Locale.US, "%.1f", average);
        fuelUnit = null;
        lowBattery = false;
        trip = distance;
        tripName = name;
        invalidate();
    }

    /** EV battery percentage (0..100) and estimated remaining range in km. */
    void setEv(int batteryPct, float rangeKm) {
        fuel = batteryPct < 0 ? null : batteryPct + "%";
        fuelUnit = batteryPct >= 0 && batteryPct <= 20 ? Lang.t("แบตต่ำ!", "Low!") : Lang.t("แบต", "Battery");
        lowBattery = batteryPct >= 0 && batteryPct <= 20;
        trip = rangeKm < 0 ? null : String.format(Locale.US, "%.0f", rangeKm);
        tripName = Lang.t("วิ่งได้", "Range") + Lang.t(" กม.", " km");
        invalidate();
    }

    /** How long this drive has taken, or null. */
    void setDrive(String time) {
        drive = time == null ? null : Lang.t("ขับมา ", "Driving ") + time;
        invalidate();
    }

    /** Engine speed, and the three temperatures and volts that only the bare figures show. Null hides them. */
    void setEngine(String rpm, String kinds, String[] warm) {
        if (java.util.Objects.equals(rpm, this.rpm) && kinds.equals(warmKinds) && java.util.Arrays.equals(warm, this.warm)) return;
        this.rpm = rpm;
        this.warm = warm;
        warmKinds = kinds;
        invalidate();
    }

    /** Size of the driving time below a dial, and the height that the dial then needs. At 18 it stays readable on a small card. */
    private float driveSize() { return Math.max(21, 18 * look.u / Math.max(.01f, Math.min(getWidth() / 360f, getHeight() / 330f))); }
    /** Clear of the fuel and distance figures, whose names end at 118. */
    private float driveLine() { return (fuel == null && trip == null ? 120 : 129) + driveSize(); }
    /** The middle lies 170 below the top. */
    private float high() { return drive == null ? 292 : 170 + driveLine() + 8; }

    /** How far down the middle of the dial lies, 0 to 1. */
    float middle() { return face != null ? .5f : 170 / high(); }

    @Override protected void onDetachedFromWindow() {
        if (anim != null) anim.cancel();
        super.onDetachedFromWindow();
    }

    @Override protected void onDraw(Canvas c) {
        if (bare) { drawBare(c); return; }
        if (style.equals("line")) { drawLine(c); return; }
        if (face != null) { drawMetal(c); return; }
        float high = high(), s = Math.min(getWidth() / 360f, getHeight() / high);
        c.translate(getWidth() / 2f, (getHeight() - high * s) / 2 + 170 * s);
        c.scale(s, s);
        p.setTypeface(Look.face(getContext(), false));
        p.setTextAlign(Paint.Align.CENTER);

        if (drive != null) drawDrive(c, driveSize(), driveLine());
        if (!style.equals("glow")) {
            drawTicks(c);
            drawFigures(c, 104);
            return;
        }
        drawGlow(c);
        if (fuel == null && trip == null) { drawFigures(c, 112); return; }
        // No marks inside this ring, so the small figures can be larger.
        String f = fuel, t = trip;
        fuel = trip = null;
        c.save();
        c.translate(0, -26); // The engine speed goes with it.
        drawFigures(c, 104);
        c.restore();
        fuel = f;
        trip = t;
        boolean two = f != null && t != null;
        if (f != null) figure(c, two ? -52 : 0, f, fuelUnit != null ? fuelUnit : Lang.t("กม./ล.", "km/L"), 31, 19, 86);
        if (t != null) figure(c, two ? 44 : 0, t, tripName, 31, 19, 86);
    }

    private void drawDrive(Canvas c, float size, float y) {
        p.setStyle(Paint.Style.FILL);
        p.setTextSize(size);
        p.setColor(look.ink);
        c.drawText(drive, 0, y, p);
    }

    private void drawTicks(Canvas c) {
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(14);
        p.setColor(look.soft);
        p.setStrokeCap(Paint.Cap.ROUND);
        c.drawArc(arc, 135, 270, false, p);
        p.setStrokeCap(Paint.Cap.BUTT);
        p.setColor(over ? look.warn : look.accent);
        c.drawArc(arc, 135, shown * 1.5f, false, p);

        for (int v = 0; v <= MAX; v += 5) {
            boolean major = v % 20 == 0;
            c.save();
            c.rotate(v * 1.5f - 135);
            p.setColor(major ? look.ink : look.dim);
            p.setStrokeWidth(major ? 3 : 1.4f);
            c.drawLine(0, major ? -137 : -139.5f, 0, major ? -149 : -146.5f, p);
            c.restore();
        }
        c.save();
        c.rotate(shown * 1.5f - 135);
        p.setColor(look.ink);
        p.setStrokeWidth(6);
        p.setStrokeCap(Paint.Cap.ROUND);
        c.drawLine(0, -128, 0, -168, p);
        c.restore();

        p.setStyle(Paint.Style.FILL);
        p.setTextSize(18);
        p.setColor(look.dim);
        for (int v = 0; v <= MAX; v += 20) {
            double a = Math.toRadians(v * 1.5 - 225);
            c.drawText(String.valueOf(v), (float) Math.cos(a) * 117, (float) Math.sin(a) * 117 + 6, p);
        }
    }

    /** One ring of light that fills with speed, without marks. */
    private void drawGlow(Canvas c) {
        int light = over ? look.warn : look.accent;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(12);
        p.setColor(look.soft);
        c.drawArc(arc, 135, 270, false, p);
        float turn = Math.max(.5f, shown * 1.5f);
        light(c, light, 12, () -> c.drawArc(arc, 135, turn, false, p));
        double a = Math.toRadians(135 + turn);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFFFFFFFF);
        c.drawCircle((float) Math.cos(a) * 160, (float) Math.sin(a) * 160, 4, p);
    }

    /** Draws a stroke with a soft halo. */
    private void light(Canvas c, int color, float width, Runnable stroke) {
        int rgb = color & 0xFFFFFF;
        for (int i = 4; i > 0; i--) {
            p.setStrokeWidth(width + i * width * .55f);
            p.setColor((look.dark ? 26 : 16) << 24 | rgb);
            stroke.run();
        }
        p.setStrokeWidth(width);
        p.setColor(color);
        stroke.run();
    }

    /** A turned aluminium face with fine engraved marks. */
    private void drawMetal(Canvas c) {
        float s = Math.min(getWidth(), getHeight()) / 344f;
        c.translate(getWidth() / 2f, getHeight() / 2f);
        c.scale(s, s);
        RectF disc = new RectF(-170, -170, 170, 170), ring = new RectF(-154, -154, 154, 154);
        p.setStyle(Paint.Style.FILL);
        p.setFilterBitmap(true);
        p.setColor(0xFF000000);
        c.drawBitmap(face, null, disc, p);
        p.setTypeface(Look.face(getContext(), false));
        p.setTextAlign(Paint.Align.CENTER);
        for (int v = 0; v <= MAX; v += 5) {
            boolean major = v % 20 == 0;
            c.save();
            c.rotate(v * 1.5f - 135);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.BUTT);
            p.setColor(major ? look.ink : look.dim);
            p.setStrokeWidth(major ? 2.6f : 1.2f);
            c.drawLine(0, major ? -130 : -137, 0, -145, p);
            c.restore();
            if (!major) continue;
            double a = Math.toRadians(v * 1.5 - 225);
            p.setStyle(Paint.Style.FILL);
            p.setTextSize(17);
            c.drawText(String.valueOf(v), (float) Math.cos(a) * 111, (float) Math.sin(a) * 111 + 6, p);
        }
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.BUTT);
        light(c, over ? look.warn : look.accent, 5, () -> c.drawArc(ring, 135, shown * 1.5f, false, p));
        c.save();
        c.rotate(shown * 1.5f - 135);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(5);
        p.setColor(over ? look.warn : look.ink);
        c.drawLine(0, -126, 0, -158, p);
        c.restore();
        p.setStyle(Paint.Style.FILL);
        drawFigures(c, 96);
        if (drive != null) drawDrive(c, 18, fuel == null && trip == null ? 144 : 147);
    }

    /** Large figures over one straight line of light. */
    private void drawLine(Canvas c) {
        float w = getWidth(), h = getHeight(), u = look.u, n = Math.min(h * .62f, w * .40f);
        if (rpm != null) n = Math.min(n, (h * .61f - 36 * u) / .72f); // Clear of the line above.
        String s = speed < 0 ? "--" : String.valueOf(speed), unit = speed < 0 ? Lang.t("รอ GPS", "No GPS") : Lang.t("กม./ชม.", "km/h");
        float left = 14 * u, right = w - 14 * u, y = h * .72f;
        p.setStyle(Paint.Style.FILL);
        p.setTypeface(Look.face(getContext(), false));
        p.setTextAlign(Paint.Align.LEFT);
        p.setTextSize(n);
        p.setColor(over ? look.warn : look.ink);
        c.drawText(s, left - n * .05f, y - h * .11f, p);
        p.setTextAlign(Paint.Align.RIGHT);
        p.setTextSize(Math.max(20 * u, n * .17f));
        p.setColor(look.dim);
        c.drawText(unit, right, y - h * .11f, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(5 * u);
        p.setColor(look.soft);
        c.drawLine(left, y, right, y, p);
        float at = left + (right - left) * Math.max(.004f, shown / MAX);
        light(c, over ? look.warn : look.accent, 5 * u, () -> c.drawLine(left, y, at, y, p));
        p.setStyle(Paint.Style.FILL);
        p.setTextSize(18 * u);
        if (drive != null) { // Above the figures, for the space below them is taken.
            p.setTextAlign(Paint.Align.LEFT);
            p.setColor(look.ink);
            c.drawText(drive, left, 20 * u, p);
        }
        if (rpm != null) {
            p.setTextAlign(Paint.Align.RIGHT);
            p.setColor(look.ink);
            c.drawText(rpm + turns(), right, 20 * u, p);
        }
        p.setColor(look.dim);
        float under = Math.min(h - 6 * u, y + 34 * u);
        if (fuel == null && trip == null) {
            for (int v = 0; v <= MAX; v += 60) {
                p.setTextAlign(v == 0 ? Paint.Align.LEFT : v == MAX ? Paint.Align.RIGHT : Paint.Align.CENTER);
                c.drawText(String.valueOf(v), left + (right - left) * v / MAX, under, p);
            }
            return;
        }
        p.setColor(look.ink);
        String one = fuel == null ? "" : fuel + " " + (fuelUnit != null ? fuelUnit : Lang.t("กม./ล.", "km/L")), two = trip == null ? "" : tripName.replace(Lang.t(" กม.", " km"), "") + " " + trip + Lang.t(" กม.", " km");
        float wide = p.measureText(one) + p.measureText(two) + 14 * u;
        if (wide > right - left) p.setTextSize(p.getTextSize() * (right - left) / wide); // A narrow card with a long distance.
        p.setTextAlign(Paint.Align.LEFT);
        c.drawText(one, left, under, p);
        p.setTextAlign(Paint.Align.RIGHT);
        c.drawText(two, right, under, p);
    }

    private static String turns() { return Lang.t(" รอบ", " rpm"); }

    private void drawFigures(Canvas c, float size) {
        p.setStyle(Paint.Style.FILL);
        p.setTextAlign(Paint.Align.CENTER);
        p.setColor(look.dim);
        p.setTextSize(20);
        c.drawText(speed < 0 ? Lang.t("รอ GPS", "No GPS") : Lang.t("กม./ชม.", "km/h"), 0, 68, p);
        p.setTextSize(size);
        p.setColor(over ? look.warn : look.ink);
        c.drawText(speed < 0 ? "--" : String.valueOf(speed), 0, 34, p);
        if (rpm != null) { // At least 18 units on the screen, but clear of the numbers around it.
            float s = Math.min(getWidth() / 360f, getHeight() / 330f), most = style.equals("glow") ? 190 : 112;
            p.setTextSize(Math.max(22, 18 * look.u / Math.max(.01f, s)));
            p.setTextSize(p.getTextSize() * Math.min(1, most / p.measureText("8,888" + turns())));
            p.setColor(look.ink);
            c.drawText(rpm + turns(), 0, 34 - size * .72f - 14, p);
        }
        boolean both = fuel != null && trip != null;
        if (fuel != null) figure(c, both ? -42 : 0, fuel, fuelUnit != null ? fuelUnit : Lang.t("กม./ล.", "km/L"));
        if (trip != null) figure(c, both ? 27 : 0, trip, tripName);
    }

    private void drawBare(Canvas c) {
        boolean words = fuel != null || trip != null || drive != null, info = words || warm != null;
        float w = getWidth(), h = getHeight(), high = (words && warm != null ? 72 : 38) * look.u, n = Math.min(h * .72f, w * .42f);
        if (warm != null) n = Math.min(n, (h - high - 13 * look.u) / .76f); // Two lines below, and the speed stays clear of what is above it.
        float small = Math.max(20 * look.u, n * .17f), mid = w / 2;
        float base = info ? (h + 38 * look.u - high) * .5f + n * .24f : h / 2 + n * .36f, y = Math.min(h - high - 2 * look.u, base + n * .12f);
        if (info) base = Math.min(base, y - 11 * look.u); // On a low screen the line below must not touch the speed.
        String s = speed < 0 ? "--" : String.valueOf(speed), unit = speed < 0 ? Lang.t("รอ GPS", "No GPS") : Lang.t("กม./ชม.", "km/h");
        p.setStyle(Paint.Style.FILL);
        p.setTypeface(Look.face(getContext(), true));
        p.setTextAlign(Paint.Align.LEFT);
        p.setShadowLayer(16 * look.u, 0, 2 * look.u, look.shade);
        p.setTextSize(small);
        float uw = Math.max(p.measureText(unit), rpm == null ? 0 : p.measureText("8,888" + turns()));
        p.setTextSize(n);
        float sw = p.measureText(s), x = mid - (sw + uw + n * .1f) / 2;
        p.setColor(over ? look.warn : look.ink);
        c.drawText(s, x, base, p);
        p.setTextSize(small);
        p.setColor(look.ink);
        c.drawText(unit, x + sw + n * .1f, base, p);
        if (rpm != null) c.drawText(rpm + turns(), x + sw + n * .1f, base - small * 1.5f, p);
        p.clearShadowLayer();
        if (!info) return;
        String line = (fuel == null ? "" : fuel + " " + (fuelUnit != null ? fuelUnit : Lang.t("กม./ล.", "km/L"))) + (fuel != null && trip != null ? "     " : "") + (trip == null ? "" : tripName.replace(Lang.t(" กม.", " km"), "") + " " + trip + Lang.t(" กม.", " km"));
        if (drive != null) line = drive + (line.isEmpty() ? "" : "     " + line);
        p.setTypeface(Look.face(getContext(), false));
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(21 * look.u);
        float wide = p.measureText(line), most = w - 64 * look.u;
        if (wide > most) p.setTextSize(p.getTextSize() * most / wide);
        float lw = Math.min(wide, most) / 2 + 20 * look.u;
        float size = p.getTextSize();
        if (warm != null) lw = Math.max(words ? lw : 0, EngineRow.width(p, look, warm) / 2 + 20 * look.u);
        lw = Math.min(lw, w / 2);
        p.setColor(look.veil);
        c.drawRoundRect(mid - lw, y, mid + lw, y + high, 14 * look.u, 14 * look.u, p);
        p.setColor(look.ink);
        p.setTextSize(size);
        if (words) c.drawText(line, mid, y + 26.5f * look.u, p);
        if (warm == null) return;
        if (icons == null) icons = EngineRow.icons(getContext(), look);
        EngineRow.draw(c, p, look, icons, warmKinds, warm, mid, y + high - (words ? 20 : 19) * look.u, w - 40 * look.u);
    }

    private void figure(Canvas c, float x, String value, String name) { figure(c, x, value, name, 21, 12, 101); }

    private void figure(Canvas c, float x, String value, String name, float size, float small, float y) {
        p.setTextSize(value.length() > 5 ? size * .85f : size);
        p.setColor(look.ink);
        c.drawText(value, x, y, p);
        p.setTextSize(small);
        p.setColor(look.dim);
        c.drawText(name, x, y + small + 4, p);
    }
}
