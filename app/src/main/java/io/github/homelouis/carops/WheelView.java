package io.github.homelouis.carops;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;

/** A steering wheel that turns with the real one, so that the driver sees at once whether the car's data is right. */
final class WheelView extends View {
    private final Look look;
    private final boolean still;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path spokes = new Path();
    private Shader glow;
    private float shown, goal;
    private boolean heard;
    private long before;

    WheelView(Context c, Look look, boolean still) {
        super(c);
        this.look = look;
        this.still = still;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    /** Degrees, right is positive. NaN while the car has not said. */
    void turn(float degrees) {
        boolean now = !Float.isNaN(degrees);
        float to = now ? degrees : 0;
        if (now == heard && to == goal) return;
        heard = now;
        goal = to;
        if (still) shown = goal;
        before = 0;
        invalidate();
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) { glow = null; }

    @Override protected void onDraw(Canvas c) {
        float x = getWidth() / 2f, y = getHeight() / 2f, r = Math.min(x, y) * .8f;
        if (r <= 0) return;
        long now = SystemClock.uptimeMillis();
        float dt = before == 0 ? .016f : Math.min(.05f, (now - before) / 1000f);
        before = now;
        shown += (goal - shown) * (1 - (float) Math.exp(-dt * 9)); // The car speaks about twice a second. This fills the gaps.
        if (Math.abs(goal - shown) < .2f) shown = goal;
        if (glow == null) glow = new RadialGradient(x, y, r * 1.2f, alpha(look.glow, look.dark ? .4f : .3f), alpha(look.glow, 0), Shader.TileMode.CLAMP);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFF000000);
        p.setShader(glow);
        c.drawCircle(x, y, r * 1.2f, p);
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        // How far it is turned, along the outside.
        p.setStrokeWidth(look.u * 4);
        p.setColor(alpha(look.dim, .25f));
        c.drawCircle(x, y, r * 1.14f, p);
        p.setColor(look.accent);
        float arc = Math.max(-360, Math.min(360, shown));
        if (heard && Math.abs(arc) > .5f) c.drawArc(x - r * 1.14f, y - r * 1.14f, x + r * 1.14f, y + r * 1.14f, -90, arc, false, p);
        int layer = c.saveLayerAlpha(0, 0, getWidth(), getHeight(), heard ? 255 : 90); // In one piece, so that the parts do not show through each other.
        c.rotate(shown, x, y);
        p.setColor(look.ink);
        p.setStrokeWidth(r * .15f);
        c.drawCircle(x, y, r * .9f, p);
        p.setStrokeCap(Paint.Cap.BUTT);
        p.setStrokeWidth(r * .17f);
        spokes.rewind();
        spokes.moveTo(x - r * .86f, y + r * .04f);
        spokes.quadTo(x, y - r * .06f, x + r * .86f, y + r * .04f);
        spokes.moveTo(x, y);
        spokes.lineTo(x, y + r * .86f);
        c.drawPath(spokes, p);
        p.setStyle(Paint.Style.FILL);
        c.drawCircle(x, y + r * .02f, r * .27f, p);
        if (heard) { // The mark at the top of the rim.
            p.setStyle(Paint.Style.STROKE);
            p.setColor(look.accent);
            p.setStrokeWidth(r * .15f);
            c.drawArc(x - r * .9f, y - r * .9f, x + r * .9f, y + r * .9f, -97, 14, false, p);
        }
        c.restoreToCount(layer);
        if (shown != goal) postInvalidateOnAnimation(); else before = 0;
    }

    private static int alpha(int color, float a) { return Math.round((color >>> 24) * a) << 24 | color & 0xFFFFFF; }
}
