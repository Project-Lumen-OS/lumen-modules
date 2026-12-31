// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.aipq;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.lumen.core.CoreCalls;
import org.lumen.core.CoreEvents;
import org.lumen.core.LightGovernor;
import org.lumen.module.blackframe.CoreBlackFrame;
import org.lumen.moduleapi.CoreProtocol;
import org.lumen.moduleapi.ModuleLink;

/**
 * The rule as the module runs it (CoreBlackFrame, Lumen Core's "frames.lit" and "light", LightGovernor, the light of the family) makes the same light calls as the rule on that light
 * alone, step by step on one clock, over one played scene: pictures, black frames, noise under and over the allowance, failed captures past the error limit, a retry, a capture that
 * hangs while the light is off. Then what only Core adds: the light comes back when the module dies or falls silent, the user's own light off is left alone, and the fade keeps the
 * user's light.
 */
public final class BlackFrameOnCoreTest {
    /** The light of the family: a list of the calls. */
    static final class Hal implements LightGovernor.Hal {
        final List<String> calls = new ArrayList<>();
        boolean userOff, paused;

        @Override public int user() { calls.add("user"); return 1000; }

        @Override public void dim(int p) { calls.add("dim " + p); }

        @Override public void back() { calls.add("back"); }

        @Override public void off() { calls.add("off"); }

        @Override public void on() { calls.add("on"); }

        @Override public boolean userOff() { return userOff; }

        @Override public String pause() { return paused ? CoreProtocol.LIGHT_HDR : null; }
    }

    static final class Marks implements LightGovernor.Journal {
        final Map<String, Boolean> m = new HashMap<>();

        @Override public boolean owed(String k) { return m.getOrDefault(k, false); }

        @Override public void owe(String k, boolean v) { m.put(k, v); }
    }

    static final class Clock implements BlackFrameRun.Clock {
        long now = 10_000;

        @Override public long now() { return now; }

        @Override public void sleep(long ms) { now += ms; }
    }

    /** The scripted scene: the lit pixels per capture (-1 a failed capture). */
    static List<Integer> scene(BlackFrame.Tuning t) {
        List<Integer> s = new ArrayList<>();
        int P = BlackFrame.PICTURE, allow = t.allowance();
        for (int k = 0; k < 5; k++) s.add(P);
        for (int k = 0; k < 6; k++) s.add(0);                  // black: off after `frames` of them
        for (int k = 0; k < 3; k++) s.add(P);                  // a picture: on at once
        for (int k = 0; k < 2; k++) s.add(0);                  // too short for off
        s.add(P);
        for (int k = 0; k < 8; k++) s.add(allow);              // noise within the allowance is black
        s.add(allow + 1);                                      // over it: a picture
        for (int k = 0; k < 5; k++) s.add(0);
        for (int k = 0; k < t.errors + 1; k++) s.add(-1);      // failed captures: the light back, a retry later
        for (int k = 0; k < 4; k++) s.add(P);
        for (int k = 0; k < 5; k++) s.add(0);                  // off again: then the capture hangs (watchdog)
        return s;
    }

    /** The module on Core with the limits of a projector, over the lit pixels of {@code scene}. */
    private static final class OnCore {
        final Hal hal = new Hal();
        final Clock clock = new Clock();
        final CoreCalls.Caller me = new CoreCalls.Caller(true, false, "uid:10090 blackframe", 10090, "org.lumen.module.blackframe");
        final LightGovernor light = new LightGovernor(hal, new LightGovernor.Limits(0, 1000, 80, 40, 1500, 2000), new Marks(), clock::now, new CoreEvents());
        final CoreCalls core;
        final ModuleLink link;
        final BlackFrameRun run;
        int at;

        OnCore(BlackFrame.Tuning t, List<Integer> scene) {
            Map<String, CoreCalls.Capability> caps = new LinkedHashMap<>();
            caps.put(CoreProtocol.CAP_LIGHT, light);
            caps.put(CoreProtocol.CAP_FRAMES, (verb, args, client) -> {
                Map<String, Object> r = new HashMap<>();
                if ("info".equals(verb) || "close".equals(verb)) return r;
                if (!"lit".equals(verb)) return null;
                int lit = scene.get(Math.min(at++, scene.size() - 1));
                if (lit >= 0) light.renew(client);
                r.put(CoreProtocol.KEY_LIT, lit);
                r.put(CoreProtocol.KEY_USER_OFF, hal.userOff());
                return r;
            });
            core = new CoreCalls(() -> null, () -> "", () -> 0L, caps);
            link = new ModuleLink((op, args) -> core.call(me, op, args));
            CoreBlackFrame.Frames frames = new CoreBlackFrame.Frames(link, t);
            run = new BlackFrameRun(new BlackFrame(t), frames, new CoreBlackFrame.Light(link, frames), new CoreBlackFrame.Owed(), clock, line -> { });
        }
    }

