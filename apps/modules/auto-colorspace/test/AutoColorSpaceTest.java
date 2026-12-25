// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.autocolorspace;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.stream.Collectors;

import org.lumen.core.ColorSpaceCap;
import org.lumen.core.CoreCalls;
import org.lumen.core.ModuleRowValues;
import org.lumen.core.ModuleSettings;
import org.lumen.moduleapi.CorePort;
import org.lumen.moduleapi.CoreProtocol;
import org.lumen.moduleapi.ModuleRows;

/**
 * Auto colour space host test: the decision table for every (label, HDR type) pair, the per-slot memory (manual, auto,
 * Native for an external 3D LUT, fixed), the timing (nothing before the vendor's reload, a stale HDR type ignored, one
 * write per event, no loop), the driver end to end over a fake vendor, Core's capability and the module's files.
 */
public final class AutoColorSpaceTest {
    private static int bad;

    static void ok(String what, boolean c) {
        System.out.println((c ? "ok   " : "FAIL ") + what);
        if (!c) bad++;
    }

    static final List<String> X50 = Arrays.asList("native", "bt2020", "p3", "bt709");
    static final List<String> RS30 = Arrays.asList("native", "bt2020", "adobe", "p3", "bt709");
    static final List<String> NO_P3 = Arrays.asList("native", "bt2020", "bt709");

    // ================================================================== 1. the table
    static void table() {
        // {hdr, label, expected} on a row with DCI-P3 (the X50 list): the AVS measurements first
        Object[][] t = {
                // SDR
                {0, 1, "bt2020"}, {0, 3, "bt709"}, {0, -1, "bt709"}, {0, 2, "p3"},
                // HDR10, HDR10+, HLG, HDR Vivid: the label as sent; no label: BT.2020
                {1, 1, "bt2020"}, {1, 3, "bt709"}, {1, -1, "bt2020"}, {1, 2, "p3"},
                {5, 1, "bt2020"}, {5, 3, "bt709"}, {5, -1, "bt2020"},
                {4, 1, "bt2020"}, {4, 3, "bt709"}, {4, -1, "bt2020"},
                {6, 1, "bt2020"}, {6, 3, "bt709"}, {6, -1, "bt2020"},
                // Dolby Vision: TV-led (labelled 709, tunnelled) and LLDV (BT.2020 as sent)
                {2, 3, "bt2020"}, {2, 1, "bt2020"}, {2, -1, "bt2020"}, {2, 2, "p3"},
                // a code that is no label (native 4, Adobe RGB 7, unknown): leave it as it is
                {0, 4, null}, {1, 4, null}, {0, 7, null}, {2, 7, null}, {0, 5, null}, {0, 0, null},
                {0, Integer.MIN_VALUE, null}, {1, Integer.MIN_VALUE, null},
                // the HDR type unread
                {-1, 1, null}, {-1, -1, null}};
        for (Object[] r : t) {
            String got = AutoColorSpace.pick((Integer) r[0], (Integer) r[1], X50);
            ok("hdr " + r[0] + " label " + r[1] + " -> " + r[2], java.util.Objects.equals(got, r[2]));
        }
        ok("DCI-P3 label on a row without DCI-P3: no change (never guessed)", AutoColorSpace.pick(0, 2, NO_P3) == null);
        ok("Adobe RGB never chosen (RS30 list, label 7)", AutoColorSpace.pick(0, 7, RS30) == null);
        ok("an HDR row without BT.2020: no change", AutoColorSpace.pick(1, 1, Arrays.asList("native", "bt709")) == null);
        // DCI-P3 and Adobe RGB are never the answer of "no label" or "BT.709"
        for (int hdr : new int[] {0, 1, 2, 4, 5, 6}) {
            for (int label : new int[] {-1, 1, 3}) {
                String g = AutoColorSpace.pick(hdr, label, RS30);
                ok("hdr " + hdr + " label " + label + ": never P3, Adobe or Native", "bt2020".equals(g) || "bt709".equals(g));
            }
        }
    }

    // ================================================================== 2. the driver over a fake vendor
    static final class Vendor implements Driver.Reads, Memory.Store, Driver.Out {
        long now = 1_000_000;
        int port = 1, hdr = 0, label = -1;
        boolean present = true, game = false, enabled = true, limited;
        List<String> options = X50;
        String value = "native", mode = "movie";
        String refuse, takes = "yes";
        /** the lens mode lets the vendor switch the colour space (null = not told), given with the value */
        Boolean switchable;
        final List<String> writes = new ArrayList<>(), log = new ArrayList<>(), picks = new ArrayList<>();
        final List<Long> readAt = new ArrayList<>();
        int reads, valueReads, choiceShown;
        String shownChoice;
        /** a hook before every read (a signal that changes while the check reads it) */
        Runnable onRead;
        final Map<String, String> kv = new HashMap<>();

        @Override public long nowMs() { return now; }
        @Override public void pause(long ms) { now += ms; }

        @Override public AutoColorSpace.Seen read(boolean withValue) {
            if (onRead != null) onRead.run();
            reads++;
            readAt.add(now);
            if (withValue) valueReads++;
            if (limited) return null;
            return new AutoColorSpace.Seen(port, present, game, hdr, label, options, withValue ? value : null,
                    withValue ? mode : null, withValue ? switchable : null);
        }

        @Override public String[] set(String token) {
            writes.add(port + ":" + mode + ":" + hdr + "=" + token);
            if (refuse != null) return new String[] {refuse, value};
            if ("yes".equals(takes)) value = token;
            return new String[] {null, value};
        }

        @Override public boolean enabled() { return enabled; }
        @Override public void showChoice(String c) { shownChoice = c; choiceShown++; }
        @Override public String get(String k) { return kv.get(k); }
        @Override public boolean put(String k, String v) { kv.put(k, v); return true; }
        @Override public void pick(String token) { picks.add(String.valueOf(token)); }
        @Override public void line(String s) { log.add(s); }
    }

    static Driver driver(Vendor v) {
        Driver d = new Driver(v, v, v);
        d.begin();
        return d;
    }

    /** Runs ticks every 250 ms for {@code ms} of the fake clock. */
    static void run(Driver d, Vendor v, long ms) {
        long end = v.now + ms;
        while (v.now < end) {
            d.tick();
            v.now += 250;
        }
    }

