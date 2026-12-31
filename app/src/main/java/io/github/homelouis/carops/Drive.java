package io.github.homelouis.carops;

import android.Manifest;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Handler;
import android.os.Looper;

/** Speed, heading and distance from GPS while the home screen is visible. The car's own distance wins when it is there. */
final class Drive implements LocationListener {
    private static final long STALE_MS = 4000;

    private final Context context;
    private final SharedPreferences prefs;
    private final Runnable changed;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable expire;
    private final CarData car;
    private Location last;
    private double pending; // Metres driven since the odometer was last saved.
    int speed = -1;
    float bearing = Float.NaN;
    /** The last known heading. It stays when the car stops, for a car that stands still cannot turn. */
    float facing = Float.NaN;
    private Location faced;
    private Location mark; // See speedFrom().
    private float worked;
    private boolean resumed;
    /** How sharply the road turns, in 1/m, right above zero. */
    float bend;
    private float before = Float.NaN;

    Drive(Context context, SharedPreferences prefs, CarData car, Runnable changed) {
        this.context = context;
        this.prefs = prefs;
        this.car = car;
        this.changed = changed;
        expire = () -> { speed = -1; bend = 0; bearing = before = Float.NaN; changed.run(); };
    }

    boolean allowed() {
        return context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    void start() {
        if (!allowed()) return;
        LocationManager m = context.getSystemService(LocationManager.class);
        if (!m.getAllProviders().contains(LocationManager.GPS_PROVIDER)) return;
        resumed = true;
        if (last == null) last = m.getLastKnownLocation(LocationManager.GPS_PROVIDER);
        m.requestLocationUpdates(LocationManager.GPS_PROVIDER, 500, 0, this);
    }

    void stop() {
        context.getSystemService(LocationManager.class).removeUpdates(this);
        handler.removeCallbacks(expire);
        saveDistance();
        speed = -1;
    }

    Location where() { return last; }

    @Override public void onLocationChanged(Location now) {
        float ms = now.hasSpeed() ? now.getSpeed() : speedFrom(now);
        int kmh = Math.round(ms * 3.6f);
        speed = kmh < 3 ? 0 : kmh;
        float rawBearing = now.hasBearing() ? now.getBearing() : (last != null && last.distanceTo(now) > 3 ? (last.bearingTo(now) + 360f) % 360f : Float.NaN);
        bearing = ms > 1.5f ? rawBearing : Float.NaN;
        if (!Float.isNaN(bearing)) {
            facing = bearing;
            faced = now;
        } else if (resumed && faced != null && faced.distanceTo(now) > 40) facing = Float.NaN; // Driven on while another app was open.
        resumed = false;
        float metres = last == null ? 0 : ms * (now.getElapsedRealtimeNanos() - last.getElapsedRealtimeNanos()) / 1e9f;
        float turned = Float.isNaN(bearing) || Float.isNaN(before) || ms < 3 || metres <= 0 || metres > 100 ? 0 : ((bearing - before + 540) % 360 - 180) * (float) Math.PI / 180 / metres;
        bend += (turned - bend) * .5f;
        before = bearing;
        if (last != null && (!now.hasAccuracy() || now.getAccuracy() < 60)) {
            double sec = (now.getElapsedRealtimeNanos() - last.getElapsedRealtimeNanos()) / 1e9;
            float d = last.distanceTo(now);
            float effMs = now.hasSpeed() ? ms : sec > 0 ? (float) (d / sec) : 0f;
            // Count real driving movement (> ~4.3 km/h) and skip GPS jumps (> ~234 km/h or huge leaps).
            if (sec > 0 && sec < 30 && effMs > 1.2f && d / sec < 65 && d < Math.max(effMs, 10f) * sec * 2 + 20) pending += d;
            if (pending >= 100) saveDistance();
        }
        last = now;
        handler.removeCallbacks(expire);
        handler.postDelayed(expire, STALE_MS);
        changed.run();
    }

    /** For units whose GPS gives places but no speed. Measured over about two seconds, or a place that jumps a little would look like driving. */
    private float speedFrom(Location now) {
        float sec = mark == null ? 99 : (now.getElapsedRealtimeNanos() - mark.getElapsedRealtimeNanos()) / 1e9f;
        if (sec < 1.8f) return worked;
        float metres = mark == null ? 0 : mark.distanceTo(now);
        worked = sec > 8 || now.getAccuracy() > 30 || metres < Math.max(4, now.getAccuracy() / 2) || metres / sec > 70 ? 0 : metres / sec;
        mark = now;
        return worked;
    }

    /** Whole kilometres go to the odometer once the owner has set it; metres carry over. */
    private void saveDistance() {
        double metres = pending;
        pending = 0;
        if (metres == 0 || car.counts()) return;
        SharedPreferences.Editor e = prefs.edit().remove("trip"); // GPS has these kilometres now, so the car must start afresh.
        add(prefs, e, metres);
        e.apply();
    }

    static void add(SharedPreferences prefs, SharedPreferences.Editor e, double metres) {
        double total = prefs.getFloat("metres", 0) + metres;
        if (prefs.getInt("odo", 0) > 0) e.putInt("odo", prefs.getInt("odo", 0) + (int) (total / 1000));
        e.putFloat("metres", (float) (total % 1000));
        e.putFloat("tripB", (float) (prefs.getFloat("tripB", 0) + metres));
        float full = Math.max(1f, prefs.getFloat("evFull", 301f));
        float remain = Math.max(0f, prefs.getFloat("evRange", full) - (float) (metres / 1000.0));
        e.putFloat("evRange", remain);
    }

    @Override public void onProviderDisabled(String p) { expire.run(); }
    @Override public void onProviderEnabled(String p) {}
    @Override public void onStatusChanged(String p, int status, android.os.Bundle b) {} // Android 9 calls it, and closes the app if it is missing.
}
