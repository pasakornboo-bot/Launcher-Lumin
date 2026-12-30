package io.github.homelouis.carops;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.view.View;

/** The moving picture beside each question of the first start. Drawn in a square of 500 units, centred in the view. */
final class GuideArt extends View {
    private static final RectF SCREEN = new RectF(50, 135, 450, 365);

    private final Look look;
    private final String kind;
    private final boolean still;
    private final long born, doneAt;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path(), piece = new Path();
    private final PathMeasure measure = new PathMeasure();
    private final float[] at = new float[2], tan = new float[2];
    private final RectF r = new RectF();

    /** born and doneAt are in uptimeMillis, so that a rebuild of the page goes on where the picture was. doneAt 0 means not done. */
    GuideArt(Context c, Look look, String kind, boolean still, long born, long doneAt) {
        super(c);
        this.look = look;
        this.kind = kind;
        this.still = still;
        this.born = born;
        this.doneAt = doneAt;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    @Override protected void onDraw(Canvas c) {
        long now = SystemClock.uptimeMillis();
        float t = still ? 3.4f : (now - born) / 1000f, done = doneAt == 0 ? 0 : still ? 1 : Math.min(1, (now - doneAt) / 700f);
        float s = Math.min(getWidth(), getHeight()) / 500f;
        c.save();
        c.translate(getWidth() / 2f - 250 * s, getHeight() / 2f - 250 * s);
        c.scale(s, s);
        glow(c, t);
        boolean end = kind.equals("end");
        if (done > 0 && !end) c.saveLayerAlpha(-300, -300, 800, 800, Math.round(255 * (1 - .78f * ease(done * 2))));
        switch (kind) {
            case "hello": hello(c, t); break;
            case "home": home(c, t); break;
            case "place": place(c, t); break;
            case "map": map(c, t); break;
            case "window": window(c, t); break;
            case "music": music(c, t); break;
            case "access": access(c, t); break;
            default:
        }
        if (done > 0 && !end) c.restore();
        if (end) check(c, span(t, .1f, 1), t);
        else if (done > 0) check(c, done, 9);
        c.restore();
        if (!still && isShown()) postInvalidateOnAnimation();
    }

    @Override public void onVisibilityAggregated(boolean shown) {
        super.onVisibilityAggregated(shown);
        if (shown) invalidate();
    }

    // ---- The pictures ----

    /** A light runs around a dial with the logo in the middle. */
    private void hello(Canvas c, float t) {
        int n = 72;
        for (int i = 0; i < n; i++) {
            float in = span(t, i * .012f, i * .012f + .5f), behind = ((t * .22f - i / (float) n) % 1 + 1) % 1, lit = Math.max(0, 1 - behind * 2.6f);
            double a = Math.toRadians(i * 360f / n - 90);
            float far = 196, near = far - (i % 6 == 0 ? 26 : 15) * in;
            stroke(blend(look.line, look.accent, lit), i % 6 == 0 ? 5 : 3);
            p.setAlpha(Math.round(p.getAlpha() * in));
            c.drawLine(250 + far * (float) Math.cos(a), 250 + far * (float) Math.sin(a), 250 + near * (float) Math.cos(a), 250 + near * (float) Math.sin(a), p);
        }
        float in = pop(span(t, .15f, .9f));
        Drawable logo = getContext().getDrawable(R.drawable.ic_launcher);
        int half = Math.round(92 * in);
        logo.setBounds(250 - half, 250 - half, 250 + half, 250 + half);
        logo.draw(c);
    }

    /** The unit's own page of apps makes room for CarOps. */
    private void home(Canvas c, float t) {
        float l = t % 6, in = l < 5.4f ? ease(span(l, 1.1f, 2.1f)) : 1 - ease(span(l, 5.4f, 6)), old = 1 - span(in, 0, .5f);
        screen(c);
        for (int i = 0; i < 10 && old > 0; i++) {
            float x = 98 + (i % 5) * 76, y = 212 + (i / 5) * 82, half = 23 * (.7f + .3f * old);
            fill(alpha(look.dim, .42f * old));
            c.drawRoundRect(x - half, y - half, x + half, y + half, 12, 12, p);
        }
        cards(c, in, true);
        // The start button of the car.
        float push = l < 1.1f ? (float) Math.sin(Math.PI * span(l, .5f, 1.1f)) : 0;
        fill(alpha(look.accent, .16f + .5f * push));
        c.drawCircle(250, 428, 26 - 4 * push, p);
        stroke(look.accent, 5);
        r.set(239, 417, 261, 439);
        c.drawArc(r, -60, 300, false, p);
        c.drawLine(250, 412, 250, 426, p);
    }

    /** A pin falls on the streets and sends out rings. */
    private void place(Canvas c, float t) {
        r.set(60, 60, 440, 440);
        streets(c, new RectF(r), 40, .8f);
        float fall = pop(span(t, .2f, .9f)), l = Math.max(0, t - .7f);
        for (int i = 0; i < 3 && l > 0; i++) {
            float w = l / 2.7f - i / 3f;
            if (w < 0) continue;
            w %= 1;
            stroke(alpha(look.accent, .75f * (1 - w)), 4);
            c.drawOval(250 - 150 * w, 318 - 52 * w, 250 + 150 * w, 318 + 52 * w, p);
        }
        float y = 318 - 170 * (1 - fall) - 5 * (float) Math.sin(l * 2.2f);
        fill(alpha(look.accent, Math.min(1, span(t, .2f, .45f))));
        path.reset();
        path.moveTo(250, y);
        path.cubicTo(238, y - 44, 186, y - 66, 186, y - 116);
        path.arcTo(186, y - 180, 314, y - 52, 180, 180, false);
        path.cubicTo(314, y - 66, 262, y - 44, 250, y);
        c.drawPath(path, p);
        fill(look.onAccent);
        c.drawCircle(250, y - 116, 25, p);
    }

    /** A route draws itself and the car follows it. */
    private void map(Canvas c, float t) {
        RectF all = new RectF(60, 60, 440, 440);
        streets(c, all, 40, .8f);
        float l = t % 5.2f, out = 1 - span(l, 4.8f, 5.2f);
        route(all);
        float len = measure.getLength(), line = ease(span(l, .2f, 1.7f)), car = ease(span(l, 1.5f, 4.3f));
        piece.reset();
        measure.getSegment(len * car, len * line, piece, true);
        stroke(alpha(look.accent, out), 15);
        c.drawPath(piece, p);
        measure.getPosTan(len * line, at, tan);
        fill(alpha(look.accent, out));
        c.drawCircle(at[0], at[1], 15, p);
        fill(alpha(look.onAccent, out));
        c.drawCircle(at[0], at[1], 6, p);
        measure.getPosTan(len * car, at, tan);
        arrow(c, 27, out);
    }

    /** The full map becomes a window in its card. */
    private void window(Canvas c, float t) {
        screen(c);
        cards(c, 1, false);
        float l = t % 5, in = l < 4.4f ? ease(span(l, .9f, 1.9f)) : 1 - ease(span(l, 4.4f, 5));
        r.set(mix(SCREEN.left + 7, 66, in), mix(SCREEN.top + 7, 151, in), mix(SCREEN.right - 7, 246, in), mix(SCREEN.bottom - 7, 293, in));
        RectF win = new RectF(r);
        fill(look.dark ? 0xFF1C2A36 : 0xFFE3EEF6);
        c.drawRoundRect(win, 14, 14, p);
        streets(c, win, 14, 1);
        route(win);
        stroke(look.accent, mix(11, 7, in));
        c.drawPath(path, p);
        measure.getPosTan(measure.getLength() * ((t * .11f) % 1), at, tan);
        arrow(c, mix(21, 14, in), 1);
        stroke(alpha(look.accent, .9f), 3);
        c.drawRoundRect(win, 14, 14, p);
    }

    /** A cover over sound bars. */
    private void music(Canvas c, float t) {
        float in = pop(span(t, .05f, .75f)), beat = 1 + .02f * (float) Math.sin(t * 5.2f), half = 82 * in * beat;
        fill(look.accent);
        c.drawRoundRect(250 - half, 178 - half, 250 + half, 178 + half, 34, 34, p);
        icon(c, R.drawable.ic_music, 250, 178, 46 * in * beat, look.onAccent);
        int n = 13;
        for (int i = 0; i < n; i++) {
            float middle = 1 - Math.abs(i - 6) / 8.5f, x = 250 + (i - 6) * 27;
            float h = 9 + 54 * middle * (.5f + .5f * (float) (Math.sin(t * 4.1f + i * .9f) * .6f + Math.sin(t * 6.7f - i * 1.7f) * .4f)) * span(t, .2f + i * .03f, .8f + i * .03f);
            fill(blend(look.line, look.accent, middle));
            c.drawRoundRect(x - 7, 368 - h, x + 7, 368 + h, 7, 7, p);
        }
    }

    /** The switch goes on and the buttons of the player light up. */
    private void access(Canvas c, float t) {
        float l = t % 5.4f, on = l < 5 ? ease(span(l, 1.1f, 1.5f)) : 1 - span(l, 5, 5.4f), run = on * span(l, 1.5f, 5);
        // The switch.
        fill(blend(alpha(look.dim, .35f), look.accent, on));
        c.drawRoundRect(196, 78, 304, 136, 29, 29, p);
        fill(0xFFFFFFFF);
        c.drawCircle(225 + 50 * on, 107, 23, p);
        // The player.
        fill(alpha(look.ink, look.dark ? .08f : .07f));
        c.drawRoundRect(75, 176, 425, 416, 32, 32, p);
        fill(blend(alpha(look.dim, .35f), look.accent, on));
        c.drawRoundRect(103, 204, 185, 286, 20, 20, p);
        icon(c, R.drawable.ic_music, 144, 245, 22, look.onAccent);
        fill(blend(alpha(look.dim, .35f), look.ink, on));
        c.drawRoundRect(208, 219, 208 + 150 * mix(.6f, 1, on), 235, 8, 8, p);
        fill(alpha(look.dim, .35f + .35f * on));
        c.drawRoundRect(208, 253, 208 + 96 * mix(.6f, 1, on), 265, 6, 6, p);
        fill(alpha(look.dim, .3f));
        c.drawRoundRect(103, 310, 397, 318, 4, 4, p);
        fill(look.accent);
        if (run > 0) c.drawRoundRect(103, 310, 103 + 294 * Math.max(.03f, run * .8f), 318, 4, 4, p);
        int ink = blend(alpha(look.dim, .5f), look.ink, on);
        icon(c, R.drawable.ic_prev, 176, 366, 19, ink);
        icon(c, on > .5f ? R.drawable.ic_pause : R.drawable.ic_play, 250, 366, 25, ink);
        icon(c, R.drawable.ic_next, 324, 366, 19, ink);
    }

    private void check(Canvas c, float in, float t) {
        float ring = ease(span(in, 0, .6f)), wave = span(t, .7f, 1.7f);
        if (wave > 0 && wave < 1) { stroke(alpha(look.accent, .5f * (1 - wave)), 5); c.drawCircle(250, 250, 104 + 90 * ease(wave), p); }
        fill(alpha(look.accent, ring));
        c.drawCircle(250, 250, 104 * pop(span(in, 0, .75f)), p);
        path.reset();
        path.moveTo(204, 253);
        path.lineTo(238, 287);
        path.lineTo(299, 219);
        measure.setPath(path, false);
        piece.reset();
        measure.getSegment(0, measure.getLength() * ease(span(in, .4f, 1)), piece, true);
        stroke(look.onAccent, 17);
        if (in > .4f) c.drawPath(piece, p);
    }

    // ---- Parts ----

    private void glow(Canvas c, float t) {
        float x = 250 + 70 * (float) Math.sin(t * .5f), y = 235 + 45 * (float) Math.cos(t * .37f);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFF000000);
        p.setShader(new RadialGradient(x, y, 330, alpha(look.glow, look.dark ? .42f : .34f), alpha(look.glow, 0), Shader.TileMode.CLAMP));
        c.drawCircle(x, y, 330, p);
        p.setShader(null);
    }

