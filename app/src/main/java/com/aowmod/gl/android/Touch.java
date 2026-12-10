package com.aowmod.gl.android;

import android.os.Handler;
import android.os.Looper;

import java.lang.reflect.Field;
import java.util.concurrent.ConcurrentLinkedQueue;

import javax.microedition.lcdui.Canvas;

/**
 * Lapisan gesture sentuh. Semua gesture diterjemahkan jadi aksi yang sudah dikenal game:
 * pindah kursor (set e.as/e.at), tombol OK, tombol angka 1/3/7/9, softkey, dan geser kamera.
 *
 * Konteks (dibaca dari state game):
 *  - PETA     : a.eQ==1 dan e.aL==-1
 *  - POPUP    : a.eQ==1 dan e.aL!=-1 (menu bangunan 135-137, menu perintah 145, dialog, dll)
 *  - PETA BESAR: a.eQ==2 (diteruskan ke kode sentuh bawaan game)
 *  - LAINNYA  : menu utama dsb (swipe = panah, tap = OK)
 */
final class Touch {
    static final int KEY_DOWN = 0, KEY_UP = 1;
    private static final int UP = -1, DOWN = -2, LEFT = -3, RIGHT = -4, FIRE = -5, SOFT_L = -6, SOFT_R = -7;
    private static final int K1 = 49, K3 = 51, K7 = 55, K9 = 57;

    // ---- konstanta yang bisa disetel ----
    private static final int LONG_PRESS_MS = 380;
    private static final int SLOP = 6;                 // piksel game: batas tap vs geser
    private static final int HUD_Y = 305;              // area HUD bawah (softkey + slot 1/3/7/9)
    private static final int MENU_L = 40, MENU_T = 94, MENU_W = 160, MENU_H = 135; // kotak menu bangunan
    private static final int CMD_DX = -16, CMD_DY = 7, CMD_BW = 27, CMD_BH = 24;   // tombol menu perintah dari kursor

    private final ConcurrentLinkedQueue<int[]> events;
    private final Handler ui = new Handler(Looper.getMainLooper());

    private Field fEQ, fFZ, fA, fBI, fAL, fAS, fAT, fAU, fAV, fAB, fAC, fEV, fH;
    private Field fHI, fHJ, fHG, fHH, fHP;
    private Field fIL, fIM, fIN, fIO;
    private boolean ready;

    // ---- state sentuhan ----
    private int ctx;                 // 0 peta, 1 popup, 2 peta besar, 3 lainnya
    private int startX, startY, lastX, lastY, anchorX, anchorY;
    private boolean moved, longPressed, boxMode, boxArmed, hudTouch, bigMap;
    private int pressId;

    Touch(ConcurrentLinkedQueue<int[]> events) { this.events = events; }

