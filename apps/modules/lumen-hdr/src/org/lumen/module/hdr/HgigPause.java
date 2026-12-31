// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.hdr;

import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

import org.lumen.moduleapi.CorePort;
import org.lumen.moduleapi.CoreProtocol;
import org.lumen.moduleapi.ModuleRows;

/**
 * Lumen HDR stands aside while HGiG is on in the game menu of the projector (plain Java over Lumen Core, host tested). With HGiG the console
 * maps the tones for the screen, so a curve of ours on top of that would map them twice. Game mode alone changes nothing.
 * <ul>
 *   <li>A pause begins only while the kernel module is loaded and HDR10 plays, and nobody is asked before that. Then it lasts until HGiG is off: the menu of a console is
 *       often SDR between two HDR10 games, and a curve that came back there would lie over the next game until the pause has begun again.</li>
 *   <li>It asks Core for HGiG and nothing else, which is one call of the vendor for each look.</li>
 *   <li>Each change starts the root loader once, so only what two looks say counts. What Core does not say changes nothing.</li>
 *   <li>Core keeps the last word for the next load. So a pause that was left behind by a power cut ends at the start, and the end of the
 *       service, which is also the row turned off, ends the pause.</li>
 *   <li>A Core that is too old to know HGiG: Lumen HDR is as it was without this rule, and the row says so.</li>
 * </ul>
 */
final class HgigPause {
    /** The row this module declares (assets/lumen_module/rows.tsv): off, Lumen HDR stays on with HGiG too. */
    static final String ROW = "hgig_pause";
    static final String SIGNAL = CoreProtocol.CAP_SIGNAL + ".info";
    /** The first Core that says it. */
    static final int SINCE = 19;
    /** Between two looks, before the second one that a change needs, while nothing is loaded, and after the root loader has refused. */
    static final long LOOK_MS = 4_000L, SURE_MS = 2_000L, IDLE_MS = 10_000L, AGAIN_MS = 30_000L;
    /** The lines under the row, names of texts of this module. */
    static final String PAUSED = "hgig_paused", OLD_CORE = "hgig_core";

    private final CorePort core;
    private final KmodLoader loader;
    private final Supplier<KmodLoader.Now> now;
    private final Consumer<String> line;
    /** Whether Core can say it, null until it has answered. */
    private Boolean says;
    /** What the last look said and nobody has done yet. */
    private Boolean seen;
    private boolean ended;

    /**
     * @param now  what the loaded kernel module does, null when it cannot be read
     * @param line hears the line under the row, null for the row's own text
     */
    HgigPause(CorePort core, KmodLoader loader, Supplier<KmodLoader.Now> now, Consumer<String> line) {
        this.core = core;
        this.loader = loader;
        this.now = now;
        this.line = line;
    }

    /** Lumen HDR has to stand aside now, for who chooses a level meanwhile: the row is on, and HGiG too. */
    static boolean due(CorePort core) { return ModuleRows.ON.equals(core.row(ROW)) && Boolean.TRUE.equals(hgig(core)); }

    /** HGiG is on; null when Core does not say. */
    private static Boolean hgig(CorePort core) {
        Map<String, Object> signal = core.call(SIGNAL, CoreProtocol.KEY_WANT, new String[] {CoreProtocol.KEY_HGIG});
        return CorePort.ok(signal) && signal.get(CoreProtocol.KEY_HGIG) instanceof Boolean on ? on : null;
    }

    /** One look. Answers how many ms to wait until the next one. */
    synchronized long step() {
        if (ended) return IDLE_MS;
        if (says == null) {
            Map<String, Object> info = core.call(CoreProtocol.OP_INFO);
            if (!CorePort.ok(info)) return LOOK_MS;
            says = CorePort.i(info, CoreProtocol.KEY_API, 0) >= SINCE;
        }
        KmodLoader.Now does = now.get();
        if (does == null && !loader.state().loaded()) return rests(false, IDLE_MS);
        boolean paused = loader.paused(), idle = does != null && !does.hdr10 && !paused;
        Boolean want = !says || idle ? Boolean.FALSE : hgig(core);
        if (want != null && want == paused) return rests(want, LOOK_MS);
        boolean twice = want != null && want.equals(seen);
        seen = twice ? null : want;
        if (!twice) return want == null ? LOOK_MS : SURE_MS;
        try {
            loader.pause(want);
            return rests(want, LOOK_MS);
        } catch (KmodLoader.Failure f) {
            return AGAIN_MS;
        }
    }

    /** All is as it has to be, for so long. */
    private long rests(boolean paused, long ms) {
        seen = null;
        line.accept(!says ? OLD_CORE : paused ? PAUSED : null);
        return ms;
    }

    /** The service ends: the curve is back, and Core keeps that. A step at work is waited for, and none comes after it. */
    synchronized void end() {
        ended = true;
        try {
            if (loader.paused()) loader.pause(false);
        } catch (KmodLoader.Failure f) {
            // the loader does not answer: Core has the word all the same and sets it with the next load
        }
    }
}
