package com.aowmod.gl.android;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * Pengganti Class.getResourceAsStream untuk kode game (dipasang lewat tools/RewriteResources.java).
 * Stream resource di Android bisa mengembalikan pembacaan parsial; game J2ME mengira
 * satu read(byte[]) selalu penuh, sehingga gambar/data terpotong dan game macet.
 * Di sini seluruh resource dibaca penuh ke memori, jadi read() dan available() akurat seperti di J2ME.
 */
public final class Res {
    private Res() { }

    public static InputStream open(Class<?> c, String name) {
        InputStream in = c.getResourceAsStream(name);
        if (in == null) return null;
        try {
            ByteArrayOutputStream bo = new ByteArrayOutputStream(Math.max(1024, 8192));
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            return new ByteArrayInputStream(bo.toByteArray());
        } catch (IOException e) {
            Host.log("res read FAIL " + name + ": " + e);
            return null;
        } finally {
            try { in.close(); } catch (IOException ignored) { }
        }
    }
}
