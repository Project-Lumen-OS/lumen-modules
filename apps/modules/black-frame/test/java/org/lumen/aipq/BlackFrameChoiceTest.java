// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.aipq;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.lumen.core.CoreCalls;
import org.lumen.core.CoreEvents;
import org.lumen.core.LightGovernor;
import org.lumen.core.ModuleRowValues;
import org.lumen.core.ModuleSettings;
import org.lumen.module.blackframe.Choice;
import org.lumen.module.blackframe.CoreBlackFrame;
import org.lumen.moduleapi.CoreProtocol;
import org.lumen.moduleapi.ModuleLink;
import org.lumen.moduleapi.ModuleRows;
import org.lumen.modules.testkit.ModuleFiles;

/**
 * What the user chooses on the two rows of Turn off light on black frames, over captured frames of the size and the form
 * that the projector gives (R, G, B, A, 640 x 360): which pictures count as black under each sensitivity, that a film full
 * of dark scenes keeps its light, how fast the light goes and comes at each speed, and that a choice of the user stays.
 */
public final class BlackFrameChoiceTest {
    private static final int W = 640, H = 360;
    private static final String PKG = "org.lumen.module.blackframe";
    /** The tuning of every projector, which the package brings. */
    private static final List<String> SHARED = ModuleFiles.read(ModuleFiles.inPackage("assets/lumen_aipq/black_frame.tsv")).lines().toList();

    // ------------------------------------------------------------------ the frames, as measured on encoded pictures and in the reports of projectors (Choice)
    /** A frame of code 0. */
    private static byte[] frame() {
        byte[] f = new byte[W * H * 4];
        for (int i = 3; i < f.length; i += 4) f[i] = (byte) 255;
        return f;
    }

    /** {@code n} pixels, spread over the frame from {@code first} on, with codes {@code from} .. {@code to} in one channel. */
    private static byte[] with(byte[] f, int first, int n, int from, int to) {
        int step = Math.max(1, (W * H - first) / n);
        for (int k = 0; k < n; k++) f[(first + k * step) * 4 + k % 3] = (byte) (from + k % (to - from + 1));
        return f;
    }

    private static Map<String, byte[]> frames() {
        Map<String, byte[]> m = new LinkedHashMap<>();
        m.put("black", frame());
        m.put("black as the capture rounds it", with(frame(), 0, W * H, 1, 1));
        m.put("black with two blocks a step off", with(with(frame(), 0, W * H, 1, 1), 0, 56, 2, 3));
        m.put("black with weak grain in a stream", with(with(with(with(frame(), 0, 3500, 1, 1), 1, 589, 2, 2), 2, 36, 3, 3), 3, 6, 4, 4));
        m.put("a faint glow", with(frame(), 0, 1001, 2, 4));
        m.put("one faint light", with(frame(), 900, 1, 5, 5));
        m.put("a room that is just not black", with(frame(), 0, W * H, 1, 4));
        m.put("a lamp that is just not black", with(frame(), 0, 222, 12, 12));
        m.put("black with grain in a stream", with(with(with(with(with(frame(), 0, 29000, 1, 1), 1, 15400, 2, 2), 2, 1470, 3, 3), 3, 212, 4, 4), 5, 37, 5, 7));
        m.put("black with strong grain", with(with(frame(), 0, 20000, 1, 4), 7, 218, 5, 11));
        m.put("a dark room", with(with(frame(), 0, 80000, 1, 4), 3, 12000, 5, 7));
        m.put("a dim lamp", with(with(with(frame(), 0, 1400, 1, 4), 5, 860, 5, 16), 11, 200, 17, 25));
        m.put("stars", with(frame(), 900, 60, 30, 68));
        m.put("a faint logo", with(frame(), 5000, 360, 13, 15));
        m.put("a subtitle", with(frame(), W * 300, 900, 200, 235));
        byte[] wide = frame();
        for (int y = 45; y < 315; y++) Arrays.fill(wide, y * W * 4, (y + 1) * W * 4, (byte) 60);
        m.put("a picture between black bars", wide);
        return m;
    }

    private static int lit(byte[] f, BlackFrame.Tuning t) {
        return FrameStats.lit(ByteBuffer.wrap(f).order(ByteOrder.LITTLE_ENDIAN), W, H, W * 4, t.level.black, t.level.noiseMax, t.allowance());
    }

