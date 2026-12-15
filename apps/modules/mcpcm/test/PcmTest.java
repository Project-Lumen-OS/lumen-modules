// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.mcpcm;

/** The module's rule (Pcm) without Android: every choice against every Core state that matters. */
public final class PcmTest {
    static int checks, fails;

    static void eq(String what, Object want, Object got) {
        checks++;
        if (!want.equals(got)) {
            fails++;
            System.out.println("FAIL " + what + ": want " + want + ", got " + got);
        }
    }

    static Pcm.State s(boolean core, boolean earc, boolean held, boolean busy, int ch, boolean refused) {
        Pcm.State s = new Pcm.State();
        s.core = core;
        s.earc = earc;
        s.held = held;
        s.busy = busy;
        s.channels = ch;
        s.refused = refused;
        return s;
    }

    public static void main(String[] a) {
        Pcm.Choice off = Pcm.Choice.OFF, c51 = Pcm.Choice.CH_51, c71 = Pcm.Choice.CH_71;
        eq("tokens", "off 5.1 7.1", off.token + " " + c51.token + " " + c71.token);
        eq("channels", "0 6 8", off.channels + " " + c51.channels + " " + c71.channels);
        eq("unknown token is off", off, Pcm.Choice.of("9.1"));
        eq("token 7.1", c71, Pcm.Choice.of("7.1"));
        // off
        eq("off, held: back", Pcm.Action.BACK, Pcm.step(off, s(true, true, true, false, 6, false)));
        eq("off, not held: stop", Pcm.Action.STOP, Pcm.step(off, s(true, true, false, false, 2, false)));
        eq("off, no core: stop", Pcm.Action.STOP, Pcm.step(off, s(false, false, false, false, 2, false)));
        // on
        eq("5.1, eARC, free: ask", Pcm.Action.ASK, Pcm.step(c51, s(true, true, false, false, 2, false)));
        eq("5.1, held 5.1: nothing", Pcm.Action.NONE, Pcm.step(c51, s(true, true, true, false, 6, false)));
        eq("7.1, held 5.1: ask again", Pcm.Action.ASK, Pcm.step(c71, s(true, true, true, false, 6, false)));
        eq("5.1, no eARC: wait", Pcm.Action.NONE, Pcm.step(c51, s(true, false, false, false, 2, false)));
        eq("5.1, busy: wait", Pcm.Action.NONE, Pcm.step(c51, s(true, true, false, true, 6, false)));
        eq("5.1, no core: wait", Pcm.Action.NONE, Pcm.step(c51, s(false, true, false, false, 2, false)));
        // status
        eq("status off", Pcm.Status.OFF, Pcm.status(off, s(true, true, true, false, 6, false)));
        eq("status no core", Pcm.Status.NO_CORE, Pcm.status(c51, s(false, false, false, false, 2, false)));
        eq("status on", Pcm.Status.ON, Pcm.status(c51, s(true, true, true, false, 6, false)));
        eq("status busy", Pcm.Status.BUSY, Pcm.status(c71, s(true, true, false, true, 6, false)));
        eq("status no eARC", Pcm.Status.NO_EARC, Pcm.status(c71, s(true, false, false, false, 2, false)));
        eq("status refused", Pcm.Status.REFUSED, Pcm.status(c71, s(true, true, false, false, 2, true)));
        eq("status waiting", Pcm.Status.NO_EARC, Pcm.status(c71, s(true, true, false, false, 2, false)));
        System.out.println("PcmTest: " + checks + " checks, " + fails + " failures");
        if (fails > 0) System.exit(1);
    }
}
