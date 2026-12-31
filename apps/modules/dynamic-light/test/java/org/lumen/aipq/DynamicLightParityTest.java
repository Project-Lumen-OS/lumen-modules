// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.aipq;

import static com.google.common.truth.Truth.assertThat;
import static com.google.common.truth.Truth.assertWithMessage;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.lumen.core.CoreCalls;
import org.lumen.core.CoreEvents;
import org.lumen.core.LightGovernor;
import org.lumen.core.ModuleRowValues;
import org.lumen.core.ModuleSettings;
import org.lumen.module.dynamiclight.CoreDynamicLight;
import org.lumen.module.dynamiclight.Status;
import org.lumen.moduleapi.CoreProtocol;
import org.lumen.moduleapi.ModuleLink;
import org.lumen.moduleapi.ModuleRows;
import org.lumen.modules.testkit.ModuleFiles;

/**
 * Dynamic laser in its Store module makes the same light calls as it did in the projector app. One scripted film (a dark scene, a cut to a
 * bright one, a slow dissolve, a pause for HDR, the user lowering his light, failed captures past the error limit and a retry) runs by the clock,
 * whether somebody captures a frame of it or not, and drives the rule twice on one clock: wired as the projector app had it (the family's light called directly) and as the module runs it (CoreDynamicLight, Lumen
 * Core's frames.stats and light, LightGovernor, the same family light). golden/dynamic_light_hal.txt has the calls of every preset;
 * LUMEN_UPDATE=1 writes it anew. Beside it what only Core adds: its limits, the kill switch, the lease, the dynamic black of the vendor.
 */
class DynamicLightParityTest {
    private static final Path GOLDEN = ModuleFiles.of("test/golden/dynamic_light_hal.txt");
    private static final DynamicLight.Tuning TUNING = DynamicLight.Tuning.DEFAULT;
    private static final String PKG = "org.lumen.module.dynamiclight";

    /** The family's light: every call in its order. */
    private static final class Hal implements LightGovernor.Hal, DynamicLightRun.Light {
        final List<String> calls = Collections.synchronizedList(new ArrayList<>());
        int user = 800;
        boolean paused;

        @Override public int user() { calls.add("user"); return user; }

        @Override public void dim(int p) { calls.add("dim " + Math.max(0, Math.min(DynamicLight.FULL, p))); }

        @Override public void back() { calls.add("back"); }

        @Override public void off() { calls.add("off"); }

        @Override public void on() { calls.add("on"); }

        @Override public boolean userOff() { return false; }

        @Override public String pause() {
            calls.add("paused");
            return paused ? CoreProtocol.LIGHT_HDR : null;
        }

        // as the projector app called it
        @Override public boolean paused() { return pause() != null; }

        @Override public void set(int p) { dim(p); }

        @Override public void restore() { back(); }

        String last() { return calls.get(calls.size() - 1); }
    }

    private static final class Clock implements BlackFrameRun.Clock {
        long now = 50_000;

        @Override public long now() { return now; }

        @Override public void sleep(long ms) { now += ms; }
    }

    /** One frame of the film, which has one every {@code TUNING.frameMs}: its numbers, or null for a failed capture; with the family's state at that frame. */
    private record Frame(FrameStats stats, boolean paused, int user) {}

    private static List<Frame> film() {
        List<Frame> f = new ArrayList<>();
        for (int k = 0; k < 40; k++) f.add(new Frame(FrameStats.flat(18 + k % 3, 180), false, 800));     // a dark scene
        for (int k = 0; k < 25; k++) f.add(new Frame(FrameStats.flat(200, 180), false, 800));            // a cut: bright
        for (int k = 0; k < 30; k++) f.add(new Frame(FrameStats.flat(200 - k * 6, 180), false, 800));    // a dissolve
        for (int k = 0; k < 25; k++) f.add(new Frame(FrameStats.flat(30, 180), true, 800));              // HDR: pause
        for (int k = 0; k < 30; k++) f.add(new Frame(FrameStats.flat(25, 180), false, 600));             // he lowers it
        for (int k = 0; k < TUNING.errors + 1; k++) f.add(new Frame(null, false, 600));                  // the capture fails
        for (int k = 0; k < 45; k++) f.add(new Frame(FrameStats.flat(40, 180), false, 600));             // after the wait of the retry
        return f;
    }

