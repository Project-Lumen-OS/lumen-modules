// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.fan;

import java.util.Map;
import java.util.function.Consumer;

import org.lumen.moduleapi.CorePort;
import org.lumen.moduleapi.CoreProtocol;

/**
 * The choice of the row goes to Lumen Core once, when the user has made it, and from then on the row says what the fans have. The vendor may take a step away: when the projector gets too warm
 * it goes back to Auto by itself, and so does the row. Nobody sends the step again then but the user. And it may have a step that is older than this module: then the row takes it over, or the user
 * would read Auto over a fan that does not follow the heat. Plain Java, one thread.
 */
public final class Fan {
    /** The row that this module declares (assets/lumen_module/rows.tsv). */
    public static final String ROW = "fan";
    private static final String AUTO = CoreProtocol.FAN_AUTO;
    /** So soon a new choice on the row is heard. */
    public static final long PACE_MS = 1_000;
    /** While the row has a step, the projector is asked with each so many steps what its fans have. */
    static final int LOOK = 10;

    private static final String INFO = CoreProtocol.CAP_FAN + "." + CoreProtocol.FAN_INFO, SET = CoreProtocol.CAP_FAN + "." + CoreProtocol.FAN_SET;

    private final CorePort core;
    /** What the user sees for a few seconds, a text of this module by its name. */
    private final Consumer<String> notice;
    /** What the fans have as the row says it, null before Core has confirmed that. */
    private String has;
    private int steps;

    public Fan(CorePort core, Consumer<String> notice) {
        this.core = core;
        this.notice = notice;
    }

    /** Every {@link #PACE_MS}. */
    public void step() {
        String row = core.row(ROW);
        if (row == null) return;                                   // Core does not answer
        if (!row.equals(has)) set(row);
        else if (!AUTO.equals(row) && ++steps % LOOK == 0) look();
    }

    private void set(String want) {
        has = null;
        Map<String, Object> r = core.call(SET, CoreProtocol.KEY_VALUE, want);
        boolean auto = AUTO.equals(want);
        if (CoreProtocol.ERR_UNKNOWN_OP.equals(CorePort.s(r, CoreProtocol.KEY_ERROR))) {
            if (!auto) follow(AUTO, "fan_none");
            has = AUTO;
            return;
        }
        String now = CorePort.s(r, CoreProtocol.KEY_VALUE), why = CorePort.s(r, CoreProtocol.KEY_REASON);
        if (now == null) return;                                   // the choice stays, and is sent with the next step
        if (now.equals(want) && CorePort.done(r)) has = want;
        else if (!CoreProtocol.FAN_NOT_NOW.equals(why)) follow(now, CoreProtocol.FAN_PERFORMANCE.equals(why) ? "fan_performance" : CoreProtocol.FAN_VENDOR.equals(why) ? "fan_refused" : null);
        else if (auto) has = want;                                 // the projector does not take Auto yet, and Core tries on by itself
    }

    private void look() {
        String now = CorePort.s(core.call(INFO), CoreProtocol.KEY_VALUE);
        if (now != null && !now.equals(has)) follow(now, null);
    }

    /** The row says what the fans have {@code now}; {@code why}: what the user hears about it, null for nothing, as in the stock. */
    private void follow(String now, String why) {
        has = null;
        if (core.row(ROW, now) && why != null) notice.accept(why);
    }
}
