package javax.microedition.io;

import java.io.IOException;

/** Networking is intentionally not provided in this port (the original only used it for online extras). */
public class Connector {
    public static final int READ = 1, WRITE = 2, READ_WRITE = 3;
    private Connector() { }
    public static Connection open(String name) throws IOException {
        throw new ConnectionNotFoundException("network not available: " + name);
    }
    public static Connection open(String name, int mode) throws IOException { return open(name); }
    public static Connection open(String name, int mode, boolean timeouts) throws IOException { return open(name); }
}