    // ---------------- refleksi ----------------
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
            fBI = field(ac, "bi");
            fA = field(ac, "A");
            Class<?> ec = fA.getType();
            fAL = field(ec, "aL");
            fAS = field(ec, "as");
            fAT = field(ec, "at");
            fAU = field(ec, "au");
            fAV = field(ec, "av");
            fAB = field(ec, "aB");
            fAC = field(ec, "aC");
            fEV = field(ec, "ev");
            fH = field(ec, "i");
            Class<?> hc = fH.getType();
            fHI = field(hc, "i");
            fHJ = field(hc, "j");
            fHG = field(hc, "g");
            fHH = field(hc, "h");
            fHP = field(hc, "p");
            fIL = field(ec, "il");
            fIM = field(ec, "im");
            fIN = field(ec, "in");
            fIO = field(ec, "io");
            ready = true;
        } catch (Throwable t) {
            Host.reportError("touch-init", t);
        }
    }

    private Object e(Object a) throws Exception { return fA.get(a); }
    private int eq(Object a) { try { return fEQ.getByte(a); } catch (Throwable t) { return -1; } }
    private int al(Object a) { try { return fAL.getShort(e(a)); } catch (Throwable t) { return -1; } }

    private int selCount(Object a) {
        try {
            byte[][] ev = (byte[][]) fEV.get(e(a));
            return ev[0][50];
        } catch (Throwable t) { return 0; }
    }

    private int[] cursorTile(Object a) {
        try {
            Object e = e(a);
            return new int[] { fAS.getByte(e), fAT.getByte(e) };
        } catch (Throwable t) { return new int[] { -1, -1 }; }
    }

    private int[] tileAt(Object a, int x, int y) {
        try {
            Object e = e(a), h = fH.get(e);
            int tx = (x + fAB.getInt(e)) / 30 + fHI.getByte(h);
            int ty = (Math.max(15, Math.min(304, y)) + fAC.getInt(e)) / 20 + fHJ.getByte(h);
            tx = Math.max(0, Math.min(fHG.getByte(h) - 1, tx));
            ty = Math.max(0, Math.min(fHH.getByte(h) - 1, ty));
            return new int[] { tx, ty };
        } catch (Throwable t) { return new int[] { -1, -1 }; }
    }

    private void moveCursor(Object a, int x, int y) {
        try {
            int[] t = tileAt(a, x, y);
            if (t[0] < 0) return;
            Object e = e(a);
            fAS.setByte(e, (byte) t[0]); fAT.setByte(e, (byte) t[1]);
            fAU.setByte(e, (byte) t[0]); fAV.setByte(e, (byte) t[1]);
        } catch (Throwable t) { Host.reportError("touch-cursor", t); }
    }

    private void panCamera(Object a, int dx, int dy) {
        try {
            Object e = e(a), h = fH.get(e);
            int camX = fHI.getByte(h) * 30 + fAB.getInt(e) - dx;
            int camY = fHJ.getByte(h) * 20 + fAC.getInt(e) - dy;
            int hh = fBI.getBoolean(a) ? 320 : 290;
            int maxX = (fHG.getByte(h) - 8) * 30;
            int maxY = (fHH.getByte(h) - fHP.getByte(h)) * 20 + (20 - hh % 20) % 20;
            camX = Math.max(0, Math.min(maxX, camX));
            camY = Math.max(0, Math.min(maxY, camY));
            fAB.setInt(e, camX % 30); fHI.setByte(h, (byte) (camX / 30));
            fAC.setInt(e, camY % 20); fHJ.setByte(h, (byte) (camY / 20));
        } catch (Throwable t) { Host.reportError("touch-pan", t); }
    }

    private void setEdgeZones(Object a) {
        try {
            Object e = e(a);
            fIL.setInt(e, 12); fIM.setInt(e, 32); fIN.setInt(e, 228); fIO.setInt(e, 290);
        } catch (Throwable ignored) { }
    }

    // ---------------- tombol ----------------
    private void key(final int code, long delay) {
        ui.postDelayed(new Runnable() {
            public void run() {
                events.add(new int[] { KEY_DOWN, code, 0 });
                ui.postDelayed(new Runnable() { public void run() { events.add(new int[] { KEY_UP, code, 0 }); } }, 90);
            }
        }, delay);
    }

    private void key(int code) { key(code, 0); }

    // ---------------- gesture ----------------
    /** Return true bila event sudah ditangani (jangan diteruskan ke kode sentuh bawaan game). */
    synchronized boolean handle(Canvas c, int type, int x, int y) {
        init(c);
        if (!ready) return false;
        final Object a = c;
        boolean down = type == 2, drag = type == 3, up = type == 4;

        if (down) {
            pressId++;
            startX = lastX = anchorX = x; startY = lastY = anchorY = y;
            moved = false; longPressed = false; boxMode = false; hudTouch = y >= HUD_Y;
            int q = eq(a);
            bigMap = q == 2;
            if (q == 2) ctx = 2;
            else if (q == 1) ctx = al(a) == -1 ? 0 : 1;
            else ctx = 3;
            if (ctx == 2) { setEdgeZones(a); return false; }
            if (ctx == 0 && !hudTouch) {
                if (boxArmed) { boxMode = true; }
                else scheduleLongPress(a);
            }
            return true;
        }
        if (ctx == 2) {
            if (up) {                                  // lepas: bebaskan tombol arah/OK yang ditanam kode sentuh bawaan
                ui.postDelayed(new Runnable() {
                    public void run() { try { fFZ.setByte(a, (byte) -1); } catch (Throwable ignored) { } }
                }, 140);
            }
            return false;
        }

        if (drag) {
            if (!moved && Math.abs(x - startX) <= SLOP && Math.abs(y - startY) <= SLOP) return true;
            moved = true;
            if (hudTouch) return true;
            if (ctx == 0) {
                if (boxMode) moveCursor(a, x, y);
                else if (!longPressed) panCamera(a, x - lastX, y - lastY);
            } else if (ctx == 1 || ctx == 3) {
                swipeAsArrow(x, y);
            }
            lastX = x; lastY = y;
            return true;
        }

        if (up) {
            if (hudTouch) { if (!moved) hudTap(a, x, y); return true; }
            if (ctx == 0) {
                if (boxMode) { key(FIRE); boxMode = false; boxArmed = false; return true; }
                if (!moved && !longPressed) tapMap(a, x, y);
            } else if (ctx == 1) {
                if (!moved) tapPopup(a, x, y);
            } else if (ctx == 3) {
                if (!moved) key(FIRE);
            }
        }
        return true;
    }

    private void scheduleLongPress(final Object a) {
        final int id = pressId;
        ui.postDelayed(new Runnable() {
            public void run() {
                synchronized (Touch.this) {
                    if (id != pressId || moved || ctx != 0 || longPressed) return;
                    longPressed = true;
                    moveCursor(a, startX, startY);
                    boolean sel = selCount(a) > 0;
                    key(FIRE, 60);       // tanpa seleksi: mulai kotak seleksi; dengan seleksi: buka menu perintah
                    if (!sel) boxMode = true;
                    Host.log("sentuh: tahan " + (sel ? "-> menu perintah" : "-> kotak seleksi"));
                }
            }
        }, LONG_PRESS_MS);
    }

    private void tapMap(Object a, int x, int y) {
        int[] cur = cursorTile(a), t = tileAt(a, x, y);
        boolean same = cur[0] == t[0] && cur[1] == t[1];
        boolean sel = selCount(a) > 0;
        if (same) { key(FIRE); return; }          // tap kedua di tempat yang sama = OK (pilih / buka menu bangunan)
        moveCursor(a, x, y);
        if (!sel) return;                          // tanpa seleksi: hanya pindahkan kursor
        // ada unit terseleksi: perintahkan bergerak / serang
        key(FIRE, 80);
        final Object aa = a;
        ui.postDelayed(new Runnable() {
            public void run() {
                int l = al(aa);
                if (l == 145) key(K3);                  // menu perintah terbuka (tanah kosong) -> bergerak
                else if (l >= 135 && l <= 137) key(SOFT_R); // ternyata bangunan sendiri: tutup menu, kursor saja
            }
        }, 380);
    }

    private void tapPopup(Object a, int x, int y) {
        int l = al(a);
        if (l == 145) {                            // menu perintah (1 / 3 / 7 / 9)
            try {
                Object e = e(a), h = fH.get(e);
                int cx = (fAS.getByte(e) - fHI.getByte(h)) * 30 - fAB.getInt(e);
                int cy = (fAT.getByte(e) - fHJ.getByte(h)) * 20 - fAC.getInt(e);
                int x0 = cx + CMD_DX, y0 = cy + CMD_DY;
                if (y >= y0 - 4 && y < y0 + CMD_BH && x >= x0 && x < x0 + 4 * CMD_BW) {
                    int idx = (x - x0) / CMD_BW;
                    int k = idx == 0 ? K1 : idx == 1 ? K3 : idx == 2 ? K7 : K9;
                    if (k == K1) boxArmed = true;       // tombol 1: buka kotak seleksi lagi, geser berikutnya menyeleksi
                    key(k);
                    Host.log("sentuh: tombol menu " + (idx == 0 ? 1 : idx == 1 ? 3 : idx == 2 ? 7 : 9));
                }
            } catch (Throwable t) { Host.reportError("touch-cmd", t); }
            return;
        }
        if (l >= 135 && l <= 137) {                // menu bangunan: tap di dalam kotak = OK
            if (x >= MENU_L && x < MENU_L + MENU_W && y >= MENU_T && y < MENU_T + MENU_H) key(FIRE);
            return;
        }
        key(FIRE);                                 // dialog lain: tap = OK
    }

    private void hudTap(Object a, int x, int y) {
        if (x < 32) key(SOFT_L);
        else if (x >= 208) { boxArmed = false; key(SOFT_R); }
        else if (x >= 55 && x < 88) key(K1);
        else if (x >= 88 && x < 121) key(K3);
        else if (x >= 121 && x < 154) key(K7);
        else if (x >= 154 && x < 187) key(K9);
    }

    private void swipeAsArrow(int x, int y) {
        int dy = y - anchorY, dx = x - anchorX;
        if (Math.abs(dy) >= 14 && Math.abs(dy) >= Math.abs(dx)) {
            key(dy < 0 ? UP : DOWN); anchorY = y; anchorX = x;
        } else if (Math.abs(dx) >= 24 && Math.abs(dx) > Math.abs(dy)) {
            key(dx < 0 ? LEFT : RIGHT); anchorY = y; anchorX = x;
        }
    }
}
