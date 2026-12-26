// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.example;

import android.app.Activity;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Map;

import org.lumen.moduleapi.CoreClient;
import org.lumen.moduleapi.CorePort;
import org.lumen.moduleapi.CoreProtocol;

/**
 * The screen of the example row: asks Lumen Core for "info" and shows the lines {@link Info} makes. A module talks to the projector only through Core
 * (LUMEN_CORE_API.md of lumen-os), and every call waits for an answer, so it goes out on a thread of its own and never on the one that draws. A service has that
 * from ModuleService, {@link ExampleService}.
 */
public final class ExampleActivity extends Activity {
    private LinearLayout lines;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        lines = new LinearLayout(this);
        lines.setOrientation(LinearLayout.VERTICAL);
        lines.setPadding(48, 48, 48, 48);
        setContentView(lines);
        CorePort core = CoreClient.port(this);
        new Thread(() -> {
            Map<String, Object> info = core.call(CoreProtocol.OP_INFO);
            runOnUiThread(() -> show(info));                 // nobody minds when the screen is closed by then
        }, "example-core").start();
    }

    private void show(Map<String, Object> info) {
        if (!CorePort.ok(info)) {                            // no Core, not trusted, Core restarting
            add(getString(R.string.example_no_core));
            return;
        }
        for (String line : Info.lines(CorePort.s(info, CoreProtocol.KEY_MODEL), CorePort.s(info, CoreProtocol.KEY_LUMEN), CorePort.i(info, CoreProtocol.KEY_API, 0))) add(line);
    }

    private void add(String line) {
        TextView t = new TextView(this);
        t.setText(line);
        t.setTextSize(20);
        lines.addView(t);
    }
}
