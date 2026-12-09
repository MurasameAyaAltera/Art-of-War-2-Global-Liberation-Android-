package javax.microedition.lcdui;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import java.io.IOException;
import java.io.InputStream;

public class Image {
    Bitmap bmp;
    private final boolean mutable;

    private Image(Bitmap b, boolean mutable) { this.bmp = b; this.mutable = mutable; }

    private static BitmapFactory.Options opts() {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inScaled = false;
        o.inPreferredConfig = Bitmap.Config.ARGB_8888;
        return o;
    }

    private static Bitmap argb(Bitmap b) {
        if (b.getConfig() == Bitmap.Config.ARGB_8888) return b;
        Bitmap c = b.copy(Bitmap.Config.ARGB_8888, true);
        b.recycle();
        return c;
    }

    public static Image createImage(int w, int h) {
        if (w <= 0 || h <= 0) throw new IllegalArgumentException();
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        b.eraseColor(0xFFFFFFFF);
        return new Image(b, true);
    }

    public static Image createImage(String name) throws IOException {
        InputStream is = com.aowmod.gl.android.Res.open(Image.class, name);
        if (is == null) { com.aowmod.gl.android.Host.log("MISSING resource " + name); throw new IOException("resource not found: " + name); }
        try {
            Bitmap b = BitmapFactory.decodeStream(is, null, opts());
            if (b == null) { com.aowmod.gl.android.Host.log("DECODE FAIL " + name); throw new IOException("cannot decode: " + name); }
            return new Image(argb(b), false);
        } finally {
            try { is.close(); } catch (IOException ignored) { }
        }
    }

    public static Image createImage(byte[] data, int off, int len) {
        Bitmap b = BitmapFactory.decodeByteArray(data, off, len, opts());
        if (b == null) { com.aowmod.gl.android.Host.log("DECODE FAIL bytes len=" + len); throw new IllegalArgumentException("cannot decode image"); }
        return new Image(argb(b), false);
    }

    public static Image createImage(Image src) {
        return new Image(src.bmp.copy(Bitmap.Config.ARGB_8888, false), false);
    }

    public static Image createRGBImage(int[] rgb, int w, int h, boolean processAlpha) {
        if (w <= 0 || h <= 0) throw new IllegalArgumentException();
        int[] c = new int[w * h];
        System.arraycopy(rgb, 0, c, 0, Math.min(c.length, rgb.length));
        if (!processAlpha) for (int i = 0; i < c.length; i++) c[i] |= 0xFF000000;
        return new Image(Bitmap.createBitmap(c, w, h, Bitmap.Config.ARGB_8888), false);
    }

    public Graphics getGraphics() {
        if (!bmp.isMutable()) bmp = bmp.copy(Bitmap.Config.ARGB_8888, true);
        return new Graphics(new android.graphics.Canvas(bmp), bmp.getWidth(), bmp.getHeight());
    }

    public boolean isMutable() { return mutable; }
    public int getWidth() { return bmp.getWidth(); }
    public int getHeight() { return bmp.getHeight(); }

    public void getRGB(int[] rgb, int offset, int scanlength, int x, int y, int w, int h) {
        bmp.getPixels(rgb, offset, scanlength, x, y, w, h);
    }
}
