// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.aipq;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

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

/**
 * Dynamic laser that does nothing says why, and one that works does not flash: the module's rule, light and page on Lumen
 * Core (its light with the limits of every projector that has one, its rows and its live line) over a projector whose
 * signal, 3D mode, frames and light the test plays, and whose answers take a different time in every step.
 */
public final class StatusTest {
    private static int checks, bad;

    private static void ok(String what, boolean good) {
        checks++;
        if (good) return;
        bad++;
        System.out.println("FAIL " + what);
    }

    private static void same(String what, Object got, Object want) { ok(what + ": " + got + ", not " + want, String.valueOf(want).equals(String.valueOf(got))); }

    private static final String PKG = "org.lumen.module.dynamiclight";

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
        int user = 800, hdr, luma = 20;
        boolean game, dble, frames = true, refuses;
        String stereo = "off";
        Status.Why told;

        Unit(File module) throws Exception {
            rows = ModuleRows.parse(read(new File(module, "assets/lumen_module/rows.tsv")));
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
            caps.put(CoreProtocol.CAP_SIGNAL, (verb, a, c) -> new HashMap<>(Map.of(CoreProtocol.KEY_HDR_TYPE, hdr, CoreProtocol.KEY_GAME, game)));
            caps.put(CoreProtocol.CAP_STEREO, (verb, a, c) -> new HashMap<>(Map.of(CoreProtocol.KEY_VALUE, stereo)));
            caps.put(CoreProtocol.CAP_FRAMES, (verb, a, c) -> {
                Map<String, Object> r = new HashMap<>();
                if (!"stats".equals(verb) || !frames) return r;
                governor.renew(c);
                FrameStats f = FrameStats.flat(luma, 180);
                r.put(CoreProtocol.KEY_MEAN, f.mean);
                r.put(CoreProtocol.KEY_HIGH, f.high);
                r.put(CoreProtocol.KEY_BOTTOM, f.bottom);
                r.put(CoreProtocol.KEY_HIST, f.hist.clone());
                r.put(CoreProtocol.KEY_PIXELS, f.pixels);
                return r;
            });
            DynamicLight rule = new DynamicLight(t, CoreDynamicLight.preset(link, t, "dynamic_light"));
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
        @Override public boolean paused() {
            now += ++reads % 3 == 0 ? 70 : 5;
            return hdr != 0 || game || dble || !stereo.equals("off");
        }

        /** The module works for {@code ms}: its loop, and the service's look at the state four times a second. */
        void run(long ms) throws Exception {
            long end = now + ms, look = now;
            while (now < end) {
                long began = now, wait = run.step();
                for (; look <= now; look += 250) page(look);
                now = Math.max(now, began + wait);
            }
        }

        private void page(long at) {
            Status.Why w = status.look(at);
            if (w == told) return;
            told = w;
            CoreDynamicLight.note(link, "dynamic_light", w.note);
        }

        /** The line that the menu shows under the row, null: the row's own text. */
        String line() { return values.note(PKG, rows.row("dynamic_light")); }

        long count(String op) { return calls.stream().filter(op::equals).count(); }
    }

    public static void main(String[] a) throws Exception {
        File module = new File(a[0]);
        noFlash(module);
        reasons(module);
        otherProjectors(module);
        texts(module);
        System.out.println((bad == 0 ? "ok   " : "FAIL ") + "StatusTest: " + checks + " checks, " + bad + " failed");
        System.exit(bad == 0 ? 0 : 1);
    }

    /** A fire in a dark room: the light follows it for a minute, and never jumps back to the user's in between. */
    private static void noFlash(File module) throws Exception {
        Unit u = new Unit(module);
        for (int k = 0; k < 150; k++) {
            u.luma = k % 2 == 0 ? 14 : 34;
            u.run(400);
        }
        ok("the light follows the scene: " + u.dims.size() + " changes", u.dims.size() > 150);
        ok("it is never given back while the rule works", !u.light.contains("back"));
        long closest = Long.MAX_VALUE;
        for (int k = 1; k < u.dims.size(); k++) closest = Math.min(closest, u.dims.get(k) - u.dims.get(k - 1));
        ok("two changes are never closer than Core allows: " + closest, closest >= 80);
        same("a rule that works says nothing", u.line(), null);
        ok("and asks for no reason", u.count("signal.info") == 0 && u.count("stereo.info") == 0);
    }

