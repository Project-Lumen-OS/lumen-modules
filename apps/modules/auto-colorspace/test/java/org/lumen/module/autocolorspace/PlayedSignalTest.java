// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.autocolorspace;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;

import org.junit.jupiter.api.Named;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.lumen.core.ColorSpaceCap;
import org.lumen.core.CoreCalls;
import org.lumen.core.ModuleRowValues;
import org.lumen.core.ModuleSettings;
import org.lumen.moduleapi.CoreProtocol;
import org.lumen.moduleapi.ModuleRows;
import org.lumen.modules.testkit.ModuleFiles;

/**
 * A played signal from the source through Lumen Core to the slots of the vendor, on the colour space row of every family that has one: Auto shows the right colour space, writes once,
 * and every value of the user comes back.
 */
public final class PlayedSignalTest {
    private static final List<String> X50 = Vendor.X50, RS30 = Vendor.RS30, NO_P3 = Vendor.NO_P3;

    /** A projector as the vendor makes it: a colour space per input, picture mode and HDR type, and a source that plays. */
    static final class Played implements ColorSpaceCap.Unit {
        static final String PKG = "org.lumen.module.autocolorspace";
        final List<String> options, writes = new ArrayList<>();
        final Map<String, String> slots = new TreeMap<>(), kept = new HashMap<>();
        int port = 1, hdr, label = 3, reads, calls, looks;
        String refuse;
        String mode = "movie";
        /** a game runs; the stock's game menu has the colour space; the vendor has a call for the label alone */
        boolean game, inGame, labels = true;
        Boolean switchable;
        long now = 10_000;
        final ColorSpaceCap cap = new ColorSpaceCap(this, () -> now);
        final CoreCalls core;
        final ModuleRowValues values;
        final ModuleRows rows;
        final Driver driver;

        Played(List<String> options) throws Exception {
            this.options = options;
            rows = ModuleRows.parse(ModuleFiles.text("assets/lumen_module/rows.tsv"));
            ModuleSettings.Store store = new ModuleSettings.Store() {
                @Override public Map<String, String> all(String p) { return new HashMap<>(kept); }

                @Override public boolean put(String p, String k, String v) { kept.put(k, v); return true; }

                @Override public boolean remove(String p, String k) { return kept.remove(k) != null; }
            };
            values = new ModuleRowValues(store, p -> rows, (key, v) -> told("feature", key + "=" + v));
            Map<String, CoreCalls.Capability> caps = new HashMap<>();
            caps.put("colorspace", cap);
            caps.put("rows", values);
            caps.put("settings", new ModuleSettings(store));
            core = new CoreCalls(() -> null, () -> "", () -> 0L, caps);
            CoreCalls.Caller me = new CoreCalls.Caller(true, false, "acs", 10060, PKG);
            CoreReads reads = new CoreReads((op, a) -> {
                calls++;
                return core.call(me, op, a);
            }, () -> now, ms -> now += ms);
            driver = new Driver(reads, new Driver.Out() {
                @Override public void pick(String token) { reads.pick(token, token == null ? null : "Auto (" + token + ")"); }

                @Override public void off() { reads.pick(null, "off here"); }

                @Override public void line(String l) { }
            }, reads);
            driver.begin();
        }

        void told(String name, String value) { if (driver != null) driver.event(name, value); }

        String slot() { return port + "." + mode + "." + hdr; }

        String shown() { return slots.getOrDefault(slot(), "native"); }

        @Override public List<String> options() { return options; }

        @Override public ColorSpaceCap.Facts read(boolean withValue) {
            reads++;
            ColorSpaceCap.Facts f = new ColorSpaceCap.Facts();
            f.port = port;
            if (port == 0) return f;
            f.present = true;
            f.hdrType = hdr;
            f.label = label;
            f.game = game;
            if (withValue) {
                f.value = shown();
                f.mode = mode;
                f.switchable = switchable;
            }
            return f;
        }

        @Override public String write(String token) {
            if (refuse != null) return refuse;
            writes.add(slot() + "=" + token);
            slots.put(slot(), token);
            told("feature", "picture.gamut=" + token);
            return null;
        }