    /** The film on one projector; the last frame stays. */
    private static final class Projector {
        final Hal hal = new Hal();
        final Clock clock = new Clock();
        private final List<Frame> film = film();
        private final long began = clock.now;

        private long at() { return (clock.now - began) / TUNING.frameMs; }

        private Frame shown() { return film.get((int) Math.min(at(), film.size() - 1)); }

        /** The projector is as it is at this point of the film. */
        void plays() {
            hal.paused = shown().paused;
            hal.user = shown().user;
        }

        FrameStats next() { return shown().stats; }

        boolean over() { return at() >= film.size(); }
    }

    /** The rule as the projector app had it: its session on the family's light, without Core. */
    private static DynamicLightRun inTheApp(Projector p, DynamicLight.Preset preset) {
        DynamicLight rule = new DynamicLight(TUNING, null);
        rule.preset(preset);
        return new DynamicLightRun(rule, new DynamicLightRun.Frames() {
            @Override public boolean open() { return true; }

            @Override public FrameStats next() { return p.next(); }

            @Override public void close() {}
        }, p.hal, new CoreDynamicLight.Journal(), p.clock, line -> { });
    }

    /** Lumen Core over a projector, and the module's line to it. */
    private static final class Core {
        final LightGovernor light;
        final Map<String, CoreCalls.Capability> caps = new LinkedHashMap<>();
        final CoreCalls calls = new CoreCalls(() -> null, () -> "", () -> 0L, caps);
        final CoreCalls.Caller module = new CoreCalls.Caller(true, false, "uid:10091 dynamiclight", 10091, PKG);
        final ModuleLink link = new ModuleLink((op, args) -> calls.call(module, op, args));

        Core(Projector p) {
            Map<String, Boolean> marks = new HashMap<>();
            light = new LightGovernor(p.hal, new LightGovernor.Limits(0, 1000, 80, 40, 1500, 2000), new LightGovernor.Journal() {
                @Override public boolean owed(String kind) { return marks.getOrDefault(kind, false); }

                @Override public void owe(String kind, boolean held) { marks.put(kind, held); }
            }, p.clock::now, new CoreEvents());
            caps.put(CoreProtocol.CAP_LIGHT, light);
            caps.put(CoreProtocol.CAP_FRAMES, (verb, args, client) -> {
                Map<String, Object> r = new HashMap<>();
                if ("info".equals(verb) || "close".equals(verb)) return r;
                if (!"stats".equals(verb)) return null;
                FrameStats s = p.next();
                if (s == null) return r;
                light.renew(client);
                return numbers(s);
            });
        }

        /** What frames.stats answers for a frame. */
        static Map<String, Object> numbers(FrameStats s) {
            return new HashMap<>(Map.of(CoreProtocol.KEY_MEAN, s.mean, CoreProtocol.KEY_HIGH, s.high, CoreProtocol.KEY_TOP, s.top, CoreProtocol.KEY_BOTTOM, s.bottom,
                    CoreProtocol.KEY_HIST, s.hist.clone(), CoreProtocol.KEY_PIXELS, s.pixels));
        }

        /** The module's row with {@code preset} as its default, nothing chosen by the user. */
        void row(DynamicLight.Preset preset) throws ModuleRows.Bad {
            ModuleRows rows = ModuleRows.parse("row picture dynamic_light choice t off=o " + preset.name + "=p\ndefault dynamic_light " + preset.name + "\nrun dynamic_light\n");
            caps.put(CoreProtocol.CAP_ROWS, new ModuleRowValues(new ModuleSettings.Store() {
                @Override public Map<String, String> all(String pkg) { return new HashMap<>(); }

                @Override public boolean put(String pkg, String key, String value) { return true; }

                @Override public boolean remove(String pkg, String key) { return true; }
            }, pkg -> rows, (k, v) -> { }));
        }
    }

