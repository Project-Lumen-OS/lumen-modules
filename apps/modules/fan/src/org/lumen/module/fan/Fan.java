// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.fan;

import java.util.Map;
import java.util.function.Consumer;

import org.lumen.moduleapi.CorePort;
import org.lumen.moduleapi.CoreProtocol;
import org.lumen.moduleapi.ModuleRows;

/**
 * The step of the row goes to Lumen Core once, when the user has chosen it, and from then on the row says what the fans have. The vendor may take the step away: when the projector gets too warm
 * it goes back to Auto by itself, and so does the row. Nobody sends the step again then but the user. Plain Java, one thread.
 */
public final class Fan {
    /** The row that this module declares (assets/lumen_module/rows.tsv). */
    public static final String ROW = "fan";
    /** Auto in the row: the module does not run. */
    static final String AUTO = ModuleRows.OFF;
    /** So soon a new choice on the row is heard. */
    public static final long PACE_MS = 1_000;
    /** With each so many steps the projector is asked what its fans have. */
    static final int LOOK = 10;

    private static final String INFO = CoreProtocol.CAP_FAN + "." + CoreProtocol.FAN_INFO, SET = CoreProtocol.CAP_FAN + "." + CoreProtocol.FAN_SET;

    private final CorePort core;
    /** What the user sees for a few seconds, a text of this module by its name. */
    private final Consumer<String> notice;
    /** The step that the fans have for this module, null before Core has said so. */
    private String has;
    private int steps;

    public Fan(CorePort core, Consumer<String> notice) {
        this.core = core;
        this.notice = notice;
    }

    /** Every {@link #PACE_MS}. */
    public void step() {
        String row = core.row(ROW);
        if (row == null || AUTO.equals(row)) return;               // Core does not answer, or it is about to end this service and gives Auto back
        if (!row.equals(has)) set(row);
        else if (++steps % LOOK == 0) look();
    }

    private void set(String step) {
        has = null;
        Map<String, Object> r = core.call(SET, CoreProtocol.KEY_VALUE, step);
        if (CorePort.done(r)) {
            has = step;
            return;
        }
        if (CoreProtocol.ERR_UNKNOWN_OP.equals(CorePort.s(r, CoreProtocol.KEY_ERROR))) {
            follow(CoreProtocol.FAN_AUTO, "fan_none");
            return;
        }
        String now = CorePort.s(r, CoreProtocol.KEY_VALUE), why = CorePort.s(r, CoreProtocol.KEY_REASON);
        if (now == null || CoreProtocol.FAN_NOT_NOW.equals(why)) return;     // the choice stays, and is sent with the next step
        follow(now, CoreProtocol.FAN_PERFORMANCE.equals(why) ? "fan_performance" : CoreProtocol.FAN_VENDOR.equals(why) ? "fan_refused" : null);
    }

    private void look() {
        String now = CorePort.s(core.call(INFO), CoreProtocol.KEY_VALUE);
        if (now != null && !now.equals(has)) follow(now, null);
    }

    /** The row says what the fans have {@code now}; {@code why}: what the user hears about it, null for nothing, as in the stock. */
    private void follow(String now, String why) {
        has = null;
        if (core.row(ROW, CoreProtocol.FAN_AUTO.equals(now) ? AUTO : now) && why != null) notice.accept(why);
    }
}
