package javax.microedition.lcdui;

import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;

/** MIDP Graphics on top of an Android Canvas. Clip and translate are tracked here (Android cannot enlarge a clip). */
public class Graphics {
    public static final int HCENTER = 1, VCENTER = 2, LEFT = 4, RIGHT = 8, TOP = 16, BOTTOM = 32, BASELINE = 64;
    public static final int SOLID = 0, DOTTED = 1;

    private final android.graphics.Canvas cv;
    private final int sw, sh;
    private int tx, ty;
    private int cx, cy, cw, ch;     // clip in absolute (device) coordinates
    private int color;              // 0xRRGGBB
    private Font font;
    private int stroke;
    private final Paint fillPaint = new Paint();
    private final Paint linePaint = new Paint();
    private final Paint bmpPaint = new Paint();
    private final Matrix matrix = new Matrix();
    private final float[] mv = new float[9];
    private final Rect srcR = new Rect(), dstR = new Rect();
    private final RectF rectF = new RectF();
    private final Path path = new Path();

    Graphics(android.graphics.Canvas c, int w, int h) {
        cv = c; sw = w; sh = h;
        fillPaint.setAntiAlias(false);
        fillPaint.setStyle(Paint.Style.FILL);
        linePaint.setAntiAlias(false);
        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeWidth(1f);
        bmpPaint.setAntiAlias(false);
        bmpPaint.setFilterBitmap(false);
        bmpPaint.setDither(false);
        reset();
    }

    void reset() {
        tx = 0; ty = 0; cx = 0; cy = 0; cw = sw; ch = sh;
        font = Font.getDefaultFont();
        stroke = SOLID;
        setColor(0);
    }

    private boolean begin() {
        if (cw <= 0 || ch <= 0) return false;
        cv.save();
        cv.clipRect(cx, cy, cx + cw, cy + ch);
        return true;
    }

    private void end() { cv.restore(); }

    private static int ax(int x, int w, int a) {
        if ((a & HCENTER) != 0) return x - w / 2;
        if ((a & RIGHT) != 0) return x - w;
        return x;
    }

    private static int ay(int y, int h, int a) {
        if ((a & VCENTER) != 0) return y - h / 2;
        if ((a & BOTTOM) != 0) return y - h;
        return y;
    }

    // ---- state ----
    public void setColor(int rgb) {
        color = rgb & 0xFFFFFF;
        int argb = 0xFF000000 | color;
        fillPaint.setColor(argb);
        linePaint.setColor(argb);
    }
    public void setColor(int r, int g, int b) { setColor(((r & 255) << 16) | ((g & 255) << 8) | (b & 255)); }
    public void setGrayScale(int v) { setColor(v, v, v); }
    public int getColor() { return color; }
    public int getRedComponent() { return (color >> 16) & 255; }
    public int getGreenComponent() { return (color >> 8) & 255; }
    public int getBlueComponent() { return color & 255; }
    public int getGrayScale() { return (getRedComponent() + getGreenComponent() + getBlueComponent()) / 3; }
    public int getDisplayColor(int c) { return c & 0xFFFFFF; }
    public void setStrokeStyle(int s) { stroke = s; }
    public int getStrokeStyle() { return stroke; }
    public Font getFont() { return font; }
    public void setFont(Font f) { font = f == null ? Font.getDefaultFont() : f; }

    public void translate(int x, int y) { tx += x; ty += y; }
    public int getTranslateX() { return tx; }
    public int getTranslateY() { return ty; }

    public void setClip(int x, int y, int w, int h) {
        int l = Math.max(0, x + tx), t = Math.max(0, y + ty);
        int r = Math.min(sw, x + tx + Math.max(w, 0)), b = Math.min(sh, y + ty + Math.max(h, 0));
        cx = l; cy = t; cw = Math.max(0, r - l); ch = Math.max(0, b - t);
    }
    public void clipRect(int x, int y, int w, int h) {
        int l = Math.max(cx, x + tx), t = Math.max(cy, y + ty);
        int r = Math.min(cx + cw, x + tx + Math.max(w, 0)), b = Math.min(cy + ch, y + ty + Math.max(h, 0));
        cx = l; cy = t; cw = Math.max(0, r - l); ch = Math.max(0, b - t);
    }
    public int getClipX() { return cx - tx; }
    public int getClipY() { return cy - ty; }
    public int getClipWidth() { return cw; }
    public int getClipHeight() { return ch; }

