import org.objectweb.asm.*;
import java.io.*; import java.util.zip.*;

/** Ganti Class.getResourceAsStream(String) di semua class game dengan com.aowmod.gl.android.Res.open(Class,String). */
public class Rewrite {
    public static void main(String[] a) throws Exception {
        ZipInputStream in = new ZipInputStream(new FileInputStream(a[0]));
        ZipOutputStream out = new ZipOutputStream(new FileOutputStream(a[1]));
        ZipEntry e; int[] n = {0};
        while ((e = in.getNextEntry()) != null) {
            byte[] d = in.readAllBytes();
            if (e.getName().endsWith(".class")) {
                ClassReader cr = new ClassReader(d);
                ClassWriter cw = new ClassWriter(0);
                cr.accept(new ClassVisitor(Opcodes.ASM9, cw) {
                    @Override public MethodVisitor visitMethod(int acc, String name, String desc, String sig, String[] ex) {
                        return new MethodVisitor(Opcodes.ASM9, super.visitMethod(acc, name, desc, sig, ex)) {
                            @Override public void visitMethodInsn(int op, String owner, String nm, String ds, boolean itf) {
                                if (op == Opcodes.INVOKEVIRTUAL && owner.equals("java/lang/Class") && nm.equals("getResourceAsStream")) {
                                    n[0]++;
                                    super.visitMethodInsn(Opcodes.INVOKESTATIC, "com/aowmod/gl/android/Res", "open",
                                        "(Ljava/lang/Class;Ljava/lang/String;)Ljava/io/InputStream;", false);
                                } else super.visitMethodInsn(op, owner, nm, ds, itf);
                            }
                        };
                    }
                }, 0);
                d = cw.toByteArray();
            }
            out.putNextEntry(new ZipEntry(e.getName())); out.write(d); out.closeEntry();
        }
        out.close();
        System.err.println("getResourceAsStream diganti: " + n[0]);
    }
}
