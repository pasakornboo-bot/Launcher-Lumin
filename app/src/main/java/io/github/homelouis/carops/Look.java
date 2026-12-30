package io.github.homelouis.carops;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.fonts.Font;
import android.graphics.fonts.FontFamily;
import android.os.Build;

import java.io.IOException;

/** Colours, type and scale. Sizes are in design units: the screen is 1250 units wide and at least 696 high, or longer. An upright home screen is 800 wide. */
final class Look {
    private static Typeface medium, bold;

    final float u;
    final boolean dark, home;
    final int ink, dim, accent, onAccent, soft, warn, sheet, line, edge, edge2, ring, glow, shade, veil;
    private final int glassRgb;
    int glassLevel;

    /** Upright, like the screens that stand in the middle of the dashboard. */
    static boolean tall(int w, int h) { return w < h * .82f; }

    /** Pixels in one design unit on the home screen. */
    static float unit(int w, int h) { return tall(w, h) ? w / 800f : Math.min(w / 1250f, h / 696f); }

    Look(float u, boolean dark, boolean home, int glassLevel) {
        this.u = u;
        this.dark = dark;
        this.home = home;
        this.glassLevel = glassLevel;
        ink = dark ? 0xFFF4F7F9 : 0xFF0E1317;
        dim = dark ? 0xFFB3BEC7 : 0xFF46525C;
        accent = dark ? 0xFF4DB5FF : 0xFF0069C2;
        onAccent = dark ? 0xFF07121B : 0xFFFFFFFF;
        soft = dark ? 0x24FFFFFF : 0x1A0E1317;
        warn = dark ? 0xFFFF9179 : 0xFFB3260A;
        sheet = dark ? 0xCC101214 : 0xCCF6F9FB;
        line = dark ? 0x3DFFFFFF : 0x420E1317;
        edge = dark ? 0x6BFFFFFF : 0xFFFFFFFF;
        edge2 = dark ? 0x14FFFFFF : 0x66FFFFFF;
        ring = dark ? 0xFF24292E : 0xFFC3CED7;
        glow = dark ? 0xFF0E6CB4 : 0xFF58B4F5;
        shade = dark ? 0xB3000000 : 0xCCFFFFFF; // Around text that lies straight on a picture.
        veil = dark ? 0x7A080C12 : 0x8CFFFFFF;
        glassRgb = dark ? 0x262B30 : 0xFFFFFF;
    }

    int px(float units) { return Math.round(units * u); }

    /** Glass tint: level 0 is clear, 10 is nearly solid. Pages full of text stay readable at every level: their colours do not follow the picture behind. */
    int glass() { return (Math.round((home ? .10f + glassLevel * .083f : .84f + glassLevel * .009f) * 255) << 24) | glassRgb; }

    float blur() { return 3 + glassLevel * 3.7f; }

    static Typeface face(Context c, boolean strong) {
        if (medium == null) {
            medium = load(c, 500);
            bold = load(c, 600);
        }
        return strong ? bold : medium;
    }

    /** Saira for Latin and digits, Anuphan for Thai. */
    private static Typeface load(Context c, int weight) {
        try {
            if (Build.VERSION.SDK_INT < 29) // Android 9 cannot join two font files, so its own font shows the Thai.
                return new Typeface.Builder(c.getAssets(), "saira.ttf").setFontVariationSettings("'wght' " + weight).setWeight(weight).build();
            return new Typeface.CustomFallbackBuilder(family(c, "saira.ttf", weight))
                    .addCustomFallback(family(c, "anuphan.ttf", weight))
                    .setSystemFallback("sans-serif").build();
        } catch (IOException | RuntimeException e) {
            android.util.Log.e("CarOps", "font", e);
            return Typeface.create("sans-serif-medium", Typeface.NORMAL);
        }
    }

    private static FontFamily family(Context c, String file, int weight) throws IOException {
        return new FontFamily.Builder(new Font.Builder(c.getAssets(), file)
                .setFontVariationSettings("'wght' " + weight).setWeight(weight).build()).build();
    }
}
