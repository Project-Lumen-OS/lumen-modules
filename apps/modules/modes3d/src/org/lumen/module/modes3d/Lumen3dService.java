// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.modes3d;

import org.lumen.moduleapi.ModuleService;

/**
 * The 3D module's run service: Lumen Core binds it while the row's mode is not off and Android is awake (ModuleService:
 * the session and the events); the rule is {@link Modes3d}, polled every Modes3d.POLL_MS. A refusal's reason is a short
 * notice on screen.
 */
public final class Lumen3dService extends ModuleService {
    private volatile Modes3d rule;

    @Override protected String tag() { return "Lumen3dModule"; }

    @Override protected void begin() {
        Modes3d r = new Modes3d(link, this::notice, getPackageName());
        rule = r;
        boolean[] begun = {false};
        work(() -> {
            if (begun[0]) r.poll();
            else begun[0] = r.begin();
            return Modes3d.POLL_MS;
        });
    }

    @Override protected void onEvent(String name, String value) {
        Modes3d r = rule;
        if (r != null) r.event(name, value);
    }

    @Override protected void end() {
        Modes3d r = rule;
        if (r != null) r.end();
    }
}
