// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.auto3d;

import android.os.SystemClock;
import android.util.Log;

import org.lumen.moduleapi.ModuleService;

/**
 * Auto 3D's run service: Lumen Core binds it while the row is on and Android is awake (ModuleService: the session and
 * the events). One step a second ({@link Driver}); a switch is a short notice on screen. Stopping (the row off, the
 * sleep, the module removed) gives back the mode Auto 3D turned on; Core's kill switch does it when the process dies.
 */
public final class LumenAuto3dService extends ModuleService {
    static final long STEP_MS = 1_000;
    private volatile Driver driver;

    @Override protected String tag() { return "LumenAuto3d"; }

    @Override protected void begin() {
        Driver d = new Driver(new CoreReads(link, SystemClock::uptimeMillis), new Driver.Out() {
            @Override public void notice(String name) { briefNotice(name); }

            @Override public void line(String s) { Log.i(tag(), s); }
        });
        driver = d;
        work(() -> {
            d.tick(true);
            return STEP_MS;
        });
    }

    @Override protected void end() {
        Driver d = driver;
        if (d != null) d.stop();
    }
}