    static void timing() {
        // begin plans the safety checks of a module that starts mid-picture: nothing before 5 s
        Vendor v = new Vendor();
        v.hdr = 1; v.label = 1;
        Driver d = driver(v);
        d.tick();
        run(d, v, 4_000);
        ok("module start: no read, no write before 5 s", v.reads == 0 && v.writes.isEmpty());
        run(d, v, 1_500);
        ok("module start: the 5 s check writes BT.2020 for HDR10 / BT.2020", v.writes.equals(List.of("1:movie:1=bt2020")));

        // event 0 (status 3 or any) is no trigger: only the safety checks
        v = new Vendor(); v.hdr = 0; v.label = 3;
        d = driver(v);
        run(d, v, 6_000);                                          // the start's own check passes (writes bt709)
        v.writes.clear(); v.reads = 0; v.label = 1;                // the source now labels BT.2020 (a container switch)
        d.event("signal", "0:status:3");
        long t0 = v.now;
        run(d, v, 4_900);
        ok("event 0 status:3: no read and no write before 5 s", v.reads == 0 && v.writes.isEmpty());
        run(d, v, 600);
        ok("event 0 status:3: the check at 5 s writes", v.writes.equals(List.of("1:movie:0=bt2020")) && v.now - t0 >= 5_000);

        // event 13: a check at once, whatever the number in its text says (the HDR type is read, never taken from the text)
        v = new Vendor(); v.hdr = 2; v.label = 3; v.value = "bt709";
        d = driver(v);
        d.event("signal", "13:Hdrtype:0");                         // LLDV / TV-led DV: the event said 0, the vendor says 2
        d.tick();
        ok("event 13 Hdrtype:0 while getHdrType says Dolby Vision labelled 709: BT.2020 at once",
                v.writes.equals(List.of("1:movie:2=bt2020")));
        v = new Vendor(); v.hdr = 0; v.label = 1; v.value = "bt2020";
        d = driver(v);
        d.event("signal", "13:Hdrtype:1");                         // stale the other way: the event says HDR10, the vendor SDR
        d.tick();
        ok("event 13 Hdrtype:1 while the vendor still reads SDR 2020: nothing to change", v.writes.isEmpty());

        // any new event cancels what is pending
        v = new Vendor(); v.hdr = 1; v.label = 1;
        d = driver(v);
        d.event("signal", "13:Hdrtype:1");
        d.event("signal", "0:status:1");                            // before the check ran: the immediate check is gone
        d.tick();
        ok("a newer event cancels the pending check", v.reads == 0 && v.writes.isEmpty());
        run(d, v, 5_500);
        ok("... and the check comes 5 s after the newer event", v.writes.size() == 1);

        // the checks at 10 s and 20 s repeat nothing when nothing differs
        v = new Vendor(); v.hdr = 1; v.label = 1;
        d = driver(v);
        d.event("signal", "13:Hdrtype:1");
        run(d, v, 25_000);
        ok("event 13 plus the 5, 10, 20 s checks: ONE write", v.writes.size() == 1);

        // a vendor that puts the old value back after the write (a later reload): one write per event, no flapping
        v = new Vendor(); v.hdr = 1; v.label = 1; v.value = "native";
        d = driver(v);
        d.event("signal", "13:Hdrtype:1");
        d.tick();
        v.value = "native";                                         // the vendor's second reload loads the stored slot value
        run(d, v, 25_000);
        ok("the vendor undoes it: still one write for that event (5 / 10 / 20 s do not write again)", v.writes.size() == 1);
        d.event("signal", "13:Hdrtype:1");                          // the next event may write once more
        d.tick();
        ok("the next event writes again", v.writes.size() == 2);

        // repeated event 13 with nothing to change: no write, no loop
        v = new Vendor(); v.hdr = 1; v.label = 1; v.value = "bt2020";
        d = driver(v);
        for (int k = 0; k < 20; k++) { d.event("signal", "13:Hdrtype:1"); d.tick(); v.now += 100; }
        ok("20 x event 13, value already right: no write", v.writes.isEmpty());

        // the two reads must agree: a label that flickers mid check is not acted on
        v = new Vendor(); v.hdr = 1; v.label = 1; v.value = "native";
        d = driver(v);
        final Vendor fv = v;
        final int[] n = {0};
        v.onRead = () -> { if (++n[0] == 2) fv.label = -1; };      // the second read of the check sees another label
        d.event("signal", "13:Hdrtype:1");
        d.tick();
        ok("label differs between the two reads: nothing written", v.writes.isEmpty());

        // an event that comes while the check reads: its own checks decide
        v = new Vendor(); v.hdr = 1; v.label = 1; v.value = "native";
        d = driver(v);
        final Driver fd = d;
        final int[] m = {0};
        v.onRead = () -> { if (++m[0] == 2) fd.event("signal", "0:status:1"); };
        d.event("signal", "13:Hdrtype:1");
        d.tick();
        ok("a newer event during the reads: no write from the old check", v.writes.isEmpty());

        // a read Core answered with the last one (limited) is no second read
        v = new Vendor(); v.hdr = 1; v.label = 1; v.limited = true;
        d = driver(v);
        d.event("signal", "13:Hdrtype:1");
        d.tick();
        ok("no fresh read: nothing written", v.writes.isEmpty());
    }

    static void scope() {
        // the internal player and the home screen: no write, no row change, Core's reading says port 0
        Vendor v = new Vendor(); v.port = 0; v.hdr = 1; v.label = 1;
        Driver d = driver(v);
        d.event("signal", "13:Hdrtype:1");
        run(d, v, 25_000);
        ok("internal player (no HDMI input on screen): never written", v.writes.isEmpty() && v.choiceShown == 0);
        v = new Vendor(); v.present = false; v.hdr = 1; v.label = 1;
        d = driver(v);
        d.event("signal", "13:Hdrtype:1");
        run(d, v, 25_000);
        ok("an HDMI input without a signal: never written", v.writes.isEmpty());
        v = new Vendor(); v.game = true; v.hdr = 1; v.label = 1;
        d = driver(v);
        d.event("signal", "13:Hdrtype:1");
        run(d, v, 25_000);
        ok("the game picture on: never written", v.writes.isEmpty());
        v = new Vendor(); v.enabled = false; v.hdr = 1; v.label = 1;
        d = driver(v);
        d.event("signal", "13:Hdrtype:1");
        run(d, v, 25_000);
        ok("the switch off: no read, no write", v.reads == 0 && v.writes.isEmpty());
        v = new Vendor(); v.hdr = 1; v.label = 1; v.mode = null;
        d = driver(v);
        d.event("signal", "13:Hdrtype:1");
        run(d, v, 25_000);
        ok("the picture mode unread: nothing written", v.writes.isEmpty());
    }