        @Override public long minMs() { return 400; }

        @Override public boolean inGame() { return inGame; }

        @Override public boolean labels() { return labels; }

        @Override public ColorSpaceCap.Facts label() {
            looks++;
            ColorSpaceCap.Facts f = new ColorSpaceCap.Facts();
            f.port = port;
            if (port > 0) f.label = label;
            return f;
        }

        String line() { return values.note(PKG, rows.row("autocs")); }

        String choice() { return values.get(PKG, rows.row("autocs_input")); }

        void pass(long ms) {
            for (long end = now + ms; now < end; now += 250) driver.tick();
        }

        /** The source plays another signal: the HDR type of before stays until the vendor has loaded the picture mode (event 13). */
        void play(int toPort, int toHdr, int toLabel) {
            boolean other = toHdr != hdr;
            port = toPort;
            told("signal", "0:status:1");
            pass(500);
            label = toLabel;
            told("signal", "0:status:3");
            pass(1500);
            hdr = toHdr;
            if (other) told("signal", "13:Hdrtype:0");
            pass(21_000);
        }
    }

    static Stream<Named<List<String>>> families() { return Stream.of(Named.of("X50 and TITAN", X50), Named.of("RS30 Flagship", RS30), Named.of("a row without DCI-P3", NO_P3)); }

    @ParameterizedTest(name = "{0}") @MethodSource("families")
    void aFilmOnTwoInputsGetsItsColourSpaceAndTheUserHisOwnBack(List<String> options) throws Exception {
        // {input, HDR type, label, what Auto shows}: madVR, a Fire TV, a processor; input 2 has an external 3D LUT
        Object[][] film = {{1, 0, 3, "bt709"}, {1, 0, 1, "bt2020"}, {1, 1, 1, "bt2020"}, {1, 1, 3, "bt709"}, {1, 1, -1, "bt2020"},
                {1, 2, 3, "bt2020"}, {1, 2, 1, "bt2020"}, {1, 4, 3, "bt709"}, {1, 5, -1, "bt2020"}, {1, 0, -1, "bt709"},
                {2, 1, 1, "native"}, {2, 0, 3, "native"}, {1, 1, 1, "bt2020"}, {2, 2, 3, "native"}, {1, 0, 3, "bt709"}};
        String on = "played: ";
        Played p = new Played(options);
        Map<String, String> users = new TreeMap<>(Map.of("1.movie.0", "native", "1.movie.1", "native", "1.movie.2", "bt709",
                "1.movie.4", "bt2020", "1.movie.5", "bt709", "2.movie.0", "bt709", "2.movie.1", "bt2020", "2.movie.2", "bt709"));
        p.slots.putAll(users);
        p.play(1, 1, 1);
        assertTrue(p.reads == 0 && p.writes.isEmpty(), on + "the switch off, nothing is read or written");
        p.calls = 0;
        p.pass(60_000);
        assertTrue(p.calls <= 61, on + "and Core is asked once a second at most: " + p.calls);
        p.values.set(Played.PKG, p.rows.row("autocs"), "on");
        p.pass(22_000);
        assertEquals("bt2020", p.shown(), on + "switched on, the signal on screen gets its colour space");
        p.play(2, 0, 3);
        p.values.set(Played.PKG, p.rows.row("autocs_input"), "native_ext");
        p.pass(22_000);
        for (Object[] x : film) {
            int before = p.writes.size();
            p.play((Integer) x[0], (Integer) x[1], (Integer) x[2]);
            String what = "input " + x[0] + " HDR type " + x[1] + " label " + x[2];
            assertEquals(x[3], p.shown(), on + what);
            assertTrue(p.writes.size() - before <= 1, on + what + ": one write at most");
            assertEquals((Integer) x[0] == 2 ? "native_ext" : "auto", p.choice(), on + what + ": the row shows the choice of the input");
            String line = p.line();
            assertTrue((Integer) x[0] == 2
                    ? line == null && p.cap.autoToken() == null : ("Auto (" + x[3] + ")").equals(line) && x[3].equals(p.cap.autoToken()), on + what + ": the line and Core's mark say what Auto stands for: " + line);
        }
        int writes = p.writes.size();
        p.port = 0;
        p.told("source", "0");
        p.pass(22_000);
        assertTrue(p.writes.size() == writes && p.line() == null
                && p.cap.autoToken() == null, on + "the internal player: nothing written, no line");
        // the switch goes off: each slot has the user's own value again as soon as it has been on screen
        p.play(1, 0, 3);
        p.values.set(Played.PKG, p.rows.row("autocs"), "off");
        p.pass(1_000);
        assertEquals(users.get(p.slot()), p.shown(), on + "switched off: the one on screen at once");
        p.game = true;
        p.play(1, 1, 1);
        assertEquals("bt2020", p.shown(), on + "not in a game whose menu has no colour space");
        p.game = false;
        p.switchable = false;
        p.play(1, 1, 1);
        assertEquals("bt2020", p.shown(), on + "nor in Boost");
        p.switchable = null;
        for (int port = 1; port <= 2; port++) for (int hdr : new int[] {1, 2, 4, 5, 0}) p.play(port, hdr, 1);
        for (Map.Entry<String, String> u : users.entrySet()) {
            assertEquals(u.getValue(), p.slots.get(u.getKey()), on + "off, the user's value of slot " + u.getKey());
        }
        writes = p.writes.size();
        for (int hdr : new int[] {1, 0}) p.play(1, hdr, 1);
        assertTrue(p.writes.size() == writes, on + "off: and never touched again");
        p.play(2, 0, 3);
        assertEquals("native_ext", p.choice(), on + "off: the row still shows the choice of the input");
        p.play(1, 0, 3);
        assertEquals("auto", p.choice(), on + "off: of each input");
    }