    /** The rule as the module runs it, on Core. */
    private static DynamicLightRun inTheModule(Projector p, Core core, DynamicLight.Preset preset) {
        DynamicLight rule = new DynamicLight(TUNING, null);
        rule.preset(preset);
        Status status = new Status(core.link);
        return new DynamicLightRun(rule, new CoreDynamicLight.Frames(core.link, TUNING, status), new CoreDynamicLight.Light(core.link, status, p.clock),
                new CoreDynamicLight.Journal(), p.clock, line -> { });
    }

    static List<DynamicLight.Preset> presets() { return TUNING.presets; }

    @ParameterizedTest @MethodSource("presets")
    void theModuleMakesTheLightCallsOfTheApp(DynamicLight.Preset preset) throws Exception {
        Projector app = new Projector(), now = new Projector();
        Core core = new Core(now);
        core.row(preset);
        DynamicLight.Preset read = CoreDynamicLight.preset(core.link, TUNING, "dynamic_light");
        assertWithMessage("the preset that Core gives the module").that(read).isSameInstanceAs(preset);
        DynamicLightRun before = inTheApp(app, preset), after = inTheModule(now, core, read);

        for (int step = 1; !app.over(); step++) {
            app.plays();
            now.plays();
            long w1 = before.step(), w2 = after.step();
            assertWithMessage("the light calls after step " + step).that(now.hal.calls).isEqualTo(app.hal.calls);
            assertWithMessage("the time to step " + (step + 1)).that(w2).isEqualTo(w1);
            app.clock.now += w1;
            now.clock.now += w2;
        }
        assertThat(now.hal.calls.stream().anyMatch(c -> c.startsWith("dim "))).isTrue();
        assertThat(now.hal.calls).contains("back");
        before.stop(true);
        after.stop(true);
        assertWithMessage("the option off").that(now.hal.calls).isEqualTo(app.hal.calls);
    }

    @Test void theLightCallsAreTheRecordedOnes() throws Exception {
        StringBuilder trace = new StringBuilder();
        for (DynamicLight.Preset preset : presets()) {
            Projector p = new Projector();
            DynamicLightRun run = inTheModule(p, new Core(p), preset);
            while (!p.over()) {
                p.plays();
                p.clock.now += run.step();
            }
            run.stop(true);
            trace.append("# preset ").append(preset.name).append('\n').append(String.join("\n", p.hal.calls)).append('\n');
        }
        if ("1".equals(System.getenv("LUMEN_UPDATE"))) Files.writeString(GOLDEN, trace);
        assertThat(trace.toString()).isEqualTo(Files.readString(GOLDEN));
    }

    @Test void coreHoldsTheLightWithinItsLimitsAndGivesItBack() {
        Projector p = new Projector();
        Core core = new Core(p);
        Map<String, Object> up = core.link.call("light.dim", CoreProtocol.KEY_PERMILLE, 5000);
        assertThat(up).containsEntry(CoreProtocol.KEY_CLAMPED, true);
        assertWithMessage("never brighter than the user's light").that(p.hal.last()).isEqualTo("dim 800");

        p.clock.now += 100;
        Map<String, Object> down = core.link.call("light.dim", CoreProtocol.KEY_PERMILLE, -300);
        assertThat(down).containsEntry(CoreProtocol.KEY_CLAMPED, true);
        assertWithMessage("never below the floor").that(p.hal.last()).isEqualTo("dim 0");

        p.clock.now += 10;
        int written = p.hal.calls.size();
        assertThat(core.link.call("light.dim", CoreProtocol.KEY_PERMILLE, 100)).containsEntry(CoreProtocol.KEY_LIMITED, true);
        assertWithMessage("a dim 10 ms later is not written").that(p.hal.calls).hasSize(written);

        core.calls.clientGone(core.module);
        assertWithMessage("the module dies dimmed").that(p.hal.last()).isEqualTo("back");

        p.clock.now += 100;
        core.link.call("light.dim", CoreProtocol.KEY_PERMILLE, 200);
        assertThat(p.hal.last()).isEqualTo("dim 200");
        p.clock.now += 1501;
        core.light.tick();
        assertWithMessage("a module that is silent for 1.5 s while it dims").that(p.hal.last()).isEqualTo("back");
    }

