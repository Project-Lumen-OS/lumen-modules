// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.systemmonitor;

import android.os.SystemClock;

import org.lumen.moduleapi.ModuleService;

/** Lumen Core binds it while the row is on and Android is awake. The rule is {@link Monitor}. The card goes with the session, which ModuleService closes. */
public final class SystemMonitorService extends ModuleService {
    @Override protected String tag() { return "LumenSystemMonitor"; }

    @Override protected void begin() {
        Monitor monitor = new Monitor(link, this::text, SystemClock::uptimeMillis, getPackageName());
        onEvent(monitor::event);
        onEnd(monitor::end);
        work(() -> {
            long wait = monitor.step();
            return wait == Monitor.STOP ? DONE : wait;
        });
    }
}
