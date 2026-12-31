// SPDX-License-Identifier: GPL-3.0-only
// ClipGuard by FenceMan (AVS Forum; github.com/peterbiancardi-fenceman/ClipGuard-Media-Player). This module is a port of
// the DBLE model of ClipGuard (unplugged-VideoRenderer Source/ClipGuard.h, branch clipguard-media-player) for Lumen OS,
// used with his permission under the GNU General Public License version 3 (LICENSE and NOTICE in this folder).
package org.lumen.module.clipguard;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.IBinder;
import android.util.Log;

/**
 * The loop while a mode or a scene rule is chosen, on its own thread: on a Core with per-frame numbers it takes every new
 * frame Core's capture thread delivers (the call waits for it, no polling), else the level twelve times a second; once a
 * second it reads the screen's settings again, the signal's frame rate (a film started after the menu: 24p, not the
 * menu's 60 Hz) and the projector's DBLE strength (Low or High), and looks whether it has anything to do ({@link Status}). DBLE back when it ends.
 */
public final class GuardService extends Service {
    private static final String TAG = "LumenClipGuard";
    static final String PREFS = "clipguard", MODE = "mode";
    /** The rule picked under Rules and values (1.4), kept while the switch is off. */
    static final String RULE = "rule";
    /** The scene rules' settings (SceneRules): both off by default. */
    static final String GATE = "gate", GATE_LEVEL = "gate_level", GATE_MEASURE = "gate_measure", HOLD = "hold",
            HOLD_FRAMES = "hold_frames";
    /** The model rules' values (Guard): "DBLE back on after" in frames, "Dark scene below" on 0..255. */
    static final String BACK_FRAMES = "back_frames", DARK_BELOW = "dark_below";
    /** A level 1 Core: the level twelve times a second (the model's own pace there). */
    private static final long TICK_MS = 83L;
    /** No new frame from Core's call (an older Core answers at once): wait this long before asking again. */
    private static final long FRAME_TICK_MS = 16L;
    /** The settings, the frame rate and the DBLE strength are read again this often. */
    static final long RELOAD_MS = 1000L;
    /** The thread at work and the last start that Android gave this service; both under the monitor of this object. */
    private Thread loop;
    private int asked;
    /** What the loop has found out about itself, null while none runs. */
    private static volatile Status.Why status;
    /** Somebody looks at the screen of the module. */
    private static volatile boolean watched;
    /** Core has the line that belongs to {@link #status}. */
    private boolean noted;

    static Status.Why status() { return status; }

    static void watched(boolean yes) { watched = yes; }

    static int text(Status.Why why) {
        return switch (why) {
            case WORKS -> R.string.clipguard_status_works;
            case DBLE_OFF -> R.string.clipguard_status_off;
            case DYNAMIC_LASER -> R.string.clipguard_status_laser;
            case NO_PICTURE -> R.string.clipguard_status_picture;
        };
    }

    static Guard.Mode mode(Context c) {
        return Guard.Mode.of(c.getSharedPreferences(PREFS, MODE_PRIVATE).getString(MODE, Guard.Mode.OFF.token));
    }

    /** The scene rules as the user set them. */
    static SceneRules scene(Context c) {
        android.content.SharedPreferences p = c.getSharedPreferences(PREFS, MODE_PRIVATE);
        SceneRules r = new SceneRules();
        r.gateOn = p.getBoolean(GATE, false);
        r.level = Math.max(SceneRules.LEVEL_MIN, Math.min(SceneRules.LEVEL_MAX, p.getInt(GATE_LEVEL, SceneRules.LEVEL)));
        r.measure = SceneRules.Measure.of(p.getString(GATE_MEASURE, SceneRules.Measure.PEAK.token));
        r.holdOn = p.getBoolean(HOLD, false);
        r.holdFrames = Math.max(SceneRules.HOLD_MIN, Math.min(SceneRules.HOLD_MAX, p.getInt(HOLD_FRAMES, SceneRules.HOLD_FRAMES)));
        return r;
    }

    /** The model rules' values as the user set them, into {@code g} (Guard clamps them to FenceMan's ranges). */
    static void model(Context c, Guard g) {
        android.content.SharedPreferences p = c.getSharedPreferences(PREFS, MODE_PRIVATE);
        g.set(p.getInt(BACK_FRAMES, Guard.BACK_FRAMES), p.getInt(DARK_BELOW, Guard.DARK_BELOW));
    }

    private static boolean wanted(Context c) { return mode(c) != Guard.Mode.OFF || scene(c).any(); }

    /** Whether ClipGuard runs at all (the screen's switch): a rule or a scene rule on. */
    static boolean on(Context c) { return wanted(c); }

    /** The rule that the switch stands for: the picked one, else the one that runs (a version before 1.7 has not kept it), else the default. */
    static Guard.Mode rule(Context c) {
        return Guard.Mode.switched(true, Guard.Mode.of(c.getSharedPreferences(PREFS, MODE_PRIVATE).getString(RULE, mode(c).token)));
    }

    /**
     * The screen's switch: on = the picked rule (FenceMan's DBLE only in dark scenes by default) with the values as set; off =
     * every rule off, the scene rules too, so one switch stops everything. The rule stays for the next on.
     */
    static void switchTo(Context c, boolean on) {
        android.content.SharedPreferences p = c.getSharedPreferences(PREFS, MODE_PRIVATE);
        Guard.Mode rule = rule(c);
        android.content.SharedPreferences.Editor e = p.edit().putString(RULE, rule.token).putString(MODE, Guard.Mode.switched(on, rule).token);
        if (!on) e.putBoolean(GATE, false).putBoolean(HOLD, false);
        e.apply();
        apply(c);
    }

