package javax.microedition.lcdui;

import android.graphics.Paint;
import android.graphics.Typeface;

public final class Font {
    public static final int FACE_SYSTEM = 0, FACE_MONOSPACE = 32, FACE_PROPORTIONAL = 64;
    public static final int STYLE_PLAIN = 0, STYLE_BOLD = 1, STYLE_ITALIC = 2, STYLE_UNDERLINED = 4;
    public static final int SIZE_MEDIUM = 0, SIZE_SMALL = 8, SIZE_LARGE = 16;

    final Paint paint = new Paint();
    final Paint.FontMetrics fm = new Paint.FontMetrics();
    private final int face, style, size;
    private final int height, baseline;
    private static Font def;

    private Font(int face, int style, int size) {
        this.face = face; this.style = style; this.size = size;
        paint.setAntiAlias(true);
        int ts = (style & 1) != 0 ? ((style & 2) != 0 ? Typeface.BOLD_ITALIC : Typeface.BOLD)
                : ((style & 2) != 0 ? Typeface.ITALIC : Typeface.NORMAL);
        paint.setTypeface(Typeface.create(face == FACE_MONOSPACE ? Typeface.MONOSPACE : Typeface.SANS_SERIF, ts));
        paint.setTextSize(size == SIZE_SMALL ? 9f : (size == SIZE_LARGE ? 14f : 11f));
        paint.setUnderlineText((style & STYLE_UNDERLINED) != 0);
        paint.getFontMetrics(fm);
        height = (int) Math.ceil(fm.descent - fm.ascent);
        baseline = (int) Math.ceil(-fm.ascent);
    }

    public static synchronized Font getDefaultFont() {
        if (def == null) def = new Font(FACE_SYSTEM, STYLE_PLAIN, SIZE_MEDIUM);
        return def;
    }

    public static Font getFont(int face, int style, int size) { return new Font(face, style, size); }
    public static Font getFont(int fontSpecifier) { return getDefaultFont(); }

    public int getStyle() { return style; }
    public int getSize() { return size; }
    public int getFace() { return face; }
    public boolean isPlain() { return style == 0; }
    public boolean isBold() { return (style & 1) != 0; }
    public boolean isItalic() { return (style & 2) != 0; }
    public boolean isUnderlined() { return (style & 4) != 0; }
    public int getHeight() { return height; }
    public int getBaselinePosition() { return baseline; }
    public int charWidth(char c) { return (int) Math.ceil(paint.measureText(String.valueOf(c))); }
    public int charsWidth(char[] ch, int off, int len) { return (int) Math.ceil(paint.measureText(ch, off, len)); }
    public int stringWidth(String s) { return (int) Math.ceil(paint.measureText(s)); }
    public int substringWidth(String s, int off, int len) { return (int) Math.ceil(paint.measureText(s, off, off + len)); }
}