    @Test void aPickCountsWhateverCoreAnswersAtThatMoment() throws Exception {
        // a pick right after a read of Core, which answers no fresh one now: it counts all the same
        Played p = new Played(X50);
        p.values.set(Played.PKG, p.rows.row("autocs"), "on");
        p.play(2, 1, 1);
        p.told("signal", "13:Hdrtype:1");
        p.pass(250);
        p.values.set(Played.PKG, p.rows.row("autocs_input"), "native_ext");
        p.pass(22_000);
        assertTrue(p.choice().equals("native_ext") && p.shown().equals("native"), "played: a pick while Core gives no fresh read is kept");
        // back to that input in the moment when the row was set to the choice of another one
        p.port = 1;
        p.told("signal", "0:status:3");
        for (int k = 0; k < 100 && !p.choice().equals("auto"); k++) p.pass(250);
        p.port = 2;
        p.play(2, 1, 1);
        assertTrue(p.choice().equals("native_ext") && p.shown().equals("native"), "played: what the row shows for one input is no pick for the next");
        p.values.set(Played.PKG, p.rows.row("autocs_input"), "bt709");
        p.values.set(Played.PKG, p.rows.row("autocs_input"), "native_ext");
        p.values.set(Played.PKG, p.rows.row("autocs_input"), "auto");
        p.pass(1_000);
        p.values.set(Played.PKG, p.rows.row("autocs_input"), "native_ext");
        p.pass(22_000);
        assertTrue(p.choice().equals("native_ext") && p.shown().equals("native"), "played: the last of several picks counts, also the one that was shown");
        // refused: what is on screen is not Auto's, so no line says it
        p.refuse = "rules_office";
        p.port = 1;
        p.hdr = 0;
        p.label = 3;
        p.told("signal", "13:Hdrtype:0");
        p.pass(1_000);
        assertTrue(p.line() == null && p.cap.autoToken() == null, "played: a refused write leaves no line");
    }

