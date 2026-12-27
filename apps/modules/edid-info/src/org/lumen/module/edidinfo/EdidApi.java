// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.edidinfo;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.lumen.moduleapi.CorePort;
import org.lumen.moduleapi.CoreProtocol;
import org.lumen.moduleweb.WebAccess;
import org.lumen.netapi.Http;

/**
 * The EDID info page's /api/ (paired clients only, WebAccess): the EDID the projector's HDMI inputs offer, through
 * Lumen Core's capability edid (Core API 8, READ ONLY), in HDMI Edid Center's own server shape: {@code GET files}
 * ([{name, size, mtime, port}]), {@code GET file?name=} ({name, port, hex}: the page's lumen-edid.js turns it into the
 * bytes the editor loads), {@code GET edid/info}. edid_guard: every other method is refused (405) before Core is asked,
 * so the editor's Save and Save report never write anything on the projector: a change is downloaded as a file.
 */
public final class EdidApi implements WebAccess.Api {
    static final String EDID = CoreProtocol.CAP_EDID + CoreProtocol.CAPABILITY_SEPARATOR;
    private final CorePort core;

    public EdidApi(CorePort core) { this.core = core; }

    @Override public Http.Response handle(Http.Request r, String path, String client) {
        if (!"GET".equals(r.method)) {
            return WebAccess.error(405, "read_only", "the projector's EDID is read only here: use Download to keep a copy");
        }
        switch (path) {
            case "edid/info":
                return WebAccess.core(core.call(EDID + CoreProtocol.EDID_INFO));
            case "files": {
                Map<String, Object> a = core.call(EDID + CoreProtocol.EDID_INFO);
                if (!ok(a)) return WebAccess.core(a);
                String[] names = CorePort.texts(a, CoreProtocol.KEY_NAMES);
                int[] sizes = CorePort.numbers(a, CoreProtocol.KEY_SIZES), ports = CorePort.numbers(a, CoreProtocol.KEY_PORTS);
                List<Object> files = new ArrayList<>();
                for (int k = 0; k < names.length; k++) files.add(Http.fields("name", names[k], "size", sizes[k], "mtime", 0, "port", ports[k]));
                return Http.json(200, files);
            }
            case "file": {
                String name = r.param("name");
                if (name == null) return WebAccess.error(400, "bad_request", "file?name=<one of files>");
                Map<String, Object> a = core.call(EDID + CoreProtocol.EDID_READ);
                if (!ok(a)) return WebAccess.core(a);
                String[] names = CorePort.texts(a, CoreProtocol.KEY_NAMES), data = CorePort.texts(a, CoreProtocol.KEY_DATA);
                if (data.length != names.length) return WebAccess.error(502, "core_error", "Lumen Core gave no EDID bytes");
                int k = Arrays.asList(names).indexOf(name);
                if (k >= 0) return Http.json(200, Http.fields("name", name, "port", CorePort.numbers(a, CoreProtocol.KEY_PORTS)[k], "hex", data[k]));
                return WebAccess.error(404, "not_found", "no such EDID on this projector");
            }
            default:
                return null;
        }
    }

    /** A whole answer of Core's edid: ok and its parallel arrays. */
    static boolean ok(Map<String, Object> a) {
        int files = CorePort.texts(a, CoreProtocol.KEY_NAMES).length;
        return CorePort.done(a) && a.get(CoreProtocol.KEY_NAMES) instanceof String[] && CorePort.numbers(a, CoreProtocol.KEY_PORTS).length == files
                && CorePort.numbers(a, CoreProtocol.KEY_SIZES).length == files;
    }
}
