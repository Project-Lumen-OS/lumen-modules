// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.dvinput;

import org.lumen.moduleapi.ModuleService;

/**
 * The service of Dolby Vision on this input and of the Dolby Vision black level row: Lumen Core binds it while the
 * module is installed and Android is awake (the input row's tokens are never off; ModuleService: the session and the
 * events). The rules are {@link DvInputs} and {@link DvBlackRow}: started and polled every DvInputs.POLL_MS on a thread
 * of their own (a bind of Core's EDID bridge and a dv_black apply take seconds, never on the main thread). Nothing is
 * given back here at the end: the session's close is Core's kill switch.
 */
public final class DvInputService extends ModuleService {
    private volatile DvInputs rule;
    private volatile DvBlackRow black;

    @Override protected String tag() { return "LumenDvInput"; }

    @Override protected void begin() {
        DvInputs inputs = new DvInputs(link, this::notice, getPackageName());
        DvBlackRow floor = new DvBlackRow(link, this::notice, getPackageName());
        rule = inputs;
        black = floor;
        boolean[] begun = {false};
        work(() -> {
            if (begun[0]) {
                inputs.poll();
                floor.poll();
            } else {
                begun[0] = true;
                inputs.begin();
                floor.begin();
            }
            return DvInputs.POLL_MS;
        });
    }

    @Override protected void onEvent(String name, String value) {
        DvInputs r = rule;
        if (r != null) r.event(name, value);
        DvBlackRow b = black;
        if (b != null) b.event(name, value);
    }

    @Override protected void end() {
        DvInputs r = rule;
        if (r != null) r.end();
    }
}
