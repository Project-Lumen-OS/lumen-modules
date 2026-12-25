// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.aipq;

import java.io.File;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.lumen.core.CoreCalls;
import org.lumen.core.CoreEvents;
import org.lumen.core.LightGovernor;
import org.lumen.core.ModuleRowValues;
import org.lumen.core.ModuleSettings;
import org.lumen.moduleapi.CoreProtocol;
import org.lumen.moduleapi.ModuleLink;
import org.lumen.moduleapi.ModuleRows;
import org.lumen.module.blackframe.Choice;
import org.lumen.module.blackframe.CoreBlackFrame;

/**
 * What the user chooses on the two rows of Turn off light on black frames, over captured frames of the size and the form
 * that the projector gives (R, G, B, A, 640 x 360): which pictures count as black under each sensitivity, that a film full
 * of dark scenes keeps its light, how fast the light goes and comes at each speed, and that a choice of the user stays.
 */
public final class BlackFrameChoiceTest {
    private static int checks, bad;

    private static void ok(String what, boolean good) {
        checks++;
        if (good) return;
        bad++;
        System.out.println("FAIL " + what);
    }

    private static void same(String what, Object got, Object want) { ok(what + ": " + got + ", not " + want, String.valueOf(want).equals(String.valueOf(got))); }

    private static final int W = 640, H = 360;
    private static final String PKG = "org.lumen.module.blackframe";
    private static List<String> shared;

    // ------------------------------------------------------------------ the frames, as measured on encoded pictures (Choice)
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
        m.put("black with the noise of a stream", with(frame(), 0, 30000, 1, 3));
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

    private static void sensitivities() {
        Map<String, List<String>> black = new LinkedHashMap<>();
        black.put("black", List.of("black", "black with the noise of a stream", "black with strong grain"));
        black.put("near", List.of("black", "black with the noise of a stream", "black with strong grain", "a dark room"));
        black.put("dark", List.of("black", "black with the noise of a stream", "black with strong grain", "a dark room", "a dim lamp", "a faint logo"));
        for (Map.Entry<String, List<String>> e : black.entrySet()) {
            BlackFrame.Tuning t = tuning(e.getKey(), null);
            BlackFrame rule = new BlackFrame(t);
            for (Map.Entry<String, byte[]> f : frames().entrySet()) {
                boolean want = e.getValue().contains(f.getKey());
                same("sensitivity " + e.getKey() + ", " + f.getKey() + " is black", rule.black(lit(f.getValue(), t)), want);
            }
        }
    }