    @Test void eachSensitivityHasItsBlackPictures() {
        Map<String, List<String>> black = new LinkedHashMap<>();
        List<String> all = new ArrayList<>(List.of("black", "black as the capture rounds it", "black with two blocks a step off", "black with weak grain in a stream"));
        black.put("black", List.copyOf(all));
        all.addAll(List.of("a faint glow", "one faint light", "a room that is just not black", "a lamp that is just not black", "black with grain in a stream", "black with strong grain"));
        black.put("near", List.copyOf(all));
        all.addAll(List.of("a dark room", "a dim lamp", "a faint logo"));
        black.put("dark", List.copyOf(all));
        for (Map.Entry<String, List<String>> e : black.entrySet()) {
            BlackFrame.Tuning t = tuning(e.getKey(), null);
            BlackFrame rule = new BlackFrame(t);
            for (Map.Entry<String, byte[]> f : frames().entrySet()) {
                boolean want = e.getValue().contains(f.getKey());
                assertEquals(want, rule.black(lit(f.getValue(), t)), "sensitivity " + e.getKey() + ", " + f.getKey() + " is black");
            }
        }
    }

    private static BlackFrame.Tuning tuning(String level, String speed) {
        List<String> problems = new ArrayList<>();
        BlackFrame.Tuning t = Choice.tuning(SHARED, level, speed, problems);
        assertEquals(List.of(), problems, "nothing of the tuning is left out");
        return t;
    }

    // ------------------------------------------------------------------ on Lumen Core
    /** The module's rule on Lumen Core with the limits of every projector that has a light for modules. */
    private static final class Unit implements LightGovernor.Hal, BlackFrameRun.Clock {
        final Map<String, String> settings = new HashMap<>();
        final List<String> light = new ArrayList<>(), events = new ArrayList<>();
        final List<Long> at = new ArrayList<>();
        final ModuleRowValues values;
        final ModuleRows rows;
        final Map<String, CoreCalls.Capability> caps = new LinkedHashMap<>();
        final CoreCalls core = new CoreCalls(() -> null, () -> "", () -> 0L, caps);
        final CoreCalls.Caller me = new CoreCalls.Caller(true, false, "bf", 10090, PKG);
        final ModuleLink link = new ModuleLink((op, a) -> core.call(me, op, a));
        byte[] picture = frame();
        long now = 50_000, from;
        BlackFrameRun run;

        Unit() throws Exception {
            rows = ModuleRows.parse(ModuleFiles.text("assets/lumen_module/rows.tsv"), ModuleFiles.text("assets/lumen_module/places.tsv"));
            values = new ModuleRowValues(new ModuleSettings.Store() {
                @Override public Map<String, String> all(String p) { return new HashMap<>(settings); }

                @Override public boolean put(String p, String k, String v) { settings.put(k, v); return true; }

                @Override public boolean remove(String p, String k) { settings.remove(k); return true; }
            }, p -> rows, (k, v) -> events.add(k + "=" + v));
            LightGovernor governor = new LightGovernor(this, new LightGovernor.Limits(0, 1000, 80, 40, 1500, 2000), new LightGovernor.Journal() {
                @Override public boolean owed(String kind) { return false; }

                @Override public void owe(String kind, boolean held) { }
            }, () -> now, new CoreEvents());
            caps.put(CoreProtocol.CAP_LIGHT, governor);
            caps.put(CoreProtocol.CAP_ROWS, values);
            caps.put(CoreProtocol.CAP_FRAMES, (verb, a, client) -> {
                Map<String, Object> r = new HashMap<>();
                if (!"lit".equals(verb)) return r;
                now += 40;                                     // the next frame of Core's one capture
                governor.renew(client);
                r.put(CoreProtocol.KEY_LIT, FrameStats.lit(ByteBuffer.wrap(picture).order(ByteOrder.LITTLE_ENDIAN), W, H, W * 4,
                        (Integer) a.get(CoreProtocol.KEY_BLACK), (Integer) a.get(CoreProtocol.KEY_NOISE_MAX), (Integer) a.get(CoreProtocol.KEY_ALLOWANCE)));
                return r;
            });
        }

