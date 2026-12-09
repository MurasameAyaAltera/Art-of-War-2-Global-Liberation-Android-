import org.objectweb.asm.*;
import java.io.*; import java.util.zip.*;

/** Menyambungkan a.pointerPressed/Dragged/Released ke kode sentuh bawaan e.g/e.h/e.i (sebelumnya tak terpanggil). */
public class WireTouch {
    public static void main(String[] args) throws Exception {
        ZipInputStream in = new ZipInputStream(new FileInputStream(args[0]));
        ZipOutputStream out = new ZipOutputStream(new FileOutputStream(args[1]));
        ZipEntry e; int patched = 0;
        while ((e = in.getNextEntry()) != null) {
            byte[] d = in.readAllBytes();
            String n = e.getName();
            if (n.equals("a.class")) { d = patchA(d); patched++; }
            else if (n.equals("e.class")) { d = patchE(d); patched++; }
            out.putNextEntry(new ZipEntry(n)); out.write(d); out.closeEntry();
        }
        out.close();
        System.err.println("class dipatch: " + patched);
    }
    static byte[] patchA(byte[] d) {
        ClassReader cr = new ClassReader(d);
        ClassWriter cw = new ClassWriter(0);
        cr.accept(new ClassVisitor(Opcodes.ASM9, cw) {
            @Override public MethodVisitor visitMethod(int acc, String name, String desc, String sig, String[] ex) {
                String target = name.equals("pointerPressed") ? "tp" : name.equals("pointerDragged") ? "td" : name.equals("pointerReleased") ? "tr" : null;
                final MethodVisitor dst = super.visitMethod(acc, name, desc, sig, ex);
                if (target == null || !desc.equals("(II)V")) return dst;
                return new MethodVisitor(Opcodes.ASM9, null) {
                    @Override public void visitEnd() {
                        dst.visitCode();
                        dst.visitVarInsn(Opcodes.ALOAD, 0);
                        dst.visitFieldInsn(Opcodes.GETFIELD, "a", "A", "Le;");
                        dst.visitVarInsn(Opcodes.ILOAD, 1);
                        dst.visitVarInsn(Opcodes.ILOAD, 2);
                        dst.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "e", target, "(II)V", false);
                        dst.visitInsn(Opcodes.RETURN);
                        dst.visitMaxs(3, 3);
                        dst.visitEnd();
                    }
                };
            }
        }, 0);
        return cw.toByteArray();
    }
    static byte[] patchE(byte[] d) {
        ClassReader cr = new ClassReader(d);
        ClassWriter cw = new ClassWriter(0);
        cr.accept(new ClassVisitor(Opcodes.ASM9, cw) {
            @Override public void visitEnd() {
                String[][] m = { {"tp", "g"}, {"td", "h"}, {"tr", "i"} };
                for (String[] x : m) {
                    MethodVisitor mv = cv.visitMethod(Opcodes.ACC_FINAL, x[0], "(II)V", null, null);
                    mv.visitCode();
                    mv.visitVarInsn(Opcodes.ALOAD, 0);
                    mv.visitVarInsn(Opcodes.ILOAD, 1);
                    mv.visitVarInsn(Opcodes.ILOAD, 2);
                    mv.visitMethodInsn(Opcodes.INVOKESPECIAL, "e", x[1], "(II)V", false);
                    mv.visitInsn(Opcodes.RETURN);
                    mv.visitMaxs(3, 3);
                    mv.visitEnd();
                }
                super.visitEnd();
            }
        }, 0);
        return cw.toByteArray();
    }
}