    /** The rule on the light alone, as the projector app had it before it became a module. */
    private static final class Alone {
        final Hal hal = new Hal();
        final Clock clock = new Clock();
        final BlackFrameRun run;
        int at;

        Alone(BlackFrame.Tuning t, List<Integer> scene) {
            run = new BlackFrameRun(new BlackFrame(t), new BlackFrameRun.Frames() {
                @Override public boolean open() { return true; }

                @Override public int next() { return scene.get(Math.min(at++, scene.size() - 1)); }

                @Override public void close() {}
            }, new BlackFrameRun.Light() {
                @Override public void off() { hal.off(); }

                @Override public void on() { hal.on(); }

                @Override public boolean userOff() { return hal.userOff(); }
            }, new BlackFrameRun.Owed() {
                boolean o;

                @Override public boolean owed() { return o; }

                @Override public void owe(boolean v) { o = v; }
            }, clock, line -> { });
        }
    }

    /** The hard switch, which the projector app had. The fade is asked below. */
    private static BlackFrame.Tuning hard() { return BlackFrame.Tuning.parse(List.of("fade_out_ms 0", "fade_in_ms 0"), null); }

    @Test void onCoreTheLightIsSwitchedAsWithoutIt() throws Exception {
        BlackFrame.Tuning t = hard();
        List<Integer> scene = scene(t);
        Alone before = new Alone(t, scene);
        OnCore now = new OnCore(t, scene);
        for (int step = 1; before.at < scene.size(); step++) {
            long wait = before.run.step();
            assertEquals(wait, now.run.step(), "the wait after step " + step);
            assertEquals(before.hal.calls, now.hal.calls, "the light calls after step " + step);
            before.clock.now += wait;
            now.clock.now += wait;
        }
        assertEquals(List.of("off", "on", "off", "on", "off", "on", "off"), now.hal.calls, "off in each black part, on at the picture and when the captures fail");
        // the capture hangs with the light off: the watchdog gives it back once
        before.clock.now += t.staleMs + 1;
        now.clock.now += t.staleMs + 1;
        before.run.watch();
        now.run.watch();
        now.light.tick();
        assertEquals(List.of("off", "on", "off", "on", "off", "on", "off", "on"), now.hal.calls, "the light is on again after the hang");
        assertEquals(before.hal.calls, now.hal.calls, "the hang, with Core and without it");
        before.run.stop(true);
        now.run.stop(true);
        assertEquals(8, before.hal.calls.size(), "switched off with nothing held: nothing sent");
        assertEquals(before.hal.calls, now.hal.calls, "switched off, with Core and without it");
    }

    @Test void theLightComesBackAtOnceWhenTheModuleDies() {
        OnCore u = new OnCore(hard(), List.of(0));
        u.link.call("light.off");
        u.core.clientGone(u.me);                               // the module's process died (its session token)
        assertEquals(List.of("off", "on"), u.hal.calls);
    }

    @Test void theLightComesBackWhenTheModuleFallsSilent() {
        OnCore u = new OnCore(hard(), List.of(0));
        u.link.call("light.off");
        u.clock.now += 1501;
        u.light.tick();
        assertEquals(List.of("off", "on"), u.hal.calls);
    }

    @Test void whileTheUserHasTheScreenOffNothingIsSwitched() {
        OnCore u = new OnCore(hard(), List.of(0));
        u.hal.userOff = true;
        assertEquals(true, u.link.call("light.off").get(CoreProtocol.KEY_USER_OFF));
        assertEquals(List.of(), u.hal.calls);
    }

    /**
     * The fade: the user's light read through Core, the dims under Core's pace and floor, the off at the fade's end, the light on at the first picture and the user's own light given
     * back by Core's "back". While another module holds a dim (Dynamic laser), or in a pause of the family (HDR, 3D, game, the stock DBLE): the hard switch.
     */
    @ParameterizedTest(name = "{0}") @CsvSource(delimiter = ':', value = {
        "free : user, dim 500, dim 250, dim 125, off, on, dim 354, back",
        "busy : user, off, on",
        "paused : off, on"})
    void theLightFadesOnlyWhenItIsFree(String light, String calls) throws Exception {
        int p = BlackFrame.PICTURE;
        List<Integer> scene = List.of(p, 0, 0, 0, 0, 0, 0, 0, p, p, p, p);
        OnCore u = new OnCore(BlackFrame.Tuning.DEFAULT, scene);
        u.hal.paused = light.equals("paused");
        if (light.equals("busy")) {
            u.core.call(new CoreCalls.Caller(true, false, "uid:10091 dynamiclight", 10091, "org.lumen.module.dynamiclight"), "light.dim", new HashMap<>(Map.of(CoreProtocol.KEY_PERMILLE, 700)));
            u.clock.now += 100;
        }
        u.hal.calls.clear();
        while (u.at < scene.size()) {
            u.run.step();
            u.clock.now += 100;                          // a frame per 100 ms: one fade step per frame
        }
        assertEquals(calls, String.join(", ", u.hal.calls));
    }
}
