package com.aowmod.gl.android;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.os.Build;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;

import java.util.concurrent.ConcurrentLinkedQueue;

import javax.microedition.lcdui.Bridge;
import javax.microedition.lcdui.Displayable;
import javax.microedition.lcdui.Graphics;

/**
 * Renders the 240x320 MIDP screen scaled to the phone screen (nearest neighbour, aspect kept),
 * draws the on-screen keypad and turns touches into MIDP key/pointer events.
 */
public class GameView extends SurfaceView implements SurfaceHolder.Callback, Runnable {
    private static final int GW = 240, GH = 320;
    private static final int KEY_DOWN = 0, KEY_UP = 1, PTR_DOWN = 2, PTR_DRAG = 3, PTR_UP = 4;

    private final Bitmap screen = Bitmap.createBitmap(GW, GH, Bitmap.Config.ARGB_8888);
    private final Graphics g = Bridge.createGraphics(new Canvas(screen), GW, GH);
    private final Paint blit = new Paint();
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Rect src = new Rect(0, 0, GW, GH);
    private final Rect dst = new Rect();
    private final VirtualPad pad = new VirtualPad();
    private final ConcurrentLinkedQueue<int[]> events = new ConcurrentLinkedQueue<int[]>();
    private final Touch touch = new Touch(events);

    // per touch pointer: key code held by the pad, or game-pointer mode
    private final int[] heldKey = new int[16];
    private final boolean[] gamePtr = new boolean[16];

    // diagnostics
    private final Paint dbgText = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dbgBg = new Paint();
    private java.util.List<String> dbgThreads = new java.util.ArrayList<String>();
    private long dbgNext, dbgSecStart = System.currentTimeMillis();
    private int dbgFrames, dbgFps;
    private long lastDbgTick;
    private long pressT;
    private float pressX, pressY;

    private volatile boolean surfaceReady;
    private volatile boolean running;
    private Thread thread;

    public GameView(Context ctx) {
        super(ctx);
        screen.eraseColor(0xFF000000);
        blit.setFilterBitmap(false);
        blit.setAntiAlias(false);
        java.util.Arrays.fill(heldKey, VirtualPad.NONE);
        getHolder().addCallback(this);
        setFocusable(true);
    }

    // ---------------------------------------------------------------- surface / layout
    public void surfaceCreated(SurfaceHolder h) {
        surfaceReady = true;
        running = true;
        thread = new Thread(this, "AoW-Render");
        thread.start();
    }

    public void surfaceChanged(SurfaceHolder h, int format, int w, int hgt) {
        layout(w, hgt);
        Bridge.requestRepaint();
    }

    public void surfaceDestroyed(SurfaceHolder h) {
        surfaceReady = false;
        running = false;
        if (thread != null) {
            try { thread.join(1000); } catch (InterruptedException ignored) { }
            thread = null;
        }
        events.clear();
        pad.releaseAll();
    }

    private void layout(int w, int h) {
        float s = Math.min(w / (float) GW, h / (float) GH);
        float gw = GW * s, gh = GH * s;
        float left = (w - gw) / 2f;
        boolean panel = (h - gh) >= 0.30f * w;
        float top = panel ? 0f : (h - gh) / 2f;
        dst.set(Math.round(left), Math.round(top), Math.round(left + gw), Math.round(top + gh));
        if (panel) {
            pad.layout(0, dst.bottom, w, h, false);
        } else {
            float ph = Math.min(h * 0.55f, w * 0.95f);
            pad.layout(0, h - ph, w, h, true);
        }
    }

