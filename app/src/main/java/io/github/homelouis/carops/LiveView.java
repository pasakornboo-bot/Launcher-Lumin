package io.github.homelouis.carops;

import android.app.ActivityManager;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.opengl.GLES30;
import android.opengl.GLSurfaceView;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.Choreographer;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

/**
 * The moving backgrounds. It lies behind the window, so the cards above it are not redrawn when it moves.
 * It draws only as often as needed: every frame, half of them, or once a second when nothing changes.
 */
final class LiveView extends GLSurfaceView implements GLSurfaceView.Renderer, Choreographer.FrameCallback {
    static final List<String> SCENES = List.of("road", "sky", "terrain", "bars", "glow", "rings");
    static final List<String> CARS = List.of("civic", "city", "jazz", "hrv", "crv", "ativ", "cross", "yaris", "fortuner", "estima12", "estima18",
            "pajero", "triton", "tiida", "swift", "goodcat", "lumin", "suv", "pickup", "ev", "sport");
    static final String WHOLE = "#version 300 es\nin vec2 p;uniform vec4 v;out vec2 q;void main(){q=v.xy+vec2(p.x*.5+.5,.5-p.y*.5)*v.zw;gl_Position=vec4(p,0,1);}";
    private static final int[] WIDTHS = {1500, 1250, 1000, 800, 640}; // Pixels drawn across; the screen's own hardware enlarges it.
    /** The car is drawn over the enlarged road with the screen's own pixels, unless the unit is so slow that it needs one of the last widths. */
    private static final int FULL = 2048, SLOW = 3;
    static final int START = 1; // The width a unit begins with.
    private static final int SHOT = 480;
    private static final float QUIET = .13f;

    /** What the driver chose and what the car does now. The screen thread writes it, the drawing thread reads it. */
    static final class State {
        volatile String scene = "road", air = "dry", night = "city", car = "civic", colour = "grey", motion = "full";
        volatile boolean dark, playing, left; // left: the steering wheel is on the left, so the road is mirrored.
        volatile float speed, steer, hour = 12, share, dialX = 588, dialY = 400;
        volatile int code;
    }

    final State state;
    final boolean low; // The driver chose the mode for slow units. Without it, nothing here may differ.
    private final IntConsumer onLevel;
    private final int first;
    private final long born = SystemClock.uptimeMillis();
    private final Consumer<Bitmap> onShot;
    private final Runnable onFail;
    private final ExecutorService worker;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final float[] view = {0, 54, 1250, 696}, seen = {0, 54, 1250, 696};

    // Screen thread.
    private boolean showing;
    private int level, tick, fixedWide, fixedHigh;
    private volatile int roadWide;
    private final Runnable slow = this::next;

    // Drawing thread.
    private Gl gl;
    private Road road;
    private Gl.Program flat;
    private int wide, high, frames, skipped, layer, layerStore, layerWide, layerHigh;
    private long last, measured;
    private double t;
    private final float[] skies = new float[6];
    private boolean firstSky = true;
    private float sound = QUIET; // How high the fins stand, 0 to 1.
    private volatile boolean busy = true, loaded;
    private volatile long shotDue;
    private String shotOf = "";

    /** Backgrounds made to fit between the cards, which must be mirrored with them. */
    static boolean turns(String scene) { return scene.equals("road") || scene.equals("bars"); }

    static boolean supported(Context c) {
        return c.getSystemService(ActivityManager.class).getDeviceConfigurationInfo().reqGlEsVersion >= 0x30000;
    }

    /** first: the width to begin with, 0 to 4. Only a low one tells onLevel when it goes down. */
    LiveView(Context c, State state, ExecutorService worker, Consumer<Bitmap> onShot, Runnable onFail, boolean low, int first, IntConsumer onLevel) {
        super(c);
        this.low = low;
        this.first = first;
        this.onLevel = onLevel;
        level = Math.max(0, Math.min(WIDTHS.length - 1, first));
        this.state = state;
        this.worker = worker;
        this.onShot = onShot;
        this.onFail = onFail;
        setEGLContextClientVersion(3);
        setEGLConfigChooser(8, 8, 8, 0, 0, 0);
        setPreserveEGLContextOnPause(false);
        setRenderer(this);
        setRenderMode(RENDERMODE_WHEN_DIRTY);
    }

    // ---- When to draw (screen thread) ----

    void show(boolean on) {
        if (on == showing) return;
        showing = on;
        main.removeCallbacks(slow);
        Choreographer.getInstance().removeFrameCallback(this);
        if (on) next();
    }

