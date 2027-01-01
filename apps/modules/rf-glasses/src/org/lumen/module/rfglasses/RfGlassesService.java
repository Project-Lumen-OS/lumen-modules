// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.rfglasses;

import org.lumen.moduleapi.ModuleService;

/** Lumen Core binds it while the row is not off and Android is awake. The rule is {@link RfGlasses}. What becomes of the glasses at the end, which is also that of a sleep, Core decides alone. */
public final class RfGlassesService extends ModuleService {
    @Override protected String tag() { return "LumenRfGlasses"; }

    @Override protected void begin() {
        RfGlasses glasses = new RfGlasses(link, this::text, this::notice);
        onEvent(glasses::event);
        onEnd(glasses::end);
        work(() -> {
            glasses.step();
            return RfGlasses.PACE_MS;
        });
    }
}
