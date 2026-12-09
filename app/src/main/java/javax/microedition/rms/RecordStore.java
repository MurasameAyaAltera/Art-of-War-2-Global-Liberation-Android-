package javax.microedition.rms;

import com.aowmod.gl.android.Host;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;

/** RecordStore kept as one small file per store in the app's private storage. */
public class RecordStore {
    private static final HashMap<String, RecordStore> OPEN = new HashMap<String, RecordStore>();

    private final String name;
    private final File file;
    private final TreeMap<Integer, byte[]> recs = new TreeMap<Integer, byte[]>();
    private int next = 1;
    private int opens;
    private int version;
    private long modified = System.currentTimeMillis();

    private RecordStore(String name, File f) { this.name = name; this.file = f; }

    private static File fileFor(String name) {
        File dir = Host.dir("rms");
        return new File(dir, name.replaceAll("[^A-Za-z0-9_.-]", "_") + ".rms");
    }

    public static RecordStore openRecordStore(String name, boolean create) throws RecordStoreException {
        synchronized (RecordStore.class) {
            RecordStore rs = OPEN.get(name);
            if (rs == null) {
                Host.log("rms open " + name);
                File f = fileFor(name);
                rs = new RecordStore(name, f);
                if (f.exists()) {
                    rs.load();
                } else {
                    if (!create) throw new RecordStoreNotFoundException(name);
                    rs.save();
                }
                OPEN.put(name, rs);
            }
            rs.opens++;
            return rs;
        }
    }

    public static void deleteRecordStore(String name) throws RecordStoreException {
        synchronized (RecordStore.class) {
            RecordStore rs = OPEN.get(name);
            if (rs != null && rs.opens > 0) throw new RecordStoreException("store is open: " + name);
            File f = fileFor(name);
            if (!f.exists()) throw new RecordStoreNotFoundException(name);
            f.delete();
        }
    }

    public static String[] listRecordStores() {
        File[] fs = Host.dir("rms").listFiles();
        if (fs == null || fs.length == 0) return null;
        String[] r = new String[fs.length];
        for (int i = 0; i < fs.length; i++) {
            String n = fs[i].getName();
            r[i] = n.endsWith(".rms") ? n.substring(0, n.length() - 4) : n;
        }
        return r;
    }

    private void load() throws RecordStoreException {
        recs.clear();
        try {
            DataInputStream in = new DataInputStream(new java.io.BufferedInputStream(new FileInputStream(file)));
            try {
                version = in.readInt();
                next = in.readInt();
                int n = in.readInt();
                for (int i = 0; i < n; i++) {
                    int id = in.readInt();
                    byte[] d = new byte[in.readInt()];
                    in.readFully(d);
                    recs.put(id, d);
                }
            } finally {
                in.close();
            }
        } catch (IOException e) {
            throw new RecordStoreException("cannot read " + name + ": " + e);
        }
    }

    private void save() throws RecordStoreException {
        modified = System.currentTimeMillis();
        File tmp = new File(file.getPath() + ".tmp");
        try {
            DataOutputStream out = new DataOutputStream(new java.io.BufferedOutputStream(new FileOutputStream(tmp)));
            try {
                out.writeInt(version);
                out.writeInt(next);
                out.writeInt(recs.size());
                for (Map.Entry<Integer, byte[]> e : recs.entrySet()) {
                    out.writeInt(e.getKey());
                    out.writeInt(e.getValue().length);
                    out.write(e.getValue());
                }
            } finally {
                out.close();
            }
            if (!tmp.renameTo(file)) {
                file.delete();
                if (!tmp.renameTo(file)) throw new IOException("rename failed");
            }
        } catch (IOException e) {
            throw new RecordStoreException("cannot write " + name + ": " + e);
        }
    }

    private void checkOpen() throws RecordStoreNotOpenException {
        if (opens <= 0) throw new RecordStoreNotOpenException();
    }

    public synchronized void closeRecordStore() throws RecordStoreException {
        checkOpen();
        opens--;
        if (opens == 0) synchronized (RecordStore.class) { OPEN.remove(name); }
    }

    public String getName() { return name; }
    public synchronized int getVersion() { return version; }
    public synchronized long getLastModified() { return modified; }
    public synchronized int getNextRecordID() { return next; }
    public synchronized int getNumRecords() { return recs.size(); }

    public synchronized int getSize() {
        int s = 12;
        for (byte[] d : recs.values()) s += d.length + 8;
        return s;
    }

    public int getSizeAvailable() { return 16 * 1024 * 1024; }

    public synchronized int addRecord(byte[] data, int offset, int numBytes) throws RecordStoreException {
        checkOpen();
        byte[] d = new byte[Math.max(numBytes, 0)];
        if (data != null && numBytes > 0) System.arraycopy(data, offset, d, 0, numBytes);
        int id = next++;
        recs.put(id, d);
        version++;
        save();
        return id;
    }

    public synchronized void setRecord(int id, byte[] data, int offset, int numBytes) throws RecordStoreException {
        checkOpen();
        if (!recs.containsKey(id)) throw new InvalidRecordIDException();
        byte[] d = new byte[Math.max(numBytes, 0)];
        if (data != null && numBytes > 0) System.arraycopy(data, offset, d, 0, numBytes);
        recs.put(id, d);
        version++;
        save();
    }

    public synchronized void deleteRecord(int id) throws RecordStoreException {
        checkOpen();
        if (recs.remove(id) == null) throw new InvalidRecordIDException();
        version++;
        save();
    }

    public synchronized byte[] getRecord(int id) throws RecordStoreException {
        checkOpen();
        byte[] d = recs.get(id);
        if (d == null) throw new InvalidRecordIDException();
        return d.clone();
    }

    public synchronized int getRecord(int id, byte[] buffer, int offset) throws RecordStoreException {
        checkOpen();
        byte[] d = recs.get(id);
        if (d == null) throw new InvalidRecordIDException();
        if (buffer.length - offset < d.length) throw new ArrayIndexOutOfBoundsException();
        System.arraycopy(d, 0, buffer, offset, d.length);
        return d.length;
    }

    public synchronized int getRecordSize(int id) throws RecordStoreException {
        checkOpen();
        byte[] d = recs.get(id);
        if (d == null) throw new InvalidRecordIDException();
        return d.length;
    }
}
