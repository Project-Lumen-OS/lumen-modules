// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.example;

import android.os.Bundle;

import java.util.Map;

import org.lumen.moduleapi.CoreClient;
import org.lumen.moduleapi.CorePort;
import org.lumen.moduleapi.CoreProtocol;
import org.lumen.moduleapi.ModuleScreen;

/**
 * The screen of the example row: asks Lumen Core for "info" and shows the lines {@link Info} makes. A module talks to the projector only through Core
 * (LUMEN_CORE_API.md of lumen-os). Every call waits for an answer, so CoreClient.ask makes it beside the thread that draws.
 */
public final class ExampleActivity extends ModuleScreen {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        CoreClient.ask(this, core -> core.call(CoreProtocol.OP_INFO), this::show);
    }

    private void show(Map<String, Object> info) {
        if (!CorePort.ok(info)) {                            // no Core, not trusted, Core restarting
            status(getString(R.string.example_no_core));
            return;
        }
        for (String line : Info.lines(CorePort.s(info, CoreProtocol.KEY_MODEL), CorePort.s(info, CoreProtocol.KEY_LUMEN), CorePort.i(info, CoreProtocol.KEY_API, 0))) status(line);
    }
}
