// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.autocolorspace;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.lumen.core.ColorSpaceCap;
import org.lumen.moduleapi.CorePort;
import org.lumen.moduleapi.CoreProtocol;

/** Core's capability colorspace over a unit that plays its vendor, and the module's own line to it (CoreReads). */
public final class CoreColorSpaceTest {
    private static final List<String> X50 = Vendor.X50;

    static final class Unit implements ColorSpaceCap.Unit {
        List<String> options = X50;
        int reads, writes;
        String value = "native";
        /** the lens mode lets the vendor switch the colour space (null = the unit does not tell) */
        Boolean switchable;
        /** a game runs, the stock's game menu has the colour space, the vendor has a call for the label alone */
        boolean game, inGame, labels;

        @Override public List<String> options() { return options; }

        @Override public ColorSpaceCap.Facts read(boolean withValue) {
            reads++;
            ColorSpaceCap.Facts f = new ColorSpaceCap.Facts();
            f.port = 1; f.present = true; f.hdrType = 1; f.label = 1; f.game = game;
            if (withValue) { f.value = value; f.mode = "movie"; f.switchable = switchable; }
            return f;
        }

        @Override public String write(String token) {
            writes++;
            if (token.equals("p3")) return "rules_not_boost";
            value = token;
            return null;
        }

        @Override public long minMs() { return 400; }

        @Override public boolean inGame() { return inGame; }

        @Override public boolean labels() { return labels; }

        @Override public ColorSpaceCap.Facts label() {
            ColorSpaceCap.Facts f = new ColorSpaceCap.Facts();
            f.port = 1; f.label = 3;
            return f;
        }
    }

    /** Modules that are installed already say these words. */
    @Test void theNamesOnTheWireStayAsTheyAre() {
        assertTrue(CoreProtocol.API >= 12, "the Core of the capability");
        assertEquals("colorspace info set auto label switchable in_game signal", String.join(" ", CoreProtocol.CAP_COLOR_SPACE, CoreProtocol.COLORSPACE_INFO, CoreProtocol.COLORSPACE_SET, CoreProtocol.COLORSPACE_AUTO,
                CoreProtocol.COLORSPACE_LABEL, CoreProtocol.KEY_SWITCHABLE, CoreProtocol.KEY_IN_GAME, CoreProtocol.EV_SIGNAL));
    }

    @Test void theVerbsReadAndWriteWithTheRulesOfTheMenu() throws Exception {
        Unit u = new Unit();
        long[] clock = {10_000};
        ColorSpaceCap c = new ColorSpaceCap(u, () -> clock[0]);
        assertTrue(Arrays.equals(c.verbs(), new String[] {"info", "set", "auto"}), "verbs info, set and auto");
        assertTrue(c.limits().get("options").equals("native,bt2020,p3,bt709") && c.limits().get("min_ms").equals("400"), "limits name the options and the read pace");
        Map<String, Object> i = c.call("info", new HashMap<>(), "m");
        assertTrue((Integer) i.get("port") == 1 && (Integer) i.get("hdr_type") == 1 && (Integer) i.get("label") == 1
                && Boolean.TRUE.equals(i.get("present")) && i.get("value") == null, "info: the input, the vendor's HDR type and label");
        Map<String, Object> again = c.call("info", new HashMap<>(), "m");
        assertTrue(u.reads == 1 && Boolean.TRUE.equals(again.get("limited")), "a faster ask gets the last read, marked limited");
        clock[0] += 500;
        Map<String, Object> a = new HashMap<>();
        a.put("on", true);
        Map<String, Object> w = c.call("info", a, "m");
        assertTrue(u.reads == 2 && "native".equals(w.get("value")) && "movie".equals(w.get("mode")), "a read with the value is a fresh one: value and picture mode");
        Map<String, Object> s = new HashMap<>();
        s.put("value", "bt2020");
        Map<String, Object> done = c.call("set", s, "m");
        assertTrue(u.writes == 1 && "bt2020".equals(done.get("value")) && done.get("refused") == null, "set: written, answered with the read-back");
        s.put("value", "adobe");
        assertTrue(Boolean.TRUE.equals(c.call("set", s, "m").get("refused")) && u.writes == 1, "set of a token the row does not have: refused before any call");
        s.put("value", "p3");
        Map<String, Object> no = c.call("set", s, "m");
        assertTrue(Boolean.TRUE.equals(no.get("refused")) && "rules_not_boost".equals(no.get("reason")), "set refused by the menu: its reason comes back");
        assertNull(c.call("back", new HashMap<>(), "m"), "unknown verb: none");
        u.options = new ArrayList<>();
        assertTrue(c.verbs().length == 0 && c.limits().isEmpty() && c.call("info", new HashMap<>(), "m") == null, "no row or no label on this unit: no verbs, no limits, no answer");
    }