    static void refusals() {
        // a stock refusal of the menu (office mode, Boost, a game lock): once, not again inside the block time
        Vendor v = new Vendor(); v.hdr = 1; v.label = 1; v.refuse = "rules_not_boost";
        Driver d = driver(v);
        d.event("signal", "13:Hdrtype:1");
        run(d, v, 25_000);
        ok("refused by the menu: one try for that event", v.writes.size() == 1);
        d.event("signal", "13:Hdrtype:1");
        d.tick();
        ok("refused a moment ago: the same value is not tried again by the next event", v.writes.size() == 1);
        v.now += AutoColorSpace.BLOCK_MS + 1_000;
        d.event("signal", "13:Hdrtype:1");
        d.tick();
        ok("... after the block time it is tried again", v.writes.size() == 2);

        // the vendor says yes but the read-back differs (a game picture that ignores it): the same
        v = new Vendor(); v.hdr = 1; v.label = 1; v.takes = "no";
        d = driver(v);
        d.event("signal", "13:Hdrtype:1");
        run(d, v, 25_000);
        d.event("signal", "13:Hdrtype:1");
        d.tick();
        ok("read-back differs: one try, then blocked", v.writes.size() == 1);
        ok("a refused write leaves nothing remembered", v.kv.getOrDefault("slots", "").isEmpty());
    }

    static void slots() {
        // Auto remembers the value it replaced; the user's own change turns Auto off for that picture mode
        Vendor v = new Vendor(); v.hdr = 1; v.label = 1; v.value = "bt709";
        Driver d = driver(v);
        d.event("signal", "13:Hdrtype:1");
        d.tick();
        ok("slot HDR10: written BT.2020 over the user's BT.709", v.writes.size() == 1 && v.value.equals("bt2020"));
        ok("... the user's value is remembered, and so is Auto's", v.kv.get("slots").equals("1.movie.1=bt709:bt2020"));
        ok("... the line under the row shows what Auto stands for", v.picks.contains("bt2020"));

        // the user picks BT.709 in the menu (an event that is not Auto's own echo)
        v.value = "bt709";
        d.event("feature", "picture.gamut=bt709");
        d.tick();
        ok("a colour space picked by hand: Auto off for that picture mode", v.kv.get("off").equals("movie"));
        v.writes.clear();
        d.event("signal", "13:Hdrtype:1");
        run(d, v, 25_000);
        ok("... and it writes nothing there any more", v.writes.isEmpty());

        // another slot of the same mode (SDR) that Auto had written before: gets the user's old value back when active
        v = new Vendor(); v.hdr = 0; v.label = 3; v.value = "native"; v.mode = "movie";
        d = driver(v);
        d.event("signal", "13:Hdrtype:0");
        d.tick();
        ok("SDR slot: Auto wrote BT.709 over Native", v.value.equals("bt709") && v.kv.get("slots").contains("1.movie.0=native:bt709"));
        v.hdr = 1; v.label = 1; v.value = "native";
        d.event("signal", "13:Hdrtype:1");
        d.tick();
        ok("HDR10 slot of the same mode written too", v.value.equals("bt2020"));
        v.value = "p3";                                             // the user picks P3 in the HDR10 slot
        d.event("feature", "picture.gamut=p3");
        d.tick();
        v.writes.clear();
        v.hdr = 0; v.label = 3; v.value = "bt709";                  // back to SDR: its slot still holds Auto's BT.709
        d.event("signal", "13:Hdrtype:0");
        d.tick();
        ok("Auto is off for the mode: the SDR slot gets the user's Native back when it is next active",
                v.writes.equals(List.of("1:movie:0=native")) && v.value.equals("native"));
        ok("... and the slot is forgotten", !v.kv.get("slots").contains("1.movie.0"));
        v.writes.clear();
        d.event("signal", "13:Hdrtype:0");
        run(d, v, 25_000);
        ok("... nothing more for that slot", v.writes.isEmpty());

        // the vendor shows another value than the one Auto wrote (a reload, another app): not taken as the user's, Auto
        // writes once for the next event and stays on
        v = new Vendor(); v.hdr = 1; v.label = 1; v.value = "native";
        d = driver(v);
        d.event("signal", "13:Hdrtype:1");
        d.tick();
        v.value = "bt709";                                          // no menu event arrived
        d.event("signal", "13:Hdrtype:1");
        d.tick();
        ok("a value that is not the one Auto wrote and no menu event: written again, Auto stays on",
                v.writes.size() == 2 && v.value.equals("bt2020") && v.kv.getOrDefault("off", "").isEmpty());

        // Auto's own write echoes as an EV_FEATURE: no hand change
        v = new Vendor(); v.hdr = 1; v.label = 1; v.value = "native";
        d = driver(v);
        d.event("signal", "13:Hdrtype:1");
        d.tick();
        d.event("feature", "picture.gamut=bt2020");
        d.tick();
        ok("Auto's own write comes back as an event: not taken as the user's", v.kv.getOrDefault("off", "").isEmpty());

        // another picture mode is not touched by the first one's off state
        v = new Vendor(); v.hdr = 1; v.label = 1; v.value = "native";
        d = driver(v);
        d.event("feature", "picture.gamut=p3");
        d.tick();                                                   // off for movie
        v.mode = "standard"; v.value = "native";
        d.event("signal", "13:Hdrtype:1");
        d.tick();
        ok("off for movie, standard still works", v.writes.equals(List.of("1:standard:1=bt2020")));

        // the switch goes off: the slot on screen gets the user's value
        v = new Vendor(); v.hdr = 1; v.label = 1; v.value = "native";
        d = driver(v);
        d.event("signal", "13:Hdrtype:1");
        d.tick();
        v.enabled = false;
        v.writes.clear();
        d.stop();
        ok("switch off: the slot on screen is given back its Native", v.writes.equals(List.of("1:movie:1=native")));
        ok("... the next start is a fresh one", v.kv.get("switch").equals("1"));
        v.enabled = true;
        Driver again = driver(v);
        ok("... which turns Auto on for every mode again", v.kv.get("switch").isEmpty());
        // the value on screen is the user's: nothing is given back
        v = new Vendor(); v.hdr = 1; v.label = 1; v.value = "native";
        d = driver(v);
        d.event("signal", "13:Hdrtype:1");
        d.tick();
        v.value = "p3";
        v.writes.clear();
        d.stop();
        ok("stop with a value that is not Auto's: nothing written", v.writes.isEmpty());
        // sleep (the switch still on): nothing marked, nothing given back, the memory stays
        v = new Vendor(); v.hdr = 1; v.label = 1; v.value = "native";
        d = driver(v);
        d.event("signal", "13:Hdrtype:1");
        d.tick();
        v.writes.clear();
        d.stop();
        ok("stop while the switch is on (sleep): no write, the next start is no fresh one",
                v.writes.isEmpty() && v.kv.getOrDefault("switch", "").isEmpty());
    }

