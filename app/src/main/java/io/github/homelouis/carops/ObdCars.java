package io.github.homelouis.carops;

import android.content.Context;
import android.util.Log;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Which questions a car understands, by make, model and year. The list is assets/obd-cars.txt, made by tools/obd-cars.js from the open OBDb data. */
final class ObdCars {
    /** One value in one answer. */
    static final class Ask {
        char kind;
        String to, from, what, flags;
        boolean flow;
        int bit, bits;
        double times, plus, empty;
        String years, unproven;

        /** Nobody has confirmed this one for that year, or the year is not known. */
        boolean trial(int year) { return !unproven.isEmpty() && (unproven.equals("*") || year == 0 || in(unproven, year)); }
        private boolean fits(int year) { return years.isEmpty() || year == 0 || in(years, year); }

        /** The value, or NaN when the bytes say that there is none. */
        double read(byte[] d) {
            if (d == null || d.length * 8 < bit + bits) return Double.NaN;
            long raw = 0;
            for (int i = 0; i < bits; i++) {
                int at = bit + i;
                if (flags.contains("l")) at = bit + (bits / 8 - 1 - i / 8) * 8 + i % 8; // Low byte first.
                raw = raw << 1 | d[at / 8] >> 7 - at % 8 & 1;
            }
            if (kind != 'S' && raw == (1L << bits) - 1) return Double.NaN; // Every bit set is what a missing sensor sends.
            if (flags.contains("s") && raw >> bits - 1 == 1) raw -= 1L << bits;
            double v = raw * times + plus;
            if (v >= empty) return Double.NaN;
            if (flags.contains("u") && d[0] == 2) v *= 1.609344; // The dashboard counts in miles.
            boolean sane = kind == 'O' ? v >= 1 && v < 2_000_000 : kind == 'S' ? v >= 0 && v <= 100.5 : v > -40 && v <= 180;
            return sane ? v : Double.NaN;
        }
    }

    /** "from,to,years": a span, or everything outside one when it ends before it starts, and single years next to it. */
    static boolean in(String span, int year) {
        String[] p = span.split(",", -1);
        int from = p[0].isEmpty() ? 0 : Integer.parseInt(p[0]), to = p[1].isEmpty() ? 9999 : Integer.parseInt(p[1]);
        for (String y : p[2].split(" ")) if (y.equals(String.valueOf(year))) return true;
        if (p[0].isEmpty() && p[1].isEmpty()) return p[2].isEmpty();
        return from <= to ? year >= from && year <= to : year >= from || year <= to;
    }

    private static Map<String, Map<String, List<Ask>>> cars;

    static synchronized Map<String, Map<String, List<Ask>>> all(Context c) {
        if (cars != null) return cars;
        try (BufferedReader r = new BufferedReader(new InputStreamReader(c.getAssets().open("obd-cars.txt"), StandardCharsets.UTF_8))) {
            return cars = read(r);
        } catch (IOException | RuntimeException e) {
            Log.w("CarOpsObd", "car list", e);
            return cars = new LinkedHashMap<>();
        }
    }

    static Map<String, Map<String, List<Ask>>> read(BufferedReader r) throws IOException {
        Map<String, Map<String, List<Ask>>> all = new LinkedHashMap<>();
        List<Ask> now = null;
        for (String l; (l = r.readLine()) != null; ) {
            if (l.isEmpty() || l.startsWith("#")) continue;
            String[] f = l.split("\\|", -1);
            if (l.startsWith(">")) {
                all.computeIfAbsent(f[0].substring(1), k -> new LinkedHashMap<>()).put(f[1], now = new ArrayList<>());
                continue;
            }
            Ask a = new Ask();
            a.kind = f[0].charAt(0);
            a.to = f[1];
            a.from = f[2];
            a.flow = f[3].equals("1");
            a.what = f[4];
            a.bit = Integer.parseInt(f[5]);
            a.bits = Integer.parseInt(f[6]);
            a.flags = f[7];
            a.times = Double.parseDouble(f[8]);
            a.plus = Double.parseDouble(f[9]);
            a.empty = f[10].isEmpty() ? Double.MAX_VALUE : Double.parseDouble(f[10]);
            a.years = f[11];
            a.unproven = f[12];
            now.add(a);
        }
        return all;
    }