    /** Scenes of another brightness, so that there is something to change. */
    private static void film(Unit u, long ms) throws Exception {
        for (long end = u.now + ms; u.now < end; u.run(250)) u.luma = u.luma == 20 ? 90 : 20;
    }

    interface Set {
        void set(Unit u, boolean on);
    }

    private static void reasons(File module) throws Exception {
        Map<Status.Why, Set> all = new LinkedHashMap<>();
        all.put(Status.Why.HDR, (u, on) -> u.hdr = on ? 1 : 0);
        all.put(Status.Why.GAME, (u, on) -> u.game = on);
        all.put(Status.Why.STEREO, (u, on) -> u.stereo = on ? "sbs" : "off");
        all.put(Status.Why.DBLE, (u, on) -> u.dble = on);
        all.put(Status.Why.NO_FRAMES, (u, on) -> u.frames = !on);
        all.put(Status.Why.REFUSED, (u, on) -> u.refuses = on);
        all.put(Status.Why.LOWEST, (u, on) -> u.user = on ? 0 : 800);
        all.put(Status.Why.BUSY, (u, on) -> {
            if (!on) {
                u.core.clientGone(u.other);
                return;
            }
            u.core.clientGone(u.me);
            u.now += 100;
            u.core.call(u.other, "light.dim", new HashMap<>(Map.of(CoreProtocol.KEY_PERMILLE, 300)));
        });
        for (Map.Entry<Status.Why, Set> e : all.entrySet()) {
            Status.Why w = e.getKey();
            Unit u = new Unit(module);
            u.run(5000);
            same(w + ": it works at first", u.line(), null);
            u.calls.clear();
            e.getValue().set(u, true);
            film(u, 1500);
            same(w + ": a moment is no reason", u.line(), null);
            film(u, 6000);
            same(w + ": then the row says why", u.line(), w.note);
            same(w + ": and the HUD", u.status.now(), w);
            ok(w + ": the reason is asked for once a second at most: " + u.count("signal.info"), u.count("signal.info") <= 9);
            e.getValue().set(u, false);
            u.luma = 60;
            u.run(3500);
            same(w + ": over, the row has its own text again", u.line(), null);
            ok(w + ": and the light follows the scene again", u.light.get(u.light.size() - 1).startsWith("dim "));
        }
        for (int kind : new int[] {1, 2, 4, 5, 6}) {
            Unit u = new Unit(module);
            u.hdr = kind;
            u.run(4500);
            same("every kind of HDR, " + kind, u.status.now(), Status.Why.HDR);
        }
    }

    /** A projector whose Core gives no light or no frames (every family but one): the module says that it can do nothing. */
    private static void otherProjectors(File module) throws Exception {
        for (String missing : new String[] {CoreProtocol.CAP_LIGHT, CoreProtocol.CAP_FRAMES}) {
            Unit u = new Unit(module);
            u.caps.remove(missing);
            u.run(8000);
            same("without " + missing, u.line(), Status.Why.NO_LIGHT.note);
        }
    }

    private static String read(File f) throws Exception { return new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8); }

    private static void texts(File module) throws Exception {
        int languages = 0;
        for (File d : new File(module, "res").listFiles()) {
            String s = read(new File(d, "strings.xml"));
            for (Status.Why w : Status.Why.values()) ok(d.getName() + " " + w, w.note == null || s.contains("<string name=\"" + w.note + "\">"));
            languages++;
        }
        same("in as many languages as the menu", languages, 18);
        for (Status.Why w : Status.Why.values()) {
            ok("the HUD takes " + w, w.hud == null || ("DL " + w.hud).length() <= CoreProtocol.HUD_FIELD_CHARS);
        }
    }
}
