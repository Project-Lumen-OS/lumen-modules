// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.cectools;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.lumen.moduleapi.CorePort;
import org.lumen.moduleapi.CoreProtocol;
import org.lumen.moduleweb.android.WebScreen;

/**
 * CEC tools' screen for the remote (its General row): HDMI-CEC on or off, the devices the projector sees on the bus,
 * the web page's address, code and QR code, and the credits. A projector whose Lumen Core has no capability cec says
 * so (the page then decodes logs only).
 */
public final class CecScreen extends WebScreen {
    @Override protected String title() { return getString(R.string.cec_tools_name); }

    @Override protected List<String> status(CorePort core) {
        Map<String, Object> info = core.call(CecApi.CEC + CoreProtocol.CEC_INFO);
        if (!CorePort.ok(info)) return List.of(getString(R.string.cec_tools_no_core));
        List<String> out = new ArrayList<>();
        out.add(getString(CorePort.b(info, CoreProtocol.KEY_ON) ? R.string.cec_tools_on : R.string.cec_tools_off));
        Map<String, Object> d = core.call(CecApi.CEC + CoreProtocol.CEC_DEVICES);
        String[] names = CorePort.texts(d, CoreProtocol.KEY_NAMES);
        int[] logical = CorePort.numbers(d, CoreProtocol.KEY_LOGICAL);
        if (!CorePort.ok(d) || names.length != logical.length) return out;
        out.add(getString(R.string.cec_tools_devices, names.length));
        for (int k = 0; k < names.length; k++) out.add("  " + logical[k] + "  " + (names[k].isEmpty() ? "-" : names[k]));
        return out;
    }

    @Override protected String credits() { return getString(R.string.cec_tools_credits); }
}
