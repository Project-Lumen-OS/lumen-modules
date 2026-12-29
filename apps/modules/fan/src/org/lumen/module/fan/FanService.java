// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.fan;

import org.lumen.moduleapi.ModuleService;

/** Lumen Core binds it while the row has a step and Android is awake. The rule is {@link Fan}. At its end there is nothing to do: Core gives Auto back, or keeps the step over a sleep. */
public final class FanService extends ModuleService {
    @Override protected String tag() { return "LumenFan"; }

    @Override protected void begin() {
        Fan fan = new Fan(link, this::notice);
        work(() -> {
            fan.step();
            return Fan.PACE_MS;
        });
    }
}
