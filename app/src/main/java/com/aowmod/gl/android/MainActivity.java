package com.aowmod.gl.android;

import android.app.Activity;
import android.os.Bundle;
import android.os.Process;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import javax.microedition.lcdui.Bridge;
import javax.microedition.lcdui.Canvas;
import javax.microedition.lcdui.Displayable;
import javax.microedition.midlet.MIDlet;

public class MainActivity extends Activity {
    private GameView view;
    private volatile MIDlet midlet;
    private final ExecutorService life = Executors.newSingleThreadExecutor();
    private boolean paused;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Host.init(this);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        view = new GameView(this);
        setContentView(view);
        hideSystemUi();

        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            public void uncaughtException(Thread t, Throwable e) { Host.reportError(t.getName(), e); }
        });

        life.execute(new Runnable() {
            public void run() {
                try {
                    Host.log("startApp begin");
                    midlet = (MIDlet) Class.forName("aow2").newInstance();
                    midlet.androidStart();
                    Host.log("startApp done");
                } catch (Throwable t) {
                    Host.reportError("startApp", t);
                }
            }
        });
    }

    private void hideSystemUi() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideSystemUi();
    }

    @Override
    protected void onPause() {
        super.onPause();
        paused = true;
        life.execute(new Runnable() {
            public void run() {
                try {
                    Displayable d = Bridge.current();
                    if (d instanceof Canvas) Bridge.hideNotify((Canvas) d);
                    if (midlet != null) midlet.androidPause();
                } catch (Throwable t) {
                    Host.reportError("pause", t);
                }
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!paused) return;
        paused = false;
        life.execute(new Runnable() {
            public void run() {
                try {
                    Displayable d = Bridge.current();
                    if (d instanceof Canvas) Bridge.showNotify((Canvas) d);
                    if (midlet != null) midlet.androidStart();
                    Bridge.requestRepaint();
                } catch (Throwable t) {
                    Host.reportError("resume", t);
                }
            }
        });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (isFinishing()) {
            try { if (midlet != null) midlet.androidDestroy(); } catch (Throwable ignored) { }
            Process.killProcess(Process.myPid());   // the game keeps static state: always start clean
        }
    }

    private static int mapKey(int k) {
        switch (k) {
            case KeyEvent.KEYCODE_DPAD_UP: return -1;
            case KeyEvent.KEYCODE_DPAD_DOWN: return -2;
            case KeyEvent.KEYCODE_DPAD_LEFT: return -3;
            case KeyEvent.KEYCODE_DPAD_RIGHT: return -4;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER: return -5;
            case KeyEvent.KEYCODE_BACK: return -7;       // Back = right soft key
            case KeyEvent.KEYCODE_MENU: return -6;       // Menu = left soft key
            case KeyEvent.KEYCODE_STAR: return 42;
            case KeyEvent.KEYCODE_POUND: return 35;
            default:
                if (k >= KeyEvent.KEYCODE_0 && k <= KeyEvent.KEYCODE_9) return 48 + (k - KeyEvent.KEYCODE_0);
                return 0;
        }
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        int code = mapKey(e.getKeyCode());
        if (code != 0 && e.getRepeatCount() == 0) {
            if (e.getAction() == KeyEvent.ACTION_DOWN) { view.sendKey(true, code); return true; }
            if (e.getAction() == KeyEvent.ACTION_UP) { view.sendKey(false, code); return true; }
        }
        if (code != 0) return true;
        return super.dispatchKeyEvent(e);
    }
}
