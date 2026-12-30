package io.github.homelouis.carops;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.os.SystemClock;
import android.view.View;

/** The sky over the car: north is up, the rim is the horizon. A beam goes round, and each satellite lights up as it passes. */
final class SkyView extends View {
    private final Look look;
    private final GpsCheck gps;
    private final boolean still;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Shader beam, glow;

    SkyView(Context c, Look look, GpsCheck gps, boolean still) {
        super(c);
        this.look = look;
        this.gps = gps;
        this.still = still;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) { beam = glow = null; }

    @Override protected void onDraw(Canvas c) {
        float x = getWidth() / 2f, y = getHeight() / 2f, r = Math.min(x, y) * .86f, at = still ? 0 : SystemClock.uptimeMillis() % 4000 / 4000f * 360;
        if (r <= 0) return;
        if (beam == null) {
            beam = new SweepGradient(x, y, new int[]{alpha(look.accent, 0), alpha(look.accent, 0), alpha(look.accent, .42f)}, new float[]{0, .7f, 1});
            glow = new RadialGradient(x, y, r * 1.15f, alpha(look.glow, look.dark ? .4f : .3f), alpha(look.glow, 0), Shader.TileMode.CLAMP);
        }
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFF000000);
        p.setShader(glow);
        c.drawCircle(x, y, r * 1.15f, p);
        if (!still) {
            p.setShader(beam);
            c.save();
            c.rotate(at, x, y);
            c.drawCircle(x, y, r, p);
            c.restore();
        }
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(look.u * 2);
        for (int i = 1; i <= 3; i++) {
            p.setColor(alpha(look.dim, i == 3 ? .55f : .25f));
            c.drawCircle(x, y, r * i / 3, p);
        }
        p.setColor(alpha(look.dim, .2f));
        c.drawLine(x - r, y, x + r, y, p);
        c.drawLine(x, y - r, x, y + r, p);
        for (float[] s : gps.sky) {
            double a = Math.toRadians(s[0] - 90);
            float far = r * (90 - Math.max(0, Math.min(90, s[1]))) / 90, sx = x + far * (float) Math.cos(a), sy = y + far * (float) Math.sin(a);
            float behind = ((at - (s[0] - 90)) % 360 + 360) % 360, lit = still ? 0 : Math.max(0, 1 - behind / 90), size = look.u * (6 + Math.min(45, s[2]) * .13f);
            int color = s[3] == 1 ? look.accent : look.dim;
            p.setStyle(Paint.Style.FILL);
            if (lit > 0) { p.setColor(alpha(color, .35f * lit)); c.drawCircle(sx, sy, size * (1.4f + 1.2f * (1 - lit)), p); }
            p.setColor(s[3] == 1 ? color : alpha(color, .75f));
            c.drawCircle(sx, sy, size, p);
        }
        p.setStyle(Paint.Style.FILL);
        p.setColor(look.ink);
        c.drawCircle(x, y, look.u * 6, p);
        if (still) postInvalidateDelayed(1000); else if (isShown()) postInvalidateOnAnimation();
    }

    private static int alpha(int color, float a) { return Math.round((color >>> 24) * a) << 24 | color & 0xFFFFFF; }
}