    private static BlackFrame.Tuning tuning(String level, String speed) {
        List<String> problems = new ArrayList<>();
        BlackFrame.Tuning t = Choice.tuning(shared, level, speed, problems);
        same("nothing of the tuning is left out", problems, List.of());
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

        Unit(File module) throws Exception {
            rows = ModuleRows.parse(read(new File(module, "assets/lumen_module/rows.tsv")), read(new File(module, "assets/lumen_module/places.tsv")));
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

        @Override public boolean paused() { return false; }
    }

    /** The report: a film with many very dark scenes lost its light fifteen times, and none of them was black. */
    private static void aDarkFilm(File module) throws Exception {
        Map<String, byte[]> f = frames();
        for (String level : new String[] {null, "dark"}) {
            Unit u = new Unit(module);
            if (level != null) u.settings.put(CoreProtocol.rowKey(Choice.LEVEL), level);
            u.start();
            for (int scene = 0; scene < 15; scene++) {
                u.show(f.get("a picture between black bars"), 400);
                u.show(f.get(scene % 2 == 0 ? "a dark room" : "a dim lamp"), 2000);
            }
            int dark = count(u.light, "off");
            u.show(f.get("a picture between black bars"), 400);
            u.show(f.get("black"), 1000);
            u.show(f.get("stars"), 400);
            same("sensitivity " + level + ": the light goes in " + (level == null ? "no" : "every") + " dark scene", dark, level == null ? 0 : 15);
            same("sensitivity " + level + ": and in the black pause", count(u.light, "off") - dark, 1);
            same("sensitivity " + level + ": it is on again at the end", count(u.light, "on"), count(u.light, "off"));
        }
    }

    private static int count(List<String> l, String s) { return (int) l.stream().filter(s::equals).count(); }

    private static void speeds(File module) throws Exception {
        Map<String, byte[]> f = frames();
        Unit u = new Unit(module);
        u.start();
        u.show(f.get("stars"), 400);
        u.show(f.get("black"), 1000);
        ok("soft: the light is dimmed first, then it goes: " + u.light, u.light.equals(List.of("dim", "dim", "dim", "off")));
        ok("soft: within half a second: " + u.when("off"), u.when("off") > 300 && u.when("off") <= 500);
        u.show(f.get("stars"), 1000);
        ok("soft: it is on with the first picture: " + u.when("on"), u.when("on") <= 40);
        ok("soft: and rises to the user's light: " + u.when("back"), u.when("back") > 100 && u.when("back") <= 300);

        u = new Unit(module);
        u.settings.put(CoreProtocol.rowKey(Choice.SPEED), "instant");
        u.start();
        u.show(f.get("stars"), 400);
        u.show(f.get("black"), 1000);
        same("instant: off without a dim", u.light, List.of("off"));
        same("instant: at the second black frame, ms", u.when("off"), 80);
        u.show(f.get("stars"), 1000);
        same("instant: and on without a rise", u.light, List.of("off", "on"));
        same("instant: with the first picture, ms", u.when("on"), 40);
        u.show(f.get("black"), 40);
        u.show(f.get("stars"), 400);
        same("instant: one black frame alone is a cut of the film", u.light, List.of("off", "on"));
    }

    /** What the user chose stays, and works at once. */
    private static void choices(File module) throws Exception {
        Unit u = new Unit(module);
        ModuleRows.Row on = u.rows.row("black_frame"), level = u.rows.row(Choice.LEVEL), speed = u.rows.row(Choice.SPEED);
        same("nobody chose: on", u.values.get(PKG, on), "on");
        same("nobody chose: only true black", u.values.get(PKG, level), "black");
        same("nobody chose: soft", u.values.get(PKG, speed), "fade");
        u.settings.put(CoreProtocol.rowKey("black_frame"), "off");                                     // stored by 3.3
        same("switched off before the update: it stays off", u.values.get(PKG, on), "off");
        BlackFrame.Tuning before = BlackFrame.Tuning.parse(shared, null), eager = tuning("dark", "fade");
        ok("dark scenes too and soft are what 3.3 did", eager.level.black == before.level.black && eager.level.noiseMax == before.level.noiseMax
                && eager.level.noisePx == before.level.noisePx && eager.frames == before.frames && eager.fadeOutMs == before.fadeOutMs && eager.fadeInMs == before.fadeInMs);
        for (String junk : new String[] {null, "", "x"}) {
            BlackFrame.Tuning t = tuning(junk, junk);
            ok("a value that no row has is the default: " + junk, t.level.black == tuning("black", "fade").level.black && t.fadeOutMs == before.fadeOutMs);
        }
        for (ModuleRows.Row r : new ModuleRows.Row[] {level, speed}) {
            for (String token : r.tokens()) {
                u.values.set(PKG, r, token);
                ok("a new " + r.id + " is told to the module", Choice.made(PKG, CoreProtocol.EV_FEATURE, u.events.get(u.events.size() - 1)));
                same("and read by it", CoreBlackFrame.row(u.link, r.id), token);
            }
            same("beside the switch", r.beside(), on.beside());
            ok("every " + r.id + " is another tuning", r.tokens().size() == r.tokens().stream().map(v -> r == level ? tuning(v, null) : tuning(null, v))
                    .map(t -> t.level.black + " " + t.level.noiseMax + " " + t.frames + " " + t.fadeOutMs + " " + t.fadeInMs).distinct().count());
        }
        u.values.set(PKG, on, "on");
        ok("the switch itself is no choice of the two", !Choice.made(PKG, CoreProtocol.EV_FEATURE, u.events.get(u.events.size() - 1)));
        ok("nor is a row of the projector or another event", !Choice.made(PKG, CoreProtocol.EV_FEATURE, "picture.mode=movie") && !Choice.made(PKG, CoreProtocol.EV_SOURCE, PKG + "/" + Choice.LEVEL + "=dark"));
        int languages = 0;
        for (File d : new File(module, "res").listFiles()) {
            String s = read(new File(d, "strings.xml"));
            for (ModuleRows.Row r : new ModuleRows.Row[] {level, speed}) {
                List<String> names = new ArrayList<>(r.options.values());
                names.add(r.title);
                if (r.summary() != null) names.add(r.summary());
                for (String n : names) ok(d.getName() + " " + n, s.contains("<string name=\"" + n + "\">"));
            }
            languages++;
        }
        same("in as many languages as the menu", languages, 18);
    }

    private static String read(File f) throws Exception { return new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8); }

    public static void main(String[] a) throws Exception {
        File module = new File(a[0]);
        shared = Files.readAllLines(new File(a[1]).toPath(), StandardCharsets.UTF_8);
        sensitivities();
        aDarkFilm(module);
        speeds(module);
        choices(module);
        System.out.println((bad == 0 ? "ok   " : "FAIL ") + "BlackFrameChoiceTest: " + checks + " checks, " + bad + " failed");
        System.exit(bad == 0 ? 0 : 1);
    }
}
