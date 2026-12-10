package com.aowmod.gl.android;

import android.graphics.Bitmap;
import android.graphics.Paint;
import android.graphics.Rect;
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
    // menu perintah 1/3/7/9 ditampilkan di tepi kanan (koordinat game), tersusun dari atas ke bawah
    private static final int CMD_X = 199, CMD_Y0 = 60, CMD_W = 38, CMD_H = 31, CMD_STEP = 35;
    private static final int SRC_W = 27, SRC_H = 22;     // ukuran tombol asli di bitmap game

    private final ConcurrentLinkedQueue<int[]> events;
    private final Handler ui = new Handler(Looper.getMainLooper());

    private Field fEQ, fFZ, fGB, fA, fBI, fAL, fAS, fAT, fAU, fAV, fAB, fAC, fEV, fEW, fH;
    private java.lang.reflect.Method mU, mV, mW, mX, mR;
    private Field fHI, fHJ, fHG, fHH, fHP;
    private Field fIL, fIM, fIN, fIO;
    private Field fDO, fDP, fBR;
    private final Bitmap[] cmdBmp = new Bitmap[4];
    private final Paint cmdPaint = new Paint();
    private volatile boolean cmdCaptured;
    private int cmdCount, stableFrames, lastDo = -1, lastDp = -1;
    private boolean swiped;
    private boolean ready;

    // ---- state sentuhan ----
    private int ctx;                 // 0 peta, 1 popup, 2 peta besar, 3 lainnya
    private int startX, startY, lastX, lastY, anchorX, anchorY;
    private boolean moved, longPressed, boxMode, hudTouch, bigMap;
    private boolean holdActive, pendingConfirm;
    private int accX, accY;
    private int pressId;
    private int edgeX, edgeY;        // tombol arah yang ditekan berulang saat jari di tepi layar (mode kotak seleksi)
    private boolean edgeOn;
    private static final int EDGE_L = 24, EDGE_R = 216, EDGE_T = 44, EDGE_B = 280, EDGE_MS = 100;

    private final Runnable edgeTick = new Runnable() {
        public void run() {
            synchronized (Touch.this) {
                if (!boxMode || (edgeX == 0 && edgeY == 0)) { edgeOn = false; return; }
                if (edgeX != 0) key(edgeX);
                if (edgeY != 0) key(edgeY);
            }
            ui.postDelayed(this, EDGE_MS);
        }
    };

    /** Mode kotak seleksi: jari di tepi layar menekan tombol arah berulang, jadi game menggeser kamera dan kotak membesar ke layar sebelah. */
    private void updateEdge(int x, int y) {
        edgeX = x < EDGE_L ? LEFT : x > EDGE_R ? RIGHT : 0;
        edgeY = y < EDGE_T ? UP : y >= EDGE_B ? DOWN : 0;
        if ((edgeX != 0 || edgeY != 0) && !edgeOn) { edgeOn = true; ui.postDelayed(edgeTick, EDGE_MS); }
    }

    Touch(ConcurrentLinkedQueue<int[]> events) { this.events = events; }

    // ---------------- refleksi ----------------
    private static Field field(Class<?> c, String n) throws Exception {
        Field f = c.getDeclaredField(n);
        f.setAccessible(true);
        return f;
    }

    private static java.lang.reflect.Method meth(Class<?> c, String n) throws Exception {
        java.lang.reflect.Method m = c.getDeclaredMethod(n);
        m.setAccessible(true);
        return m;
    }

    private void init(Object a) {
        if (ready) return;
        try {
            Class<?> ac = a.getClass();
            fEQ = field(ac, "eQ");
            fFZ = field(ac, "fZ");
            fGB = field(ac, "gb");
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
            fEW = field(ec, "ew");
            mU = meth(ec, "u"); mV = meth(ec, "v"); mW = meth(ec, "w"); mX = meth(ec, "x"); mR = meth(ec, "R");
            fH = field(ec, "i");
            Class<?> hc = fH.getType();
            fHI = field(hc, "i");
            fHJ = field(hc, "j");
            fHG = field(hc, "g");
            fHH = field(hc, "h");
            fHP = field(hc, "p");
            fDO = field(ec, "do"); fDP = field(ec, "dp"); fBR = field(ec, "br");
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

    /** Geser kamera lewat rutin scroll asli game (u/v/w/x) supaya cache objek ikut bergeser; kursor dipulihkan. */
    private void panCamera(Object a, int dx, int dy) {
        accX += dx; accY += dy;
        while (accX >= 30)  { postStep(a, 0); accX -= 30; }   // jari ke kanan -> kamera ke kiri
        while (accX <= -30) { postStep(a, 1); accX += 30; }
        while (accY >= 20)  { postStep(a, 2); accY -= 20; }   // jari ke bawah -> kamera ke atas
        while (accY <= -20) { postStep(a, 3); accY += 20; }
    }

    /** Langkah kamera dijalankan di thread game (setelah update frame) supaya tidak bentrok dengan logika game. */
    private void postStep(final Object a, final int dir) {
        javax.microedition.lcdui.Bridge.postGame(new Runnable() { public void run() { camStep(a, dir); } });
    }

    private void camStep(Object a, int dir) {
        try {
            Object e = e(a), h = fH.get(e);
            int hi = fHI.getByte(h), hj = fHJ.getByte(h);
            int g = fHG.getByte(h), hh = fHH.getByte(h), p = fHP.getByte(h);
            byte as0 = fAS.getByte(e), at0 = fAT.getByte(e);
            switch (dir) {
                case 0: if (hi <= 0) return;           fAS.setByte(e, (byte) (hi + 1)); mU.invoke(e); break;
                case 1: if (hi + 8 >= g) return;       fAS.setByte(e, (byte) (hi + 6)); mV.invoke(e); break;
                case 2: if (hj <= 0) return;           fAT.setByte(e, (byte) (hj + 3)); mW.invoke(e); break;
                default: if (hj + p >= hh) return;     fAT.setByte(e, (byte) (hj + p - 3)); mX.invoke(e); break;
            }
            // kembalikan kursor, tapi jepit ke area yang terlihat supaya game tidak menarik kamera kembali ke kursor
            int hi2 = fHI.getByte(h), hj2 = fHJ.getByte(h), p2 = fHP.getByte(h);
            int cx = Math.max(hi2, Math.min(hi2 + 7, as0)), cy = Math.max(hj2, Math.min(hj2 + p2 - 1, at0));
            fAS.setByte(e, (byte) cx); fAT.setByte(e, (byte) cy);
            fAU.setByte(e, (byte) cx); fAV.setByte(e, (byte) cy);
        } catch (Throwable t) { Host.reportError("touch-pan", t); }
    }

    private int ew(Object a) { try { return fEW.getByte(e(a)); } catch (Throwable t) { return -1; } }
    private int gb(Object a) { try { return fGB.getInt(a); } catch (Throwable t) { return 0; } }
    private int fz(Object a) { try { return fFZ.getByte(a); } catch (Throwable t) { return -1; } }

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

    /** Tahan OK seperti tombol fisik: game baru menganggap "tahan" setelah ~4 frame (a.gb == 4). Lepas begitu sudah terbaca. */
    private void holdFire(final Object a) {
        holdActive = true;
        events.add(new int[] { KEY_DOWN, FIRE, 0 });
        final long t0 = System.currentTimeMillis();
        ui.postDelayed(new Runnable() {
            public void run() {
                long dt = System.currentTimeMillis() - t0;
                boolean done = gb(a) >= 6 || (dt > 150 && fz(a) == -1) || dt > 1500;
                if (!done) { ui.postDelayed(this, 25); return; }
                events.add(new int[] { KEY_UP, FIRE, 0 });
                holdActive = false;
                synchronized (Touch.this) {
                    if (pendingConfirm) { pendingConfirm = false; key(FIRE, 140); }
                }
            }
        }, 25);
    }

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
            accX = accY = 0;
            edgeX = edgeY = 0;
            moved = false; longPressed = false; boxMode = false; swiped = false; hudTouch = y >= HUD_Y;
            int q = eq(a);
            bigMap = q == 2;
            if (q == 2) ctx = 2;
            else if (q == 1) ctx = al(a) == -1 ? 0 : 1;
            else ctx = 3;
            if (ctx == 2) { setEdgeZones(a); return false; }
            if (ctx == 1) Host.log("sentuh: popup aL=" + al(a));
            if (ctx == 0 && !hudTouch) {
                if (ew(a) != -1) boxMode = true;       // kotak seleksi sedang terbuka di game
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
            if (!moved) pressId++;                     // mulai geser: batalkan timer tahan
            moved = true;
            if (hudTouch) return true;
            if (ctx == 0) {
                if (boxMode) { moveCursor(a, x, y); refreshBox(a); updateEdge(x, y); }
                else if (!longPressed) panCamera(a, x - lastX, y - lastY);
            } else if (ctx == 1 && al(a) != 145 && !isBuildMenu(al(a))) {
                swipeAsArrow(x, y, 8, 12);
            } else if (ctx == 3) {
                swipeAsArrow(x, y, 14, 24);
            }
            lastX = x; lastY = y;
            return true;
        }

        if (up) {
            pressId++;                                 // batalkan timer tahan yang belum jalan
            edgeX = edgeY = 0;
            if (hudTouch) { if (!moved) hudTap(a, x, y); return true; }
            if (ctx == 0) {
                if (boxMode) {
                    if (longPressed && !moved) return true;   // baru dibuka dengan tahan: biarkan terbuka, geser berikutnya menyeleksi
                    if (!moved) { moveCursor(a, x, y); refreshBox(a); }
                    if (holdActive) pendingConfirm = true; else key(FIRE);
                    boxMode = false;
                    return true;
                }
                if (!moved && !longPressed) tapMap(a, x, y);
            } else if (ctx == 1) {
                if (!moved) tapPopup(a, x, y);
                else if (!swiped && al(a) != 145 && !isBuildMenu(al(a))) flingArrow(x, y);
            } else if (ctx == 3) {
                if (!moved) key(FIRE);
            }
        }
        return true;
    }

    private void refreshBox(Object a) {
        final Object aa = a;
        javax.microedition.lcdui.Bridge.postGame(new Runnable() {
            public void run() { try { if (ew(aa) != -1) mR.invoke(e(aa)); } catch (Throwable ignored) { } }
        });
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
                    holdFire(a);         // tahan OK: tanpa seleksi -> kotak seleksi; dengan seleksi -> menu perintah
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

    private static boolean isBuildMenu(int l) { return l >= 135 && l <= 137; }

    private void tapPopup(Object a, int x, int y) {
        int l = al(a);
        if (l == 145) {                            // menu perintah di tepi kanan: 1 / 3 / 7 / 9 dari atas ke bawah
            Host.log("sentuh: tap menu perintah x=" + x + " y=" + y);
            if (x >= CMD_X - 2 && x < CMD_X + CMD_W + 4) {
                int idx = (y - CMD_Y0 + 2) / CMD_STEP;
                if (y >= CMD_Y0 - 2 && idx >= 0 && idx < Math.max(cmdCount, 2) && (y - CMD_Y0) - idx * CMD_STEP < CMD_H + 2) {
                    int k = idx == 0 ? K1 : idx == 1 ? K3 : idx == 2 ? K7 : K9;
                    key(k);
                    Host.log("sentuh: tombol menu " + (idx == 0 ? 1 : idx == 1 ? 3 : idx == 2 ? 7 : 9));
                }
            }
            return;
        }
        if (isBuildMenu(l)) {                      // menu bangunan: dalam kotak = OK, di luar kotak = arah sesuai sisi
            int ox = x < MENU_L ? MENU_L - x : x >= MENU_L + MENU_W ? x - (MENU_L + MENU_W) + 1 : 0;
            int oy = y < MENU_T ? MENU_T - y : y >= MENU_T + MENU_H ? y - (MENU_T + MENU_H) + 1 : 0;
            if (ox == 0 && oy == 0) { key(FIRE); Host.log("sentuh: tap OK"); }
            else if (ox >= oy) { key(x < MENU_L ? LEFT : RIGHT); Host.log("sentuh: tap " + (x < MENU_L ? "kiri" : "kanan")); }
            else { key(y < MENU_T ? UP : DOWN); Host.log("sentuh: tap " + (y < MENU_T ? "atas" : "bawah")); }
            return;
        }
        key(FIRE);                                 // dialog lain: tap = OK
    }

    private void hudTap(Object a, int x, int y) {
        if (x < 32) key(SOFT_L);
        else if (x >= 208) key(SOFT_R);
        else if (x >= 55 && x < 88) key(K1);
        else if (x >= 88 && x < 121) key(K3);
        else if (x >= 121 && x < 154) key(K7);
        else if (x >= 154 && x < 187) key(K9);
    }

    private void swipeAsArrow(int x, int y, int th, int tw) {
        int dy = y - anchorY, dx = x - anchorX;
        if (Math.abs(dy) >= th && Math.abs(dy) >= Math.abs(dx)) {
            key(dy < 0 ? UP : DOWN); anchorY = y; anchorX = x; swiped = true;
            Host.log("sentuh: geser " + (dy < 0 ? "atas" : "bawah"));
        } else if (Math.abs(dx) >= tw && Math.abs(dx) > Math.abs(dy)) {
            key(dx < 0 ? LEFT : RIGHT); anchorY = y; anchorX = x; swiped = true;
            Host.log("sentuh: geser " + (dx < 0 ? "kiri" : "kanan"));
        }
    }

    /** Sapuan cepat pendek di popup: kirim satu arah berdasarkan total perpindahan. */
    private void flingArrow(int x, int y) {
        int dy = y - startY, dx = x - startX;
        if (Math.abs(dx) >= Math.abs(dy) && Math.abs(dx) >= 5) { key(dx < 0 ? LEFT : RIGHT); Host.log("sentuh: sapu " + (dx < 0 ? "kiri" : "kanan")); }
        else if (Math.abs(dy) >= 5) { key(dy < 0 ? UP : DOWN); Host.log("sentuh: sapu " + (dy < 0 ? "atas" : "bawah")); }
    }

    // ---------------- menu perintah 1/3/7/9 di tepi kanan ----------------
    /** Dipanggil dari render thread setelah game selesai menggambar satu frame. */
    boolean afterPaint(Object canvas, Bitmap screen) {
        if (!ready && !canvas.getClass().getName().equals("a")) return false;
        init(canvas);
        if (!ready) return false;
        try {
            Object a = canvas;
            if (eq(a) == 1 && al(a) == 145) {
                if (cmdCaptured) { holdFrames = 0; return false; }
                Object e = e(a);
                int dox = fDO.getInt(e), dpy = fDP.getInt(e), n = fBR.getInt(e) + 2;
                if (dox < 0 || dpy < 0 || n < 2 || n > 4) { stableFrames = 0; return holdFrame(); }
                if (dox == lastDo && dpy == lastDp) stableFrames++; else { stableFrames = 0; lastDo = dox; lastDp = dpy; }
                if (stableFrames < 2) { javax.microedition.lcdui.Bridge.requestRepaint(); return holdFrame(); }
                for (int i = 0; i < n; i++) {
                    int sx = dox + i * SRC_W, sy = dpy;
                    int w = Math.min(SRC_W, 240 - sx), h = Math.min(SRC_H, 320 - sy);
                    if (sx < 0 || sy < 0 || w <= 0 || h <= 0) { cmdBmp[i] = null; continue; }
                    cmdBmp[i] = Bitmap.createBitmap(screen, sx, sy, w, h);
                }
                cmdCount = n;
                fDO.setInt(e, -500); fDP.setInt(e, -500);       // sembunyikan menu asli di dekat kursor
                cmdCaptured = true;
                javax.microedition.lcdui.Bridge.requestRepaint();
                Host.log("sentuh: menu perintah dipindah ke kanan (" + n + " tombol)");
                holdFrames = 0;
                return true;                                    // frame ini masih memuat menu di kursor: jangan ditampilkan
            } else if (cmdCaptured || stableFrames != 0) {
                cmdCaptured = false; stableFrames = 0; lastDo = lastDp = -1;
                for (int i = 0; i < 4; i++) cmdBmp[i] = null;
                holdFrames = 0;
            }
        } catch (Throwable t) { Host.reportError("cmd-menu", t); }
        return false;
    }

    private int holdFrames;
    /** Jangan tampilkan frame yang menggambar menu di kursor (maks 10 frame berturut-turut agar layar tidak membeku). */
    private boolean holdFrame() { return ++holdFrames <= 10; }

    /** Gambar menu perintah di tepi kanan (koordinat layar dihitung dari rect game di layar). */
    void drawOverlay(android.graphics.Canvas c, Rect dst) {
        if (!cmdCaptured) return;
        float s = dst.width() / 240f;
        for (int i = 0; i < cmdCount; i++) {
            Bitmap b = cmdBmp[i];
            if (b == null) continue;
            float l = dst.left + CMD_X * s, t = dst.top + (CMD_Y0 + i * CMD_STEP) * s;
            c.drawBitmap(b, null, new android.graphics.RectF(l, t, l + CMD_W * s, t + CMD_H * s), cmdPaint);
        }
    }
}
