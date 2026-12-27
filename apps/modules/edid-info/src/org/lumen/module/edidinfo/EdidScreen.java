// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.edidinfo;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.lumen.moduleapi.CorePort;
import org.lumen.moduleapi.CoreProtocol;
import org.lumen.moduleweb.android.WebScreen;

/**
 * EDID info's screen for the remote (its General row): the EDID files the HDMI inputs offer (read only), the web
 * page's address, code and QR code, and the credits. A projector whose Lumen Core has no capability edid (an older Core,
 * a family without the EDID bridge) says so: the page then decodes files the user opens.
 */
public final class EdidScreen extends WebScreen {
    @Override protected String title() { return getString(R.string.edid_info_name); }

    @Override protected List<String> status(CorePort core) {
        Map<String, Object> info = core.call(EdidApi.EDID + CoreProtocol.EDID_INFO);
        if (!EdidApi.ok(info)) return List.of(getString(R.string.edid_info_no_core));
        String[] names = CorePort.texts(info, CoreProtocol.KEY_NAMES);
        int[] ports = CorePort.numbers(info, CoreProtocol.KEY_PORTS), sizes = CorePort.numbers(info, CoreProtocol.KEY_SIZES);
        List<String> out = new ArrayList<>();
        out.add(getString(R.string.edid_info_files, names.length));
        for (int k = 0; k < names.length; k++) out.add(getString(R.string.edid_info_file, ports[k], names[k], sizes[k]));
        return out;
    }

    @Override protected String credits() { return getString(R.string.edid_info_credits); }
}
