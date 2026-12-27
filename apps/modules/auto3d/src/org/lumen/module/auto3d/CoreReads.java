// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.auto3d;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.LongSupplier;

import org.lumen.moduleapi.CorePort;
import org.lumen.moduleapi.CoreProtocol;

/**
 * Auto 3D's reads over Lumen Core (Core API 6): signal.info for the input on screen and its size, stereo.info for the
 * modes and the mode now, stereo.receiver for the source's 3D announcement, stereo.set and stereo.back. Plain Java: the
 * host test runs it against Core itself.
 */
public final class CoreReads implements Driver.Reads {
    private final CorePort core;
    private final LongSupplier clock;
    private List<String> modes;
    private Map<String, Object> caps;

    public CoreReads(CorePort core, LongSupplier clock) {
        this.core = core;
        this.clock = clock;
    }

    @Override public long nowMs() { return clock.getAsLong(); }

    @Override public int[] signal() {
        Map<String, Object> r = core.call(CoreProtocol.CAP_SIGNAL + ".info");
        if (!CorePort.ok(r)) return null;
        return new int[] {CorePort.i(r, CoreProtocol.KEY_PORT, 0), CorePort.i(r, CoreProtocol.KEY_WIDTH, 0),
                CorePort.i(r, CoreProtocol.KEY_HEIGHT, 0), CorePort.i(r, CoreProtocol.KEY_RATE_CENTI, 0),
                CorePort.b(r, CoreProtocol.KEY_INTERLACED) ? 1 : 0};
    }

    @Override public int[] receiver() {
        Map<String, Object> r = core.call(CoreProtocol.CAP_STEREO + "." + CoreProtocol.STEREO_RECEIVER);
        if (!CorePort.done(r)) return null;
        return new int[] {CorePort.i(r, CoreProtocol.KEY_WIDTH, 0), CorePort.i(r, CoreProtocol.KEY_HEIGHT, 0),
                CorePort.b(r, CoreProtocol.KEY_INTERLACED) ? 1 : 0, CorePort.i(r, CoreProtocol.KEY_STRUCTURE, -1)};
    }

    @Override public boolean hasReceiver() { return limit("receiver_ms") != null; }

    @Override public boolean receiverPeriodic() { return "true".equals(limit("receiver_periodic")); }

    @Override public List<String> modes() {
        if (modes == null) {
            Map<String, Object> r = core.call(CoreProtocol.CAP_STEREO + "." + CoreProtocol.STEREO_INFO);
            if (!CorePort.ok(r)) return null;                   // not an answer to keep: the next step asks again
            modes = Arrays.asList(CorePort.texts(r, CoreProtocol.KEY_OPTIONS));
        }
        return modes;
    }

    @Override public String mode() {
        Map<String, Object> r = core.call(CoreProtocol.CAP_STEREO + "." + CoreProtocol.STEREO_INFO);
        return CorePort.ok(r) ? CorePort.s(r, CoreProtocol.KEY_VALUE) : null;
    }

    @Override public String set(String token) {
        Map<String, Object> r = core.call(CoreProtocol.CAP_STEREO + "." + CoreProtocol.STEREO_SET, CoreProtocol.KEY_VALUE, token);
        return CorePort.done(r) ? null : Objects.requireNonNullElse(CorePort.s(r, CoreProtocol.KEY_REASON), CoreProtocol.STEREO_VENDOR);
    }

    @Override public void back() {
        core.call(CoreProtocol.CAP_STEREO + "." + CoreProtocol.STEREO_BACK);
    }

    /** A limit of the stereo capability on this unit, read once Core has answered. */
    private String limit(String name) {
        if (caps == null) {
            Map<String, Object> r = core.call(CoreProtocol.OP_CAPS);
            if (!CorePort.ok(r)) return null;
            caps = r;
        }
        return CorePort.limit(caps, CoreProtocol.CAP_STEREO, name);
    }
}
