// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.systemmonitor;

import java.util.Map;
import java.util.function.LongSupplier;

import org.lumen.moduleapi.CorePort;
import org.lumen.moduleapi.CoreProtocol;
import org.lumen.moduleapi.RowNote;
import org.lumen.scopes.Words;

/**
 * The work of System monitor while its row is on: ask Lumen Core how busy the projector is, as often as the user wants, and hand Core the card. Nothing is asked of the
 * projector while nobody sees the card, under a menu or behind the card of another module: then Core is only offered the last card again, until it is on the screen. The full
 * look also asks who takes the most, and not more often than every {@link #APPS_MS}. Plain Java.
 */
final class Monitor {
    /** The rows (assets/lumen_module/rows.tsv). */
    static final String ROW = "system_monitor", PLACE = "system_monitor_place", PACE = "system_monitor_pace";
    static final String FULL = "full";
    /** So often an unseen card is offered again, and a Core that does not answer is asked again. The first load needs two looks, and the second one comes after this long. */
    static final long AGAIN_MS = 1_000;
    static final long APPS_MS = 5_000;
    /** The answer of {@link #step}: this Lumen Core cannot say it, there is nothing to do. */
    static final long STOP = -1;

    private static final String LOAD = CoreProtocol.CAP_SYSTEM + "." + CoreProtocol.SYSTEM_LOAD, APPS = CoreProtocol.CAP_SYSTEM + "." + CoreProtocol.SYSTEM_APPS,
            SHOW = CoreProtocol.CAP_OVERLAY + "." + CoreProtocol.OVERLAY_SHOW;

    private final CorePort core;
    private final MonitorCard card;
    private final Words words;
    private final LongSupplier clock;
    private final String own;
    private final RowNote note;
    private final Past past = new Past();
    private String look, place;
    private long paceMs, appsAt;
    private Map<String, Object> load, apps = Map.of();
    private boolean unseen, waited;

    Monitor(CorePort core, Words words, LongSupplier clock, String pkg) {
        this.core = core;
        this.words = words;
        this.clock = clock;
        own = pkg + "/";
        card = new MonitorCard(words);
        note = new RowNote(core, ROW);
    }

    /** One look, or one more try to be seen; how long to wait before the next one. */
    synchronized long step() {
        if (look == null && !rows()) return AGAIN_MS;
        if (unseen && !show()) return AGAIN_MS;
        long now = clock.getAsLong();
        Map<String, Object> r = core.call(LOAD);
        if (CoreProtocol.ERR_UNKNOWN_OP.equals(CorePort.s(r, CoreProtocol.KEY_ERROR))) {
            note.say(words.text("sysmon_old_core"));
            return STOP;
        }
        if (!CorePort.ok(r)) return AGAIN_MS;
        boolean shares = r.containsKey(CoreProtocol.KEY_CPU), first = !shares && !waited;
        waited = !shares;
        if (first) return AGAIN_MS;
        load = r;
        past.add(now, r);
        if (!show()) return AGAIN_MS;
        // behind the card: when the memory is short Android may take seconds for this answer, and it comes with the next card
        if (FULL.equals(look) && (apps.isEmpty() || now - appsAt >= APPS_MS)) {
            apps = core.call(APPS);
            appsAt = now;
        }
        return paceMs;
    }

    /** The user has changed one of the rows: the card on the screen follows at once. */
    synchronized void event(String name, String value) {
        if (!CoreProtocol.EV_FEATURE.equals(name) || value == null || !value.startsWith(own) || !rows() || load == null) return;
        show();
    }

    synchronized void end() { note.end(); }

    private boolean rows() {
        String l = core.row(ROW), p = core.row(PLACE), pace = core.row(PACE);
        if (l == null || p == null || pace == null) return false;
        look = l;
        place = p;
        paceMs = Long.parseLong(pace) * 1_000;
        return true;
    }

    /** Hands Core the card; whether it is on the screen. */
    private boolean show() {
        Map<String, Object> a = card.of(load, FULL.equals(look) ? apps : null, past, clock.getAsLong()).args();
        a.put(CoreProtocol.KEY_PLACE, place);
        Map<String, Object> r = core.call(SHOW, a);
        String why = CorePort.s(r, CoreProtocol.KEY_REASON);
        unseen = !CorePort.b(r, CoreProtocol.KEY_SHOWN) && !CoreProtocol.WHY_RATE.equals(why);
        note.say(CoreProtocol.WHY_REPLACED.equals(why) ? words.text("sysmon_other_card") : null);
        return !unseen;
    }
}
