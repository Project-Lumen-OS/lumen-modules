// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.auto3d;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.lumen.core.CoreCalls;
import org.lumen.core.CoreEvents;
import org.lumen.core.StereoCap;
import org.lumen.moduleapi.CoreProtocol;
import org.lumen.moduleapi.ModuleLink;
import org.lumen.moduleapi.ModuleRows;
import org.lumen.modules.testkit.ModuleFiles;

/**
 * Auto 3D: its row, the detection (the HDMI 3D_Structure Lumen Core
 * reads from the receiver, the frame-packed timing), the state machine (debounce, ownership: never fights the user,
 * modes the projector lacks, a refusal retried once, signal loss, leaving HDMI, a layout change) and the driver end to
 * end on Lumen Core itself (lumen-core StereoCap with a fake unit, a fake signal reading and a fake receiver): a
 * frame-packed source switches the mode on, its end gives it back, the user's own mode is left alone, a refusal
 * passes through, the module's stop and Core's kill switch give the mode back.
 */
public final class Auto3dTest {
    @Test void detection() {
        assertEquals(Detection.Source.UNKNOWN, Detection.of(true, 0, 1920, 1080, false).source, "FP announced on a plain size = contradiction");
        assertEquals(Detection.Source.UNKNOWN, Detection.of(true, 6, 1920, 2205, false).source, "TB announced on an FP size = contradiction");
        Detection halOnly = Detection.of(false, -1, 1920, 2205, null);
        assertEquals(Stereo.FRAME_PACKING, halOnly.stereo, "FP from the signal size, no receiver");
        assertFalse(halOnly.vsifRead, "size-only detection says it read no VSIF");
        assertEquals(Detection.Source.VSIF, Detection.of(true, 0, 1920, 2205, false).source, "FP announced and on an FP size");
        assertEquals(Detection.Source.PLAIN, Detection.of(false, -1, 1920, 1080, null).source, "plain size, no receiver");
        assertEquals(Detection.Source.UNKNOWN, Detection.of(false, -1, 0, 0, null).source, "no facts");
        assertEquals(Stereo.SIDE_BY_SIDE_HALF, Detection.of(true, 8, 1920, 1080, false).stereo, "SBS half announced");
        assertEquals(Stereo.NONE, Detection.of(true, 7, 1920, 1080, false).stereo, "a reserved structure is no 3D");
        assertEquals(Stereo.NONE, Detection.of(false, 6, 1920, 1080, false).stereo, "a structure without a receiver read never counts");
        assertTrue(!FramePackTiming.is(1920, 2228, false) && FramePackTiming.is(1920, 2228, null), "1080i FP needs interlace when known");
        assertTrue(FramePackTiming.is(720, 1005, null) && FramePackTiming.is(720, 1201, null), "SD FP sizes");
        assertEquals(1080, FramePackTiming.eyeHeight(2205), "eye height 1080p FP");
        assertEquals(Mode3d.FRAME_PACKING, Stereo.FRAME_PACKING.projectorMode(), "FP shown by frame packing");
        assertEquals(Mode3d.SBS, Stereo.SIDE_BY_SIDE_FULL.projectorMode(), "full SBS shown by the SBS mode");
        assertNull(Stereo.LINE_ALTERNATIVE.projectorMode(), "line alternative has no projector mode");
        assertEquals(Mode3d.FRAME_PACKING, Mode3d.of("frame_packing"), "Core token frame_packing");
        assertEquals(Mode3d.OTHER, Mode3d.of("sbs_2d"), "3D as 2D counts as another mode");
        assertNull(Mode3d.of(null), "unknown stays unknown");
        assertEquals(EnumSet.of(Mode3d.SBS, Mode3d.TB), Driver.supported(Arrays.asList("sbs", "tb", "sbs_2d", "tb_2d")), "supported: no 2D modes");
    }

    // ------------------------------------------------------------------ state machine

