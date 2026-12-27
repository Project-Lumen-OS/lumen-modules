// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.netapi;

import org.lumen.control.Projector;
import org.lumen.moduleapi.CoreProtocol;
import org.lumen.moduleapi.ModuleService;
import org.lumen.netapi.CoreProjector;
import org.lumen.netapi.android.NetApi;

/**
 * Network control (org.lumen.module.netapi): Lumen Core binds this service while the app's row is on and the projector
 * is awake; it serves the network control API (lumen-netapi NetApi: HTTP on port 8070, mDNS) with the projector reached
 * through Core (CoreProjector: the menu's operations and the capability control), and keeps the line under its row at
 * the pairing code and the projector's address (Core's live line, CoreProtocol.noteKey; {@link PairingLine}). On its first start after the
 * update that made the API an app, it takes the pairing the projector app kept (Core's hand-over), so paired
 * controllers keep their tokens. Unbound with the row off: every paired client is forgotten; unbound for a sleep: kept.
 */
public final class NetApiService extends ModuleService {
    /** So often the line is held against the address of now: after a wake the network comes later than this service. */
    private static final long LOOK_MS = 3_000;
    private volatile PairingLine line;

    @Override protected String tag() { return "LumenNetApi"; }

    @Override protected void begin() {
        String[] old = CoreProjector.takeHandover(link);
        if (old != null) NetApi.adopt(this, old[0], old[1]);
        PairingLine l = new PairingLine(NetApi::address, (code, ip) -> getString(R.string.lumen_m_netapi_code, code, ip),
                text -> link.setting(CoreProtocol.noteKey(Projector.ROW), text));
        line = l;
        NetApi.start(this, new CoreProjector(link), l::code);
        work(() -> {
            l.look();
            return LOOK_MS;
        });
    }

    @Override protected void end() {
        NetApi.stop(this, !CoreProjector.rowOn(link));
        PairingLine l = line;
        if (l != null) l.end();
    }
}