    /** Something was changed by hand: draw now, and give the glass a new picture. */
    void changed() {
        shotDue = SystemClock.uptimeMillis() + 2500;
        busy = true;
        size();
        main.removeCallbacks(slow);
        Choreographer.getInstance().removeFrameCallback(this);
        if (showing) next();
    }

    private void next() {
        requestRender();
        schedule();
    }

    private void schedule() {
        if (!showing) return;
        if (busy) Choreographer.getInstance().postFrameCallback(this);
        else main.postDelayed(slow, state.motion.equals("off") ? 5000 : 500);
    }

    @Override public void doFrame(long nanos) {
        if (everyFrame() || !loaded || ++tick % 2 == 0) requestRender();
        schedule();
    }

    private boolean everyFrame() { return state.motion.equals("full") && !low; }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        size();
    }

    private void size() {
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) return;
        float u = Look.unit(w, h);
        roadWide = Math.min(w, Math.round(WIDTHS[level] * Math.min(1, (float) Math.sqrt(1.67f * w / h)))); // As many pixels in all on an upright screen.
        int across = state.scene.equals("road") && level < SLOW ? Math.min(w, FULL) : roadWide, down = Math.round(across * h / (float) w);
        // The car stays between the cards, which are stretched to fill a wider screen.
        float vw = w / u, vh = h / u;
        // The bar with the apps grows with the height, so lift the car above it.
        float lift = !state.scene.equals("road") ? 0 : Look.tall(w, h) ? 120 : 124 * (vh / 696 - 1);
        queueEvent(() -> { view[0] = 640 - 640 * vw / 1250; view[1] = 750 - vh + lift; view[2] = vw; view[3] = vh; });
        if (across != fixedWide || down != fixedHigh) {
            fixedWide = across;
            fixedHigh = down;
            getHolder().setFixedSize(across, down);
        }
    }

    // ---- Drawing thread ----

    @Override public void onSurfaceCreated(GL10 g, EGLConfig c) {
        if (gl != null) gl.drop();
        road = null;
        flat = null;
        loaded = false;
        layer = layerStore = layerWide = 0; // They went with the old context.
        shotOf = "";
        gl = new Gl(getContext().getAssets(), worker, this::queueEvent, low);
        try {
            road = new Road(gl, view, seen);
            road.thrifty = low;
            flat = gl.program(WHOLE, "flat.glsl");
        } catch (IOException e) {
            Log.e("CarOps", "background", e);
            road = null;
            main.post(onFail);
        }
    }

    @Override public void onSurfaceChanged(GL10 g, int w, int h) {
        wide = w;
        high = h;
        last = 0;
        busy = true;
        requestRender();
    }

    @Override public void onDrawFrame(GL10 g) {
        if (road == null || flat == null) { busy = false; return; }
        long now = SystemClock.elapsedRealtimeNanos();
        float dt = last == 0 ? 0 : (now - last) / 1e9f;
        boolean still = state.motion.equals("off");
        measure(dt);
        last = now;
        // With motion off, one big step lets light and weather settle at once and nothing travels.
        step(still ? 0 : Math.min(dt, .1f), still);
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0);
        GLES30.glViewport(0, 0, wide, high);
        boolean ok = state.scene.equals("road") && roadWide > 0 && roadWide < wide ? paintLayers() : paint();
        if (!ok) { GLES30.glClearColor(.04f, .06f, .09f, 1); GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT); }
        boolean done = ok && gl.idle();
        if (done && !loaded) { loaded = true; measured = 0; }
        boolean moves = !still && (!state.scene.equals("road") && (!state.scene.equals("bars") || state.playing || sound > QUIET + .01f) || road.moving());
        busy = !done || moves;
        String what = state.scene + state.car + state.colour + state.air + state.night + state.dark + state.left + state.code + Math.round(state.hour * 4);
        if (ok && (done || SystemClock.uptimeMillis() > shotDue + 6000) && (shotOf.isEmpty() || SystemClock.uptimeMillis() >= shotDue) && !what.equals(shotOf)) {
            shotOf = what;
            shoot();
        }
    }

    /** When frames keep coming late, draw fewer pixels instead. */
    private void measure(float dt) {
        if (!loaded || !busy || dt == 0 || dt > .5f) { frames = 0; measured = 0; return; }
        measured += (long) (dt * 1e9f);
        if (++frames < 90) return;
        float ms = measured / 1e6f / frames;
        frames = 0;
        measured = 0;
        if (Log.isLoggable("CarOpsLive", Log.DEBUG)) Log.d("CarOpsLive", ms + " ms at " + wide + "x" + high + ", road " + roadWide);
        if (low && first > START && SystemClock.uptimeMillis() - born < 60_000) return; // It knows its width. Starting up slows everything for a while.
        if (ms > (everyFrame() ? 24 : 42) && ++skipped >= 2) {
            skipped = 0;
            main.post(() -> { if (level < WIDTHS.length - 1) { level++; size(); if (low) onLevel.accept(level); } });
        }
    }

    private void step(float dt, boolean still) {
        State s = state;
        sound = still ? .7f : sound + ((s.playing ? 1 : QUIET) - sound) * (1 - (float) Math.exp(-dt * 2.5f));
        t += s.scene.equals("bars") ? dt * Math.max(0, (sound - QUIET - .01f) / (1 - QUIET)) : dt; // The wave comes to rest with the music.
        road.hour = s.hour;
        road.air = s.air;
        road.night = s.night;
        road.car = s.car;
        road.colour = s.colour;
        road.gentle = s.motion.equals("gentle");
        road.speed = still ? 0 : Math.max(0, s.speed);
        road.steer = still ? 0 : s.left ? -s.steer : s.steer;
        if (s.scene.equals("road")) road.step(still ? 5 : dt);
    }

    private void aim() {
        boolean turn = state.left && turns(state.scene);
        seen[0] = turn ? view[0] + view[2] : view[0];
        seen[1] = view[1];
        seen[2] = turn ? -view[2] : view[2];
        seen[3] = view[3];
    }

    private boolean paint() {
        aim();
        if (!state.scene.equals("road")) return paintFlat();
        if (!road.drawRoad()) return false;
        road.drawCar();
        return true;
    }

    /** The road costs the most to draw, so it gets fewer pixels and is enlarged. The car on top gets all of them and stays sharp. */
    private boolean paintLayers() {
        int w = roadWide, h = Math.max(1, Math.round(w * high / (float) wide));
        if (w != layerWide || h != layerHigh) {
            if (layerWide > 0) {
                GLES30.glDeleteFramebuffers(1, new int[]{layer}, 0);
                GLES30.glDeleteRenderbuffers(1, new int[]{layerStore}, 0);
            }
            int[] made = new int[2];
            GLES30.glGenFramebuffers(1, made, 0);
            GLES30.glGenRenderbuffers(1, made, 1);
            layer = made[0];
            layerStore = made[1];
            layerWide = w;
            layerHigh = h;
            GLES30.glBindRenderbuffer(GLES30.GL_RENDERBUFFER, layerStore);
            GLES30.glRenderbufferStorage(GLES30.GL_RENDERBUFFER, GLES30.GL_RGBA8, w, h);
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, layer);
            GLES30.glFramebufferRenderbuffer(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_RENDERBUFFER, layerStore);
        }
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, layer);
        if (GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER) != GLES30.GL_FRAMEBUFFER_COMPLETE) {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0);
            GLES30.glViewport(0, 0, wide, high);
            return paint();
        }
        aim();
        GLES30.glViewport(0, 0, w, h);
        boolean ok = road.drawRoad();
        GLES30.glBindFramebuffer(GLES30.GL_DRAW_FRAMEBUFFER, 0);
        if (ok) GLES30.glBlitFramebuffer(0, 0, w, h, 0, 0, wide, high, GLES30.GL_COLOR_BUFFER_BIT, GLES30.GL_LINEAR);
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0);
        GLES30.glViewport(0, 0, wide, high);
        if (ok) road.drawCar();
        return ok;
    }

    private boolean paintFlat() {
        String scene = state.scene;
        Gl.Picture a = null, b = null, c1 = null, c2 = null;
        float mixed = 0, rain = 0, night = 0;
        if (scene.equals("sky")) {
            float h = state.hour;
            rain = state.code > 48 ? state.code <= 57 ? .5f : 1 : 0;
            int goal = rain > 0 ? 4 : state.code == 3 && h >= 6 && h < 18.4f ? 5 : h < 5.3f || h >= 19 ? 0 : h < 7 ? 1 : h >= 17.2f ? 2 : 3;
            int one = goal, two = goal;
            for (int i = 0; i < 6; i++) {
                skies[i] = firstSky || state.motion.equals("off") ? i == goal ? 1 : 0 : skies[i] + ((i == goal ? 1 : 0) - skies[i]) * .03f;
                if (i != goal && skies[i] > .01f && (two == goal || skies[i] > skies[two])) two = i;
            }
            firstSky = false;
            a = sky(one);
            b = two == one ? a : sky(two);
            c1 = gl.picture("clouds-a.webp", Gl.REPEAT, Gl.CLAMP);
            c2 = gl.picture("clouds-b.webp", Gl.REPEAT, Gl.CLAMP);
            if (a == null || b == null) return false;
            mixed = two == one ? 0 : skies[two] / (skies[one] + skies[two]);
            night = goal == 0 ? 1 : 0;
        } else if (scene.equals("terrain")) { if ((a = gl.picture("map-terrain.webp", Gl.MIRROR, Gl.CLAMP)) == null) return false; }
        else if (scene.equals("glow")) { if ((a = gl.picture("minimal-glow.webp", Gl.MIRROR, Gl.CLAMP)) == null) return false; }
        else if (scene.equals("bars")) {
            a = gl.picture(state.dark ? "wave-room-dark.webp" : "wave-room-light.webp", Gl.MIRROR, Gl.CLAMP);
            b = gl.picture("wave-metal.webp", Gl.MIRROR, Gl.MIRROR);
            if (a == null || b == null) return false;
        }
        GLES30.glDisable(GLES30.GL_BLEND);
        GLES30.glUseProgram(flat.id);
        Gl.bind(3, c2);
        Gl.bind(2, c1);
        Gl.bind(1, b);
        Gl.bind(0, a);
        GLES30.glUniform1i(flat.at("a"), 0);
        GLES30.glUniform1i(flat.at("b"), 1);
        GLES30.glUniform1i(flat.at("c1"), 2);
        GLES30.glUniform1i(flat.at("c2"), 3);
        GLES30.glUniform4fv(flat.at("v"), 1, seen, 0);
        GLES30.glUniform1f(flat.at("zoom"), Math.max(1, view[3] / 750));
        GLES30.glUniform1i(flat.at("mode"), SCENES.indexOf(scene));
        GLES30.glUniform1f(flat.at("t"), (float) (t % 100_000) * (state.motion.equals("gentle") ? .6f : 1));
        GLES30.glUniform1f(flat.at("mixed"), mixed);
        GLES30.glUniform1f(flat.at("cloud"), c1 == null || c2 == null ? 0 : night > 0 ? .25f : rain > 0 ? .35f : state.code == 0 ? .5f : 1);
        GLES30.glUniform1f(flat.at("rain"), rain);
        GLES30.glUniform1f(flat.at("night"), night);
        GLES30.glUniform1f(flat.at("share"), scene.equals("bars") ? sound : state.share);
        GLES30.glUniform2f(flat.at("dial"), state.dialX, state.dialY);
        GLES30.glUniform1i(flat.at("dark"), state.dark ? 1 : 0);
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4);
        return true;
    }

    /** Mirrored, as all these pictures are: a long screen is wider than they are. */
    private Gl.Picture sky(int i) { return gl.picture("sky-" + new String[]{"night", "dawn", "dusk", "day", "rain", "cloudy"}[i] + ".webp", Gl.MIRROR, Gl.CLAMP); }

    /** A small still copy: the glass blurs it, and other pages use it as their background. */
    private void shoot() {
        int w = SHOT, h = Math.max(1, Math.round(SHOT * high / (float) wide));
        int[] frame = new int[1], store = new int[1];
        GLES30.glGenFramebuffers(1, frame, 0);
        GLES30.glGenRenderbuffers(1, store, 0);
        GLES30.glBindRenderbuffer(GLES30.GL_RENDERBUFFER, store[0]);
        GLES30.glRenderbufferStorage(GLES30.GL_RENDERBUFFER, GLES30.GL_RGBA8, w, h);
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, frame[0]);
        GLES30.glFramebufferRenderbuffer(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_RENDERBUFFER, store[0]);
        GLES30.glViewport(0, 0, w, h);
        paint();
        ByteBuffer pixels = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.nativeOrder());
        GLES30.glReadPixels(0, 0, w, h, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, pixels);
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0);
        GLES30.glDeleteFramebuffers(1, frame, 0);
        GLES30.glDeleteRenderbuffers(1, store, 0);
        for (int i = 3; i < pixels.capacity(); i += 4) pixels.put(i, (byte) 255);
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        b.copyPixelsFromBuffer(pixels);
        Matrix flip = new Matrix();
        flip.setScale(1, -1);
        Bitmap up = Bitmap.createBitmap(b, 0, 0, w, h, flip, false);
        main.post(() -> onShot.accept(up));
    }
}