    static final Set<Mode3d> ALL = EnumSet.of(Mode3d.SBS, Mode3d.TB, Mode3d.FRAME_PACKING);
    static final Set<Mode3d> NO_FP = EnumSet.of(Mode3d.SBS, Mode3d.TB);
    static final Detection FP = Detection.of(false, -1, 1920, 2205, null);
    static final Detection TB = Detection.of(true, 6, 1920, 1080, false);
    static final Detection SBS = Detection.of(true, 8, 1920, 1080, false);
    static final Detection PLAIN = Detection.of(true, -1, 1920, 1080, false);

    static Auto3d.Action at(Auto3d a, long t, Detection d, Mode3d proj) {
        return a.step(new Auto3d.Obs(t, true, true, d, proj));
    }

    @Test void machineFramePacking() {
        Auto3d a = new Auto3d(ALL);
        assertTrue(at(a, 0, FP, Mode3d.OFF).none(), "first FP sighting waits");
        assertTrue(at(a, 1000, FP, Mode3d.OFF).none(), "FP not stable yet");
        Auto3d.Action on = at(a, 1600, FP, Mode3d.OFF);
        assertEquals(Mode3d.FRAME_PACKING, on.set, "FP switches on after 1.5 s");
        assertTrue(at(a, 1700, FP, Mode3d.OFF).none(), "no second call while switching");
        assertEquals(Auto3d.T_ON_FP, a.applied(Mode3d.FRAME_PACKING, true, null, 1800).toast, "toast after the vendor said yes");
        assertEquals(Auto3d.State.ON_AUTO, a.state(), "owns FP");
        assertTrue(at(a, 3000, PLAIN, Mode3d.FRAME_PACKING).none(), "2D seen, waits");
        assertTrue(at(a, 4000, FP, Mode3d.FRAME_PACKING).none(), "2D blip under 3 s keeps 3D");
        assertEquals(Auto3d.State.ON_AUTO, a.state(), "still on after the blip");
        assertTrue(at(a, 5000, PLAIN, Mode3d.FRAME_PACKING).none(), "2D again");
        assertTrue(at(a, 7000, PLAIN, Mode3d.FRAME_PACKING).none(), "2D for 2 s keeps 3D");
        Auto3d.Action off = at(a, 8100, PLAIN, Mode3d.FRAME_PACKING);
        assertEquals(Mode3d.OFF, off.set, "2D for 3 s switches off");
        assertEquals(Auto3d.T_OFF, off.toast, "off toast");
        assertEquals(Auto3d.State.IDLE, a.state(), "idle after off");
    }

    @Test void machineUnsupported() {
        Auto3d a = new Auto3d(NO_FP);
        at(a, 0, FP, Mode3d.OFF);
        Auto3d.Action u = at(a, 1600, FP, Mode3d.OFF);
        assertTrue(u.set == null && Auto3d.T_UNSUPPORTED.equals(u.toast), "FP on a model without FP mode: one toast, no call");
        assertTrue(at(a, 5000, FP, Mode3d.OFF).none(), "no repeated toast");
        at(a, 6000, PLAIN, Mode3d.OFF);
        at(a, 9100, PLAIN, Mode3d.OFF);
        assertEquals(Auto3d.State.IDLE, a.state(), "back to idle after stable 2D");
        at(a, 10000, TB, Mode3d.OFF);
        assertEquals(Mode3d.TB, at(a, 11600, TB, Mode3d.OFF).set, "TB VSIF switches TB where frame packing is missing");
    }

