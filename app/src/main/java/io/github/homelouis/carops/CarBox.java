package io.github.homelouis.carops;

import android.content.Context;
import android.content.pm.PackageManager;

/** Which car and which CAN box the shop set on the unit. The code is box, make and model: 0x01030049 is a Raise box in a Honda. */
final class CarBox {
    private static final String[] BOXES = {"", "Raise", "Hiworld", "Simple", "HCY", "Dogen", "BSJ", "Oudi", "", "Binary"};
    /** From make 1 on. An empty one is a number that the unit's own list does not use. */
    private static final String[] MAKES = {"Volkswagen", "Toyota", "Honda", "Nissan", "Ford", "Mazda", "Peugeot / Citroen", "GM", "Hyundai / Kia", "Fiat", "Jeep", "Renault", "Haval", "Great Wall", "Changan",
            "Baojun", "GAC", "Geely", "Zotye", "Brilliance", "SAIC / MG", "Tata", "BMW", "Audi", "Volvo", "Lifan", "BAIC", "Haima", "Besturn", "JAC", "Chery",
            "Mercedes-Benz", "Soueast", "Landwind", "Jinbei", "Dongfeng", "Maxus", "Venucia", "Bisu", "Hanteng", "Mitsubishi", "", "", "", "", "", "", "", "SWM",
            "BYD", "Porsche", "Dodge", "Qoros", "Xinte", "Huanghai", "Yema", "Land Rover"};
    /** Other kinds of units, by an app that they come with. CarOps cannot read their CAN data yet, but the name helps to add it. */
    private static final String[][] OTHERS = {{"com.syu.canbus", "FYT"}, {"com.syu.ms", "FYT"}, {"com.microntek.canbus", "MTCD"}, {"com.tw.service", "Topway"}};

    private CarBox() {}

    static String make(int code) {
        int m = code >>> 16 & 0xFF;
        return m >= 1 && m <= MAKES.length ? MAKES[m - 1] : "";
    }

    /** The make as the OBD2 list calls it, or null when the code does not say it clearly. */
    static String listed(int code) {
        String m = make(code);
        switch (m) {
            case "GM": return "Chevrolet";
            case "Haval": case "Great Wall": return "GWM";
            case "SAIC / MG": return "MG";
            case "BYD": case "Changan": case "Ford": case "Honda": case "Mazda": case "Mitsubishi": case "Nissan": case "Toyota": case "Volkswagen": return m;
            default: return null;
        }
    }

    static String box(int code) {
        int b = code >>> 24;
        return b < BOXES.length ? BOXES[b] : "";
    }

    static String number(int code) { return String.format(java.util.Locale.US, "%04X %04X", code >>> 16, code & 0xFFFF); }

    static boolean installed(Context c, String app) {
        try { c.getPackageManager().getPackageInfo(app, 0); return true; } catch (PackageManager.NameNotFoundException e) { return false; }
    }

    /** The family of a unit without the service that CarOps reads, or "". */
    static String family(Context c) {
        for (String[] o : OTHERS) if (installed(c, o[0])) return o[1];
        return "";
    }
}