    static void inputs() {
        // per input: Auto, Native for an external LUT, a fixed colour space; each input its own
        Vendor v = new Vendor(); v.port = 2; v.hdr = 1; v.label = 1; v.value = "bt709";
        Driver d = driver(v);
        d.event("feature", "org.lumen.module.autocolorspace/autocs_input=native_ext");
        d.tick();
        ok("choice Native (external 3D LUT) kept for input 2", v.kv.get("inputs").equals("2=native_ext"));
        v.now += 6_000;
        d.event("signal", "13:Hdrtype:1");
        d.tick();
        ok("input 2 on Native (external 3D LUT): the slot gets Native, whatever the label says", v.writes.equals(List.of("2:movie:1=native")));
        v.port = 1; v.value = "native"; v.writes.clear();
        d.event("signal", "13:Hdrtype:1");
        d.tick();
        ok("input 1 is still Auto: BT.2020 for the HDR10 label", v.writes.equals(List.of("1:movie:1=bt2020")));
        ok("the row follows the input on screen", "auto".equals(v.shownChoice));
        v.port = 3; v.value = "native"; v.writes.clear();
        d.event("feature", "org.lumen.module.autocolorspace/autocs_input=bt709");
        d.tick();
        v.now += 6_000;
        d.event("signal", "13:Hdrtype:1");
        d.tick();
        ok("fixed BT.709 on input 3 whatever the label", v.writes.equals(List.of("3:movie:1=bt709")));
        ok("choices are kept per input", v.kv.get("inputs").equals("2=native_ext,3=bt709"));
        // Auto does not write on an input whose slot already holds the external LUT value
        v = new Vendor(); v.port = 2; v.hdr = 0; v.label = 3; v.value = "native";
        d = driver(v);
        d.event("feature", "org.lumen.module.autocolorspace/autocs_input=native_ext");
        d.tick();
        d.event("signal", "13:Hdrtype:0");
        d.tick();
        ok("Native already on screen on the external-LUT input: nothing written", v.writes.isEmpty());
        // a choice that is none of ours is dropped
        v = new Vendor(); v.port = 2;
        d = driver(v);
        d.event("feature", "org.lumen.module.autocolorspace/autocs_input=srgb");
        d.tick();
        ok("an unknown choice stores nothing", v.kv.getOrDefault("inputs", "").isEmpty());
        v = new Vendor(); v.kv.put("inputs", "2=native_ext,9=bt709,1=junk,3=p3");
        Memory m = new Memory(v);
        ok("stored choices: only inputs 1..4 with a known token", m.choice(2).equals("native_ext") && m.choice(3).equals("p3")
                && m.choice(1).equals("auto"));
        v = new Vendor(); v.kv.put("slots", "1.movie.1=Bad Text:x");
        ok("a stored text that is not ours: nothing remembered", new Memory(v).slotCount() == 0);
    }

    // ================================================================== 3. Core's capability
    static final class Unit implements ColorSpaceCap.Unit {
        List<String> options = X50;
        int reads, writes;
        String value = "native";
        /** the lens mode lets the vendor switch the colour space (null = the unit does not tell) */
        Boolean switchable;

        @Override public List<String> options() { return options; }

        @Override public ColorSpaceCap.Facts read(boolean withValue) {
            reads++;
            ColorSpaceCap.Facts f = new ColorSpaceCap.Facts();
            f.port = 1; f.present = true; f.hdrType = 1; f.label = 1;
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
    }

    static void cap() throws Exception {
        Unit u = new Unit();
        long[] clock = {10_000};
        ColorSpaceCap c = new ColorSpaceCap(u, () -> clock[0]);
        ok("verbs info, set and auto", Arrays.equals(c.verbs(), new String[] {"info", "set", "auto"}));
        ok("limits name the options and the read pace", c.limits().get("options").equals("native,bt2020,p3,bt709") && c.limits().get("min_ms").equals("400"));
        Map<String, Object> i = c.call("info", new HashMap<>(), "m");
        ok("info: the input, the vendor's HDR type and label", (Integer) i.get("port") == 1 && (Integer) i.get("hdr_type") == 1 && (Integer) i.get("label") == 1
                && Boolean.TRUE.equals(i.get("present")) && i.get("value") == null);
        Map<String, Object> again = c.call("info", new HashMap<>(), "m");
        ok("a faster ask gets the last read, marked limited", u.reads == 1 && Boolean.TRUE.equals(again.get("limited")));
        clock[0] += 500;
        Map<String, Object> a = new HashMap<>();
        a.put("on", true);
        Map<String, Object> w = c.call("info", a, "m");
        ok("a read with the value is a fresh one: value and picture mode", u.reads == 2 && "native".equals(w.get("value")) && "movie".equals(w.get("mode")));
        Map<String, Object> s = new HashMap<>();
        s.put("value", "bt2020");
        Map<String, Object> done = c.call("set", s, "m");
        ok("set: written, answered with the read-back", u.writes == 1 && "bt2020".equals(done.get("value")) && done.get("refused") == null);
        s.put("value", "adobe");
        ok("set of a token the row does not have: refused before any call", Boolean.TRUE.equals(c.call("set", s, "m").get("refused")) && u.writes == 1);
        s.put("value", "p3");
        Map<String, Object> no = c.call("set", s, "m");
        ok("set refused by the menu: its reason comes back", Boolean.TRUE.equals(no.get("refused")) && "rules_not_boost".equals(no.get("reason")));
        ok("unknown verb: none", c.call("back", new HashMap<>(), "m") == null);
        u.options = new ArrayList<>();
        ok("no row or no label on this unit: no verbs, no limits, no answer", c.verbs().length == 0 && c.limits().isEmpty() && c.call("info", new HashMap<>(), "m") == null);
    }

    /** CoreReads against Core's capability through a plain port. */
    static void wire() throws Exception {
        final Unit u = new Unit();
        final ColorSpaceCap cap = new ColorSpaceCap(u, () -> 0L);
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
        ok("CoreReads over the capability: the facts", s.port == 1 && s.hdr == 1 && s.label == 1 && s.present && "native".equals(s.value)
                && "movie".equals(s.mode) && s.options.contains("bt709"));
        String[] done = reads.set("bt2020");
        ok("CoreReads.set: null reason and the value read back", done[0] == null && "bt2020".equals(done[1]));
        done = reads.set("p3");
        ok("CoreReads.set: the refusal reason", "rules_not_boost".equals(done[0]));
        ok("the switch row", reads.enabled());
        rows.put("autocs", "off");
        ok("the switch row off", !reads.enabled());
        reads.showChoice("native_ext");
        ok("the choice row is written", "native_ext".equals(rows.get("autocs_input")));
        reads.note("Auto (BT.2020)");
        ok("the line under the switch", "Auto (BT.2020)".equals(settings.get("note.autocs")));
        reads.note(null);
        ok("... and taken away", !settings.containsKey("note.autocs"));
        reads.put("slots", "x");
        ok("settings get and put", "x".equals(reads.get("slots")));
    }