    @Test void aReadIsFreshWhenItHasToBe() throws Exception {
        // Core: a read with the value is never answered with a read without it; a write makes the last read stale
        Unit u = new Unit();
        long[] clock = {10_000};
        ColorSpaceCap c = new ColorSpaceCap(u, () -> clock[0]);
        c.call("info", new HashMap<>(), "m");
        Map<String, Object> on = new HashMap<>();
        on.put("on", true);
        Map<String, Object> w = c.call("info", on, "m");
        assertTrue(u.reads == 2 && "native".equals(w.get("value")), "a read with the value right after one without it is a fresh read");
        clock[0] += 100;
        Map<String, Object> p3 = new HashMap<>();
        p3.put("value", "p3");
        c.call("set", p3, "m");                                      // refused
        int before = u.reads;
        c.call("info", on, "m");
        assertTrue(u.reads == before + 1, "after a write (even a refused one) the next read is fresh");
    }

    @Test void theLensModeComesWithTheValueWhenTheUnitTellsIt() throws Exception {
        // Core: the flag comes with the value only, and only when the unit tells
        Unit u = new Unit();
        long[] clock = {10_000};
        ColorSpaceCap c = new ColorSpaceCap(u, () -> clock[0]);
        Map<String, Object> on = new HashMap<>();
        on.put("on", true);
        u.switchable = Boolean.FALSE;
        Map<String, Object> plain = c.call("info", new HashMap<>(), "m");
        assertFalse(plain.containsKey("switchable"), "core: a read without the value does not carry the lens flag");
        clock[0] += 500;
        Map<String, Object> w = c.call("info", on, "m");
        assertEquals(Boolean.FALSE, w.get("switchable"), "core: a read with the value says not switchable in Boost");
        clock[0] += 500;
        u.switchable = Boolean.TRUE;
        assertEquals(Boolean.TRUE, c.call("info", on, "m").get("switchable"), "core: ... and switchable after it");
        clock[0] += 500;
        u.switchable = null;
        assertFalse(c.call("info", on, "m").containsKey("switchable"), "core: a unit that does not tell has no flag");
    }

    /** What Auto stands for, as Core keeps it for the signal panel's "BT.2020 (Auto)". */
    @Test void theMarkOfAutoLivesAsLongAsItIsTrue() throws Exception {
        Unit u = new Unit();
        ColorSpaceCap c = new ColorSpaceCap(u, () -> 10_000L);
        assertNull(c.autoToken(), "mark: none at the start");
        Map<String, Object> a = new HashMap<>();
        a.put("value", "bt2020");
        Map<String, Object> r = c.call("auto", a, "m");
        assertTrue(r != null && r.get("refused") == null && "bt2020".equals(c.autoToken()), "mark: a token of the row is kept for the panel");
        a.put("value", "adobe");
        assertTrue(Boolean.TRUE.equals(c.call("auto", a, "m").get("refused")) && "bt2020".equals(c.autoToken()), "mark: a token the row does not have is refused and changes nothing");
        c.clientGone("another module");
        assertEquals("bt2020", c.autoToken(), "mark: another client going away keeps it");
        a.put("value", "bt709");
        c.call("auto", a, "m");
        assertEquals("bt709", c.autoToken(), "mark: a new pick replaces it");
        a.put("value", "");
        c.call("auto", a, "m");
        assertNull(c.autoToken(), "mark: an empty value clears it");
        a.put("value", "bt2020");
        c.call("auto", a, "m");
        c.clientGone("m");
        assertNull(c.autoToken(), "mark: the module that said it going away clears it (no stale \"(Auto)\")");
        c.call("auto", a, "m");
        c.call("auto", new HashMap<>(), "m");
        assertNull(c.autoToken(), "mark: no value clears it");
        c.call("auto", a, "m");
        u.options = new ArrayList<>();
        assertTrue(c.autoToken() == null && c.call("auto", a, "m") == null, "mark: a unit that lost its row shows nothing");
    }

