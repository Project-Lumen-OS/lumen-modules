// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.example;

import org.lumen.moduleapi.ModuleService;

/**
 * Runs {@link SignalLine} while its row is on and Android is awake: Lumen Core binds this service then and unbinds it otherwise. ModuleService has
 * the thread, the session with Core and the end of both, so there is nothing to clean up here.
 */
public final class ExampleService extends ModuleService {
    @Override protected String tag() { return "LumenExample"; }

    @Override protected void begin() {
        SignalLine rule = new SignalLine(link);
        work(() -> {
            rule.step();
            return SignalLine.STEP_MS;
        });
    }

    /** The row has its own text again. */
    @Override protected void end() { link.note(SignalLine.ROW, null); }
}
