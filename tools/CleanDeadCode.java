import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
import java.io.*;
import java.util.*;
import java.util.zip.*;

/** Buang bytecode yang tidak terjangkau (sisa flow-obfuscation) supaya D8/R8 tidak crash. */
public class Clean {
    static boolean reach(ClassNode cn, MethodNode m, int[] removed) {
        InsnList L = m.instructions;
        AbstractInsnNode[] ins = L.toArray();
        Map<AbstractInsnNode,Integer> idx = new IdentityHashMap<>();
        for (int i = 0; i < ins.length; i++) idx.put(ins[i], i);
        boolean[] seen = new boolean[ins.length];
        Deque<Integer> st = new ArrayDeque<>();
        st.push(0);
        boolean changed = true;
        while (changed) {
            changed = false;
            while (!st.isEmpty()) {
                int i = st.pop();
                while (i < ins.length && !seen[i]) {
                    seen[i] = true;
                    AbstractInsnNode n = ins[i];
                    int op = n.getOpcode();
                    if (n instanceof JumpInsnNode) {
                        st.push(idx.get(((JumpInsnNode) n).label));
                        if (op == Opcodes.GOTO) break;
                        if (op == Opcodes.JSR) throw new IllegalStateException("jsr");
                    } else if (n instanceof TableSwitchInsnNode) {
                        TableSwitchInsnNode t = (TableSwitchInsnNode) n;
                        st.push(idx.get(t.dflt)); for (LabelNode l : t.labels) st.push(idx.get(l)); break;
                    } else if (n instanceof LookupSwitchInsnNode) {
                        LookupSwitchInsnNode t = (LookupSwitchInsnNode) n;
                        st.push(idx.get(t.dflt)); for (LabelNode l : t.labels) st.push(idx.get(l)); break;
                    } else if ((op >= Opcodes.IRETURN && op <= Opcodes.RETURN) || op == Opcodes.ATHROW || op == Opcodes.RET) {
                        break;
                    }
                    i++;
                }
            }
            for (TryCatchBlockNode t : m.tryCatchBlocks) {
                int h = idx.get(t.handler);
                if (seen[h]) continue;
                for (int i = idx.get(t.start); i < idx.get(t.end); i++)
                    if (seen[i] && ins[i].getOpcode() >= 0) { st.push(h); changed = true; break; }
            }
        }
        boolean any = false;
        for (int i = 0; i < ins.length; i++)
            if (!seen[i] && ins[i].getOpcode() >= 0) { L.remove(ins[i]); removed[0]++; any = true; }
        m.tryCatchBlocks.removeIf(t -> {
            for (AbstractInsnNode x = t.start; x != null && x != t.end; x = x.getNext()) if (x.getOpcode() >= 0) return false;
            return true;
        });
        return any;
    }
    public static void main(String[] a) throws Exception {
        ZipInputStream in = new ZipInputStream(new FileInputStream(a[0]));
        ZipOutputStream out = new ZipOutputStream(new FileOutputStream(a[1]));
        ZipEntry e; int[] removed = {0}; int methods = 0;
        while ((e = in.getNextEntry()) != null) {
            byte[] data = in.readAllBytes();
            if (e.getName().endsWith(".class")) {
                ClassNode cn = new ClassNode();
                new ClassReader(data).accept(cn, 0);
                for (MethodNode m : cn.methods)
                    if (m.instructions.size() > 0 && reach(cn, m, removed)) methods++;
                ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
                cn.accept(cw);
                data = cw.toByteArray();
            }
            out.putNextEntry(new ZipEntry(e.getName())); out.write(data); out.closeEntry();
        }
        out.close();
        System.err.println("methods cleaned: " + methods + ", insns removed: " + removed[0]);
    }
}
