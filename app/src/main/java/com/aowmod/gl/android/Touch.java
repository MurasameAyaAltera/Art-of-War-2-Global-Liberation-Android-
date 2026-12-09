package com.aowmod.gl.android;

import android.os.Handler;
import android.os.Looper;

import java.lang.reflect.Field;
import java.util.concurrent.ConcurrentLinkedQueue;

import javax.microedition.lcdui.Bridge;
import javax.microedition.lcdui.Canvas;

/**
 * Sentuhan langsung. Di peta (a.eQ == 1 dan e.aL == -1) atau peta besar (a.eQ == 2) sentuhan
 * diteruskan ke kode sentuh bawaan game (e.g/h/i). Di menu dan layar lain kode bawaan itu tidak
 * bisa dipakai (tabel zona e.iu tidak pernah terisi), jadi sentuhan diubah jadi tombol:
 * swipe = panah, tap = OK.
 */
final class Touch {
    static final int KEY_DOWN = 0, KEY_UP = 1;
    private static final int UP = -1, DOWN = -2, LEFT = -3, RIGHT = -4, FIRE = -5;

    private final ConcurrentLinkedQueue<int[]> events;
    private final Handler ui = new Handler(Looper.getMainLooper());

    private Field fEQ, fFZ, fA, fAL, fIL, fIM, fIN, fIO;
    private boolean ready, zonesSet;

    private boolean gameTouch;       // sentuhan yang sedang berlangsung dikirim ke kode bawaan game
    private int startX, startY, anchorX, anchorY;
    private boolean dragged;

    Touch(ConcurrentLinkedQueue<int[]> events) { this.events = events; }

    private static Field field(Class<?> c, String n) throws Exception {
        Field f = c.getDeclaredField(n);
        f.setAccessible(true);
        return f;
    }

    private void init(Object a) {
        if (ready) return;
        try {
            Class<?> ac = a.getClass();
            fEQ = field(ac, "eQ");
            fFZ = field(ac, "fZ");
            fA = field(ac, "A");
            Class<?> ec = fA.getType();
            fAL = field(ec, "aL");
            fIL = field(ec, "il");
            fIM = field(ec, "im");
            fIN = field(ec, "in");
            fIO = field(ec, "io");
            ready = true;
        } catch (Throwable t) {
            Host.reportError("touch-init", t);
        }
    }

    /** true bila layar sekarang peta (kode sentuh bawaan game valid). */
    private boolean mapMode(Object a) {
        try {
            int eq = fEQ.getByte(a);
            Object e = fA.get(a);
            if (e == null) return false;
            if (eq == 2) return true;
            return eq == 1 && fAL.getShort(e) == -1;
        } catch (Throwable t) { return false; }
    }

    private void setZones(Object a) {
        try {
            Object e = fA.get(a);
            if (e == null) return;
            // zona tepi (piksel layar 240x320): kiri/atas/kanan/bawah memicu scroll peta
            fIL.setInt(e, 12);
            fIM.setInt(e, 32);
            fIN.setInt(e, 228);
            fIO.setInt(e, 290);
        } catch (Throwable t) { Host.reportError("touch-zones", t); }
    }

    private void tapKey(final int code) {
        events.add(new int[] { KEY_DOWN, code, 0 });
        ui.postDelayed(new Runnable() {
            public void run() { events.add(new int[] { KEY_UP, code, 0 }); }
        }, 90);
    }

    private void releaseDir(final Object a) {
        ui.postDelayed(new Runnable() {
            public void run() {
                try { fFZ.setByte(a, (byte) -1); } catch (Throwable ignored) { }
            }
        }, 140);
    }

    /** Return true bila event sudah ditangani di sini (jangan diteruskan ke game). */
    boolean handle(Canvas c, int type, int x, int y) {
        init(c);
        if (!ready) return false;
        boolean down = type == 2, drag = type == 3, up = type == 4;
        if (down) {
            gameTouch = mapMode(c);
            if (gameTouch) setZones(c);
            startX = anchorX = x; startY = anchorY = y; dragged = false;
        }
        if (gameTouch) {
            if (up) releaseDir(c);
            return false; // lanjut ke Bridge.pointer*
        }
        // mode menu: swipe jadi panah, tap jadi OK
        if (drag) {
            int dy = y - anchorY, dx = x - anchorX;
            if (Math.abs(dy) >= 14 && Math.abs(dy) >= Math.abs(dx)) {
                tapKey(dy < 0 ? UP : DOWN); anchorY = y; anchorX = x; dragged = true;
            } else if (Math.abs(dx) >= 24 && Math.abs(dx) > Math.abs(dy)) {
                tapKey(dx < 0 ? LEFT : RIGHT); anchorY = y; anchorX = x; dragged = true;
            }
        } else if (up && !dragged && Math.abs(x - startX) < 12 && Math.abs(y - startY) < 12) {
            tapKey(FIRE);
        }
        return true;
    }
}