    private void screen(Canvas c) {
        fill(look.dark ? 0xFF14181C : 0xFFF7FAFC);
        c.drawRoundRect(SCREEN, 26, 26, p);
        stroke(look.line, 4);
        c.drawRoundRect(SCREEN, 26, 26, p);
    }

    /** CarOps in small: the map, the speed and the app bar. */
    private void cards(Canvas c, float in, boolean withMap) {
        card(c, 66, 151, 246, 293, span(in, 0, .7f));
        if (withMap && in > .4f) {
            RectF card = new RectF(66, 151, 246, 293);
            route(card);
            piece.reset();
            measure.getSegment(0, measure.getLength() * ease(span(in, .5f, 1)), piece, true);
            stroke(look.accent, 7);
            c.drawPath(piece, p);
        }
        float two = span(in, .15f, .85f);
        card(c, 258, 151, 434, 293, two);
        r.set(300, 180, 392, 272);
        stroke(alpha(look.dim, .3f * two), 9);
        c.drawArc(r, 140, 260, false, p);
        stroke(alpha(look.accent, two), 9);
        c.drawArc(r, 140, 260 * .62f * ease(span(in, .4f, 1)), false, p);
        float three = span(in, .3f, 1);
        card(c, 66, 305, 434, 349, three);
        for (int i = 0; i < 6; i++) {
            fill(i == 0 ? alpha(look.accent, three) : alpha(look.dim, .6f * three));
            c.drawRoundRect(94 + i * 58 - 9, 318 + 24 * (1 - three), 94 + i * 58 + 9, 336 + 24 * (1 - three), 6, 6, p);
        }
    }

