// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.example;

import org.lumen.moduleapi.ModuleService;

/**
 * Runs {@link SignalLine} while its row is on and Android is awake: Lumen Core binds this service then and unbinds it otherwise. ModuleService has
 * the thread, the session with Core and the end of both. Only the line under the row is taken away here.
 */
public final class ExampleService extends ModuleService {
    private volatile SignalLine rule;

    @Override protected String tag() { return "LumenExample"; }

    @Override protected void begin() {
        SignalLine r = new SignalLine(link);
        rule = r;
        work(() -> {
            r.step();
            return SignalLine.STEP_MS;
        });
    }

    @Override protected void end() {
        SignalLine r = rule;
        if (r != null) r.end();
    }
}