    @Test void machineLossAndLeave() {
        Auto3d a = owning(ALL, TB, Mode3d.TB);
        assertTrue(at(a, 10000, Detection.UNKNOWN, Mode3d.TB).none(), "signal lost: hold");
        assertTrue(at(a, 12000, Detection.UNKNOWN, Mode3d.TB).none(), "still holding at 2 s");
        assertTrue(at(a, 12500, TB, Mode3d.TB).none(), "signal back, still 3D, no call");
        at(a, 13000, Detection.UNKNOWN, Mode3d.TB);
        assertEquals(Mode3d.OFF, at(a, 18100, Detection.UNKNOWN, Mode3d.TB).set, "lost over 5 s: owned 3D goes off");

        Auto3d b = owning(ALL, TB, Mode3d.TB);
        assertEquals(Mode3d.OFF, b.step(new Auto3d.Obs(10000, true, false, TB, Mode3d.TB)).set, "leaving HDMI turns owned 3D off");
        Auto3d c = owning(ALL, TB, Mode3d.TB);
        assertEquals(Mode3d.OFF, c.step(new Auto3d.Obs(10000, false, true, TB, Mode3d.TB)).set, "setting off turns owned 3D off");
        Auto3d n = new Auto3d(ALL);
        assertTrue(n.step(new Auto3d.Obs(0, false, true, TB, Mode3d.SBS)).none(), "setting off never touches a manual 3D");
    }

    @Test void machineUser() {
        Auto3d a = owning(ALL, TB, Mode3d.TB);
        assertTrue(at(a, 10000, TB, Mode3d.OFF).none(), "user turned 3D off: no fight");
        assertEquals(Auto3d.State.HOLD, a.state(), "hold after user override");
        assertTrue(at(a, 30000, TB, Mode3d.OFF).none(), "still 3D on the wire: still hands off");
        at(a, 31000, PLAIN, Mode3d.OFF);
        at(a, 34100, PLAIN, Mode3d.OFF);
        assertEquals(Auto3d.State.IDLE, a.state(), "2D for 3 s re-arms");
        at(a, 35000, TB, Mode3d.OFF);
        assertEquals(Mode3d.TB, at(a, 36600, TB, Mode3d.OFF).set, "next 3D signal switches again");

        Auto3d m = new Auto3d(ALL);
        at(m, 0, TB, Mode3d.SBS);
        assertTrue(at(m, 1600, TB, Mode3d.SBS).none(), "a 3D mode the user picked is left alone");
        assertEquals(Auto3d.State.HOLD, m.state(), "hold over a manual mode");
        Auto3d.Action later = at(m, 60000, PLAIN, Mode3d.SBS);
        assertNull(later.set, "never turns off a mode it did not turn on");
    }

    @Test void machineRefusal() {
        Auto3d a = new Auto3d(ALL);
        at(a, 0, TB, Mode3d.OFF);
        assertEquals(Mode3d.TB, at(a, 1600, TB, Mode3d.OFF).set, "asks TB");
        assertTrue(a.applied(Mode3d.TB, false, "hdr", 1700).none(), "first refusal: silent retry");
        assertTrue(at(a, 3000, TB, Mode3d.OFF).none(), "retry waits 3 s");
        assertEquals(Mode3d.TB, at(a, 4800, TB, Mode3d.OFF).set, "retry after 3 s");
        Auto3d.Action r = a.applied(Mode3d.TB, false, "hdr", 4900);
        assertTrue(Auto3d.T_REFUSED.equals(r.toast) && "hdr".equals(r.detail) && r.set == null, "second refusal: one toast");
        assertTrue(at(a, 20000, TB, Mode3d.OFF).none(), "no more tries for this signal");
    }

