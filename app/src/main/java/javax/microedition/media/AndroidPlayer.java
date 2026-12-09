package javax.microedition.media;

import android.media.MediaPlayer;

import com.aowmod.gl.android.Host;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.atomic.AtomicInteger;

import javax.microedition.media.control.VolumeControl;

/** JSR-135 Player implemented with android.media.MediaPlayer. The data is spooled to a cache file first. */
final class AndroidPlayer implements Player, VolumeControl {
    private static final AtomicInteger COUNTER = new AtomicInteger();

    private final File tmp;
    private final String type;
    private MediaPlayer mp;
    private volatile int state = UNREALIZED;
    private int loops = 1, played;
    private int level = 100;
    private boolean muted;
    private PlayerListener listener;

    AndroidPlayer(InputStream is, String type) throws IOException {
        this.type = type;
        Host.log("snd create " + type);
        File dir = Host.cacheDir();
        tmp = new File(dir, "snd" + COUNTER.incrementAndGet() + ".bin");
        FileOutputStream os = new FileOutputStream(tmp);
        try {
            byte[] buf = new byte[8192];
            int n;
            while ((n = is.read(buf)) > 0) os.write(buf, 0, n);
        } finally {
            os.close();
        }
    }

    private void applyVolume() {
        if (mp != null) {
            float v = muted ? 0f : level / 100f;
            mp.setVolume(v, v);
        }
    }

    private synchronized void ensurePrepared() throws MediaException {
        if (state == CLOSED) throw new IllegalStateException("closed");
        if (mp != null) return;
        try {
            long t0 = System.currentTimeMillis();
            MediaPlayer m = new MediaPlayer();
            m.setDataSource(tmp.getPath());
            m.prepare();
            m.setLooping(loops == -1);
            m.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
                public void onCompletion(MediaPlayer p) { completed(); }
            });
            mp = m;
            applyVolume();
            state = PREFETCHED;
            long dt = System.currentTimeMillis() - t0;
            if (dt > 300) Host.log("snd prepare slow " + dt + "ms");
        } catch (Exception e) {
            Host.log("snd prepare FAIL " + e);
            throw new MediaException(String.valueOf(e));
        }
    }

    private void completed() {
        PlayerListener l;
        synchronized (this) {
            if (state != STARTED || mp == null) return;
            played++;
            if (loops > 1 && played < loops) {
                mp.seekTo(0);
                mp.start();
                return;
            }
            state = PREFETCHED;
            l = listener;
        }
        if (l != null) l.playerUpdate(this, PlayerListener.END_OF_MEDIA, Long.valueOf(0));
    }

    public synchronized void realize() throws MediaException { ensurePrepared(); }
    public synchronized void prefetch() throws MediaException { ensurePrepared(); }

    public void start() throws MediaException {
        PlayerListener l;
        synchronized (this) {
            ensurePrepared();
            if (state == STARTED) return;
            played = 0;
            applyVolume();
            mp.start();
            state = STARTED;
            l = listener;
        }
        if (l != null) l.playerUpdate(this, PlayerListener.STARTED, Long.valueOf(0));
    }

    public void stop() throws MediaException {
        PlayerListener l;
        synchronized (this) {
            if (mp == null || state != STARTED) return;
            mp.pause();
            state = PREFETCHED;
            l = listener;
        }
        if (l != null) l.playerUpdate(this, PlayerListener.STOPPED, Long.valueOf(0));
    }

    public synchronized void deallocate() {
        if (state == STARTED && mp != null) mp.pause();
        if (state != CLOSED && state != UNREALIZED) state = PREFETCHED;
    }

    public void close() {
        PlayerListener l;
        synchronized (this) {
            if (state == CLOSED) return;
            state = CLOSED;
            if (mp != null) {
                try { mp.stop(); } catch (Exception ignored) { }
                mp.release();
                mp = null;
            }
            tmp.delete();
            l = listener;
        }
        if (l != null) l.playerUpdate(this, PlayerListener.CLOSED, null);
    }

    public int getState() { return state; }

    public synchronized void setLoopCount(int count) {
        if (count == 0) throw new IllegalArgumentException();
        loops = count;
        if (mp != null) mp.setLooping(count == -1);
    }

    public synchronized long getDuration() {
        if (mp == null) return TIME_UNKNOWN;
        return mp.getDuration() * 1000L;
    }

    public synchronized long getMediaTime() {
        if (mp == null) return 0;
        return mp.getCurrentPosition() * 1000L;
    }

    public synchronized long setMediaTime(long now) throws MediaException {
        ensurePrepared();
        mp.seekTo((int) (now / 1000L));
        return now;
    }

    public String getContentType() { return type; }
    public synchronized void addPlayerListener(PlayerListener l) { listener = l; }
    public synchronized void removePlayerListener(PlayerListener l) { if (listener == l) listener = null; }

    public Control[] getControls() { return new Control[] { this }; }
    public Control getControl(String name) {
        if (name != null && name.endsWith("VolumeControl")) return this;
        return null;
    }

    // VolumeControl
    public synchronized void setMute(boolean m) { muted = m; applyVolume(); }
    public boolean isMuted() { return muted; }
    public synchronized int setLevel(int l) {
        level = Math.max(0, Math.min(100, l));
        applyVolume();
        return level;
    }
    public int getLevel() { return level; }
}
