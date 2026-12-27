// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.mcpcm;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Binder;
import android.os.IBinder;
import android.util.Log;

import java.util.Map;
import java.util.Objects;

import org.lumen.moduleapi.CoreClient;
import org.lumen.moduleapi.CorePort;
import org.lumen.moduleapi.CoreProtocol;
import org.lumen.moduleapi.ModuleLink;

/**
 * Runs while 5.1 or 7.1 is chosen: every {@value #TICK_MS} ms it reads Core's hdmi_audio and takes the one step of
 * {@link Pcm#step}. Off: it gives the inputs back (hdmi_audio.back) and ends; the end of its session does the same. It is no
 * ModuleService, because it goes on over a sleep: the inputs keep what they offer, and no source reads its EDID again at the wake.
 */
public final class PcmService extends Service {
    static final String TAG = "LumenMcpcm";
    static final String PREFS = "mcpcm", CHOICE = "choice";
    static final long TICK_MS = 3_000L;
    private static final String HDMI_AUDIO = CoreProtocol.CAP_HDMI_AUDIO + ".";
    /** A Binder of this process: Core watches it and gives the stock EDID back the moment this process dies. */
    private final Binder token = new Binder();
    /** The thread at work and the last start that Android gave this service; both under the monitor of this object. */
    private Thread loop;
    private int asked;
    /** The last state for the screen (any thread). */
    static volatile Pcm.State last = new Pcm.State();

    static Pcm.Choice choice(Context c) {
        return Pcm.Choice.of(c.getSharedPreferences(PREFS, MODE_PRIVATE).getString(CHOICE, Pcm.Choice.OFF.token));
    }

    static void apply(Context c) {
        Intent i = new Intent(c, PcmService.class);
        if (choice(c) == Pcm.Choice.OFF && !last.held) c.stopService(i);
        else c.startForegroundService(i);
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("mcpcm", getString(R.string.mcpcm_name),
                NotificationManager.IMPORTANCE_MIN));
        Notification n = new Notification.Builder(this, "mcpcm").setSmallIcon(android.R.drawable.ic_lock_silent_mode_off)
                .setContentTitle(getString(R.string.mcpcm_running)).build();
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

    private void run() {
        ModuleLink core = new ModuleLink(CoreClient.port(this));
        try {
            while (goesOn()) {
                Pcm.State s = read(core.call(HDMI_AUDIO + "info"));
                Pcm.Choice c = choice(this);
                Pcm.Action a = Pcm.step(c, s);
                if (a == Pcm.Action.ASK) {
                    core.open(token);                       // again each time: Core may be a new one that knows no session of ours
                    s = read(core.call(HDMI_AUDIO + "pcm", CoreProtocol.KEY_CHANNELS, c.channels));
                    if (s.refused) Log.i(TAG, "Core refused " + c.token + ": " + s.reason);
                    else Log.i(TAG, "inputs offer " + c.token + " PCM");
                } else if (a == Pcm.Action.BACK) {
                    s = read(core.call(HDMI_AUDIO + "back"));
                    Log.i(TAG, "inputs back to stock");
                }
                last = s;
                if ((a == Pcm.Action.STOP || a == Pcm.Action.BACK) && ended()) return;
                Thread.sleep(TICK_MS);
            }
        } catch (InterruptedException e) {
            // stopped
        } finally {
            core.close();                                   // Core gives back whatever is still held
        }
    }

    private synchronized boolean goesOn() { return loop == Thread.currentThread(); }

    /**
     * The service ends, unless the user has chosen again while the last step ran: his start found this thread at work and began none of
     * its own. The number of the start keeps Android from ending the service of a start that is still on its way.
     */
    private synchronized boolean ended() {
        if (choice(this) != Pcm.Choice.OFF) return false;
        if (loop == Thread.currentThread()) loop = null;
        stopSelf(asked);
        return true;
    }

    /** An answer of hdmi_audio; {@code core} false when this Core has none or does not answer now. */
    private static Pcm.State read(Map<String, Object> r) {
        Pcm.State s = new Pcm.State();
        s.core = CorePort.ok(r);
        if (!s.core) return s;
        s.refused = CorePort.b(r, CoreProtocol.KEY_REFUSED);
        s.reason = Objects.requireNonNullElse(CorePort.s(r, CoreProtocol.KEY_REASON), "");
        if (s.refused) return s;                            // a refusal carries no state: the next info reads it
        s.earc = CorePort.b(r, CoreProtocol.KEY_EARC);
        s.held = CorePort.b(r, CoreProtocol.KEY_HELD);
        s.busy = CorePort.b(r, CoreProtocol.KEY_BUSY);
        s.channels = CorePort.i(r, CoreProtocol.KEY_CHANNELS, 2);
        return s;
    }

    @Override public synchronized void onDestroy() {
        Thread t = loop;
        loop = null;
        if (t != null) t.interrupt();
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
