package io.github.homelouis.carops;

import android.Manifest;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothSocket;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;

import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Temperatures, voltage and odometer from an ELM327 adapter in the car's OBD2 socket. It only asks: services 01, 09, 21 and 22 read, and nothing here
 * writes to the car or clears a code. Without an adapter chosen by the driver nothing runs.
 */
final class Obd {
    static final int OFF = 0, CONNECTING = 1, SILENT = 2, ON = 3, FAILED = 4;
    static final int NONE = Integer.MIN_VALUE;
    private static final String TAG = "CarOpsObd";
    private static final UUID SERIAL = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");
    /** Some units (Alpha Coustic Q11) hide devices that do not say what they are, and cheap adapters do not. Those mostly share a few addresses, so call them directly. */
    private static final String HIDDEN = "hidden";
    private static final String[] USUAL = {"AA:BB:CC:11:22:33", "00:1D:A5:68:98:8B", "00:1D:A5:68:98:8A", "00:0D:18:00:00:01", "11:22:33:DD:EE:FF"};
    /** Set while the car's own number is looked at, and after it did not help. */
    static final int LOOKING = 1, UNKNOWN = 2;

    /** One value that every make asks for in its own way: gearbox, odometer, oil, charge and temperature of the drive battery. */
    final class Slot {
        final char kind;
        private final long every;
        private List<ObdCars.Ask> asks = new ArrayList<>();
        private ObdCars.Ask works;
        private long at;
        private volatile double value = Double.NaN;
        /** There is a question for it, a car answered it, and nobody has confirmed that question yet. */
        volatile boolean possible, answers, trial;

        Slot(char kind, long every) { this.kind = kind; this.every = every; }

        int value() { double v = value; return Double.isNaN(v) ? NONE : (int) Math.round(v); }

        private void reset() {
            asks = ObdCars.asks(context, car(), kind);
            works = null;
            at = 0;
            value = Double.NaN;
            answers = trial = false;
            possible = !asks.isEmpty();
        }
    }

    final Slot gear = new Slot('G', 2000), oil = new Slot('L', 5000), charge = new Slot('S', 5000), pack = new Slot('T', 5000), odo = new Slot('O', 60_000);
    private final Slot[] slots = {gear, odo, charge, pack, oil};
    volatile int detecting;
    /** The make set on the unit for its CAN box, for cars that do not tell their number. */
    volatile String unitMake;
    /** Cheap copies say OK to an address and then ask everyone anyway. Then a gearbox cannot be asked, and an answer may come from the wrong place. */
    volatile boolean blind;
    /** Questions tried and to try while a new car is looked at, or 0 of 0. */
    volatile int tried, toTry;
    private volatile boolean again;

    private final Context context;
    private final SharedPreferences prefs;
    private final Runnable changed, measured;
    private final Handler main = new Handler(Looper.getMainLooper());
    private volatile boolean active;
    private volatile Thread thread;
    private volatile Closeable link;
    private InputStream in;
    private OutputStream out;
    private String header = "";
    private int protocol;
    private int silences;

    volatile int state = OFF;
    volatile int coolant = NONE, rpm = NONE;
    /** Stored engine codes, or NONE. The warning light has its own flag. */
    volatile int codes = NONE;
    volatile boolean light;
    /** Below zero means unknown. */
    volatile float volts = -1;

    // ---- Choosing an adapter ----