        /** The module starts with what its rows say. */
        void start() {
            BlackFrame.Tuning t = tuning(CoreBlackFrame.row(link, Choice.LEVEL), CoreBlackFrame.row(link, Choice.SPEED));
            CoreBlackFrame.Frames frames = new CoreBlackFrame.Frames(link, t);
            run = new BlackFrameRun(new BlackFrame(t), frames, new CoreBlackFrame.Light(link, frames), new CoreBlackFrame.Owed(), this, line -> { });
        }

        void show(byte[] f, long ms) {
            picture = f;
            from = now;
            while (now < from + ms) run.step();
        }

        private void note(String what) {
            light.add(what);
            at.add(now - from);
        }

        /** When (after its picture came) the light call {@code what} was made last, -1 never. */
        long when(String what) { return light.contains(what) ? at.get(light.lastIndexOf(what)) : -1; }

        @Override public long now() { return now; }

        @Override public void sleep(long ms) { now += ms; }

        @Override public int user() { return 1000; }

        @Override public void dim(int p) { note("dim"); }

        @Override public void back() { note("back"); }

        @Override public void off() { note("off"); }

        @Override public void on() { note("on"); }

        @Override public boolean userOff() { return false; }

        @Override public String pause() { return null; }
    }

    /** The reports: a film with many very dark scenes lost its light again and again, and none of them was black. Who has chosen nothing keeps it in all of them. */
    @Test void aDarkFilmKeepsItsLight() throws Exception {
        Map<String, byte[]> f = frames();
        String[] scenes = {"a dark room", "a dim lamp", "a room that is just not black", "a lamp that is just not black"};
        for (String level : new String[] {null, "near", "dark"}) {
            int want = level == null ? 0 : level.equals("near") ? 8 : 16;
            Unit u = new Unit();
            if (level != null) u.settings.put(CoreProtocol.rowKey(Choice.LEVEL), level);
            u.start();
            for (int scene = 0; scene < 16; scene++) {
                u.show(f.get("a picture between black bars"), 400);
                u.show(f.get(scenes[scene % 4]), 2000);
            }
            int dark = count(u.light, "off");
            u.show(f.get("a picture between black bars"), 400);
            u.show(f.get("black"), 1000);
            u.show(f.get("stars"), 400);
            assertEquals(want, dark, "sensitivity " + level + ": the dark scenes without light");
            assertEquals(1, count(u.light, "off") - dark, "sensitivity " + level + ": and in the black pause");
            assertEquals(count(u.light, "off"), count(u.light, "on"), "sensitivity " + level + ": it is on again at the end");
        }
    }

    private static int count(List<String> l, String s) { return (int) l.stream().filter(s::equals).count(); }

    @Test void softDimsTheLightAndLetsItRise() throws Exception {
        Map<String, byte[]> f = frames();
        Unit u = new Unit();
        u.start();
        u.show(f.get("stars"), 400);
        u.show(f.get("black"), 1000);
        assertEquals(List.of("dim", "dim", "dim", "off"), u.light, "soft: the light is dimmed first, then it goes: " + u.light);
        assertTrue(u.when("off") > 300 && u.when("off") <= 500, "soft: within half a second: " + u.when("off"));
        u.show(f.get("stars"), 1000);
        assertTrue(u.when("on") <= 40, "soft: it is on with the first picture: " + u.when("on"));
        assertTrue(u.when("back") > 100 && u.when("back") <= 300, "soft: and rises to the user's light: " + u.when("back"));
    }

    @Test void instantSwitchesWithThePictureAndNotAtACut() throws Exception {
        Map<String, byte[]> f = frames();
        Unit u = new Unit();
        u.settings.put(CoreProtocol.rowKey(Choice.SPEED), "instant");
        u.start();
        u.show(f.get("stars"), 400);
        u.show(f.get("black"), 1000);
        assertEquals(List.of("off"), u.light, "instant: off without a dim");
        assertEquals(80, u.when("off"), "instant: at the second black frame, ms");
        u.show(f.get("stars"), 1000);
        assertEquals(List.of("off", "on"), u.light, "instant: and on without a rise");
        assertEquals(40, u.when("on"), "instant: with the first picture, ms");
        u.show(f.get("black"), 40);
        u.show(f.get("stars"), 400);
        assertEquals(List.of("off", "on"), u.light, "instant: one black frame alone is a cut of the film");
    }