    /** A rule picked under Rules and values: kept, and in force at once while the switch is on. */
    static void rule(Context c, Guard.Mode rule) {
        android.content.SharedPreferences p = c.getSharedPreferences(PREFS, MODE_PRIVATE);
        android.content.SharedPreferences.Editor e = p.edit().putString(RULE, rule.token);
        if (mode(c) != Guard.Mode.OFF) e.putString(MODE, Guard.Mode.switched(true, rule).token);
        e.apply();
        apply(c);
    }

    /** Start or stop the loop after a choice (from the screen or at boot). */
    static void apply(Context c) {
        Intent i = new Intent(c, GuardService.class);
        if (!wanted(c)) c.stopService(i);
        else c.startForegroundService(i);
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("clipguard", getString(R.string.clipguard_name),
                NotificationManager.IMPORTANCE_MIN));
        Notification n = new Notification.Builder(this, "clipguard").setSmallIcon(android.R.drawable.ic_menu_view)
                .setContentTitle(getString(R.string.clipguard_running)).build();
        startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        synchronized (this) {
            asked = startId;
            if (loop == null) {
                loop = new Thread(this::run, TAG);
                loop.start();
            }
        }
        return START_STICKY;
    }

    private synchronized boolean goesOn() { return loop == Thread.currentThread(); }

    /**
     * The service ends, unless the user has switched it on again while the last step ran: his start found this thread at work and began
     * none of its own. The number of the start keeps Android from ending the service of a start that is still on its way.
     */
    private synchronized boolean ended() {
        if (wanted(this)) return false;
        if (loop == Thread.currentThread()) loop = null;
        stopSelf(asked);
        return true;
    }

    private void run() {
        CoreLink core = new CoreLink(this);
        core.open();
        SceneRules scene = scene(this);
        Guard g = new Guard(core, false, TICK_MS / 1000f, scene);
        long cuts = 0, react = -1, loaded = Long.MIN_VALUE;
        boolean stepOff = false, perFrame = false;
        Status about = new Status(core, android.os.SystemClock.uptimeMillis());
        try {
            while (goesOn()) {
                Guard.Mode m = mode(this);
                long now = android.os.SystemClock.uptimeMillis();
                if (loaded == Long.MIN_VALUE || now - loaded >= RELOAD_MS) {   // the screen's changes, the signal, DBLE
                    SceneRules s = scene(this);
                    scene.gateOn = s.gateOn;
                    scene.level = s.level;
                    scene.measure = s.measure;
                    scene.holdOn = s.holdOn;
                    scene.holdFrames = s.holdFrames;
                    g.signal(core.refreshHz());
                    model(this, g);
                    boolean wasLow = g.lowDble();
                    g.strength(core.dbleLevel());
                    if (loaded == Long.MIN_VALUE || wasLow != g.lowDble()) {
                        Log.i(TAG, "DBLE model " + (g.lowDble() ? "Low" : "High") + ", frame " + scene.frameMs + " ms");
                    }
                    if (!perFrame) perFrame = core.perFrame();
                    say(core, about.look(now, g.off(), g.refused(), watched));
                    loaded = now;
                }
                if (m == Guard.Mode.OFF && !scene.any() && ended()) break;
                try {
                    if (perFrame) {
                        g.tick(m, now);
                        if (g.reactMs() != react && g.reactMs() >= 0) {
                            react = g.reactMs();
                            // FenceMan's ~0.6 s (laser.log) for "service call IDisplayManager 172" is not the network: the
                            // vendor's driver waits half a second before it writes to the chip, and logs of a TITAN Noir Max have
                            // 0.5 to 0.6 s for an off. Core measures its call (dble_ms), so the log keeps the two parts apart.
                            int call = core.dbleMs();
                            Log.i(TAG, "cut " + (++cuts) + ": DBLE off sent " + react + " ms after the frame's capture; "
                                    + "the vendor's last DBLE call (DisplayManager 172) took " + call + " ms, so about "
                                    + (call >= 0 ? react + call : -1) + " ms from the cut frame to DBLE off");
                        }
                        if (g.fresh()) about.frame(now);
                        else Thread.sleep(FRAME_TICK_MS);
                    } else {
                        boolean was = stepOff;
                        stepOff = g.step(m);
                        if (stepOff && !was) Log.i(TAG, "DBLE off (" + m.token + "): the vendor's last DBLE call "
                                + "(DisplayManager 172) took " + core.dbleMs() + " ms");
                        Thread.sleep(TICK_MS);
                    }
                } catch (InterruptedException e) {
                    throw e;
                } catch (Exception e) {
                    Log.w(TAG, "step: " + e);
                    Thread.sleep(TICK_MS);
                }
            }
        } catch (InterruptedException e) {
            // stopped
        } finally {
            try {
                g.stop();
            } catch (Exception e) {
                Log.w(TAG, "back: " + e);
            }
            say(core, null);
            core.close();
        }
    }

    /**
     * For the screen, and for the row while ClipGuard does nothing. Core has shown such a line only under rows that start their module so far, and
     * the one of ClipGuard opens a screen: until Core shows it there too, the row keeps its own text.
     */
    private void say(CoreLink core, Status.Why why) {
        if (why == status && noted) return;
        status = why;
        noted = core.note(why == null || why == Status.Why.WORKS ? null : getString(text(why)));
    }

    @Override public synchronized void onDestroy() {
        Thread t = loop;
        loop = null;
        if (t != null) t.interrupt();
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
