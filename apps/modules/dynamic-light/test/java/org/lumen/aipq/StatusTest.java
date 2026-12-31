// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.aipq;

import static com.google.common.truth.Truth.assertThat;
import static com.google.common.truth.Truth.assertWithMessage;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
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
 * Dynamic laser that does nothing says why, and one that works does not flash: the module's rule, light and page on Lumen
 * Core (its light with the limits of every projector that has one, its rows and its live line) over a projector whose
 * reason for a pause, frames and light the test plays, and whose answers take a different time in every step.
 */
class StatusTest {
    private static final String PKG = "org.lumen.module.dynamiclight", ROW = "dynamic_light";

    private static final class Unit implements LightGovernor.Hal, BlackFrameRun.Clock {
        final DynamicLight.Tuning t = DynamicLight.Tuning.DEFAULT;
        final Map<String, CoreCalls.Capability> caps = new LinkedHashMap<>();
        final CoreCalls core = new CoreCalls(() -> null, () -> "", () -> 0L, caps);
        final CoreCalls.Caller me = new CoreCalls.Caller(true, false, "dl", 10091, PKG),
                other = new CoreCalls.Caller(true, false, "x", 10092, "org.lumen.module.other");
        final List<String> calls = new ArrayList<>(), light = new ArrayList<>();
        final List<Long> dims = new ArrayList<>();
        final Map<String, String> settings = new HashMap<>();
        final ModuleRows rows;
        final ModuleRowValues values;
        final LightGovernor governor;
        final ModuleLink link = new ModuleLink(this::call);
        final Status status = new Status(link);
        final DynamicLightRun run;
        long now = 100_000, reads;
        int user = 800, luma = 20;
        boolean frames = true, refuses;
        /** What the projector says of its light, a LIGHT_ word of CoreProtocol, null: a module may dim it. */
        String pause;
        Status.Why told;

        Unit() throws Exception {
            rows = ModuleRows.parse(ModuleFiles.text("assets/lumen_module/rows.tsv"));
            ModuleSettings.Store store = new ModuleSettings.Store() {
                @Override public Map<String, String> all(String p) { return new HashMap<>(settings); }

                @Override public boolean put(String p, String k, String v) { settings.put(k, v); return true; }

                @Override public boolean remove(String p, String k) { settings.remove(k); return true; }
            };
            values = new ModuleRowValues(store, p -> rows, (k, v) -> { });
            governor = new LightGovernor(this, new LightGovernor.Limits(0, 1000, 80, 40, 1500, 2000), new LightGovernor.Journal() {
                @Override public boolean owed(String kind) { return false; }

                @Override public void owe(String kind, boolean held) { }
            }, () -> now, new CoreEvents());
            caps.put(CoreProtocol.CAP_LIGHT, governor);
            caps.put(CoreProtocol.CAP_ROWS, values);
            caps.put(CoreProtocol.CAP_SETTINGS, new ModuleSettings(store));
            caps.put(CoreProtocol.CAP_FRAMES, (verb, a, c) -> {
                if (!"stats".equals(verb) || !frames) return new HashMap<>();
                governor.renew(c);
                FrameStats f = FrameStats.flat(luma, 180);
                return new HashMap<>(Map.of(CoreProtocol.KEY_MEAN, f.mean, CoreProtocol.KEY_HIGH, f.high, CoreProtocol.KEY_BOTTOM, f.bottom,
                        CoreProtocol.KEY_HIST, f.hist.clone(), CoreProtocol.KEY_PIXELS, f.pixels));
            });
            DynamicLight rule = new DynamicLight(t, CoreDynamicLight.preset(link, t, ROW));
            run = new DynamicLightRun(rule, new CoreDynamicLight.Frames(link, t, status), new CoreDynamicLight.Light(link, status, this),
                    new CoreDynamicLight.Journal(), this, line -> { });
        }

        private Map<String, Object> call(String op, Map<String, Object> a) {
            calls.add(op);
            return core.call(me, op, a);
        }

        @Override public long now() { return now; }

        @Override public void sleep(long ms) { now += ms; }

        @Override public int user() { return user; }

