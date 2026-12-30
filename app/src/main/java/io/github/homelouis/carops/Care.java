package io.github.homelouis.carops;

import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Car care list: each item is due on a date or at an odometer reading. */
final class Care {
    /** The starting items, in Thai and English, so they follow the system language until renamed. */
    private static final String[][] NAMES = {{"พ.ร.บ.", "Compulsory insurance"}, {"ภาษีรถ", "Road tax"}, {"ตรวจเช็คระยะ EV", "EV service"},
            {"กรองแอร์", "Cabin filter"}, {"ยางรถ", "Tyres"}, {"รายการใหม่", "New item"}};

    private static String localName(String name) {
        for (String[] n : NAMES) if (name.equals(n[0]) || name.equals(n[1])) return Lang.t(n[0], n[1]);
        return name;
    }

    static String month(LocalDate d) { return d.format(DateTimeFormatter.ofPattern("MMM", Lang.locale())); }
    /** Buddhist year in Thai. */
    static int year(LocalDate d) { return d.getYear() + (Lang.thai() ? 543 : 0); }

    static final class Item {
        String name;
        boolean byDate;
        boolean set; // False until the owner has entered a real value.
        LocalDate due = LocalDate.now().plusYears(1);
        int last, every = 10000;

        long rest(int odo) { return byDate ? ChronoUnit.DAYS.between(LocalDate.now(), due) : (long) last + every - odo; }
        float used(int odo) { return Math.min(1, Math.max(0, 1 - rest(odo) / (byDate ? 365f : every))); }
        boolean soon(int odo, int warnDays) { return set && rest(odo) <= (byDate ? warnDays : 1000); }

        String left(int odo) {
            if (!set) return Lang.t("ยังไม่ได้ตั้ง", "Not set");
            long r = rest(odo);
            return (r < 0 ? Lang.t("เกิน ", "Overdue ") : "") + num(Math.abs(r)) + (byDate ? Lang.t(" วัน", Math.abs(r) == 1 ? " day" : " days") : Lang.t(" กม.", " km"));
        }

        String dueText() {
            if (!set) return Lang.t("แตะเพื่อกรอก", "Tap to enter");
            return byDate ? Lang.t("ครบ ", "Due ") + due.getDayOfMonth() + " " + month(due) + " " + year(due)
                    : Lang.t("ครบที่ ", "Due at ") + num(last + every) + Lang.t(" กม.", " km");
        }
    }

    final List<Item> items = new ArrayList<>();
    private final SharedPreferences prefs;

    Care(SharedPreferences prefs) {
        this.prefs = prefs;
        String saved = prefs.getString("care", null);
        if (saved != null) load(saved);
        else {
            add("พ.ร.บ.", true, 0);
            add("ภาษีรถ", true, 0);
            add("ตรวจเช็คระยะ EV", false, 10000);
            add("กรองแอร์", false, 20000);
            add("ยางรถ", false, 50000);
        }
    }

    Item add(String name, boolean byDate, int every) {
        Item i = new Item();
        i.name = localName(name);
        i.byDate = byDate;
        if (every > 0) i.every = every;
        items.add(i);
        return i;
    }

    String toJson() {
        JSONArray a = new JSONArray();
        try {
            for (Item i : items) {
                a.put(new JSONObject().put("name", i.name).put("byDate", i.byDate).put("set", i.set)
                        .put("due", i.due.toString()).put("last", i.last).put("every", i.every));
            }
        } catch (JSONException e) { throw new IllegalStateException(e); }
        return a.toString();
    }

    void load(String json) {
        List<Item> in = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(json);
            for (int n = 0; n < a.length(); n++) {
                JSONObject o = a.getJSONObject(n);
                Item i = new Item();
                i.name = localName(o.getString("name"));
                i.byDate = o.getBoolean("byDate");
                i.set = o.getBoolean("set");
                i.due = LocalDate.parse(o.getString("due"));
                i.last = o.getInt("last");
                i.every = Math.max(1000, o.getInt("every"));
                in.add(i);
            }
        } catch (JSONException | java.time.DateTimeException e) { return; } // Keep what we have.
        items.clear();
        items.addAll(in);
    }

    void save() { prefs.edit().putString("care", toJson()).apply(); }

    /** The item that needs attention first, or null. */
    Item urgent(int odo, int warnDays) {
        Item best = null;
        for (Item i : items) {
            if (!i.set) continue;
            if (best == null || i.soon(odo, warnDays) && !best.soon(odo, warnDays)
                    || i.soon(odo, warnDays) == best.soon(odo, warnDays) && i.used(odo) > best.used(odo)) best = i;
        }
        return best;
    }

    static String num(long n) { return String.format(Locale.US, "%,d", n); }
}