    private void card(Canvas c, float l, float t, float right, float b, float in) {
        float down = 24 * (1 - ease(in));
        fill(alpha(look.ink, (look.dark ? .11f : .08f) * in));
        c.drawRoundRect(l, t + down, right, b + down, 14, 14, p);
    }

    private void streets(Canvas c, RectF in, float corner, float strong) {
        c.save();
        piece.reset();
        piece.addRoundRect(in, corner, corner, Path.Direction.CW);
        c.clipPath(piece);
        fill(alpha(look.ink, look.dark ? .06f : .05f));
        c.drawRect(in, p);
        float w = in.width(), h = in.height();
        stroke(alpha(look.dark ? 0xFFFFFFFF : 0xFF5B7486, (look.dark ? .13f : .22f) * strong), Math.min(w, h) * .034f);
        for (float x : new float[]{.14f, .46f, .8f}) c.drawLine(in.left + w * x, in.top - 20, in.left + w * x, in.bottom + 20, p);
        for (float y : new float[]{.2f, .58f, .88f}) c.drawLine(in.left - 20, in.top + h * y, in.right + 20, in.top + h * y, p);
        c.drawLine(in.left - 20, in.top + h * .38f, in.right + 20, in.top + h * .02f, p);
        c.restore();
    }

    /** Leaves the way along the streets in path and measure. */
    private void route(RectF in) {
        float[][] way = {{.14f, .8f}, {.14f, .58f}, {.46f, .58f}, {.46f, .2f}, {.8f, .2f}, {.8f, .42f}};
        float w = in.width(), h = in.height(), bend = Math.min(w, h) * .07f;
        path.reset();
        path.moveTo(in.left + w * way[0][0], in.top + h * way[0][1]);
        for (int i = 1; i < way.length; i++) {
            float x = in.left + w * way[i][0], y = in.top + h * way[i][1];
            if (i == way.length - 1) { path.lineTo(x, y); break; }
            float fx = in.left + w * way[i - 1][0], fy = in.top + h * way[i - 1][1], nx = in.left + w * way[i + 1][0], ny = in.top + h * way[i + 1][1];
            path.lineTo(x - bend * Math.signum(x - fx), y - bend * Math.signum(y - fy));
            path.quadTo(x, y, x + bend * Math.signum(nx - x), y + bend * Math.signum(ny - y));
        }
        measure.setPath(path, false);
    }

