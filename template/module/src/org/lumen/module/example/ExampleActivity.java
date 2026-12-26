// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.example;

import android.app.Activity;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * The screen of the example row: asks Lumen Core for "info" (one ContentResolver.call on the provider org.lumen.core;
 * the answer is a Bundle with "ok", else "error") and shows the lines {@link Info} makes. A module talks to the
 * projector only through Core (docs/architecture/LUMEN_CORE_API.md). A service has a shorter way, {@link ExampleService}.
 */
public final class ExampleActivity extends Activity {
    static final String AUTHORITY = "org.lumen.core";

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(48, 48, 48, 48);
        Bundle info = call("info");
        if (info == null) {
            col.addView(text(getString(R.string.example_no_core)));
        } else {
            for (String line : Info.lines(info.getString("model"), info.getString("lumen"), info.getInt("api", 0))) {
                col.addView(text(line));
            }
        }
        setContentView(col);
    }

    private TextView text(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(20);
        return t;
    }

    private Bundle call(String op) {
        try {
            Bundle b = getContentResolver().call(AUTHORITY, op, null, new Bundle());
            return b != null && b.getBoolean("ok", false) ? b : null;
        } catch (RuntimeException e) {                      // no Core, not trusted, Core restarting
            return null;
        }
    }
}