    @Test void machineLayoutChange() {
        Auto3d a = owning(ALL, TB, Mode3d.TB);
        assertTrue(at(a, 10000, SBS, Mode3d.TB).none(), "layout change debounces");
        Auto3d.Action s = at(a, 11600, SBS, Mode3d.TB);
        assertEquals(Mode3d.SBS, s.set, "switches to the new layout");
        a.applied(Mode3d.SBS, true, null, 11700);
        assertEquals(Mode3d.SBS, a.owned(), "owns the new mode");
        // a layout change while 2D was pending, back to the owned layout: no call
        Auto3d b = owning(ALL, TB, Mode3d.TB);
        at(b, 10000, PLAIN, Mode3d.TB);
        assertTrue(at(b, 11000, TB, Mode3d.TB).none(), "back to the owned layout: keep");
        assertEquals(Auto3d.State.ON_AUTO, b.state(), "on again");
        // refusal of a new layout while an old one is owned: the old one goes off, nothing orphaned
        Auto3d c = owning(ALL, TB, Mode3d.TB);
        at(c, 10000, SBS, Mode3d.TB);
        at(c, 11600, SBS, Mode3d.TB);
        c.applied(Mode3d.SBS, false, "x", 11700);
        at(c, 14700, SBS, Mode3d.TB);
        Auto3d.Action r = c.applied(Mode3d.SBS, false, "x", 14800);
        assertEquals(Mode3d.OFF, r.set, "final refusal turns the old owned mode off");
        assertNull(c.owned(), "nothing owned after the refusal");
        // an owned mode and then a layout this model lacks: off + toast
        Auto3d d = owning(NO_FP, TB, Mode3d.TB);
        at(d, 10000, FP, Mode3d.TB);
        Auto3d.Action u = at(d, 11600, FP, Mode3d.TB);
        assertTrue(u.set == Mode3d.OFF && Auto3d.T_UNSUPPORTED.equals(u.toast), "unsupported new layout: owned mode off + toast");
    }

    /** Auto 3D gave its mode back and the projector still shows it: no mode of the user. Once the projector has shown another one, it is. */
    @Test void machineModeThatDidNotGoOff() {
        for (boolean wentOff : new boolean[] {false, true}) {
            Auto3d a = owning(ALL, TB, Mode3d.TB);
            assertEquals(Mode3d.OFF, a.step(new Auto3d.Obs(10000, true, false, TB, Mode3d.TB)).set, "leaving HDMI turns owned 3D off");
            if (wentOff) at(a, 15000, Detection.UNKNOWN, Mode3d.OFF);
            assertTrue(at(a, 20000, SBS, Mode3d.TB).none(), "the next 3D signal debounces");
            assertEquals(wentOff ? null : Mode3d.SBS, at(a, 21600, SBS, Mode3d.TB).set, "and is followed, unless the user picked a mode meanwhile");
        }
        Auto3d b = owning(ALL, TB, Mode3d.TB);
        at(b, 10000, PLAIN, Mode3d.TB);
        assertEquals(Mode3d.OFF, at(b, 13100, PLAIN, Mode3d.TB).set, "2D: off");
        at(b, 14000, TB, Mode3d.TB);
        assertEquals(Mode3d.TB, at(b, 15600, TB, Mode3d.TB).set, "3D again: the same mode is asked for, so that it is owned again");
    }

    /** A machine that already switched {@code m} on for {@code d} (at t = 1.6 s). */
    static Auto3d owning(Set<Mode3d> modes, Detection d, Mode3d m) {
        Auto3d a = new Auto3d(modes);
        at(a, 0, d, Mode3d.OFF);
        Auto3d.Action on = at(a, 1600, d, Mode3d.OFF);
        if (on.set != m) throw new IllegalStateException("setup: " + on);
        a.applied(m, true, null, 1700);
        return a;
    }

    // ------------------------------------------------------------------ the driver on Lumen Core

    /** The projector's 3D as a family gives it to Core: its modes, a refusal while no video plays, its read-back. */
    static final class Unit implements StereoCap.Unit {
        String mode = "off";
        boolean video = true, stuck;
        final List<String> sent = new ArrayList<>();

        @Override public List<String> modes() { return Arrays.asList("sbs", "tb", "sbs_2d", "tb_2d", "frame_packing"); }

        @Override public String read() { return mode; }

