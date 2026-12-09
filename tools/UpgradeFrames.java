import org.objectweb.asm.*;
import java.io.*; import java.util.*; import java.util.zip.*;

/** Naikkan class J2ME lama (v45) ke v51 dengan StackMapTable lengkap supaya D8/R8 tidak perlu menebak tipe sendiri. */
public class Frames {
    static Map<String,byte[]> game = new HashMap<>();
    static Map<String,String> shimSuper = new HashMap<>();
    static String superOf(String n) {
        byte[] b = game.get(n);
        try {
            if (b != null) return new ClassReader(b).getSuperName();
            if (shimSuper.containsKey(n)) return shimSuper.get(n);
            return new ClassReader(n).getSuperName();   // java/* dari JDK
        } catch (IOException e) { throw new RuntimeException(n, e); }
    }
    static List<String> chain(String n) { List<String> l = new ArrayList<>(); for (; n != null; n = superOf(n)) l.add(n); return l; }
    public static void main(String[] a) throws Exception {
        for (String l : java.nio.file.Files.readAllLines(java.nio.file.Paths.get(a[2]))) { // "pkg/Kelas=pkg/Super"
            if (l.isEmpty()) continue; String[] p = l.split("="); shimSuper.put(p[0], p[1]); }
        ZipInputStream in = new ZipInputStream(new FileInputStream(a[0])); ZipEntry e;
        LinkedHashMap<String,byte[]> all = new LinkedHashMap<>();
        while ((e = in.getNextEntry()) != null) { byte[] d = in.readAllBytes(); all.put(e.getName(), d);
            if (e.getName().endsWith(".class")) game.put(e.getName().substring(0, e.getName().length() - 6), d); }
        ZipOutputStream out = new ZipOutputStream(new FileOutputStream(a[1]));
        for (Map.Entry<String,byte[]> en : all.entrySet()) {
            byte[] d = en.getValue();
            if (en.getKey().endsWith(".class")) {
                ClassReader cr = new ClassReader(d);
                ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_FRAMES) {
                    @Override protected String getCommonSuperClass(String x, String y) {
                        List<String> cx = chain(x), cy = chain(y);
                        for (String s : cx) if (cy.contains(s)) return s;
                        return "java/lang/Object";
                    }
                };
                ClassVisitor cv = new ClassVisitor(Opcodes.ASM9, cw) {
                    @Override public void visit(int v, int acc, String n, String s, String sup, String[] i) { super.visit(Opcodes.V1_7, acc, n, s, sup, i); }
                };
                cr.accept(cv, ClassReader.EXPAND_FRAMES);
                d = cw.toByteArray();
            }
            out.putNextEntry(new ZipEntry(en.getKey())); out.write(d); out.closeEntry();
        }
        out.close();
    }
}
