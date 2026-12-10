package javax.microedition.lcdui;

/** Public entry points for the Android host (the MIDP callbacks are protected). */
public final class Bridge {
    private Bridge() { }

    public static Displayable current() { return Display.cur; }
    public static boolean takeRepaint() { boolean d = Display.dirty; Display.dirty = false; return d; }
    public static void requestRepaint() { Display.dirty = true; }
    /** Jalankan r di thread game, tepat setelah update frame berikutnya (aman terhadap state game). */
    public static void postGame(Runnable r) { Display.gameTasks.add(r); }
    public static int width() { return Display.W; }
    public static int height() { return Display.H; }
    public static Graphics createGraphics(android.graphics.Canvas c, int w, int h) { return new Graphics(c, w, h); }
    public static void resetGraphics(Graphics g) { g.reset(); }

    public static void paint(Canvas c, Graphics g) { c.paint(g); }
    public static void keyPressed(Canvas c, int k) { c.keyPressed(k); }
    public static void keyReleased(Canvas c, int k) { c.keyReleased(k); }
    public static void pointerPressed(Canvas c, int x, int y) { c.pointerPressed(x, y); }
    public static void pointerDragged(Canvas c, int x, int y) { c.pointerDragged(x, y); }
    public static void pointerReleased(Canvas c, int x, int y) { c.pointerReleased(x, y); }
    public static void showNotify(Canvas c) { c.showNotify(); }
    public static void hideNotify(Canvas c) { c.hideNotify(); }
}
