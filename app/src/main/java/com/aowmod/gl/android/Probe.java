package com.aowmod.gl.android;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Alat bantu analisis: membandingkan field angka milik class game (a, e, h) sebelum dan sesudah
 * sebuah tombol ditekan, lalu menulis field yang berubah ke log overlay. Dipakai untuk menemukan
 * field posisi kursor / kamera di kode game yang diobfuskasi. Field yang berubah sendiri
 * (animasi, timer) dianggap noise dan diabaikan.
 */
public final class Probe {
    private static Map<String, Long> prev;
    private static final Map<String, Long> noise = new HashMap<String, Long>();
    private static final Map<String, long[]> sig = new LinkedHashMap<String, long[]>();
    private static long next, windowUntil;
    private static boolean held;
    private static int key;
    private static final Map<Class<?>, Field[]> cache = new HashMap<Class<?>, Field[]>();

    private Probe() { }

    public static synchronized void keyDown(int code) { held = true; key = code; sig.clear(); }

    public static synchronized void keyUp(int code) { held = false; windowUntil = System.currentTimeMillis() + 450; }

    private static Field[] fields(Class<?> c) {
        Field[] f = cache.get(c);
        if (f != null) return f;
        ArrayList<Field> l = new ArrayList<Field>();
        for (Field x : c.getDeclaredFields()) {
            if (Modifier.isStatic(x.getModifiers())) continue;
            Class<?> t = x.getType();
            if (t == int.class || t == short.class || t == byte.class || t == boolean.class || t == long.class || t == char.class) {
                x.setAccessible(true);
                l.add(x);
            }
        }
        f = l.toArray(new Field[0]);
        cache.put(c, f);
        return f;
    }

    private static void snapObj(String p, Object o, Map<String, Long> out) {
        if (o == null) return;
        for (Field f : fields(o.getClass())) {
            try {
                Object v = f.get(o);
                long n = v instanceof Boolean ? (((Boolean) v) ? 1 : 0) : v instanceof Character ? (Character) v : ((Number) v).longValue();
                out.put(p + f.getName(), n);
            } catch (Throwable ignored) { }
        }
    }

    private static Object get(Object o, String name) {
        try {
            Field f = o.getClass().getDeclaredField(name);
            f.setAccessible(true);
            return f.get(o);
        } catch (Throwable t) { return null; }
    }

    public static synchronized void tick(Object a) {
        long now = System.currentTimeMillis();
        if (a == null || now < next) return;
        next = now + 120;
        Map<String, Long> s = new HashMap<String, Long>();
        try {
            snapObj("a.", a, s);
            snapObj("e.", get(a, "A"), s);
            snapObj("h.", get(a, "y"), s);
        } catch (Throwable t) { return; }
        boolean active = held || now < windowUntil;
        if (prev != null) {
            for (Map.Entry<String, Long> en : s.entrySet()) {
                Long o = prev.get(en.getKey());
                if (o == null || o.longValue() == en.getValue().longValue()) continue;
                String k = en.getKey();
                Long exp = noise.get(k);
                boolean isNoise = exp != null && exp > now;
                if (active && !isNoise) {
                    long[] r = sig.get(k);
                    if (r == null) sig.put(k, new long[] { o, en.getValue() });
                    else r[1] = en.getValue();
                } else if (!active) {
                    noise.put(k, now + 8000);
                }
            }
        }
        prev = s;
        if (!active && !sig.isEmpty()) {
            // hasil: tulis ke log, 4 field per baris
            StringBuilder sb = new StringBuilder("PROBE tombol " + key + ": ");
            int n = 0, shown = 0;
            for (Map.Entry<String, long[]> en : sig.entrySet()) {
                sb.append(en.getKey()).append(' ').append(en.getValue()[0]).append("->").append(en.getValue()[1]).append("  ");
                if (++n % 3 == 0) { Host.log(sb.toString()); sb = new StringBuilder("  "); if (++shown >= 4) break; }
            }
            if (n % 3 != 0 && shown < 4) Host.log(sb.toString());
            sig.clear();
        }
    }
}