    /** The driver's own mark, at at[] and pointing along tan[]. */
    private void arrow(Canvas c, float size, float shown) {
        c.save();
        c.translate(at[0], at[1]);
        c.rotate((float) Math.toDegrees(Math.atan2(tan[1], tan[0])) + 90);
        fill(alpha(look.dark ? 0xFFFFFFFF : 0xFF0E1317, shown));
        c.drawCircle(0, 0, size, p);
        fill(alpha(look.dark ? 0xFF0E6CB4 : 0xFFFFFFFF, shown));
        piece.reset();
        piece.moveTo(0, -size * .62f);
        piece.lineTo(size * .46f, size * .48f);
        piece.lineTo(0, size * .22f);
        piece.lineTo(-size * .46f, size * .48f);
        piece.close();
        c.drawPath(piece, p);
        c.restore();
    }

    private void icon(Canvas c, int res, float x, float y, float half, int color) {
        Drawable d = getContext().getDrawable(res).mutate();
        d.setTint(color);
        d.setBounds(Math.round(x - half), Math.round(y - half), Math.round(x + half), Math.round(y + half));
        d.draw(c);
    }

    private void fill(int color) { p.setStyle(Paint.Style.FILL); p.setColor(color); }

    private void stroke(int color, float width) {
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setStrokeWidth(width);
        p.setColor(color);
    }

    // ---- Sums ----

    private static float span(float t, float from, float to) { return Math.max(0, Math.min(1, (t - from) / (to - from))); }
    private static float ease(float t) { t = Math.max(0, Math.min(1, t)); return t * t * (3 - 2 * t); }
    /** Goes a little too far and comes back. */
    private static float pop(float t) { float u = t - 1; return t <= 0 ? 0 : 1 + 2.4f * u * u * u + 1.4f * u * u; }
    private static float mix(float a, float b, float t) { return a + (b - a) * t; }
    private static int alpha(int color, float a) { return Math.round((color >>> 24) * Math.max(0, Math.min(1, a))) << 24 | color & 0xFFFFFF; }

    private static int blend(int a, int b, float t) {
        int out = 0;
        for (int s = 0; s < 32; s += 8) out |= Math.round(mix(a >>> s & 255, b >>> s & 255, t)) << s;
        return out;
    }
}