    final List<BluetoothDevice> found = new ArrayList<>();
    boolean searching, searched;
    private boolean listens;
    private volatile int pins;
    private volatile String calling = "";
    private final BroadcastReceiver radio = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            BluetoothDevice d = i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
            String a = i.getAction();
            if (BluetoothAdapter.ACTION_DISCOVERY_FINISHED.equals(a)) { searched |= searching; searching = false; changed.run(); }
            else if (BluetoothDevice.ACTION_PAIRING_REQUEST.equals(a)) pair(d, i);
            else if (d != null && name(d) != null && !found.contains(d)) { found.add(d); sort(); changed.run(); }
        }

        /** These adapters all use one of two codes. If neither fits, the unit asks the driver as usual. */
        private void pair(BluetoothDevice d, Intent i) {
            if (d == null || !d.getAddress().equals(calling) || pins > 1 || i.getIntExtra(BluetoothDevice.EXTRA_PAIRING_VARIANT, -1) != BluetoothDevice.PAIRING_VARIANT_PIN) return;
            try {
                if (d.setPin((pins++ == 0 ? "1234" : "0000").getBytes(StandardCharsets.UTF_8))) abortBroadcast();
            } catch (RuntimeException e) { Log.w(TAG, "pin", e); }
        }
    };

    Obd(Context context, SharedPreferences prefs, Runnable changed, Runnable measured) {
        this.context = context;
        this.prefs = prefs;
        this.changed = changed;
        this.measured = measured;
    }

    String address() { return prefs.getString("obd", ""); }
    boolean chosen() { return !address().isEmpty(); }

    /** "make|model|year", "-" for a car that is not listed, or nothing. */
    String car() { return prefs.getString("obdCar", ""); }

    void setCar(String car) {
        prefs.edit().putString("obdCar", car).remove("obdCarFound").apply();
        detecting = 0;
        tryAgain();
    }

    /** Read the make from the car's number again. */
    void detect() {
        prefs.edit().remove("obdCar").remove("obdCarFound").apply();
        detecting = LOOKING;
        tryAgain();
    }

    /** Which values the chosen car may have, before it has answered anything. */
    private void offers() {
        for (Slot s : slots) {
            s.possible = !ObdCars.asks(context, car(), s.kind).isEmpty();
            s.answers = false;
        }
    }

    /** Ask the car everything anew. */
    void tryAgain() {
        offers();
        again = true;
        changed.run();
    }
    private BluetoothAdapter bluetooth() { BluetoothManager m = context.getSystemService(BluetoothManager.class); return m == null ? null : m.getAdapter(); }
    boolean hasBluetooth() { return bluetooth() != null; }
    boolean bluetoothOn() { return bluetooth() != null && bluetooth().isEnabled(); }

    /** From Android 12 on Bluetooth has permissions of its own. */
    String[] missing() {
        if (Build.VERSION.SDK_INT < 31) return allowed(Manifest.permission.ACCESS_FINE_LOCATION) ? new String[0] : new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION};
        return allowed(Manifest.permission.BLUETOOTH_SCAN) && allowed(Manifest.permission.BLUETOOTH_CONNECT) ? new String[0] : new String[]{Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT};
    }

    private boolean allowed(String p) { return context.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED; }

    static String name(BluetoothDevice d) {
        try { return d.getName(); } catch (SecurityException e) { return null; }
    }

    static boolean likely(BluetoothDevice d) {
        String n = String.valueOf(name(d)).toLowerCase(Locale.ROOT);
        return n.contains("obd") || n.contains("elm") || n.contains("vlink") || n.contains("v-link") || n.contains("viecar");
    }

    private void sort() { found.sort((a, b) -> Boolean.compare(likely(b), likely(a))); }

    void search() {
        BluetoothAdapter b = bluetooth();
        if (b == null || !b.isEnabled() || missing().length > 0) return;
        listen(true);
        found.clear();
        try {
            for (BluetoothDevice d : b.getBondedDevices()) if (name(d) != null) found.add(d);
            sort();
            if (b.isDiscovering()) b.cancelDiscovery();
            searching = b.startDiscovery();
        } catch (SecurityException e) { searching = false; }
        changed.run();
    }

    void endSearch() {
        try { if (searching && bluetooth() != null) bluetooth().cancelDiscovery(); } catch (SecurityException e) { Log.w(TAG, "search", e); }
        searching = false;
    }

    private void listen(boolean on) {
        if (on == listens) return;
        listens = on;
        if (!on) { context.unregisterReceiver(radio); return; }
        IntentFilter f = new IntentFilter(BluetoothDevice.ACTION_FOUND);
        f.addAction(BluetoothDevice.ACTION_NAME_CHANGED);
        f.addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED);
        f.addAction(BluetoothDevice.ACTION_PAIRING_REQUEST);
        f.setPriority(IntentFilter.SYSTEM_HIGH_PRIORITY - 1); // Before the unit's own question.
        context.registerReceiver(radio, f);
    }

    void choose(BluetoothDevice d) { choose(d.getAddress(), String.valueOf(name(d))); }

    /** For a unit that does not show the adapter. */
    void chooseHidden() { choose(HIDDEN, "OBDII"); }

    /** Typed by hand. False when it is not a Bluetooth address. */
    boolean chooseAddress(String typed) {
        String hex = typed.replaceAll("[^0-9A-Fa-f]", "").toUpperCase(Locale.ROOT);
        if (hex.length() != 12) return false;
        choose(hex.replaceAll("(..)(?!$)", "$1:"), "OBDII");
        return true;
    }

    private void choose(String address, String name) {
        endSearch();
        close();
        prefs.edit().putString("obd", address).putString("obdName", name).apply();
        start();
        changed.run();
    }

    void forget() {
        close();
        prefs.edit().remove("obd").remove("obdName").apply();
        changed.run();
    }

    // ---- Life cycle, on the main thread ----

    void start() {
        active = true;
        if (thread != null || !chosen()) return;
        offers();
        Thread t = new Thread(this::run, "obd");
        thread = t;
        t.start();
    }

    /** Another app is in front: keep the connection, but leave the car alone. */
    void stop() { active = false; endSearch(); }

    void close() {
        active = false;
        Thread t = thread;
        thread = null;
        if (t != null) t.interrupt();
        hangUp();
        state = OFF;
        clear();
    }

    void destroy() { endSearch(); close(); listen(false); }

    private void clear() {
        coolant = rpm = codes = NONE;
        light = false;
        volts = -1;
        for (Slot s : slots) s.value = Double.NaN;
    }
    /** Something to show on the home screen. */
    boolean known() {
        if (coolant != NONE || rpm != NONE) return true;
        for (Slot s : slots) if (s.kind != 'O' && s.value() != NONE) return true;
        return false;
    }
    private boolean mine() { return thread == Thread.currentThread(); }
    private void to(int s) { if (mine() && state != s) { state = s; main.post(changed); } }

    // ---- The conversation, on its own thread ----

    private void run() {
        int tries = 0;
        to(CONNECTING);
        while (mine()) {
            try {
                while (mine() && !active) Thread.sleep(300);
                connect();
                tries = 0;
                talk();
            } catch (InterruptedException e) {
                return;
            } catch (IOException | RuntimeException e) {
                Log.w(TAG, "link: " + e.getMessage());
            }
            if (!mine()) return;
            hangUp();
            clear();
            // Calling all the time would take radio time from the phone and the music.
            boolean hidden = address().equals(HIDDEN);
            to(++tries >= 3 || hidden ? FAILED : CONNECTING);
            if (hidden && tries >= 2) return; // Nobody at the usual addresses.
            main.post(measured);
            try { Thread.sleep(Math.min(60_000, 3000L << Math.min(tries, 5))); } catch (InterruptedException e) { return; }
        }
    }

    private void hangUp() {
        Closeable l = link;
        link = null;
        if (l != null) try { l.close(); } catch (IOException e) { Log.w(TAG, "close", e); }
    }

    private void connect() throws IOException, InterruptedException {
        String a = address();
        if (a.startsWith("tcp:")) { // Adapters with Wi-Fi speak the same language. Not offered on screen yet.
            Socket s = new Socket();
            link = s;
            s.connect(new InetSocketAddress(a.substring(4, a.lastIndexOf(':')), Integer.parseInt(a.substring(a.lastIndexOf(':') + 1))), 5000);
            in = s.getInputStream();
            out = s.getOutputStream();
            return;
        }
        BluetoothAdapter b = bluetooth();
        if (b == null || !b.isEnabled()) throw new IOException("Bluetooth is off");
        try {
            BluetoothDevice d = null;
            if (a.equals(HIDDEN)) {
                for (String u : USUAL) {
                    if (d == null && mine() && pair(b, b.getRemoteDevice(u))) d = b.getRemoteDevice(u);
                }
                if (d == null) throw new IOException("no adapter at the usual addresses");
                prefs.edit().putString("obd", d.getAddress()).apply();
            } else {
                d = b.getRemoteDevice(a);
                pair(b, d);
            }
            if (b.isDiscovering()) b.cancelDiscovery();
            IOException last = null;
            for (int way = 0; way < 3 && mine(); way++) {
                BluetoothSocket s = null;
                try {
                    // Cheap adapters often fail one of these: some do not list their serial port at all, but it is always channel 1.
                    s = way == 0 ? d.createRfcommSocketToServiceRecord(SERIAL) : way == 1 ? d.createInsecureRfcommSocketToServiceRecord(SERIAL)
                            : (BluetoothSocket) BluetoothDevice.class.getMethod("createRfcommSocket", int.class).invoke(d, 1);
                    link = s;
                    s.connect();
                    in = s.getInputStream();
                    out = s.getOutputStream();
                    Log.i(TAG, "connected, way " + way);
                    return;
                } catch (IOException e) {
                    last = e;
                    try { if (s != null) s.close(); } catch (IOException ignored) { Log.w(TAG, "close"); }
                } catch (ReflectiveOperationException e) { Log.w(TAG, "channel 1", e); }
            }
            throw last == null ? new IOException("no way in") : last;
        } catch (SecurityException e) { throw new IOException("not allowed"); }
    }

    /** Most units pair by themselves on the first call, some refuse the call instead. So pair first. */
    private boolean pair(BluetoothAdapter b, BluetoothDevice d) throws InterruptedException {
        if (d.getBondState() == BluetoothDevice.BOND_BONDED) return true;
        calling = d.getAddress();
        pins = 0;
        main.post(() -> listen(true));
        for (int n = 0; n < 2 && mine(); n++) {
            if (b.isDiscovering()) b.cancelDiscovery();
            Thread.sleep(300);
            if (!d.createBond()) break;
            boolean began = false;
            for (int i = 0; i < 150 && mine(); i++) { // Up to 30 seconds: the driver may have to type a code.
                Thread.sleep(200);
                int s = d.getBondState();
                if (s == BluetoothDevice.BOND_BONDED) { Log.i(TAG, "paired " + n); return true; }
                if (s == BluetoothDevice.BOND_BONDING) began = true;
                else if (began || i > 40) break;
            }
            if (pins == 0) break; // It never asked for a code: not here.
        }
        Log.i(TAG, "not paired, codes tried " + pins);
        return false;
    }

    private void talk() throws IOException, InterruptedException {
        silences = 0;
        reset();
        Log.i(TAG, "adapter " + send("ATI", 2000));
        volts();
        for (Slot s : slots) s.reset();
        while (mine() && !wakes()) { // The engine is off, or the adapter does not know this car.
            to(SILENT);
            volts();
            main.post(measured);
            pause(8000);
            if (again) for (Slot s : slots) s.reset(); // Another car was chosen. Its number is read once it answers.
        }
        send("ATST64", 2000); // Up to 0.4 s for the long answers.
        blind = wide() && nobody() && nobody();
        if (blind) Log.i(TAG, "adapter ignores addresses");
        to(ON);
        again = true;
        long warmAt = 0, minuteAt = 0, voltsAt = 0, probeAt = 0;
        int probes = 0;
        List<ObdCars.Ask> left = new ArrayList<>();
        while (mine()) {
            while (mine() && !active) Thread.sleep(300);
            long now = SystemClock.elapsedRealtime();
            if (again) {
                again = false;
                if (car().isEmpty()) look(true);
                for (Slot s : slots) s.reset();
                left = untried();
                tried = 0;
                toTry = left.size();
                main.post(changed);
                while (mine() && !again && !left.isEmpty()) { tried++; attempt(left.remove(0), true); }
                tried = toTry = probes = 0;
                probeAt = SystemClock.elapsedRealtime();
                main.post(changed);
                if (again) continue;
            }
            byte[] d = data(ask("010C"), "410C"); // The only one that changes fast, so it is asked in every round.
            rpm = d == null || d.length < 2 ? NONE : ((d[0] & 255) << 8 | d[1] & 255) / 4;
            if (warmAt == 0 || now - warmAt > 2000) {
                warmAt = now;
                d = data(ask("0105"), "4105");
                coolant = d == null || d.length < 1 ? NONE : (d[0] & 255) - 40;
            }
            // Some modules wake up late, so what is missing gets two more chances, one question at a time to keep the engine speed moving.
            if (!left.isEmpty()) attempt(left.remove(0), false);
            else if (probes < 2 && now - probeAt > 45_000 && known()) { left = untried(); probes++; probeAt = now; }
            for (Slot s : slots) if (s.works != null && now - s.at > s.every) {
                s.at = now;
                double v = s.works.read(ask(s.works));
                if (s.kind != 'O' || !Double.isNaN(v)) s.value = v;
            }
            if (minuteAt == 0 || now - minuteAt > 60_000) {
                minuteAt = now;
                d = data(ask("0101"), "4101");
                codes = d == null || d.length < 1 ? NONE : d[0] & 127;
                light = codes != NONE && (d[0] & 128) != 0;
            }
            if (voltsAt == 0 || now - voltsAt > 5000) { voltsAt = now; volts(); }
            boolean silent = !known();
            to(silent ? SILENT : ON);
            main.post(measured);
            pause(silent ? 3000 : 150);
        }
    }

    private void reset() throws IOException, InterruptedException {
        header = "";
        send("ATZ", 4000);
        for (String s : new String[]{"ATE0", "ATL0", "ATS0", "ATH0", "ATSP0"}) send(s, 2000);
    }

    /** Whether an address that no car uses gets an answer. */
    private boolean nobody() throws IOException, InterruptedException {
        head("DA99", "", false);
        return data(send("0100", 5000), "4100") != null;
    }

    /** Whether the car answers, and in which of the adapter's languages. */
    private boolean wakes() throws IOException, InterruptedException {
        if (!header.isEmpty()) reset(); // From the try with a fixed language.
        String first = send("0100", 15_000);
        boolean yes = data(first, "4100") != null;
        if (yes) {
            try { protocol = Integer.parseInt(send("ATDPN", 2000).replace("A", ""), 16); } catch (NumberFormatException e) { protocol = 0; }
        } else if (car().isEmpty() || !charge.asks.isEmpty()) { // Electric cars need not answer the question that every engine does.
            protocol = 6;
            send("ATSP6", 2000);
            header = "?"; // Whatever comes of it, the next try starts from the beginning.
            if (car().isEmpty()) yes = look(false);
            else for (Slot s : new Slot[]{charge, pack}) for (ObdCars.Ask a : s.asks) if (!yes && fits(a)) yes = ask(a) != null;
        }
        if (yes) Log.i(TAG, "protocol " + protocol + ", 0100 " + flat(first));
        return yes;
    }

    /** Finds the make, and for some cars the model and year, in the car's own number. The number is not kept, shown or logged. */
    private boolean look(boolean told) throws IOException, InterruptedException {
        if (told) { detecting = LOOKING; main.post(changed); }
        String car = null;
        for (String to : wide() ? new String[]{"DA10", "DA11", "DA0E", ""} : narrow() ? new String[]{"7E0", ""} : new String[]{""}) {
            if (car != null) break;
            if (to.isEmpty()) everyone(); else head(to, "", false);
            byte[] d = data(send("0902", 5000), "4902");
            if (d != null && d.length >= 18) car = ObdCars.from(new String(d, d.length - 17, 17, StandardCharsets.US_ASCII));
        }
        if (!mine() || !car().isEmpty()) return true; // Chosen by hand in the meantime.
        if (car == null && !told) return false;
        if (car == null && unitMake != null) car = unitMake + "||";
        Log.i(TAG, "car number: " + (car == null ? "no use" : car));
        if (car != null) prefs.edit().putString("obdCar", car).putBoolean("obdCarFound", true).apply();
        detecting = car == null ? UNKNOWN : 0;
        main.post(changed);
        return car != null;
    }

    /** Every way this car may know for the values that are still missing. */
    private List<ObdCars.Ask> untried() {
        List<ObdCars.Ask> l = new ArrayList<>();
        for (Slot s : slots) if (s.works == null) for (ObdCars.Ask a : s.asks) if (fits(a)) l.add(a);
        return l;
    }

    /** The first question that brings a sensible value is the one to go on with. */
    private void attempt(ObdCars.Ask a, boolean first) throws IOException, InterruptedException {
        Slot s = null;
        for (Slot x : slots) if (x.kind == a.kind) s = x;
        if (s == null || s.works != null && (!first || s.kind != 'G')) return; // The gearbox is worth comparing in the log.
        byte[] d = ask(a);
        double v = a.read(d);
        boolean trial = a.trial(ObdCars.year(car()));
        if (first) Log.i(TAG, s.kind + " " + a.to + " " + a.what + (trial ? " trial, " : ", ") + (d == null ? "no answer" : v + " in " + d.length + " bytes"));
        if (Double.isNaN(v) || s.works != null) return;
        s.works = a;
        s.at = SystemClock.elapsedRealtime();
        s.value = v;
        s.trial = trial;
        s.answers = true;
        main.post(changed);
    }

    private boolean wide() { return protocol == 7 || protocol == 9; }
    private boolean narrow() { return protocol == 6 || protocol == 8; }
    private boolean fits(ObdCars.Ask a) { return !blind && (a.to.length() == 4 ? wide() : narrow()); }

    private void pause(long ms) throws InterruptedException { Thread.sleep(ms); }

    private void volts() throws IOException, InterruptedException {
        try {
            float v = Float.parseFloat(send("ATRV", 2000).replaceAll("[^0-9.]", ""));
            volts = v > 5 && v < 30 ? v : -1;
        } catch (NumberFormatException e) { volts = -1; }
    }

    /** A question that every car knows. */
    private String ask(String what) throws IOException, InterruptedException {
        everyone();
        return send(what, 5000);
    }

    /** The bytes after the echo of the question, or null. */
    private byte[] ask(ObdCars.Ask a) throws IOException, InterruptedException {
        head(a.to, a.from, a.flow);
        return data(send(a.what, 5000), (a.what.startsWith("21") ? "61" : "62") + a.what.substring(2));
    }

    private void everyone() throws IOException, InterruptedException {
        if (header.isEmpty()) return; // Never changed.
        head(wide() ? "DB33" : "7DF", "", false);
    }

    /** Whom to ask, who answers, and for modules with unusual addresses how to tell them to go on after the first part of a long answer. */
    private void head(String to, String from, boolean flow) throws IOException, InterruptedException {
        boolean own = narrow() && !from.isEmpty() && !from.startsWith("7E"), told = narrow() && flow;
        String next = to + (own ? " " + from : "") + (told ? " flow" : "");
        if (next.equals(header)) return;
        send("ATSH" + to + (to.length() == 4 ? "F1" : ""), 2000);
        if (own) send("ATCRA" + from, 2000); else if (header.contains(" ") || header.isEmpty()) send("ATAR", 2000);
        if (told) for (String s : new String[]{"ATFCSH" + to, "ATFCSD300000", "ATFCSM1"}) send(s, 2000);
        else if (header.endsWith("flow")) send("ATFCSM0", 2000);
        header = next;
    }

    /** One line out, and everything up to the prompt back. A Bluetooth stream has no time limit of its own. */
    private String send(String line, long most) throws IOException, InterruptedException {
        while (in.available() > 0) if (in.read() < 0) throw new IOException("closed"); // Left over from an answer that came too late.
        out.write((line + "\r").getBytes(StandardCharsets.US_ASCII));
        out.flush();
        StringBuilder s = new StringBuilder();
        long end = SystemClock.elapsedRealtime() + most;
        while (SystemClock.elapsedRealtime() < end) {
            if (!mine()) throw new InterruptedException();
            if (in.available() == 0) { Thread.sleep(8); continue; }
            int c = in.read();
            if (c < 0) throw new IOException("closed");
            if (c == '>') { silences = 0; return s.toString().trim(); }
            if (c != 0) s.append((char) c);
        }
        if (++silences >= 3) throw new IOException("no answer to " + line);
        return s.toString().trim();
    }

    private static String flat(String s) { return s.replaceAll("\\s+", " "); }

    // ---- Reading the answers ----

    /**
     * The bytes after the given start, or null. A short answer is one line. A long one is its length in hex, then numbered lines: "027", "0:6223019E48AF", "1:20...".
     */
    static byte[] data(String answer, String start) {
        StringBuilder joined = new StringBuilder();
        int length = -1;
        for (String raw : answer.split("[\\r\\n]+")) {
            String l = raw.replace(" ", "").toUpperCase(Locale.ROOT);
            int colon = l.indexOf(':');
            if (colon == 1) joined.append(l.substring(2));
            else if (l.matches("[0-9A-F]{3}")) length = Integer.parseInt(l, 16);
            else if (l.startsWith(start) && l.matches("([0-9A-F]{2})+")) return bytes(l.substring(start.length()));
        }
        String all = joined.toString();
        if (!all.startsWith(start) || !all.matches("([0-9A-F]{2})+") || length < 0 || all.length() < length * 2) return null; // A line went missing: every byte after it would be wrong.
        return bytes(all.substring(start.length(), length * 2));
    }

    private static byte[] bytes(String hex) {
        byte[] b = new byte[hex.length() / 2];
        for (int i = 0; i < b.length; i++) b[i] = (byte) Integer.parseInt(hex.substring(i * 2, i * 2 + 2), 16);
        return b;
    }
}