    // ================================================================== 3b. what the first table left open
    static void more() throws Exception {
        // the 10 s and the 20 s safety checks write when the earlier ones saw a signal that was still changing
        for (long until : new long[] {9_000, 19_000}) {
            Vendor v = new Vendor(); v.hdr = 1; v.label = 1; v.value = "native";
            final Vendor fv = v;
            final long[] start = {v.now};
            Driver d = driver(v);
            d.event("signal", "0:status:1");
            final long stop = until;
            v.onRead = () -> fv.label = (fv.now < start[0] + stop && fv.reads % 2 == 1) ? -1 : 1;
            run(d, v, until + 500);
            ok("the label still flickers until " + until + " ms: no write before the check after it", v.writes.isEmpty());
            run(d, v, 1_800);
            ok("... the safety check at " + (until == 9_000 ? "10" : "20") + " s writes once", v.writes.equals(List.of("1:movie:1=bt2020")));
        }
        // the two reads of a check are GAP_MS apart
        Vendor v = new Vendor(); v.hdr = 1; v.label = 1; v.value = "native";
        Driver d = driver(v);
        d.event("signal", "13:Hdrtype:1");
        d.tick();
        ok("the two reads of a check are 500 ms apart", v.readAt.size() >= 2 && v.readAt.get(1) - v.readAt.get(0) >= Driver.GAP_MS);

        // the machine on its own: nothing to decide for a unit that is not an HDMI input with a signal
        AutoColorSpace m = new AutoColorSpace(v);
        AutoColorSpace.Seen good = new AutoColorSpace.Seen(1, true, false, 1, 1, X50, "native", "movie");
        ok("machine: the good case writes BT.2020", "bt2020".equals(m.evaluate(true, good, 0).write));
        ok("machine: the internal player (port 0) decides nothing",
                m.evaluate(true, new AutoColorSpace.Seen(0, true, false, 1, 1, X50, "native", "movie"), 0).write == null);
        ok("machine: no signal decides nothing",
                m.evaluate(true, new AutoColorSpace.Seen(1, false, false, 1, 1, X50, "native", "movie"), 0).write == null);
        ok("machine: the game picture decides nothing",
                m.evaluate(true, new AutoColorSpace.Seen(1, true, true, 1, 1, X50, "native", "movie"), 0).write == null);
        ok("machine: the switch off decides nothing", m.evaluate(false, good, 0).write == null);
        ok("machine: an unread picture mode or colour space decides nothing",
                m.evaluate(true, new AutoColorSpace.Seen(1, true, false, 1, 1, X50, "native", null), 0).write == null
                        && m.evaluate(true, new AutoColorSpace.Seen(1, true, false, 1, 1, X50, null, "movie"), 0).write == null);
        ok("machine: an unread HDR type decides nothing",
                m.evaluate(true, new AutoColorSpace.Seen(1, true, false, -1, 1, X50, "native", "movie"), 0).write == null);

        // the user's own pick of the same value, long after Auto's write, is a pick by hand, not an echo
        v = new Vendor(); v.hdr = 1; v.label = 1; v.value = "native";
        d = driver(v);
        d.event("signal", "13:Hdrtype:1");
        d.tick();
        v.now += 10_000;
        d.event("feature", "picture.gamut=bt2020");
        d.tick();
        ok("the same value picked by hand 10 s after Auto's write: Auto off for the mode", "movie".equals(v.kv.get("off")));

        // the user's value stays the first one when the vendor's reload put another one in between
        v = new Vendor(); v.hdr = 1; v.label = 1; v.value = "native";
        d = driver(v);
        d.event("signal", "13:Hdrtype:1");
        d.tick();
        v.value = "p3";                                              // a reload loaded another stored value, no menu event
        d.event("signal", "13:Hdrtype:1");
        d.tick();
        ok("the second write keeps the user's first value as the one to give back", "1.movie.1=native:bt2020".equals(v.kv.get("slots")));

        // a slot whose value is no longer Auto's is the user's, never written back
        v = new Vendor(); v.hdr = 0; v.label = 3; v.value = "native";
        d = driver(v);
        d.event("signal", "13:Hdrtype:0");
        d.tick();
        v.hdr = 1; v.label = 1; v.value = "native";
        d.event("signal", "13:Hdrtype:1");
        d.tick();
        d.event("feature", "picture.gamut=p3");                        // off for movie
        d.tick();
        v.hdr = 0; v.label = 3; v.value = "p3"; v.writes.clear();    // the SDR slot now shows p3: not Auto's bt709
        d.event("signal", "13:Hdrtype:0");
        d.tick();
        ok("Auto off, the slot shows a value that is not Auto's: nothing written, slot forgotten",
                v.writes.isEmpty() && !v.kv.get("slots").contains("1.movie.0"));

        // the switch back on after it was off gives every picture mode back
        v = new Vendor(); v.hdr = 1; v.label = 1; v.value = "native";
        d = driver(v);
        d.event("signal", "13:Hdrtype:1");
        d.tick();
        d.event("feature", "picture.gamut=p3");
        d.tick();
        ok("(setup) off for movie", "movie".equals(v.kv.get("off")));
        v.enabled = false;
        d.stop();
        v.enabled = true;
        driver(v);
        ok("switched on again: Auto is on for every picture mode", v.kv.getOrDefault("off", "").isEmpty());

        // the memory is bounded and reads only inputs 1..4
        Memory mem = new Memory(new Vendor());
        for (int i = 0; i < 130; i++) mem.wrote("1.m" + i + ".0", "native", "bt2020");
        ok("the slot memory keeps at most " + Memory.MAX_SLOTS, mem.slotCount() == Memory.MAX_SLOTS);
        Vendor st = new Vendor();
        st.kv.put("inputs", "9=bt709,2=native_ext");
        Memory many = new Memory(st);
        ok("a stored choice of an input that is not 1..4 is dropped", many.choice(9).equals("auto") && many.choice(2).equals("native_ext"));

        // a pick on the input row is looked at without waiting for another event
        v = new Vendor(); v.port = 2; v.hdr = 1; v.label = 1; v.value = "bt2020";
        d = driver(v);
        run(d, v, 26_000);                                           // the start's checks are used up
        d.event("feature", "org.lumen.module.autocolorspace/autocs_input=native_ext");
        v.writes.clear();
        run(d, v, 6_000);
        ok("a new choice for the input: its own check follows, Native written", v.writes.equals(List.of("2:movie:1=native")));

        // Core: a read with the value is never answered with a read without it; a write makes the last read stale
        Unit u = new Unit();
        long[] clock = {10_000};
        ColorSpaceCap c = new ColorSpaceCap(u, () -> clock[0]);
        c.call("info", new HashMap<>(), "m");
        Map<String, Object> on = new HashMap<>();
        on.put("on", true);
        Map<String, Object> w = c.call("info", on, "m");
        ok("a read with the value right after one without it is a fresh read", u.reads == 2 && "native".equals(w.get("value")));
        clock[0] += 100;
        Map<String, Object> p3 = new HashMap<>();
        p3.put("value", "p3");
        c.call("set", p3, "m");                                      // refused
        int before = u.reads;
        c.call("info", on, "m");
        ok("after a write (even a refused one) the next read is fresh", u.reads == before + 1);
    }