    @Test void whatNobodyChoseIsOnOnlyTrueBlackAndSoft() throws Exception {
        Unit u = new Unit();
        ModuleRows.Row on = u.rows.row("black_frame"), level = u.rows.row(Choice.LEVEL), speed = u.rows.row(Choice.SPEED);
        assertEquals("on", u.values.get(PKG, on), "nobody chose: on");
        assertEquals("black", u.values.get(PKG, level), "nobody chose: only true black");
        assertEquals("fade", u.values.get(PKG, speed), "nobody chose: soft");
        u.settings.put(CoreProtocol.rowKey("black_frame"), "off");                                     // stored by 3.3
        assertEquals("off", u.values.get(PKG, on), "switched off before the update: it stays off");
    }

    @Test void theTuningOfAChoice() {
        BlackFrame.Tuning before = BlackFrame.Tuning.parse(SHARED, null), eager = tuning("dark", "fade");
        assertTrue(eager.level.black == before.level.black && eager.level.noiseMax == before.level.noiseMax
                && eager.level.noisePx == before.level.noisePx && eager.frames == before.frames && eager.fadeOutMs == before.fadeOutMs && eager.fadeInMs == before.fadeInMs, "dark scenes too and soft are what 3.3 did");
        for (String junk : new String[] {null, "", "x"}) {
            BlackFrame.Tuning t = tuning(junk, junk);
            assertTrue(t.level.black == tuning("black", "fade").level.black && t.fadeOutMs == before.fadeOutMs, "a value that no row has is the default: " + junk);
        }
    }

    @Test void aChoiceReachesTheRunningModule() throws Exception {
        Unit u = new Unit();
        ModuleRows.Row on = u.rows.row("black_frame"), level = u.rows.row(Choice.LEVEL), speed = u.rows.row(Choice.SPEED);
        for (ModuleRows.Row r : new ModuleRows.Row[] {level, speed}) {
            for (String token : r.tokens()) {
                u.values.set(PKG, r, token);
                assertTrue(Choice.made(PKG, CoreProtocol.EV_FEATURE, u.events.get(u.events.size() - 1)), "a new " + r.id + " is told to the module");
                assertEquals(token, CoreBlackFrame.row(u.link, r.id), "and read by it");
            }
            assertEquals(on.beside(), r.beside(), "beside the switch");
            assertTrue(r.tokens().size() == r.tokens().stream().map(v -> r == level ? tuning(v, null) : tuning(null, v))
                    .map(t -> t.level.black + " " + t.level.noiseMax + " " + t.frames + " " + t.fadeOutMs + " " + t.fadeInMs).distinct().count(), "every " + r.id + " is another tuning");
        }
        u.values.set(PKG, on, "on");
        assertFalse(Choice.made(PKG, CoreProtocol.EV_FEATURE, u.events.get(u.events.size() - 1)), "the switch itself is no choice of the two");
        assertTrue(!Choice.made(PKG, CoreProtocol.EV_FEATURE, "picture.mode=movie") && !Choice.made(PKG, CoreProtocol.EV_SOURCE, PKG + "/" + Choice.LEVEL + "=dark"), "nor is a row of the projector or another event");
    }

    @Test void everyLanguageOfTheMenuHasTheTextsOfTheRows() throws Exception {
        Unit u = new Unit();
        try (Stream<Path> folders = Files.list(ModuleFiles.tree("apps/core/lumen-common-strings/res"))) {
            for (String values : folders.map(d -> d.getFileName().toString()).toList()) {
                Set<String> there = ModuleFiles.strings("res/" + values + "/strings.xml").keySet();
                for (String id : new String[] {Choice.LEVEL, Choice.SPEED}) {
                    ModuleRows.Row r = u.rows.row(id);
                    List<String> names = new ArrayList<>(r.options.values());
                    names.add(r.title);
                    if (r.summary() != null) names.add(r.summary());
                    assertTrue(there.containsAll(names), values + " has " + there + ", and the row needs " + names);
                }
            }
        }
    }
}
