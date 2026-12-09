package javax.microedition.midlet;

import com.aowmod.gl.android.Host;
import javax.microedition.io.ConnectionNotFoundException;

public abstract class MIDlet {
    protected MIDlet() { }

    protected abstract void startApp() throws MIDletStateChangeException;
    protected abstract void pauseApp();
    protected abstract void destroyApp(boolean unconditional) throws MIDletStateChangeException;

    public final void notifyDestroyed() { Host.finishApp(); }
    public final void notifyPaused() { }
    public final void resumeRequest() { }
    public final String getAppProperty(String key) { return Host.property(key); }
    public final boolean platformRequest(String url) throws ConnectionNotFoundException {
        Host.openUrl(url);
        return false;
    }

    // Entry points for the Android host (the MIDlet life-cycle methods are protected).
    public final void androidStart() throws Exception { startApp(); }
    public final void androidPause() { pauseApp(); }
    public final void androidDestroy() throws Exception { destroyApp(true); }
}
