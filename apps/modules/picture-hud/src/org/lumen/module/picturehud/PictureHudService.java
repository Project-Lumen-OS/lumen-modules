// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.picturehud;

import android.os.SystemClock;
import android.util.Log;

import org.lumen.moduleapi.ModuleService;

/**
 * Picture HUD's run service: Lumen Core binds it while the module's row is on and Android is awake, and it runs
 * {@link HudLoop} on a thread of its own until Core unbinds it. The line needs no end of its own: it goes with the
 * session, which ModuleService closes.
 */
public final class PictureHudService extends ModuleService {
    @Override protected String tag() { return "LumenPictureHud"; }

    @Override protected void begin() {
        HudLoop loop = new HudLoop(link, SystemClock::uptimeMillis);
        work(() -> {
            long wait = loop.step();
            if (wait == HudLoop.STOP) Log.i(tag(), "this Lumen Core draws no line for a module");
            return wait == HudLoop.STOP ? DONE : wait;
        });
    }
}