        @Override public void dim(int p) {
            if (refuses) throw new IllegalStateException("the vendor says no");
            dims.add(now);
            light.add("dim " + p);
        }

        @Override public void back() { light.add("back"); }

        @Override public void off() { light.add("off"); }

        @Override public void on() { light.add("on"); }

        @Override public boolean userOff() { return false; }

        /** The projector's reads for the pause: 5 ms, and 70 in every third step. */
        @Override public String pause() {
            now += ++reads % 3 == 0 ? 70 : 5;
            return pause;
        }

        /** The module works for {@code ms}: its loop, and the service's look at the state four times a second. */
        void run(long ms) {
            long end = now + ms, look = now;
            while (now < end) {
                long began = now, wait = run.step();
                now = Math.max(now, began + wait);                 // the service looks on while the rule waits
                for (; look <= now; look += 250) page(look);
            }
        }

        /** Scenes of another brightness, so that there is something to change. */
        void film(long ms) {
            for (long end = now + ms; now < end; run(250)) luma = luma == 20 ? 90 : 20;
        }

        private void page(long at) {
            Status.Why w = status.look(at);
            if (w == told) return;
            told = w;
            link.note(ROW, w.note);
        }

        /** The line that the menu shows under the row, null: the row's own text. */
        String line() { return values.note(PKG, rows.row(ROW)); }

        long count(String op) { return calls.stream().filter(op::equals).count(); }

        /** What makes the module stand still for this reason, or lets it go on. */
        void meets(Status.Why why, boolean on) {
            switch (why) {
                case HDR -> pause = on ? CoreProtocol.LIGHT_HDR : null;
                case STEREO -> pause = on ? CoreProtocol.LIGHT_3D : null;
                case GAME -> pause = on ? CoreProtocol.LIGHT_GAME : null;
                case BOOST -> pause = on ? CoreProtocol.LIGHT_BOOST : null;
                case IRIS -> pause = on ? CoreProtocol.LIGHT_IRIS : null;
                case DBLE -> pause = on ? CoreProtocol.LIGHT_DBLE : null;
                case OFF -> pause = on ? CoreProtocol.LIGHT_OFF : null;
                case NO_FRAMES -> frames = !on;
                case REFUSED -> refuses = on;
                case LOWEST -> user = on ? 0 : 800;
                case BUSY -> {
                    core.clientGone(on ? me : other);
                    if (!on) return;
                    now += 100;
                    core.call(other, "light.dim", new HashMap<>(Map.of(CoreProtocol.KEY_PERMILLE, 300)));
                }
                default -> throw new IllegalArgumentException(why.name());
            }
        }
    }

    /** A fire in a dark room: the light follows it for a minute, and never jumps back to the user's in between. */
    @Test void aLightThatWorksNeverFlashes() throws Exception {
        Unit u = new Unit();
        for (int k = 0; k < 150; k++) {
            u.luma = k % 2 == 0 ? 14 : 34;
            u.run(400);
        }
        assertWithMessage("the light follows the scene").that(u.dims.size()).isGreaterThan(150);
        assertThat(u.light).doesNotContain("back");
        long closest = Long.MAX_VALUE;
        for (int k = 1; k < u.dims.size(); k++) closest = Math.min(closest, u.dims.get(k) - u.dims.get(k - 1));
        assertWithMessage("ms between two changes, as Core allows").that(closest).isAtLeast(80);
        assertWithMessage("the line of a rule that works").that(u.line()).isNull();
    }

    /** A still picture in the dark: the vendor may send a level of its own meanwhile, so the dim is told to the light again, and Core lets it through. */
    @Test void aDimThatStaysIsToldAgainEverySecond() throws Exception {
        Unit u = new Unit();
        u.run(20_000);
        u.light.clear();
        u.run(10_000);
        assertThat(u.light.size()).isAtLeast(8);
        assertThat(u.light.size()).isAtMost(11);
        assertWithMessage("one level, and never the user's in between").that(u.light.stream().distinct().toList()).hasSize(1);
        assertThat(u.light.get(0)).startsWith("dim ");
    }

