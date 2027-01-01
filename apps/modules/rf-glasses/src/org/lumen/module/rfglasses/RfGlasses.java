// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.rfglasses;

import java.util.Map;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;

import org.lumen.moduleapi.CorePort;
import org.lumen.moduleapi.CoreProtocol;
import org.lumen.moduleapi.ModuleRows;
import org.lumen.moduleapi.RowNote;

/**
 * What the rows want of the glasses goes to Lumen Core each time that it is something else, and the line under the first row says what comes of it. To take the glasses starts Android's Bluetooth
 * anew, and the remote is gone meanwhile; to tell them the beat of the screen does not. So with 3D they are taken all the time, and told only while the projector shows 3D. Core has the chip, the
 * limits and the way back: at the end of the module, which is also that of a sleep, nothing is given back here. Plain Java: one thread steps, another one may bring the events.
 */
public final class RfGlasses {
    /** The rows that this module declares (assets/lumen_module/rows.tsv). */
    public static final String ROW = "rf_glasses", SWAP = "rf_glasses_swap", SHUTTER = "rf_glasses_shutter", TIMING = "rf_glasses_timing";
    public static final long PACE_MS = 1_000;
    /** Beside the events Core is asked with each so many steps whether there is 3D, and what the glasses have. */
    static final int STEREO_STEPS = 5, LOOK_STEPS = 10;

    private static final String INFO = CoreProtocol.CAP_GLASSES + "." + CoreProtocol.GLASSES_INFO, SET = CoreProtocol.CAP_GLASSES + "." + CoreProtocol.GLASSES_SET,
            STEREO = CoreProtocol.CAP_STEREO + "." + CoreProtocol.STEREO_INFO;

    private record Wish(String value, boolean swap, int guardUs, int trimUs) { }

    private final CorePort core;
    private final RowNote note;
    /** A text of this module by its name. */
    private final UnaryOperator<String> text;
    /** What the user sees for a few seconds, a text by its name. */
    private final Consumer<String> notice;
    /** What the events bring: the projector shows 3D; the glasses have another state. */
    private volatile boolean stereo, news;
    /** What Core has taken, null before that and when it is gone. */
    private Wish taken;
    private String state = CoreProtocol.GLASSES_OFF;
    /** The line under the row by its name, null for the text of the row itself. */
    private String line;
    private int steps;
    /** Another module has the glasses, so the next look comes before the next try; this projector has no capability glasses. */
    private boolean busy, none;

    public RfGlasses(CorePort core, UnaryOperator<String> text, Consumer<String> notice) {
        this.core = core;
        this.text = text;
        this.notice = notice;
        note = new RowNote(core, ROW);
    }

    /** An event of Core, on any thread. Nothing is asked here. */
    public void event(String name, String value) {
        if (CoreProtocol.EV_STEREO.equals(name)) stereo = forGlasses(value);
        else if (CoreProtocol.EV_GLASSES.equals(name)) news = true;
    }

    /** Every {@link #PACE_MS}. */
    public void step() {
        if (!none) follow();
        note.say(line == null ? null : text.apply(line));
    }

    /** The row has its own text again. */
    public void end() { note.end(); }

    private void follow() {
        String mode = core.row(ROW), swap = core.row(SWAP), shutter = core.row(SHUTTER), trim = core.row(TIMING);
        if (mode == null || swap == null || shutter == null || trim == null) return;      // Core does not answer
        if (ModuleRows.OFF.equals(mode)) return;                                          // the service is about to end
        int step = steps++;
        if (step % STEREO_STEPS == 0) askStereo();
        if (news || step % LOOK_STEPS == 0) look();
        boolean on = "always".equals(mode) || stereo;
        Wish want = new Wish(on ? CoreProtocol.GLASSES_ON : CoreProtocol.GLASSES_READY, ModuleRows.ON.equals(swap), guardUs(shutter), Integer.parseInt(trim));
        if (!busy && !want.equals(taken)) set(want);
    }

