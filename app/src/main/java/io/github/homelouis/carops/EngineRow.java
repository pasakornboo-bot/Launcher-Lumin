package io.github.homelouis.carops;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.view.View;

/** Up to three values from the OBD2 adapter in one quiet line. On a narrow card it moves together first, and only then gets smaller. */
final class EngineRow extends View {
    /** Coolant, gearbox, volts, engine oil, charge and temperature of the drive battery: the letters of Obd. */
    static final String KINDS = "CGVLST";
    private static final int[] ICONS = {R.drawable.ic_coolant, R.drawable.ic_gearbox, R.drawable.ic_battery, R.drawable.ic_oil, R.drawable.ic_charge, R.drawable.ic_pack};
    static final float TEXT = 21, SIDE = 24, NEAR = 7, APART = 24;
    private final Look look;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Drawable[] icons;
    private String kinds = "";
    private String[] values;

    EngineRow(Context c, Look look) {
        super(c);
        this.look = look;
        icons = icons(c, look);
        p.setTypeface(Look.face(c, false));
    }

    static Drawable[] icons(Context c, Look look) {
        Drawable[] d = new Drawable[ICONS.length];
        for (int i = 0; i < d.length; i++) { d[i] = c.getDrawable(ICONS[i]).mutate(); d[i].setTint(look.dim); }
        return d;
    }

    /** One letter of KINDS for each value. */
    void set(String kinds, String[] values) {
        if (kinds.equals(this.kinds) && java.util.Arrays.equals(values, this.values)) return;
        this.kinds = kinds;
        this.values = values;
        invalidate();
    }

    @Override protected void onDraw(Canvas c) {
        if (values != null) draw(c, p, look, icons, kinds, values, getWidth() / 2f, getHeight() / 2f, getWidth());
    }

    static float width(Paint p, Look look, String[] values) { return width(p, look.u, values, APART); }

    private static float width(Paint p, float u, String[] values, float apart) {
        p.setTextSize(TEXT * u);
        float w = apart * u * (values.length - 1);
        for (String s : values) w += (SIDE + NEAR) * u + p.measureText(s);
        return w;
    }

    /** Around the given middle. */
    static void draw(Canvas c, Paint p, Look look, Drawable[] icons, String kinds, String[] values, float x, float y, float most) {
        float u = look.u, apart = APART, w = width(p, u, values, apart);
        if (w > most) w = width(p, u, values, apart = 11);
        if (w > most) { u *= most / w; w = most; }
        p.setTextSize(TEXT * u);
        p.setTextAlign(Paint.Align.LEFT);
        p.setColor(look.ink);
        float at = x - w / 2, side = SIDE * u;
        for (int i = 0; i < values.length; i++) {
            Drawable icon = icons[KINDS.indexOf(kinds.charAt(i))];
            icon.setBounds(Math.round(at), Math.round(y - side / 2), Math.round(at + side), Math.round(y + side / 2));
            icon.draw(c);
            at += side + NEAR * u;
            c.drawText(values[i], at, y + 7.5f * u, p);
            at += p.measureText(values[i]) + apart * u;
        }
    }
}