    /** A player in game mode that changes between SDR BT.709 and BT.2020, on a projector whose own game menu has the colour space. */
    @Test void aGameHasAColourSpaceOfItsOwn() throws Exception {
        Played p = new Played(X50);
        p.inGame = true;
        p.slots.putAll(Map.of("1.movie.0", "p3", "1.game.0", "native"));
        p.values.set(Played.PKG, p.rows.row("autocs"), "on");
        p.play(1, 0, 3);
        assertEquals("bt709", p.slots.get("1.movie.0"), "(setup) Auto stands for BT.709 in the film");
        p.game = true;
        p.mode = "game";
        p.play(1, 0, 3);
        assertEquals("bt709", p.slots.get("1.game.0"), "the game mode goes on: its own slot follows the label");
        assertEquals("Auto (bt709)", p.line());
        p.label = 1;
        p.pass(16_000);
        assertEquals("bt2020", p.slots.get("1.game.0"), "only the colour space changes, and the vendor says nothing");
        assertEquals("bt709", p.slots.get("1.movie.0"), "the film has a slot of its own");
        p.slots.put("1.game.0", "p3");
        p.told("feature", "picture.gamut=p3");
        p.pass(1_000);
        assertEquals("off here", p.line(), "a pick in the game menu: Auto is off for the game mode, and says so");
        p.game = false;
        p.mode = "movie";
        p.play(1, 0, 1);
        assertEquals("bt2020", p.shown(), "and goes on in the film");
        p.values.set(Played.PKG, p.rows.row("autocs"), "off");
        p.pass(1_000);
        assertEquals(Map.of("1.movie.0", "p3", "1.game.0", "p3"), p.slots, "switched off: what the user had in the film and what he picked in the game");
    }

    /** A Z9X, whose stock keeps the colour space out of a game, and every Lumen OS before Core level 19 look the same: no word of it. */
    @Test void withoutThatWordAutoStaysOutOfAGame() throws Exception {
        Played p = new Played(NO_P3);
        p.labels = false;
        p.values.set(Played.PKG, p.rows.row("autocs"), "on");
        p.game = true;
        p.mode = "game";
        p.play(1, 0, 1);
        p.play(1, 1, 1);
        p.pass(60_000);
        assertTrue(p.writes.isEmpty() && p.looks == 0 && p.line() == null, "nothing written in the game: " + p.writes);
        p.game = false;
        p.mode = "movie";
        p.play(1, 0, 1);
        assertEquals(List.of("1.movie.0=bt2020"), p.writes, "the film is followed as before");
        p.label = 3;
        p.pass(60_000);
        assertEquals("bt2020", p.shown(), "an older Core has no look at the label");
    }

    @Test void offWhileNothingCouldBeReadIsGivenBackLater() throws Exception {
        // off at a moment when nothing can be read: the checks after it give the value back
        Played p = new Played(X50);
        p.values.set(Played.PKG, p.rows.row("autocs"), "on");
        p.play(1, 1, 1);
        p.port = 0;
        p.values.set(Played.PKG, p.rows.row("autocs"), "off");
        p.pass(1_000);
        p.port = 1;
        p.pass(6_000);
        assertEquals("native", p.shown(), "played: off while nothing could be read: given back a moment later");
    }

    @Test void aValuePickedByHandWithTheSwitchOffStays() throws Exception {
        // changed by hand while it is off: that is the user's value now
        Played p = new Played(X50);
        p.values.set(Played.PKG, p.rows.row("autocs"), "on");
        p.play(1, 1, 1);
        p.play(1, 0, 3);
        p.values.set(Played.PKG, p.rows.row("autocs"), "off");
        p.pass(1_000);
        p.hdr = 1;
        p.slots.put(p.slot(), "p3");
        p.told("feature", "picture.gamut=p3");
        p.pass(25_000);
        assertEquals("p3", p.shown(), "played: a value picked by hand with the switch off stays");
    }

    @Test void whatTheUserDidBeforeHeSwitchedItOnDoesNotKeepAutoOff() throws Exception {
        // off, a colour space picked by hand, a sleep, on: Auto works in that picture mode
        Played p = new Played(X50);
        p.told("feature", "picture.gamut=p3");
        p.pass(1_000);
        assertTrue(p.line() == null, "played: Auto is off, so nothing is said of a picture mode");
        p.driver.stop();
        p.kept.put(CoreProtocol.rowKey("autocs"), "on");
        p.driver.begin();
        p.play(1, 1, 1);
        assertEquals("bt2020", p.shown(), "played: what the user did before he switched it on does not keep Auto off");
    }
}
