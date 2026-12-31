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

    @Override protected String tag() { return "LumenAutoColorSpace"; }

    @Override protected void begin() {
        CoreReads reads = new CoreReads(link, SystemClock::uptimeMillis, ms -> {
            try {
                Thread.sleep(ms);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        Driver d = new Driver(reads, new Driver.Out() {
            @Override public void pick(String token) {
                reads.pick(token, token == null ? null : text("acs_pick", name(token)));
            }

            @Override public void off() { reads.pick(null, text("acs_off")); }

            @Override public void line(String s) { Log.i(tag(), s); }
        }, reads);
        d.begin();
        onEvent(d::event);
        onEnd(() -> stop(d));
        work(() -> {
            d.tick();
            return STEP_MS;
        });
    }

    /** The standards' own names, the same in every language. */
    static String name(String token) {
        return switch (token) {
            case "bt2020" -> "BT.2020";
            case "bt709" -> "BT.709";
            case "p3" -> "DCI-P3";
            default -> token;
        };
    }

    private static void stop(Driver d) {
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