    /**
     * The vendor's dynamic black follows the rule (CoreDynamicLight.DbleHold over DynamicLightRun.active, as the module's service ticks it):
     * off, with this module as Core's owner, while the rule acts; given back at an HDR event, where the user's DBLE works; off again when the
     * HDR ends; given back at the stop.
     */
    @Test void theDynamicBlackOfTheVendorIsOffOnlyWhileTheRuleActs() throws Exception {
        Projector p = new Projector();
        Core core = new Core(p);
        List<String> dble = new ArrayList<>();
        core.caps.put(CoreProtocol.CAP_FRAMES, (verb, args, client) -> "stats".equals(verb) ? Core.numbers(FrameStats.flat(20, 180)) : new HashMap<>());
        core.caps.put(CoreProtocol.CAP_DBLE, (verb, args, client) -> {
            dble.add(verb + (args != null && Integer.valueOf(1).equals(args.get(CoreProtocol.KEY_OWNER)) ? " owner" : ""));
            return new HashMap<>(Map.of(CoreProtocol.KEY_BUSY, false));
        });
        // the session runs, for DynamicLightRun.active, but its own thread stands still: the test makes the steps
        Thread test = Thread.currentThread();
        Status status = new Status(core.link);
        CoreDynamicLight.Frames frames = new CoreDynamicLight.Frames(core.link, TUNING, status);
        DynamicLight rule = new DynamicLight(TUNING, null);
        rule.preset(TUNING.presets.get(1));
        DynamicLightRun run = new DynamicLightRun(rule, new DynamicLightRun.Frames() {
            @Override public boolean open() throws Exception {
                if (Thread.currentThread() != test) Thread.sleep(Long.MAX_VALUE);
                return frames.open();
            }

            @Override public FrameStats next() { return frames.next(); }

            @Override public void close() { frames.close(); }
        }, new CoreDynamicLight.Light(core.link, status, p.clock), new CoreDynamicLight.Journal(), new BlackFrameRun.Clock() {
            @Override public long now() { return p.clock.now; }

            @Override public void sleep(long ms) throws InterruptedException { Thread.sleep(Long.MAX_VALUE); }
        }, line -> { });
        CoreDynamicLight.DbleHold hold = new CoreDynamicLight.DbleHold(core.link);
        run.start();

        steps(5, run, hold, p);
        assertWithMessage("the rule acts: asked for once, renewed once a second at most").that(dble).containsExactly("off owner");
        assertThat(hold.held()).isTrue();

        p.hal.paused = true;
        steps(1, run, hold, p);
        assertWithMessage("an HDR event").that(dble).containsExactly("off owner", "back").inOrder();
        assertThat(hold.held()).isFalse();
        steps(3, run, hold, p);
        assertWithMessage("nothing more while the HDR lasts").that(dble).hasSize(2);

        p.hal.paused = false;
        steps(1, run, hold, p);
        assertWithMessage("the HDR ends").that(dble).containsExactly("off owner", "back", "off owner").inOrder();
        assertThat(hold.held()).isTrue();
        p.clock.now += 1000;
        hold.tick(run.active(), p.clock.now);
        assertWithMessage("the lease renewed after a second").that(dble).hasSize(4);

        run.stop(true);
        hold.tick(run.active(), p.clock.now);
        assertWithMessage("the stop").that(dble.get(dble.size() - 1)).isEqualTo("back");
        assertThat(hold.held()).isFalse();
    }

    private static void steps(int n, DynamicLightRun run, CoreDynamicLight.DbleHold hold, Projector p) {
        for (int k = 0; k < n; k++) {
            p.clock.now += run.step();
            hold.tick(run.active(), p.clock.now);
        }
    }
}
