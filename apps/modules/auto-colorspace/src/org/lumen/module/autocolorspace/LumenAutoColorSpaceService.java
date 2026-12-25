// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.autocolorspace;

import android.os.SystemClock;
import android.util.Log;

import org.lumen.moduleapi.ModuleService;

/**
 * The run service of Auto colour space: Lumen Core binds it while the module is installed and Android is awake
 * (ModuleService: the session and the events), also with the switch off: the values that Auto had replaced go back to the
 * user's one by one, as their inputs and HDR types come on screen, and the choice of an input is taken then too. The
 * events only mark state ({@link Driver#event}); the loop below does the reads and the writes, one step every
 * {@link #STEP_MS}, and a check is made only when the rule asks for one. The line under the row goes away with the module.
 */
public final class LumenAutoColorSpaceService extends ModuleService {
    static final long STEP_MS = 250;
    private Driver driver;
    private CoreReads reads;
    private volatile Thread loop;

    @Override protected String tag() { return "LumenAutoColorSpace"; }

    @Override protected void begin() {
        reads = new CoreReads(link, SystemClock::uptimeMillis, ms -> {
            try {
                Thread.sleep(ms);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        driver = new Driver(reads, new Driver.Out() {
            @Override public void pick(String token) {
                reads.pick(token, token == null ? null : text("acs_pick", name(token)));
            }

            @Override public void line(String s) { Log.i(tag(), s); }
        }, reads);
        driver.begin();
        Thread t = new Thread(this::run, "lumen-auto-colorspace");
        t.setDaemon(true);
        loop = t;
        t.start();
    }

    /** The standards' own names, the same in every language. */
    static String name(String token) {
        switch (token) {
            case "bt2020": return "BT.2020";
            case "bt709": return "BT.709";
            case "p3": return "DCI-P3";
            default: return token;
        }
    }

    private String text(String name, Object arg) {
        int id = getResources().getIdentifier(name, "string", getPackageName());
        if (id == 0) return name.equals("acs_pick") ? "Auto (" + arg + ")" : String.valueOf(arg);
        return name.equals("acs_pick") ? getString(id, arg) : getString(id);
    }

    private void run() {
        try {
            while (loop == Thread.currentThread()) {
                try {
                    driver.tick();
                } catch (RuntimeException e) {
                    Log.w(tag(), "step: " + e);
                }
                Thread.sleep(STEP_MS);
            }
        } catch (InterruptedException e) {
            // stopped
        }
    }

    @Override protected void onEvent(String name, String value) {
        Driver d = driver;
        if (d != null) d.event(name, value);
    }

    @Override protected void end() {
        Thread t = loop;
        loop = null;
        if (t != null) t.interrupt();
        Driver d = driver;
        if (d == null) return;
        // the colour space on screen goes back to the user's value; never on the main thread (a Core call waits)
        Thread back = new Thread(d::stop, "lumen-auto-colorspace-stop");
        back.setDaemon(true);
        back.start();
        try {
            back.join(2_500);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