    @Test void theModuleReadsAndWritesThroughCore() throws Exception {
        final Unit u = new Unit();
        final long[] now = {0};
        final ColorSpaceCap cap = new ColorSpaceCap(u, () -> now[0]);
        final Map<String, String> rows = new HashMap<>();
        rows.put("autocs", "on");
        final Map<String, String> settings = new HashMap<>();
        CorePort port = (op, args) -> {
            Map<String, Object> r = new HashMap<>();
            try {
                if (op.startsWith("colorspace.")) {
                    Map<String, Object> x = cap.call(op.substring(11), args, "m");
                    if (x != null) r.putAll(x);
                } else if (op.equals("rows.value")) {
                    r.put("value", rows.get(args.get("id")));
                } else if (op.equals("rows.set")) {
                    rows.put((String) args.get("id"), (String) args.get("value"));
                } else if (op.equals("settings.get")) {
                    r.put("value", settings.get(args.get("key")));
                } else if (op.equals("settings.put")) {
                    settings.put((String) args.get("key"), (String) args.get("value"));
                } else if (op.equals("settings.remove")) {
                    settings.remove(args.get("key"));
                }
            } catch (Exception e) {
                r.put("ok", false);
                return r;
            }
            r.put("ok", true);
            return r;
        };
        CoreReads reads = new CoreReads(port, () -> 0L, ms -> { });
        AutoColorSpace.Seen s = reads.read(true);
        assertTrue(s.port == 1 && s.hdr == 1 && s.label == 1 && s.present && "native".equals(s.value)
                && "movie".equals(s.mode) && s.options.contains("bt709"), "CoreReads over the capability: the facts");
        Driver.Answer done = reads.set("bt2020");
        assertTrue(done.refused() == null && "bt2020".equals(done.after().value) && done.after().port == 1 && done.after().hdr == 1 && "movie".equals(done.after().mode),
                "CoreReads.set: no refusal, and the slot that was read behind it");
        done = reads.set("p3");
        assertEquals("rules_not_boost", done.refused(), "CoreReads.set: the refusal reason");
        assertNull(reads.label(1), "a Core before level 19 does not know the look at the label");
        u.labels = true;
        assertEquals(3, reads.label(1), "CoreReads.label: the label of this input");
        now[0] += 500;
        assertNull(reads.label(2), "... and none of another one");
        for (boolean[] x : new boolean[][] {{false, false, false}, {true, false, true}, {false, true, false}, {true, true, false}}) {
            u.game = x[0];
            u.inGame = x[1];
            now[0] += 500;
            assertEquals(x[2], reads.read(true).closed, "closed only in a game of which Core does not say that the colour space is at home there");
        }
        assertTrue(reads.enabled(), "the switch row");
        rows.put("autocs", "off");
        assertFalse(reads.enabled(), "the switch row off");
        reads.showChoice("native_ext");
        assertEquals("native_ext", rows.get("autocs_input"), "the choice row is written");
        reads.note("Auto (BT.2020)");
        assertEquals("Auto (BT.2020)", settings.get("note.autocs"), "the line under the switch");
        reads.note(null);
        assertFalse(settings.containsKey("note.autocs"), "... and taken away");
        reads.put("slots", "x");
        assertEquals("x", reads.get("slots"), "settings get and put");
    }

    @Test void theModuleSetsTheMarkAndTheLineAndTakesBothAway() throws Exception {
        // through the module's own line to Core
        final Unit wu = new Unit();
        final long[] t = {0};
        final ColorSpaceCap cap = new ColorSpaceCap(wu, () -> t[0]);
        final Map<String, String> settings = new HashMap<>();
        CorePort port = (op, args) -> {
            Map<String, Object> out = new HashMap<>();
            try {
                if (op.startsWith("colorspace.")) {
                    Map<String, Object> x = cap.call(op.substring(11), args, "m");
                    if (x != null) out.putAll(x);
                } else if (op.equals("settings.put")) {
                    settings.put((String) args.get("key"), (String) args.get("value"));
                } else if (op.equals("settings.remove")) {
                    settings.remove(args.get("key"));
                }
            } catch (Exception e) {
                out.put("ok", false);
                return out;
            }
            out.put("ok", true);
            return out;
        };
        CoreReads reads = new CoreReads(port, () -> 0L, ms -> { });
        reads.pick("bt2020", "Auto (BT.2020)");
        assertTrue("Auto (BT.2020)".equals(settings.get("note.autocs")) && "bt2020".equals(cap.autoToken()), "mark: CoreReads.pick sets the line under the switch and Core's mark");
        reads.pick(null, null);
        assertTrue(!settings.containsKey("note.autocs") && cap.autoToken() == null, "mark: ... and takes both away");
        wu.switchable = Boolean.FALSE;
        t[0] += 1_000;
        assertEquals(Boolean.FALSE, reads.read(true).switchable, "mark: CoreReads reads the lens flag of Core");
        wu.switchable = null;
        t[0] += 1_000;
        assertNull(reads.read(true).switchable, "mark: ... null when the unit does not tell");
    }
}