    /** An event may have been lost, and there is none for the 3D that was there before the module. */
    private void askStereo() {
        String now = CorePort.s(core.call(STEREO), CoreProtocol.KEY_VALUE);
        if (now != null) stereo = forGlasses(now);
    }

    /** Each eye has a picture of its own. In the modes "3D to 2D", sbs_2d and tb_2d, the projector shows that of one eye to everybody, and a broadcast would only take its time from the remote. */
    private static boolean forGlasses(String mode) { return mode != null && !CoreProtocol.STEREO_OFF.equals(mode) && !mode.endsWith("_2d"); }

    /** What Core does not take now, because Android sleeps or Core itself is just starting, goes there again with the next step. */
    private void set(Wish want) {
        Map<String, Object> r = core.call(SET, CoreProtocol.KEY_VALUE, want.value(), CoreProtocol.KEY_SWAP_EYES, want.swap(), CoreProtocol.KEY_GUARD_US, want.guardUs(),
                CoreProtocol.KEY_TRIM_US, want.trimUs());
        if (CorePort.done(r)) {
            taken = want;
            news = true;                                           // the answer is from before Core has begun
            line = line(r);
        } else if (CoreProtocol.ERR_UNKNOWN_OP.equals(CorePort.s(r, CoreProtocol.KEY_ERROR))) {
            none = true;
            line = "rfg_none";
        } else if (CoreProtocol.KEY_BUSY.equals(CorePort.s(r, CoreProtocol.KEY_REASON))) {
            busy = true;
            line = "rfg_s_busy";
        }
    }

    /**
     * What the glasses have now. Core may have lost what it had taken: it has started anew, or the screen was dark for a moment, which ends the broadcast. Then it is sent again. The remote goes
     * only when nobody had the glasses before. That is said a step later and not with the answer of the set, for a chip with another firmware is found by then, and there Bluetooth goes on.
     */
    private void look() {
        news = false;
        Map<String, Object> r = core.call(INFO);
        String now = CorePort.s(r, CoreProtocol.KEY_STATE);
        if (now == null) return;
        busy = false;
        if (taken != null && !(CorePort.b(r, CoreProtocol.KEY_HELD) && taken.value().equals(CorePort.s(r, CoreProtocol.KEY_VALUE)))) taken = null;
        if (taken != null) {
            line = line(r);
            if (CoreProtocol.GLASSES_OFF.equals(state) && CoreProtocol.GLASSES_STARTING.equals(now)) notice.accept("rfg_remote");
        }
        // what has failed for an earlier run of this module is tried from the beginning now
        state = taken == null && CoreProtocol.GLASSES_FAILED.equals(now) ? CoreProtocol.GLASSES_OFF : now;
    }

    /** So long an eye stays shut after its picture has begun and before the next one begins: at each change both are shut for twice as long. */
    private static int guardUs(String shutter) {
        return switch (shutter) {
            case "brighter" -> 500;
            case "less_ghosting" -> 2_000;
            default -> 1_200;
        };
    }

    private static String line(Map<String, Object> r) {
        String state = CorePort.s(r, CoreProtocol.KEY_STATE), why = CorePort.s(r, CoreProtocol.KEY_REASON);
        return switch (state == null ? CoreProtocol.GLASSES_OFF : state) {
            case CoreProtocol.GLASSES_STARTING -> "rfg_s_starting";
            case CoreProtocol.GLASSES_READY -> "rfg_s_waiting";
            case CoreProtocol.GLASSES_ON -> "rfg_s_on";
            case CoreProtocol.GLASSES_OTHER_FIRMWARE -> "rfg_s_firmware";
            case CoreProtocol.GLASSES_FAILED -> CoreProtocol.GLASSES_RESTART.equals(why) ? "rfg_s_restart" : CoreProtocol.GLASSES_BLUETOOTH.equals(why) ? "rfg_s_bluetooth" : "rfg_s_failed";
            default -> null;
        };
    }
}
