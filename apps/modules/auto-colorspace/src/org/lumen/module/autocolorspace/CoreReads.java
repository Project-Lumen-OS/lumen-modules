// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.autocolorspace;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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
        Map<String, Object> a = new HashMap<>();
        if (withValue) a.put(CoreProtocol.KEY_ON, true);
        Map<String, Object> r = core.call(CoreProtocol.CAP_COLOR_SPACE + "." + CoreProtocol.COLORSPACE_INFO, a);
        if (!CorePort.ok(r) || CorePort.b(r, CoreProtocol.KEY_LIMITED)) return null;
        Object o = r.get(CoreProtocol.KEY_OPTIONS);
        List<String> options = o instanceof String[] ? Arrays.asList((String[]) o) : new ArrayList<>();
        Object v = r.get(CoreProtocol.KEY_VALUE), m = r.get(CoreProtocol.KEY_MODE), sw = r.get(CoreProtocol.KEY_SWITCHABLE);
        return new AutoColorSpace.Seen(CorePort.i(r, CoreProtocol.KEY_PORT, 0), CorePort.b(r, CoreProtocol.KEY_PRESENT),
                CorePort.b(r, CoreProtocol.KEY_GAME), CorePort.i(r, CoreProtocol.KEY_HDR_TYPE, -1),
                CorePort.i(r, CoreProtocol.KEY_LABEL, Integer.MIN_VALUE), options, v instanceof String ? (String) v : null,
                m instanceof String ? (String) m : null, sw instanceof Boolean ? (Boolean) sw : null);
    }

    @Override public String[] set(String token) {
        Map<String, Object> a = new HashMap<>();
        a.put(CoreProtocol.KEY_VALUE, token);
        Map<String, Object> r = core.call(CoreProtocol.CAP_COLOR_SPACE + "." + CoreProtocol.COLORSPACE_SET, a);
        if (!CorePort.ok(r)) return null;
        Object v = r.get(CoreProtocol.KEY_VALUE);
        String back = v instanceof String ? (String) v : null;
        if (CorePort.b(r, CoreProtocol.KEY_REFUSED)) {
            Object why = r.get(CoreProtocol.KEY_REASON);
            return new String[] {why instanceof String ? (String) why : CoreProtocol.COLORSPACE_VENDOR, back};
        }
        return new String[] {null, back};
    }

    @Override public boolean enabled() {
        Map<String, Object> a = new HashMap<>();
        a.put(CoreProtocol.KEY_ID, ROW_SWITCH);
        Map<String, Object> r = core.call(CoreProtocol.CAP_ROWS + "." + CoreProtocol.ROWS_VALUE, a);
        return CorePort.ok(r) && "on".equals(r.get(CoreProtocol.KEY_VALUE));
    }

    @Override public void showChoice(String choice) {
        Map<String, Object> a = new HashMap<>();
        a.put(CoreProtocol.KEY_ID, ROW_INPUT);
        Map<String, Object> v = core.call(CoreProtocol.CAP_ROWS + "." + CoreProtocol.ROWS_VALUE, a);
        if (choice.equals(v.get(CoreProtocol.KEY_VALUE))) return;
        a.put(CoreProtocol.KEY_VALUE, choice);
        core.call(CoreProtocol.CAP_ROWS + "." + CoreProtocol.ROWS_SET, a);
    }

    // ---- Memory.Store: the module's settings in Core
    @Override public String get(String key) {
        Map<String, Object> a = new HashMap<>();
        a.put(CoreProtocol.KEY_KEY, key);
        Map<String, Object> r = core.call(CoreProtocol.CAP_SETTINGS + ".get", a);
        Object v = r.get(CoreProtocol.KEY_VALUE);
        return CorePort.ok(r) && v instanceof String ? (String) v : null;
    }

    @Override public boolean put(String key, String value) {
        Map<String, Object> a = new HashMap<>();
        a.put(CoreProtocol.KEY_KEY, key);
        a.put(CoreProtocol.KEY_VALUE, value);
        return CorePort.ok(core.call(CoreProtocol.CAP_SETTINGS + ".put", a));
    }

    /**
     * What Auto stands for now ({@code token}, null = nothing): the line under the switch ({@code text}, null = none)
     * and Core's mark, which the signal panel names "BT.2020 (Auto)" (colorspace.auto).
     */
    public void pick(String token, String text) {
        note(text);
        Map<String, Object> a = new HashMap<>();
        a.put(CoreProtocol.KEY_VALUE, token == null ? "" : token);
        core.call(CoreProtocol.CAP_COLOR_SPACE + "." + CoreProtocol.COLORSPACE_AUTO, a);
    }

    /** The line under the switch while Auto runs: what it stands for now, null = take the line away. */
    public void note(String text) {
        Map<String, Object> a = new HashMap<>();
        a.put(CoreProtocol.KEY_KEY, CoreProtocol.noteKey(ROW_SWITCH));
        if (text == null) {
            core.call(CoreProtocol.CAP_SETTINGS + ".remove", a);
            return;
        }
        a.put(CoreProtocol.KEY_VALUE, text);
        core.call(CoreProtocol.CAP_SETTINGS + ".put", a);
    }
}