    @ParameterizedTest @EnumSource(mode = EnumSource.Mode.EXCLUDE, names = {"WORKS", "NO_LIGHT"})
    void aLightThatStaysSaysWhyUnderItsRow(Status.Why why) throws Exception {
        Unit u = new Unit();
        u.run(5000);
        assertWithMessage("it works at first").that(u.line()).isNull();
        u.meets(why, true);
        u.film(1500);
        assertWithMessage("a moment is no reason").that(u.line()).isNull();
        u.film(6000);
        assertWithMessage("the line under the row").that(u.line()).isEqualTo(why.note);
        assertWithMessage("the reason for the HUD").that(u.status.now()).isEqualTo(why);
        u.meets(why, false);
        u.luma = 60;
        u.run(3500);
        assertWithMessage("over, the row has its own text again").that(u.line()).isNull();
        assertWithMessage("and the light follows the scene again").that(u.light.get(u.light.size() - 1)).startsWith("dim ");
    }

    /** The projector does not answer, or a newer Core has a reason that this version does not know: the module says that the light stays, and names no setting that is not the reason. */
    @ParameterizedTest @ValueSource(strings = {CoreProtocol.LIGHT_UNREAD, "a new one"})
    void aPauseThatNobodyCanNameBlamesNoSetting(String word) throws Exception {
        Unit u = new Unit();
        u.pause = word;
        u.run(4500);
        assertThat(u.line()).isEqualTo(Status.Why.REFUSED.note);
    }

    /** The user closes the iris while Boost is on: the reason under the row is the one of now. */
    @Test void aPauseThatGoesOnForAnotherReasonSaysTheNewOne() throws Exception {
        Unit u = new Unit();
        u.meets(Status.Why.BOOST, true);
        u.run(6000);
        assertThat(u.line()).isEqualTo(Status.Why.BOOST.note);
        u.meets(Status.Why.IRIS, true);
        u.run(6000);
        assertThat(u.line()).isEqualTo(Status.Why.IRIS.note);
    }

    /** A protected video, then a film in HDR: in a pause nobody asks for a frame, so the one that did not come before it is no reason any more. */
    @Test void aPauseIsNamedAfterAVideoThatNobodyMayCapture() throws Exception {
        Unit u = new Unit();
        u.meets(Status.Why.NO_FRAMES, true);
        u.run(6000);
        assertThat(u.status.now()).isEqualTo(Status.Why.NO_FRAMES);
        u.meets(Status.Why.HDR, true);
        u.run(8000);
        assertThat(u.line()).isEqualTo(Status.Why.HDR.note);
        long asked = u.count("frames.stats");
        u.run(5000);
        assertWithMessage("frames that are asked for in a pause").that(u.count("frames.stats")).isEqualTo(asked);
    }

    /** A projector whose Core gives no light or no frames (every family but one): the module says that it can do nothing. */
    @ParameterizedTest @ValueSource(strings = {CoreProtocol.CAP_LIGHT, CoreProtocol.CAP_FRAMES})
    void aProjectorThatGivesNoLightIsTold(String missing) throws Exception {
        Unit u = new Unit();
        u.caps.remove(missing);
        u.run(8000);
        assertThat(u.line()).isEqualTo(Status.Why.NO_LIGHT.note);
    }

    @Test void everyReasonHasItsTextInTheLanguagesOfTheMenu() throws Exception {
        List<Path> languages;
        try (Stream<Path> folders = Files.list(ModuleFiles.of("res"))) {
            languages = folders.toList();
        }
        assertThat(languages).hasSize(18);
        for (Path language : languages) {
            Map<String, String> texts = ModuleFiles.strings("res/" + language.getFileName() + "/strings.xml");
            for (Status.Why why : Status.Why.values()) {
                if (why.note != null) assertWithMessage("%s", language.getFileName()).that(texts).containsKey(why.note);
            }
        }
    }

    @ParameterizedTest @EnumSource(mode = EnumSource.Mode.EXCLUDE, names = "WORKS")
    void theHudTakesEveryReason(Status.Why why) {
        assertThat("DL " + why.hud).isNotEqualTo("DL null");
        assertThat(("DL " + why.hud).length()).isAtMost(CoreProtocol.HUD_FIELD_CHARS);
    }
}
