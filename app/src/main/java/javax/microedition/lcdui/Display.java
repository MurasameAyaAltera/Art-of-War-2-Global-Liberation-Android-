package javax.microedition.lcdui;

import javax.microedition.midlet.MIDlet;

public class Display {
    static volatile Displayable cur;
    static volatile boolean dirty = true;
    /** Tugas yang harus dijalankan di thread game (dikuras tiap Canvas.repaint() yang dipanggil game setelah update frame). */
    static final java.util.concurrent.ConcurrentLinkedQueue<Runnable> gameTasks = new java.util.concurrent.ConcurrentLinkedQueue<Runnable>();

    static void runGameTasks() {
        Runnable r;
        while ((r = gameTasks.poll()) != null) {
            try { r.run(); } catch (Throwable t) { com.aowmod.gl.android.Host.reportError("gametask", t); }
        }
    }
    /** Virtual screen size reported to the game (the game was written for 240x320). */
    static volatile int W = 240, H = 320;
    private static Display inst;

    private Display() { }

    public static synchronized Display getDisplay(MIDlet m) {
        if (inst == null) inst = new Display();
        return inst;
    }

    public Displayable getCurrent() { return cur; }

    public void setCurrent(Displayable d) {
        com.aowmod.gl.android.Host.log("setCurrent " + (d == null ? "null" : d.getClass().getName()));
        Displayable old = cur;
        if (old == d) { dirty = true; return; }
        if (old instanceof Canvas) ((Canvas) old).hideNotify();
        cur = d;
        dirty = true;
        if (d instanceof Canvas) ((Canvas) d).showNotify();
    }

    public void callSerially(Runnable r) {
        Thread t = new Thread(r);
        t.start();
    }

    public boolean isColor() { return true; }
    public int numColors() { return 16777216; }
    public int numAlphaLevels() { return 256; }
    public boolean vibrate(int ms) { return false; }
    public boolean flashBacklight(int ms) { return false; }
}