    // ================================================================== 5. round 2: the lens mode, the panel's mark
    static final AutoColorSpace.Seen seen(Boolean switchable) {
        return new AutoColorSpace.Seen(1, true, false, 1, 1, X50, "native", "movie", switchable);
    }

    /** The lens mode (dispcomm.ini LensDispSupportColorSpace {1, 0}): in Boost the vendor does not switch the colour space. */
    static void lens() throws Exception {
        AutoColorSpace m = new AutoColorSpace(new Vendor());
        AutoColorSpace.Plan boost = m.evaluate(true, seen(Boolean.FALSE), 0);
        ok("lens: the colour space is not switchable in this lens mode: nothing written, Auto stands for nothing",
                boost.write == null && boost.pick == null && boost.why.contains("lens mode"));
        ok("lens: switchable: written as before", "bt2020".equals(m.evaluate(true, seen(Boolean.TRUE), 0).write));
        ok("lens: not told by the unit: written (the stock refusal of the row decides)",
                "bt2020".equals(m.evaluate(true, seen(null), 0).write));
        // a picture mode Auto is off for gives nothing back in the Boost lens mode either
        AutoColorSpace off = new AutoColorSpace(new Vendor());
        off.changedByHand(1, "movie", 1);
        ok("lens: no give-back write in Boost for a mode Auto is off for", off.evaluate(true, seen(Boolean.FALSE), 0).write == null);

        // the driver end to end: Boost writes nothing and clears the pick; the next event after Boost writes once
        Vendor v = new Vendor(); v.hdr = 1; v.label = 1; v.value = "native"; v.switchable = Boolean.FALSE;
        Driver d = driver(v);
        d.event("signal", "13:Hdrtype:1");
        d.tick();
        ok("lens: the driver in Boost writes nothing", v.writes.isEmpty());
        ok("lens: ... and clears what Auto stands for", v.picks.equals(List.of("null")));
        ok("lens: ... and says why in its log", v.log.stream().anyMatch(s -> s.contains("not switchable in this lens mode")));
        v.switchable = Boolean.TRUE;
        v.now += 6_000;
        d.event("signal", "13:Hdrtype:1");
        d.tick();
        ok("lens: back in the 3-segment mode the next event writes once", v.writes.equals(List.of("1:movie:1=bt2020")));
        ok("lens: ... and Auto stands for BT.2020 again", v.picks.get(v.picks.size() - 1).equals("bt2020"));
        // the unit that does not tell never blocks
        v = new Vendor(); v.hdr = 1; v.label = 1; v.value = "native";
        d = driver(v);
        d.event("signal", "13:Hdrtype:1");
        d.tick();
        ok("lens: a unit that does not tell the lens mode writes", v.writes.equals(List.of("1:movie:1=bt2020")));

        // Core: the flag comes with the value only, and only when the unit tells
        Unit u = new Unit();
        long[] clock = {10_000};
        ColorSpaceCap c = new ColorSpaceCap(u, () -> clock[0]);
        Map<String, Object> on = new HashMap<>();
        on.put("on", true);
        u.switchable = Boolean.FALSE;
        Map<String, Object> plain = c.call("info", new HashMap<>(), "m");
        ok("core: a read without the value does not carry the lens flag", !plain.containsKey("switchable"));
        clock[0] += 500;
        Map<String, Object> w = c.call("info", on, "m");
        ok("core: a read with the value says not switchable in Boost", Boolean.FALSE.equals(w.get("switchable")));
        clock[0] += 500;
        u.switchable = Boolean.TRUE;
        ok("core: ... and switchable after it", Boolean.TRUE.equals(c.call("info", on, "m").get("switchable")));
        clock[0] += 500;
        u.switchable = null;
        ok("core: a unit that does not tell has no flag", !c.call("info", on, "m").containsKey("switchable"));
    }

    /** What Auto stands for, as Core keeps it for the signal panel's "BT.2020 (Auto)". */
    static void mark() throws Exception {
        Unit u = new Unit();
        ColorSpaceCap c = new ColorSpaceCap(u, () -> 10_000L);
        ok("mark: none at the start", c.autoToken() == null);
        Map<String, Object> a = new HashMap<>();
        a.put("value", "bt2020");
        Map<String, Object> r = c.call("auto", a, "m");
        ok("mark: a token of the row is kept for the panel", r != null && r.get("refused") == null && "bt2020".equals(c.autoToken()));
        a.put("value", "adobe");
        ok("mark: a token the row does not have is refused and changes nothing",
                Boolean.TRUE.equals(c.call("auto", a, "m").get("refused")) && "bt2020".equals(c.autoToken()));
        c.clientGone("another module");
        ok("mark: another client going away keeps it", "bt2020".equals(c.autoToken()));
        a.put("value", "bt709");
        c.call("auto", a, "m");
        ok("mark: a new pick replaces it", "bt709".equals(c.autoToken()));
        a.put("value", "");
        c.call("auto", a, "m");
        ok("mark: an empty value clears it", c.autoToken() == null);
        a.put("value", "bt2020");
        c.call("auto", a, "m");
        c.clientGone("m");
        ok("mark: the module that said it going away clears it (no stale \"(Auto)\")", c.autoToken() == null);
        c.call("auto", a, "m");
        c.call("auto", new HashMap<>(), "m");
        ok("mark: no value clears it", c.autoToken() == null);
        c.call("auto", a, "m");
        u.options = new ArrayList<>();
        ok("mark: a unit that lost its row shows nothing", c.autoToken() == null && c.call("auto", a, "m") == null);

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
        ok("mark: CoreReads.pick sets the line under the switch and Core's mark",
                "Auto (BT.2020)".equals(settings.get("note.autocs")) && "bt2020".equals(cap.autoToken()));
        reads.pick(null, null);
        ok("mark: ... and takes both away", !settings.containsKey("note.autocs") && cap.autoToken() == null);
        wu.switchable = Boolean.FALSE;
        t[0] += 1_000;
        ok("mark: CoreReads reads the lens flag of Core", Boolean.FALSE.equals(reads.read(true).switchable));
        wu.switchable = null;
        t[0] += 1_000;
        ok("mark: ... null when the unit does not tell", reads.read(true).switchable == null);
    }

