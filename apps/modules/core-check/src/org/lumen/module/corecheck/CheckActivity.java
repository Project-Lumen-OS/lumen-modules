// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.corecheck;

import android.app.Activity;
import android.os.Bundle;

import java.util.Map;

import org.lumen.moduleapi.CoreClient;
import org.lumen.moduleapi.CorePort;
import org.lumen.moduleapi.CoreProtocol;
import org.lumen.ui.LumenTheme;
import org.lumen.ui.page.TwoPane;

/**
 * Core check's one screen (lumen-ui TwoPane): Lumen Core's info call, asked beside the main thread (CoreClient.ask),
 * shown as rows. A Core that refuses (another signer, no Core) shows its reason.
 */
public final class CheckActivity extends Activity {
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        show(null);
        CoreClient.ask(this, core -> core.call(CoreProtocol.OP_INFO), this::show);
    }

    private void show(Map<String, Object> info) {
        TwoPane page = new TwoPane(this, LumenTheme.palette(this));
        page.guide("Lumen OS", getString(R.string.core_check_title), getString(R.string.core_check_about));
        page.clear(true);
        if (info != null && !CorePort.ok(info)) {
            page.item(getDrawable(R.drawable.lumen_ic_info), getString(R.string.core_check_none, CorePort.s(info, CoreProtocol.KEY_ERROR)), true);
        } else if (info != null) {
            row(page, R.string.core_check_model, CorePort.s(info, CoreProtocol.KEY_MODEL));
            row(page, R.string.core_check_lumen, CorePort.s(info, CoreProtocol.KEY_LUMEN) + " (" + CorePort.i(info, CoreProtocol.KEY_LUMEN_CODE, 0) + ")");
            row(page, R.string.core_check_api, String.valueOf(CorePort.i(info, CoreProtocol.KEY_API, 0)));
            String serial = String.valueOf(CorePort.s(info, CoreProtocol.KEY_SERIAL_SHA256));
            row(page, R.string.core_check_serial, serial.length() > 16 ? serial.substring(0, 16) + "…" : serial);
            String[] caps = CorePort.texts(info, CoreProtocol.KEY_CAPABILITIES);
            row(page, R.string.core_check_caps, caps.length == 0 ? getString(R.string.core_check_caps_none) : String.join(", ", caps));
        }
        setContentView(page);
    }

    private void row(TwoPane page, int title, String value) {
        page.row(getDrawable(R.drawable.lumen_ic_info), getString(title), value == null ? "" : value);
    }
}