    // ---- primitives ----
    public void fillRect(int x, int y, int w, int h) {
        if (w <= 0 || h <= 0 || !begin()) return;
        cv.drawRect(x + tx, y + ty, x + tx + w, y + ty + h, fillPaint);
        end();
    }

    public void drawRect(int x, int y, int w, int h) {
        if (w < 0 || h < 0 || !begin()) return;
        int l = x + tx, t = y + ty, r = l + w + 1, b = t + h + 1;
        cv.drawRect(l, t, r, t + 1, fillPaint);
        cv.drawRect(l, b - 1, r, b, fillPaint);
        cv.drawRect(l, t, l + 1, b, fillPaint);
        cv.drawRect(r - 1, t, r, b, fillPaint);
        end();
    }

    public void drawLine(int x1, int y1, int x2, int y2) {
        if (!begin()) return;
        x1 += tx; x2 += tx; y1 += ty; y2 += ty;
        if (y1 == y2) {
            cv.drawRect(Math.min(x1, x2), y1, Math.max(x1, x2) + 1, y1 + 1, fillPaint);
        } else if (x1 == x2) {
            cv.drawRect(x1, Math.min(y1, y2), x1 + 1, Math.max(y1, y2) + 1, fillPaint);
        } else {
            cv.drawLine(x1 + 0.5f, y1 + 0.5f, x2 + 0.5f, y2 + 0.5f, linePaint);
        }
        end();
    }

    public void fillTriangle(int x1, int y1, int x2, int y2, int x3, int y3) {
        if (!begin()) return;
        path.reset();
        path.moveTo(x1 + tx + 0.5f, y1 + ty + 0.5f);
        path.lineTo(x2 + tx + 0.5f, y2 + ty + 0.5f);
        path.lineTo(x3 + tx + 0.5f, y3 + ty + 0.5f);
        path.close();
        cv.drawPath(path, fillPaint);
        end();
    }

    public void drawRoundRect(int x, int y, int w, int h, int aw, int ah) {
        if (w < 0 || h < 0 || !begin()) return;
        rectF.set(x + tx + 0.5f, y + ty + 0.5f, x + tx + w + 0.5f, y + ty + h + 0.5f);
        cv.drawRoundRect(rectF, aw / 2f, ah / 2f, linePaint);
        end();
    }

    public void fillRoundRect(int x, int y, int w, int h, int aw, int ah) {
        if (w <= 0 || h <= 0 || !begin()) return;
        rectF.set(x + tx, y + ty, x + tx + w, y + ty + h);
        cv.drawRoundRect(rectF, aw / 2f, ah / 2f, fillPaint);
        end();
    }

    public void drawArc(int x, int y, int w, int h, int startAngle, int arcAngle) {
        if (w < 0 || h < 0 || !begin()) return;
        rectF.set(x + tx + 0.5f, y + ty + 0.5f, x + tx + w + 0.5f, y + ty + h + 0.5f);
        cv.drawArc(rectF, -startAngle, -arcAngle, false, linePaint);
        end();
    }

    public void fillArc(int x, int y, int w, int h, int startAngle, int arcAngle) {
        if (w <= 0 || h <= 0 || !begin()) return;
        rectF.set(x + tx, y + ty, x + tx + w, y + ty + h);
        cv.drawArc(rectF, -startAngle, -arcAngle, true, fillPaint);
        end();
    }

