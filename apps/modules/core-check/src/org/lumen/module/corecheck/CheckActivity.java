// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.corecheck;

import android.app.Activity;
import android.os.Bundle;

import org.lumen.moduleapi.CoreClient;
import org.lumen.moduleapi.CoreProtocol;
import org.lumen.ui.LumenTheme;
import org.lumen.ui.page.TwoPane;

/**
 * Core check's one screen (lumen-ui TwoPane): Lumen Core's info call, made off the main thread (CoreClient blocks),
 * shown as rows. A Core that refuses (another signer, no Core) shows its reason.
 */
public final class CheckActivity extends Activity {
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        show(null);
        new Thread(() -> {
            Bundle info = CoreClient.call(getApplicationContext(), CoreProtocol.OP_INFO, null);
            runOnUiThread(() -> {
                if (!isFinishing()) show(info);
            });
        }, "core-check").start();
    }

    private void show(Bundle info) {
        TwoPane page = new TwoPane(this, LumenTheme.palette(this));
        page.guide("Lumen OS", getString(R.string.core_check_title), getString(R.string.core_check_about));
        page.clear(true);
        if (info != null && !CoreClient.ok(info)) {
            page.item(getDrawable(R.drawable.lumen_ic_info), getString(R.string.core_check_none,
                    String.valueOf(info.getString(CoreProtocol.KEY_ERROR))), true);
        } else if (info != null) {
            row(page, R.string.core_check_model, info.getString(CoreProtocol.KEY_MODEL));
            row(page, R.string.core_check_lumen, info.getString(CoreProtocol.KEY_LUMEN) + " ("
                    + info.getLong(CoreProtocol.KEY_LUMEN_CODE) + ")");
            row(page, R.string.core_check_api, String.valueOf(info.getInt(CoreProtocol.KEY_API)));
            String serial = String.valueOf(info.getString(CoreProtocol.KEY_SERIAL_SHA256));
            row(page, R.string.core_check_serial, serial.length() > 16 ? serial.substring(0, 16) + "…" : serial);
            String[] caps = info.getStringArray(CoreProtocol.KEY_CAPABILITIES);
            row(page, R.string.core_check_caps, caps == null || caps.length == 0 ? getString(R.string.core_check_caps_none)
                    : String.join(", ", caps));
        }
        setContentView(page);
    }

    private void row(TwoPane page, int title, String value) {
        page.row(getDrawable(R.drawable.lumen_ic_info), getString(title), value == null ? "" : value);
    }
}
