// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.autocolorspace;

import java.util.Arrays;
import java.util.Map;
import java.util.Objects;
import java.util.function.LongConsumer;
import java.util.function.LongSupplier;

import org.lumen.moduleapi.CorePort;
import org.lumen.moduleapi.CoreProtocol;

/**
 * Auto colour space's line to Lumen Core (Core API 12): colorspace.info and colorspace.set, the module's own rows
 * (rows.value, rows.set), its settings store and the line under its switch. Plain Java: the host test runs it against
 * Core's capability itself.
 */
public final class CoreReads implements Driver.Reads, Memory.Store {
    static final String ROW_SWITCH = "autocs", ROW_INPUT = "autocs_input";
    private final CorePort core;
    private final LongSupplier clock;
    private final LongConsumer sleeper;

    public CoreReads(CorePort core, LongSupplier clock, LongConsumer sleeper) {
        this.core = core;
        this.clock = clock;
        this.sleeper = sleeper;
    }

    @Override public long nowMs() { return clock.getAsLong(); }

    @Override public void pause(long ms) { sleeper.accept(ms); }

    @Override public AutoColorSpace.Seen read(boolean withValue) {
        Map<String, Object> r = core.call(CoreProtocol.CAP_COLOR_SPACE + "." + CoreProtocol.COLORSPACE_INFO, CoreProtocol.KEY_ON, withValue);
        if (!CorePort.done(r)) return null;
        return new AutoColorSpace.Seen(CorePort.i(r, CoreProtocol.KEY_PORT, 0), CorePort.b(r, CoreProtocol.KEY_PRESENT),
                CorePort.b(r, CoreProtocol.KEY_GAME), CorePort.i(r, CoreProtocol.KEY_HDR_TYPE, -1),
                CorePort.i(r, CoreProtocol.KEY_LABEL, Integer.MIN_VALUE), Arrays.asList(CorePort.texts(r, CoreProtocol.KEY_OPTIONS)),
                CorePort.s(r, CoreProtocol.KEY_VALUE), CorePort.s(r, CoreProtocol.KEY_MODE),
                r.get(CoreProtocol.KEY_SWITCHABLE) instanceof Boolean yes ? yes : null);
    }

    @Override public String[] set(String token) {
        Map<String, Object> r = core.call(CoreProtocol.CAP_COLOR_SPACE + "." + CoreProtocol.COLORSPACE_SET, CoreProtocol.KEY_VALUE, token);
        if (!CorePort.ok(r)) return null;
        if (!CorePort.ok(r)) return null;
        String why = CorePort.done(r) ? null : Objects.requireNonNullElse(CorePort.s(r, CoreProtocol.KEY_REASON), CoreProtocol.COLORSPACE_VENDOR);
        return new String[] {why, CorePort.s(r, CoreProtocol.KEY_VALUE)};
    }

    @Override public boolean enabled() { return "on".equals(core.row(ROW_SWITCH)); }

    @Override public void showChoice(String choice) {
        if (!choice.equals(core.row(ROW_INPUT))) core.row(ROW_INPUT, choice);
    }

    // ---- Memory.Store: the module's settings in Core

    @Override public String get(String key) { return core.setting(key); }

    @Override public boolean put(String key, String value) { return core.setting(key, value); }

    /**
     * What Auto stands for now ({@code token}, null = nothing): the line under the switch ({@code text}, null = none)
     * and Core's mark, which the signal panel names "BT.2020 (Auto)" (colorspace.auto).
     */
    public void pick(String token, String text) {
        note(text);
        core.call(CoreProtocol.CAP_COLOR_SPACE + "." + CoreProtocol.COLORSPACE_AUTO, CoreProtocol.KEY_VALUE, token == null ? "" : token);
    }

    /** The line under the switch while Auto runs: what it stands for now, null = take the line away. */
    public void note(String text) { core.note(ROW_SWITCH, text); }
}