    // ---- text ----
    public void drawString(String str, int x, int y, int anchor) {
        if (str == null) throw new NullPointerException();
        if (!begin()) return;
        Paint p = font.paint;
        p.setColor(0xFF000000 | color);
        float bx = x;
        if ((anchor & (HCENTER | RIGHT)) != 0) {
            float wd = p.measureText(str);
            bx = (anchor & HCENTER) != 0 ? x - wd / 2f : x - wd;
        }
        float by;
        if ((anchor & BASELINE) != 0) by = y;
        else if ((anchor & BOTTOM) != 0) by = y - font.fm.descent;
        else by = y - font.fm.ascent;
        cv.drawText(str, bx + tx, by + ty, p);
        end();
    }

    public void drawSubstring(String str, int off, int len, int x, int y, int anchor) {
        drawString(str.substring(off, off + len), x, y, anchor);
    }
    public void drawChar(char c, int x, int y, int anchor) { drawString(String.valueOf(c), x, y, anchor); }
    public void drawChars(char[] data, int off, int len, int x, int y, int anchor) {
        drawString(new String(data, off, len), x, y, anchor);
    }

    // ---- images ----
    public void drawImage(Image img, int x, int y, int anchor) {
        if (img == null) throw new NullPointerException();
        x = ax(x, img.getWidth(), anchor);
        y = ay(y, img.getHeight(), anchor);
        if (!begin()) return;
        cv.drawBitmap(img.bmp, x + tx, y + ty, bmpPaint);
        end();
    }

    public void drawRegion(Image src, int xs, int ys, int w, int h, int transform, int xd, int yd, int anchor) {
        if (src == null) throw new NullPointerException();
        if (transform < 0 || transform > 7) throw new IllegalArgumentException();
        Bitmap b = src.bmp;
        int bw = b.getWidth(), bh = b.getHeight();
        if (xs < 0) { w += xs; xs = 0; }
        if (ys < 0) { h += ys; ys = 0; }
        if (xs + w > bw) w = bw - xs;
        if (ys + h > bh) h = bh - ys;
        if (w <= 0 || h <= 0) return;
        boolean swap = transform >= 4;
        int tw = swap ? h : w, th = swap ? w : h;
        xd = ax(xd, tw, anchor);
        yd = ay(yd, th, anchor);
        if (!begin()) return;
        srcR.set(xs, ys, xs + w, ys + h);
        if (transform == 0) {
            dstR.set(xd + tx, yd + ty, xd + tx + w, yd + ty + h);
            cv.drawBitmap(b, srcR, dstR, bmpPaint);
        } else {
            cv.translate(xd + tx, yd + ty);
            switch (transform) {
                case 1: m(1, 0, 0, 0, -1, h); break;   // mirror + rot180
                case 2: m(-1, 0, w, 0, 1, 0); break;   // mirror
                case 3: m(-1, 0, w, 0, -1, h); break;  // rot180
                case 4: m(0, 1, 0, 1, 0, 0); break;    // mirror + rot270
                case 5: m(0, -1, h, 1, 0, 0); break;   // rot90
                case 6: m(0, 1, 0, -1, 0, w); break;   // rot270
                default: m(0, -1, h, -1, 0, w); break; // mirror + rot90
            }
            cv.concat(matrix);
            dstR.set(0, 0, w, h);
            cv.drawBitmap(b, srcR, dstR, bmpPaint);
        }
        end();
    }

    private void m(float a, float b, float c, float d, float e, float f) {
        mv[0] = a; mv[1] = b; mv[2] = c; mv[3] = d; mv[4] = e; mv[5] = f; mv[6] = 0; mv[7] = 0; mv[8] = 1;
        matrix.setValues(mv);
    }

    public void drawRGB(int[] rgb, int offset, int scanlength, int x, int y, int w, int h, boolean processAlpha) {
        if (rgb == null) throw new NullPointerException();
        if (w <= 0 || h <= 0 || !begin()) return;
        cv.drawBitmap(rgb, offset, scanlength, x + tx, y + ty, w, h, processAlpha, null);
        end();
    }
}