    // ---------------------------------------------------------------- touch input
    @Override
    public boolean onTouchEvent(MotionEvent e) {
        int act = e.getActionMasked();
        if (act == MotionEvent.ACTION_DOWN) { pressT = System.currentTimeMillis(); pressX = e.getX(); pressY = e.getY(); }
        if (act == MotionEvent.ACTION_UP && pressT != 0
                && System.currentTimeMillis() - pressT > 1200
                && Math.abs(e.getX() - pressX) < 30 && Math.abs(e.getY() - pressY) < 30 && dst.contains((int) pressX, (int) pressY)) {
            Host.debug = !Host.debug;
        }
        switch (act) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_POINTER_DOWN: {
                int i = e.getActionIndex();
                touchDown(e.getPointerId(i), e.getX(i), e.getY(i));
                break;
            }
            case MotionEvent.ACTION_MOVE:
                for (int i = 0; i < e.getPointerCount(); i++) touchMove(e.getPointerId(i), e.getX(i), e.getY(i));
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_POINTER_UP: {
                int i = e.getActionIndex();
                touchUp(e.getPointerId(i), e.getX(i), e.getY(i));
                break;
            }
            case MotionEvent.ACTION_CANCEL:
                for (int id = 0; id < heldKey.length; id++) touchUp(id, -1, -1);
                break;
            default:
                break;
        }
        return true;
    }

    private void touchDown(int id, float x, float y) {
        if (id < 0 || id >= heldKey.length) return;
        int code = pad.hit(x, y);
        if (code != VirtualPad.NONE) {
            press(id, code);
        } else if (dst.contains((int) x, (int) y)) {
            gamePtr[id] = true;
            events.add(new int[] { PTR_DOWN, gx(x), gy(y) });
        }
    }

    private void touchMove(int id, float x, float y) {
        if (id < 0 || id >= heldKey.length) return;
        if (gamePtr[id]) {
            events.add(new int[] { PTR_DRAG, gx(x), gy(y) });
            return;
        }
        int code = pad.hit(x, y);
        if (code != heldKey[id]) {
            release(id);
            if (code != VirtualPad.NONE) press(id, code);
        }
    }

    private void touchUp(int id, float x, float y) {
        if (id < 0 || id >= heldKey.length) return;
        if (gamePtr[id]) {
            gamePtr[id] = false;
            events.add(new int[] { PTR_UP, gx(x), gy(y) });
        }
        release(id);
    }

    private void press(int id, int code) {
        heldKey[id] = code;
        pad.setPressed(code, true);
        events.add(new int[] { KEY_DOWN, code, 0 });
        Probe.keyDown(code);
    }

    private void release(int id) {
        int code = heldKey[id];
        if (code == VirtualPad.NONE) return;
        heldKey[id] = VirtualPad.NONE;
        pad.setPressed(code, false);
        events.add(new int[] { KEY_UP, code, 0 });
        Probe.keyUp(code);
    }

    private int gx(float x) { return Math.max(0, Math.min(GW - 1, (int) ((x - dst.left) * GW / (float) dst.width()))); }
    private int gy(float y) { return Math.max(0, Math.min(GH - 1, (int) ((y - dst.top) * GH / (float) dst.height()))); }

    /** Key from a physical keyboard / hardware button. */
    public void sendKey(boolean down, int code) {
        events.add(new int[] { down ? KEY_DOWN : KEY_UP, code, 0 });
        pad.setPressed(code, down);
    }

    // ---------------------------------------------------------------- render thread
    private boolean skipPresent;

    public void run() {
        while (running) {
            try {
                dispatchEvents();
                if (Host.debug) Probe.tick(Bridge.current());
                boolean repaint = Bridge.takeRepaint();
                repaint |= pad.takeDirty();
                if (repaint && surfaceReady) {
                    Displayable d = Bridge.current();
                    if (d instanceof javax.microedition.lcdui.Canvas) {
                        Bridge.resetGraphics(g);
                        try {
                            Bridge.paint((javax.microedition.lcdui.Canvas) d, g);
                            skipPresent = touch.afterPaint(d, screen);
                        } catch (Throwable t) {
                            Host.reportError("paint", t);
                        }
                    }
                    if (skipPresent) skipPresent = false; else present();
                } else if (Host.debug && surfaceReady && System.currentTimeMillis() - lastDbgTick > 500) {
                    lastDbgTick = System.currentTimeMillis();
                    present();
                } else {
                    try { Thread.sleep(3); } catch (InterruptedException ignored) { }
                }
            } catch (Throwable t) {
                Host.reportError("render", t);
                try { Thread.sleep(50); } catch (InterruptedException ignored) { }
            }
        }
    }

    private void dispatchEvents() {
        int[] ev;
        while ((ev = events.poll()) != null) {
            Displayable d = Bridge.current();
            if (!(d instanceof javax.microedition.lcdui.Canvas)) continue;
            javax.microedition.lcdui.Canvas c = (javax.microedition.lcdui.Canvas) d;
            try {
                if (ev[0] >= PTR_DOWN && touch.handle(c, ev[0], ev[1], ev[2])) continue;
                switch (ev[0]) {
                    case KEY_DOWN: Bridge.keyPressed(c, ev[1]); break;
                    case KEY_UP: Bridge.keyReleased(c, ev[1]); break;
                    case PTR_DOWN: Bridge.pointerPressed(c, ev[1], ev[2]); break;
                    case PTR_DRAG: Bridge.pointerDragged(c, ev[1], ev[2]); break;
                    default: Bridge.pointerReleased(c, ev[1], ev[2]); break;
                }
            } catch (Throwable t) {
                Host.reportError("input", t);
            }
        }
    }

    private void present() {
        SurfaceHolder h = getHolder();
        Canvas c = null;
        try {
            c = Build.VERSION.SDK_INT >= 26 ? h.lockHardwareCanvas() : h.lockCanvas();
            if (c == null) return;
            c.drawColor(0xFF000000);
            c.drawBitmap(screen, src, dst, blit);
            touch.drawOverlay(c, dst);
            pad.draw(c);
            dbgFrames++;
            if (Host.debug) drawDebug(c);
            if (Host.error != null) drawError(c);
        } catch (Throwable t) {
            // surface went away while drawing; the next frame will recover
        } finally {
            if (c != null) {
                try { h.unlockCanvasAndPost(c); } catch (Throwable ignored) { }
            }
        }
    }

    private void drawDebug(Canvas c) {
        long now = System.currentTimeMillis();
        if (now - dbgSecStart >= 1000) { dbgFps = dbgFrames; dbgFrames = 0; dbgSecStart = now; }
        if (now >= dbgNext) { dbgNext = now + 1000; try { dbgThreads = Host.threadLines(); } catch (Throwable ignored) { } }
        java.util.ArrayList<String> lines = new java.util.ArrayList<String>();
        lines.add("DEBUG (tahan 1 dtk di layar game = tutup)  fps=" + dbgFps
                + "  screen=" + (Bridge.current() == null ? "null" : Bridge.current().getClass().getName()));
        lines.addAll(dbgThreads);
        for (String l : Host.logLines()) lines.add(l);
        float size = Math.max(11f, getWidth() / 60f);
        dbgText.setTextSize(size);
        dbgText.setColor(0xFF66FF66);
        dbgBg.setColor(0xB0000000);
        int top = dst.top;
        c.drawRect(0, top, getWidth(), top + lines.size() * (size + 2f) + size * 0.5f, dbgBg);
        float y = top + size * 1.1f;
        for (String l : lines) {
            if (l.length() > 110) l = l.substring(0, 110);
            c.drawText(l, size * 0.4f, y, dbgText);
            y += size + 2f;
        }
    }

    private void drawError(Canvas c) {
        String[] lines = Host.error.split("\n");
        float size = Math.max(14f, getWidth() / 42f);
        text.setTextSize(size);
        text.setColor(0xFFFF8080);
        float h = Math.min(lines.length, 40) * (size + 2f) + size;
        Paint bg = new Paint();
        bg.setColor(0xDD000000);
        c.drawRect(0, 0, getWidth(), h, bg);
        float y = size * 1.4f;
        for (int i = 0; i < lines.length && i < 40; i++) {
            c.drawText(lines[i], size * 0.5f, y, text);
            y += size + 2f;
        }
    }
}