        @Override public String write(String m) {
            if (!"off".equals(m) && !video) return "lumen_m_3d_no_video";
            if ("off".equals(m) && stuck) return CoreProtocol.STEREO_VENDOR;
            sent.add(m);
            mode = m;
            return null;
        }

        @Override public long readMs() { return 5_000; }
    }

    static final class Rig {
        final long[] now = {0};
        final Unit unit = new Unit();
        int port = 1, width = 1920, height = 1080, structure = -1, rxReads;
        /** The receiver answers nothing, Core is just starting. */
        boolean silent, starting;
        final List<String> notices = new ArrayList<>();
        final StereoCap stereo;
        final CoreCalls core;
        final CoreCalls.Caller me = new CoreCalls.Caller(true, false, "auto3d", 10060, "org.lumen.module.auto3d");
        final Driver driver;

        Rig() {
            CoreEvents events = new CoreEvents();
            stereo = new StereoCap(unit, new StereoCap.Receiver() {
                @Override public StereoCap.Reading read() {
                    rxReads++;
                    return port > 0 && !silent ? new StereoCap.Reading(port, width, height, false, structure) : null;
                }

                @Override public long minMs() { return 1_000; }

                @Override public boolean periodic() { return true; }
            }, events, () -> now[0]);
            Map<String, CoreCalls.Capability> caps = new HashMap<>();
            caps.put(CoreProtocol.CAP_STEREO, stereo);
            caps.put(CoreProtocol.CAP_EVENTS, events);
            caps.put(CoreProtocol.CAP_SIGNAL, (verb, args, client) -> {
                if (!"info".equals(verb)) return null;
                Map<String, Object> m = new HashMap<>();
                m.put("port", port);
                m.put("width", width);
                m.put("height", height);
                m.put("rate_centi", 2400);
                m.put("interlaced", false);
                return m;
            });
            core = new CoreCalls(() -> null, () -> "", () -> 0L, caps);
            ModuleLink link = new ModuleLink((op, a) -> starting ? Map.of(CoreProtocol.KEY_OK, false) : core.call(me, op, a));
            driver = new Driver(new CoreReads(link, () -> now[0]), new Driver.Out() {
                @Override public void notice(String s) { notices.add(s); }

                @Override public void line(String s) { }
            });
        }

        /** Steps once a second up to {@code until} ms. */
        void run(long until) {
            for (; now[0] <= until; now[0] += 1_000) driver.tick(true);
            now[0] -= 1_000;
        }
    }

    @Test void theDriverFollowsTheSourceAndLeavesTheUsersModeAlone() {
        Rig r = new Rig();
        r.width = 1920;
        r.height = 2205;
        r.structure = 0;
        r.run(3_000);
        assertEquals("frame_packing", r.unit.mode, "a frame-packed source: frame packing on");
        assertEquals(List.of(Auto3d.T_ON_FP), r.notices, "one notice");
        int reads = r.rxReads;
        r.run(9_000);
        assertTrue(r.rxReads > reads && r.rxReads <= reads + 3, "the receiver is read again every few seconds, not every step: " + r.rxReads);
        r.height = 1080;                                                // the source back to 2D
        r.structure = -1;
        r.now[0] += 1_000;
        r.run(16_000);
        assertEquals("off", r.unit.mode, "2D again: off after the debounce");
        assertEquals(Auto3d.T_OFF, r.notices.get(r.notices.size() - 1), "off notice");

        r.structure = 6;                                                // a top and bottom source that says so
        r.now[0] += 1_000;
        r.run(21_000);
        assertEquals("tb", r.unit.mode, "announced top and bottom: tb on");
        r.unit.mode = "sbs";                                            // the user's own pick
        r.stereo.changed("sbs");
        r.now[0] += 1_000;
        r.run(30_000);
        assertEquals("sbs", r.unit.mode, "the user's mode is never touched");
        assertEquals(List.of("frame_packing", "off", "tb"), r.unit.sent, "Core sent only Auto 3D's own switches");
        r.driver.stop();
        assertEquals("sbs", r.unit.mode, "stop: the user's mode stays");
    }