    /** What to try for this value, proven questions first. The car is "make|model|year"; without a model it is what most cars of the make know. */
    static List<Ask> asks(Context c, String car, char kind) {
        List<Ask> l = new ArrayList<>();
        String[] p = car.split("\\|", -1);
        if (p.length < 3) return l;
        Map<String, List<Ask>> make = all(c).get(p[0]);
        List<Ask> known = make == null ? null : make.get(p[1]);
        int year = year(car);
        if (known != null) for (Ask a : known) if (a.kind == kind && a.fits(year)) l.add(a);
        l.sort((a, b) -> Boolean.compare(a.trial(year), b.trial(year)));
        return l;
    }

    static int year(String car) {
        try { return Integer.parseInt(car.substring(car.lastIndexOf('|') + 1)); } catch (NumberFormatException e) { return 0; }
    }

    // ---- The car's own number ----

    /** The first three signs say who built the car and where. Source: the open list on Wikibooks, plus the well-known Korean and Subaru ones. */
    private static final String[][] BUILT = {{"Honda", "MRH JHM JHL MHR MAK LHG LVH LUC"}, {"Toyota", "MR0 MR1 MR2 MR3 MHF MHK MBJ JTD JTE JTK JTL JTM JTN JTP JTF JTG JTB JT7 LFM LTV LVG"}, {"Isuzu", "MP1 MPA"},
            {"Mitsubishi", "MMA MMB MMC MMD MME MMT ML3 MK2 JMA JMB JMY"}, {"Nissan", "MNT MHB MDH JN1 JN6 JN8 LGB"}, {"Mazda", "MM0 MM6 MM7 MM8 MP2 JM0 JM1 JM3 JM6 JM7 JMZ"}, {"Ford", "MNA MNB MNC MPB MAJ"},
            {"MG", "MML LSJ MZ7"}, {"BYD", "LC0 LGX LPE"}, {"GWM", "MNU LGW"}, {"Suzuki", "MMS MHY MHD MA3 MBH JSA JS2 JS3"}, {"Chevrolet", "MMM MMU"}, {"Hyundai", "MF3 MAL MB2 KMH"}, {"Kia", "MZB KNA"},
            {"Subaru", "MMR JF1 JF2"}, {"Volkswagen", "WVW LSV LFV"}, {"Changan", "LS4 LS5 LS6"}};
    /** Hondas for Asia carry their body code next. */
    private static final String[][] HONDAS = {{"Civic", "FB FC FD FE FK FL"}, {"City", "GM GN"}, {"Jazz", "GE GK GR"}, {"HR-V", "RU RV"}, {"CR-V", "RD RE RM RS RT RW"}, {"Accord", "CM CP CR CU CV CY"}};
    private static final String LETTERS = "ABCDEFGHJKLMNPRSTVWXY"; // The tenth sign, from 2010.

    static boolean isNumber(String vin) { return vin != null && vin.matches("[A-HJ-NPR-Z0-9]{17}"); }

    /** "make|model|year" as far as the number tells, or null. Only this goes on, the number itself is not kept anywhere. */
    static String from(String vin) {
        if (!isNumber(vin)) return null;
        String make = find(BUILT, vin.substring(0, 3)), model = "";
        if (make == null) return null;
        if (make.equals("Honda")) model = find(HONDAS, vin.substring(3, 5));
        if (vin.startsWith("MP2")) model = "BT-50";
        int y = 2010 + LETTERS.indexOf(vin.charAt(9)); // Not every maker keeps the year here, so it only counts where the body code was understood.
        boolean known = model != null && !model.isEmpty() && y >= 2010 && y <= java.time.LocalDate.now().getYear() + 1;
        return make + "|" + (model == null ? "" : model) + "|" + (known ? String.valueOf(y) : "");
    }

    private static String find(String[][] list, String code) {
        for (String[] l : list) for (String s : l[1].split(" ")) if (s.equals(code)) return l[0];
        return null;
    }
}