    // ================================================================== 3c. a played signal, from the source to the vendor's slots
    /** A projector as the vendor makes it: a colour space per input, picture mode and HDR type, and a source that plays. */
    static final class Played implements ColorSpaceCap.Unit {
        static final String PKG = "org.lumen.module.autocolorspace";
        final List<String> options, writes = new ArrayList<>();
        final Map<String, String> slots = new java.util.TreeMap<>(), kept = new HashMap<>();
        int port = 1, hdr, label = 3, reads, calls;
        String refuse;
        String mode = "movie";
        boolean game;
        Boolean switchable;
        long now = 10_000;
        final ColorSpaceCap cap = new ColorSpaceCap(this, () -> now);
        final CoreCalls core;
        final ModuleRowValues values;
        final ModuleRows rows;
        final Driver driver;

        Played(List<String> options, String rowsFile) throws Exception {
            this.options = options;
            rows = ModuleRows.parse(new String(Files.readAllBytes(Paths.get(rowsFile)), StandardCharsets.UTF_8));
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

    static void played(String rowsFile) throws Exception {
        // {input, HDR type, label, what Auto shows}: madVR, a Fire TV, a processor; input 2 has an external 3D LUT
        Object[][] film = {{1, 0, 3, "bt709"}, {1, 0, 1, "bt2020"}, {1, 1, 1, "bt2020"}, {1, 1, 3, "bt709"}, {1, 1, -1, "bt2020"},
                {1, 2, 3, "bt2020"}, {1, 2, 1, "bt2020"}, {1, 4, 3, "bt709"}, {1, 5, -1, "bt2020"}, {1, 0, -1, "bt709"},
                {2, 1, 1, "native"}, {2, 0, 3, "native"}, {1, 1, 1, "bt2020"}, {2, 2, 3, "native"}, {1, 0, 3, "bt709"}};
        Map<String, List<String>> families = new java.util.LinkedHashMap<>();
        families.put("X50 and TITAN", X50);
        families.put("RS30 Flagship", RS30);
        families.put("a row without DCI-P3", NO_P3);
        for (Map.Entry<String, List<String>> f : families.entrySet()) {
            String on = "played, " + f.getKey() + ": ";
            Played p = new Played(f.getValue(), rowsFile);
            Map<String, String> users = new java.util.TreeMap<>(Map.of("1.movie.0", "native", "1.movie.1", "native", "1.movie.2", "bt709",
                    "1.movie.4", "bt2020", "1.movie.5", "bt709", "2.movie.0", "bt709", "2.movie.1", "bt2020", "2.movie.2", "bt709"));
            p.slots.putAll(users);
            p.play(1, 1, 1);
            ok(on + "the switch off, nothing is read or written", p.reads == 0 && p.writes.isEmpty());
            p.calls = 0;
            p.pass(60_000);
            ok(on + "and Core is asked once a second at most: " + p.calls, p.calls <= 61);
            p.values.set(Played.PKG, p.rows.row("autocs"), "on");
            p.pass(22_000);
            ok(on + "switched on, the signal on screen gets its colour space", p.shown().equals("bt2020"));
            p.play(2, 0, 3);
            p.values.set(Played.PKG, p.rows.row("autocs_input"), "native_ext");
            p.pass(22_000);
            for (Object[] x : film) {
                int before = p.writes.size();
                p.play((Integer) x[0], (Integer) x[1], (Integer) x[2]);
                String what = "input " + x[0] + " HDR type " + x[1] + " label " + x[2];
                ok(on + what + ": " + p.shown() + ", want " + x[3], x[3].equals(p.shown()));
                ok(on + what + ": one write at most", p.writes.size() - before <= 1);
                ok(on + what + ": the row shows the choice of the input", p.choice().equals((Integer) x[0] == 2 ? "native_ext" : "auto"));
                String line = p.values.note(Played.PKG, p.rows.row("autocs"));
                ok(on + what + ": the line and Core's mark say what Auto stands for: " + line, (Integer) x[0] == 2
                        ? line == null && p.cap.autoToken() == null : ("Auto (" + x[3] + ")").equals(line) && x[3].equals(p.cap.autoToken()));
            }
            int reads = p.reads, writes = p.writes.size();
            p.port = 0;
            p.told("signal", "0:status:1");
            p.pass(22_000);
            ok(on + "the internal player: nothing written, no line", p.writes.size() == writes && p.values.note(Played.PKG, p.rows.row("autocs")) == null
                    && p.cap.autoToken() == null);
            // the switch goes off: each slot has the user's own value again as soon as it has been on screen
            p.play(1, 0, 3);
            p.values.set(Played.PKG, p.rows.row("autocs"), "off");
            p.pass(1_000);
            ok(on + "switched off: the one on screen at once: " + p.shown(), p.shown().equals(users.get(p.slot())));
            p.game = true;
            p.play(1, 1, 1);
            ok(on + "not in a game", p.shown().equals("bt2020"));
            p.game = false;
            p.switchable = false;
            p.play(1, 1, 1);
            ok(on + "nor in Boost", p.shown().equals("bt2020"));
            p.switchable = null;
            for (int port = 1; port <= 2; port++) for (int hdr : new int[] {1, 2, 4, 5, 0}) p.play(port, hdr, 1);
            for (Map.Entry<String, String> u : users.entrySet()) {
                ok(on + "off, slot " + u.getKey() + ": " + p.slots.get(u.getKey()) + ", the user's " + u.getValue(), u.getValue().equals(p.slots.get(u.getKey())));
            }
            writes = p.writes.size();
            for (int hdr : new int[] {1, 0}) p.play(1, hdr, 1);
            ok(on + "off: and never touched again", p.writes.size() == writes);
            p.play(2, 0, 3);
            ok(on + "off: the row still shows the choice of the input", p.choice().equals("native_ext"));
            p.play(1, 0, 3);
            ok(on + "off: of each input", p.choice().equals("auto"));
        }
        // a pick right after a read of Core, which answers no fresh one now: it counts all the same
        Played p = new Played(X50, rowsFile);
        p.values.set(Played.PKG, p.rows.row("autocs"), "on");
        p.play(2, 1, 1);
        p.told("signal", "13:Hdrtype:1");
        p.pass(250);
        p.values.set(Played.PKG, p.rows.row("autocs_input"), "native_ext");
        p.pass(22_000);
        ok("played: a pick while Core gives no fresh read is kept", p.choice().equals("native_ext") && p.shown().equals("native"));
        // back to that input in the moment when the row was set to the choice of another one
        p.port = 1;
        p.told("signal", "0:status:1");
        for (int k = 0; k < 100 && !p.choice().equals("auto"); k++) p.pass(250);
        p.port = 2;
        p.play(2, 1, 1);
        ok("played: what the row shows for one input is no pick for the next", p.choice().equals("native_ext") && p.shown().equals("native"));
        p.values.set(Played.PKG, p.rows.row("autocs_input"), "bt709");
        p.values.set(Played.PKG, p.rows.row("autocs_input"), "native_ext");
        p.values.set(Played.PKG, p.rows.row("autocs_input"), "auto");
        p.pass(1_000);
        p.values.set(Played.PKG, p.rows.row("autocs_input"), "native_ext");
        p.pass(22_000);
        ok("played: the last of several picks counts, also the one that was shown", p.choice().equals("native_ext") && p.shown().equals("native"));
        // refused: what is on screen is not Auto's, so no line says it
        p.refuse = "rules_office";
        p.port = 1;
        p.hdr = 0;
        p.label = 3;
        p.told("signal", "13:Hdrtype:0");
        p.pass(1_000);
        ok("played: a refused write leaves no line", p.values.note(Played.PKG, p.rows.row("autocs")) == null && p.cap.autoToken() == null);
        // off at a moment when nothing can be read: the checks after it give the value back
        p = new Played(X50, rowsFile);
        p.values.set(Played.PKG, p.rows.row("autocs"), "on");
        p.play(1, 1, 1);
        p.port = 0;
        p.values.set(Played.PKG, p.rows.row("autocs"), "off");
        p.pass(1_000);
        p.port = 1;
        p.pass(6_000);
        ok("played: off while nothing could be read: given back a moment later", p.shown().equals("native"));
        // changed by hand while it is off: that is the user's value now
        p = new Played(X50, rowsFile);
        p.values.set(Played.PKG, p.rows.row("autocs"), "on");
        p.play(1, 1, 1);
        p.play(1, 0, 3);
        p.values.set(Played.PKG, p.rows.row("autocs"), "off");
        p.pass(1_000);
        p.hdr = 1;
        p.slots.put(p.slot(), "p3");
        p.told("feature", "picture.gamut=p3");
        p.pass(25_000);
        ok("played: a value picked by hand with the switch off stays", p.shown().equals("p3"));
        // off, a colour space picked by hand, a sleep, on: Auto works in that picture mode
        p = new Played(X50, rowsFile);
        p.told("feature", "picture.gamut=p3");
        p.pass(1_000);
        p.driver.stop();
        p.kept.put(CoreProtocol.rowKey("autocs"), "on");
        p.driver.begin();
        p.play(1, 1, 1);
        ok("played: what the user did before he switched it on does not keep Auto off", p.shown().equals("bt2020"));
    }

    // ================================================================== 4. the module's files
    static void files(String rowsPath, String placesPath, String resDir) throws Exception {
        ModuleRows rows = ModuleRows.parse(new String(Files.readAllBytes(Paths.get(rowsPath)), StandardCharsets.UTF_8),
                new String(Files.readAllBytes(Paths.get(placesPath)), StandardCharsets.UTF_8));
        ModuleRows.Row sw = rows.row("autocs"), in = rows.row("autocs_input");
        ok("rows: the switch is a toggle, OFF by default, and runs the service", sw != null && sw.kind == ModuleRows.Kind.TOGGLE
                && sw.runs() && "off".equals(sw.byDefault()));
        ok("rows: the input row is a choice of exactly the five choices, Auto by default",
                in != null && in.kind == ModuleRows.Kind.CHOICE && in.tokens().equals(Arrays.asList(AutoColorSpace.CHOICES))
                        && "auto".equals(in.byDefault()));
        ok("rows: the row of the input is never off and runs the service: what Auto replaced is given back with the switch off",
                in.runs() && in.tokens().stream().allMatch(in::on));
        ok("rows: the switch can go on the quick menu", sw.pinnable(ModuleRows.Pin.QUICK));
        ok("places: both beside the stock colour space row", sw.beside().contains("picture.gamut") && in.beside().contains("picture.gamut")
                && rows.placesError() == null);
        // every locale: the same keys, the % of acs_pick, no quote problems
        Path[] dirs = Files.list(Paths.get(resDir)).filter(p -> p.getFileName().toString().startsWith("values")).sorted()
                .toArray(Path[]::new);
        ok("res: English and the 17 locales of the menu", dirs.length == 18);
        TreeSet<String> base = keys(Paths.get(resDir, "values", "strings.xml"));
        for (Path d : dirs) {
            String text = new String(Files.readAllBytes(d.resolve("strings.xml")), StandardCharsets.UTF_8);
            ok("res " + d.getFileName() + ": the same 10 keys, acs_pick keeps its %s, no double quote inside a text",
                    keys(d.resolve("strings.xml")).equals(base) && base.size() == 10 && text.contains("%s")
                            && !text.matches("(?s).*>[^<]*\"[^<]*<.*"));
        }
        // the labels the rows name exist as strings, and no text is one the menu already has (one text, one place)
        String en = new String(Files.readAllBytes(Paths.get(resDir, "values", "strings.xml")), StandardCharsets.UTF_8);
        for (String name : new String[] {"acs_name", "acs_note", "acs_in_name", "acs_in_note", "acs_in_auto", "acs_in_native", "acs_fix_bt2020", "acs_fix_p3", "acs_fix_bt709", "acs_pick"}) {
            ok("every label the rows name exists: " + name, en.contains("name=\"" + name + "\""));
        }
        for (String t : new String[] {"bt2020", "p3", "bt709"}) ok("the choice row names " + t, in.tokens().contains(t) && en.contains("name=\"acs_fix_" + t + "\""));
        for (String bare : new String[] {">Auto<", ">Native<", ">BT.2020<", ">BT.709<", ">DCI-P3<"}) ok("no text the menu already has: " + bare, !en.contains(bare));
    }

    static TreeSet<String> keys(Path p) throws Exception {
        String s = new String(Files.readAllBytes(p), StandardCharsets.UTF_8);
        TreeSet<String> k = new TreeSet<>();
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("<string name=\"([a-z0-9_]+)\"").matcher(s);
        while (m.find()) k.add(m.group(1));
        return k;
    }

    static void protocol() {
        ok("Core API level 12 or later", CoreProtocol.API >= 12);
        ok("colorspace capability and verbs", "colorspace".equals(CoreProtocol.CAP_COLOR_SPACE) && "info".equals(CoreProtocol.COLORSPACE_INFO)
                && "set".equals(CoreProtocol.COLORSPACE_SET) && "auto".equals(CoreProtocol.COLORSPACE_AUTO)
                && "switchable".equals(CoreProtocol.KEY_SWITCHABLE));
        ok("EV_SIGNAL is a vendor signal event", "signal".equals(CoreProtocol.EV_SIGNAL));
    }

    public static void main(String[] a) throws Exception {
        protocol();
        table();
        timing();
        scope();
        refusals();
        slots();
        inputs();
        cap();
        wire();
        more();
        lens();
        mark();
        played(a[0]);
        files(a[0], a[1], a[2]);
        if (bad > 0) {
            System.out.println("FAIL AutoColorSpaceTest: " + bad);
            System.exit(1);
        }
        System.out.println("ok   AutoColorSpaceTest");
    }
}
