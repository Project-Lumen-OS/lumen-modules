// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.mcpcm;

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
 * Runs while 5.1 or 7.1 is chosen: every {@value #TICK_MS} ms it reads Core's hdmi_audio and takes the one step of
 * {@link Pcm#step}. Off: it gives the inputs back (hdmi_audio.back) and ends; its session's death does the same.
 */
public final class PcmService extends Service {
    static final String TAG = "LumenMcpcm";
    static final String PREFS = "mcpcm", CHOICE = "choice";
    static final long TICK_MS = 3_000L;
    private volatile Thread loop;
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
        if (loop == null) {
            Thread t = new Thread(this::run, TAG);
            loop = t;
            t.start();
        }
        return START_STICKY;
    }

    private void run() {
        CoreLink core = new CoreLink(this);
        core.open();
        try {
            while (loop == Thread.currentThread()) {
                Pcm.State s = new Pcm.State();
                core.info(s);
                Pcm.Choice c = choice(this);
                Pcm.Action a = Pcm.step(c, s);
                if (a == Pcm.Action.ASK) {
                    core.pcm(c.channels, s);
                    if (s.refused) Log.i(TAG, "Core refused " + c.token + ": " + s.reason);
                    else Log.i(TAG, "inputs offer " + c.token + " PCM");
                } else if (a == Pcm.Action.BACK) {
                    core.back(s);
                    Log.i(TAG, "inputs back to stock");
                }
                last = s;
                if (a == Pcm.Action.STOP || a == Pcm.Action.BACK) break;
                try {
                    Thread.sleep(TICK_MS);
                } catch (InterruptedException e) {
                    break;
                }
            }
        } finally {
            core.close();                                   // Core gives back whatever is still held
            loop = null;
            stopSelf();
        }
    }

    @Override public void onDestroy() {
        Thread t = loop;
        loop = null;
        if (t != null) t.interrupt();
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