    @Test void aSourceThatAnnouncesNo3dSwitchesNothing() {
        Rig n = new Rig();
        n.run(10_000);
        assertTrue(n.unit.sent.isEmpty() && n.notices.isEmpty(), "plain 1080p: no switch, no notice");
    }

    @Test void aRefusalGetsOneRetryAndOneNotice() {
        Rig f = new Rig();
        f.unit.video = false;
        f.structure = 6;
        f.run(12_000);
        assertTrue(f.unit.sent.isEmpty(), "refused: nothing on screen");
        assertEquals(List.of(Auto3d.T_REFUSED), f.notices, "refused twice: one notice");
    }

    @Test void theModeComesBackWhenTheModuleStopsOrDies() {
        Rig k = new Rig();
        k.structure = 8;
        k.run(3_000);
        assertEquals("sbs", k.unit.mode, "announced side by side: sbs on");
        k.driver.stop();
        assertEquals("off", k.unit.mode, "stop gives the mode back");
        k.structure = 8;
        k.now[0] += 1_000;
        k.run(7_000);
        assertEquals("sbs", k.unit.mode, "on again");
        k.core.clientGone(k.me);
        assertEquals("off", k.unit.mode, "Core's kill switch gives the mode back");
    }

    /** The next signal comes and the receiver says nothing about it: what it said about the one before is no reason to stay in 3D. */
    @Test void whatTheReceiverSaidIsForgottenWithItsSignal() {
        Rig r = new Rig();
        r.structure = 6;
        r.run(3_000);
        assertEquals("tb", r.unit.mode, "announced: on");
        r.width = 1280;
        r.height = 720;
        r.silent = true;
        r.now[0] += 1_000;
        r.run(9_000);
        assertEquals("off", r.unit.mode, "another signal without a word of 3D: off");
    }

    /** The module may be there before Core is: no answer is not "this projector has no 3D". */
    @Test void aCoreThatIsStartingIsAskedAgain() {
        Rig r = new Rig();
        r.structure = 6;
        r.starting = true;
        r.run(3_000);
        r.starting = false;
        r.now[0] += 1_000;
        r.run(8_000);
        assertEquals("tb", r.unit.mode, "on as soon as Core answers");
    }

    @Test void leavingHdmiTurnsTheOwnedModeOff() {
        Rig h = new Rig();
        h.structure = 6;
        h.run(3_000);
        h.port = 0;
        h.now[0] += 1_000;
        h.run(5_000);
        assertEquals("off", h.unit.mode, "HDMI left: off");
    }

    @Test void aRefusedOffDoesNotKeepAuto3dFromTheNextSignal() {
        Rig h = new Rig();
        h.structure = 6;
        h.run(3_000);
        h.unit.stuck = true;
        h.port = 0;
        h.now[0] += 1_000;
        h.run(5_000);
        assertEquals("tb", h.unit.mode, "HDMI left, and the projector refuses the off");
        h.port = 1;
        h.structure = 8;
        h.now[0] += 1_000;
        h.run(9_000);
        assertEquals("sbs", h.unit.mode, "the next 3D signal has its mode");
        h.unit.stuck = false;
        h.core.clientGone(h.me);
        assertEquals("off", h.unit.mode, "and it goes off with the module");
    }

    @Test void itsRowIsASwitchThatIsOnOnceInstalled() throws Exception {
        ModuleRows rows = ModuleRows.parse(ModuleFiles.text("assets/lumen_module/rows.tsv"));
        ModuleRows.Row r = rows.row("auto3d");
        assertTrue(r != null && r.kind == ModuleRows.Kind.TOGGLE && r.runs(), "row: a toggle that runs");
        assertEquals("on", r == null ? null : r.value(null), "installed = on (installed modules are on)");
    }
}
