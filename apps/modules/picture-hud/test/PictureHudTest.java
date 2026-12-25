// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.picturehud;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.lumen.core.CoreCalls;
import org.lumen.core.CoreEvents;
import org.lumen.core.CoreSessions;
import org.lumen.core.HudCap;
import org.lumen.core.HudHandover;
import org.lumen.core.ModuleMenuPlan;
import org.lumen.core.ModuleRowValues;
import org.lumen.core.ModuleSettings;
import org.lumen.moduleapi.CorePort;
import org.lumen.moduleapi.CoreProtocol;
import org.lumen.moduleapi.ModuleRows;

/**
 * Picture HUD against Lumen Core itself (CoreCalls and the capability hud) on a projector whose signal, capture and light
 * the test plays: what the line says, that it keeps saying it, what is read and how often, what happens under a menu,
 * with protected video, with a capture that got stuck and with a Lumen Core that has no line for a module.
 */
public final class PictureHudTest {
    private static int checks, bad;

    private static void ok(String what, boolean good) {
        checks++;
        if (good) return;
        bad++;
        System.out.println("FAIL " + what);
    }

    private static void same(String what, Object got, Object want) { ok(what + ": " + got + ", not " + want, want.equals(got)); }

    private static final CoreCalls.Caller HUD = new CoreCalls.Caller(true, false, "hud", 10050, "org.lumen.module.picturehud"),
            LASER = new CoreCalls.Caller(true, false, "dl", 10051, "org.lumen.module.dynamiclight");

    /** A projector: the clock only moves when the module waits, in a call or between two steps. */
    private static final class Unit implements HudCap.Light, HudCap.Sink, CorePort {
        final Map<String, CoreCalls.Capability> caps = new HashMap<>();
        final CoreCalls core = new CoreCalls(() -> null, () -> "", () -> 0L, caps);
        final List<String> drawn = new ArrayList<>(), calls = new ArrayList<>();
        final boolean camera;
        long now = 10_130, frameMs = 250, wait;
        int hdr = 1, light = 553;
        /** "" the capture works; "secure", "no_video": it gives nothing and says so. */
        String refused = "";
        boolean answers = true, rowOn = true, open;
        long openedAt, closedAt;
        /** The first frame of a capture comes no sooner; the last frame's number, and how old one was at most when it was answered. */
        long notBefore, lastSeq = -1, latest;
        java.util.function.BooleanSupplier row = () -> rowOn;
        final HudCap hud = new HudCap(new CoreEvents(), () -> now, c -> row.getAsBoolean(), this, this);
        final HudLoop loop = new HudLoop(this, () -> now);

        Unit(boolean camera) {
            this.camera = camera;
            caps.put(CoreProtocol.CAP_HUD, hud);
            caps.put(CoreProtocol.CAP_SIGNAL, cap("info", (verb, args) -> Map.of(CoreProtocol.KEY_HDR_TYPE, hdr)));
            if (camera) caps.put(CoreProtocol.CAP_FRAMES, cap("info|stats|feed|close", this::frames));
        }

        interface Verb {
            Map<String, Object> call(String verb, Map<String, Object> args);
        }

        static CoreCalls.Capability cap(String verbs, Verb v) {
            return new CoreCalls.Capability() {
                @Override public Map<String, Object> call(String verb, Map<String, Object> args, Object client) { return v.call(verb, args); }

                @Override public String[] verbs() { return verbs.split("\\|"); }
            };
        }

        /** The feed: one frame every {@link #frameMs}, waited for as long as the module allows. */
        private Map<String, Object> frames(String verb, Map<String, Object> args) {
            Map<String, Object> r = new HashMap<>();
            if (verb.equals("close")) {
                open = false;
                closedAt = now;
                return r;
            }
            if (!open) openedAt = now;
            open = true;
            ok("only the numbers are asked for, no thumbnail", Arrays.equals((String[]) args.get(CoreProtocol.KEY_WANT), new String[] {"stats"}));
            long after = (Long) args.get(CoreProtocol.KEY_AFTER), until = now + (Integer) args.get(CoreProtocol.KEY_WAIT_MS);
            ok("the next frame is asked for, never the same again", after == lastSeq);
            long due = Math.max(notBefore, Math.max(now, (after + 1) * frameMs));
            if (!refused.isEmpty() || due > until) {
                now = until;
                if (!refused.isEmpty()) r.put(CoreProtocol.KEY_REFUSED, refused);
                r.put(CoreProtocol.KEY_SEQ, after);
                return r;
            }
            now = due;
            long seq = now / frameMs;
            lastSeq = seq;
            latest = Math.max(latest, now - seq * frameMs);
            r.put(CoreProtocol.KEY_SEQ, seq);
            r.put(CoreProtocol.KEY_APL, (int) (seq % 1000));
            r.put(CoreProtocol.KEY_P995, 207);
            return r;
        }

        @Override public Map<String, Object> call(String op, Map<String, Object> args) {
            calls.add(op);
            return answers ? core.call(HUD, op, args) : new HashMap<>(Map.of(CoreProtocol.KEY_OK, false));
        }

        @Override public int shown() { return light; }

        @Override public int full() { return 1000; }

        @Override public void line(String text) { drawn.add(text == null ? "-" : text); }

        /** The module works for {@code ms}. */
        void run(long ms) {
            long end = now + ms;
            while (now < end) {
                wait = loop.step();
                if (wait == HudLoop.STOP) return;
                now += Math.max(wait, 1);
                hud.tick();                                    // Core's own watch over a module that hangs
            }
        }

        String last() { return drawn.isEmpty() ? "" : drawn.get(drawn.size() - 1); }

        long count(String op) { return calls.stream().filter(op::equals).count(); }

        void forget() {
            calls.clear();
            drawn.clear();
        }
    }

    /**
     * Lumen Core and the module as they stand on a projector: the switch in Core's store, the module bound while it is on
     * (ModuleMenuPlan.runs, the rule of ModuleRuns), its session, its loop. Either side can start again; the store stays.
     */
    private static final class Host {
        static final String PKG = "org.lumen.module.picturehud";
        final Map<String, String> store = new HashMap<>();
        final ModuleRows rows;
        final ModuleRowValues values;
        final boolean camera;
        Unit u;
        HudLoop loop;
        boolean bound;
        /** Runs between Core's look at the row and its taking of the line: the user presses off just then. */
        Runnable meanwhile;

        Host(File module, boolean camera) throws Exception {
            this.camera = camera;
            rows = ModuleRows.parse(read(new File(module, "assets/lumen_module/rows.tsv")));
            values = new ModuleRowValues(new ModuleSettings.Store() {
                @Override public Map<String, String> all(String p) { return new HashMap<>(store); }

                @Override public boolean put(String p, String k, String v) { store.put(k, v); return true; }

                @Override public boolean remove(String p, String k) { return store.remove(k) != null; }
            }, p -> rows, (k, v) -> runs());
            startCore();
        }

        /** Core starts: nothing of the last one is left but its store. */
        void startCore() {
            bound = false;
            u = new Unit(camera);
            u.row = () -> {
                boolean on = bound;
                Runnable r = meanwhile;
                meanwhile = null;
                if (r != null) r.run();
                return on;
            };
            u.caps.put(CoreProtocol.CAP_SESSION, new CoreSessions(new CoreSessions.Deaths() {
                @Override public boolean watch(Object token, Runnable died) { return true; }

                @Override public void unwatch(Object token) { }
            }, u.core::clientGone));
            runs();
        }

        /** What ModuleRuns does after every change of a row. */
        void runs() {
            boolean want = ModuleMenuPlan.runs(List.of(new ModuleMenuPlan.Entry(PKG, 1, rows)), values::get, true).contains(PKG);
            if (want == bound) return;
            bound = want;
            if (want) startModule();
            else u.core.clientGone(HUD);
        }

        void startModule() {
            u.lastSeq = -1;
            loop = new HudLoop((op, args) -> u.call(op, args), () -> u.now);     // the Core of now, also after a new start
            u.core.call(HUD, "session.open", new HashMap<>(Map.of(CoreProtocol.KEY_TOKEN, new Object())));
        }

        /** The module's service is destroyed (ModuleService.onDestroy). */
        void destroyed() { u.core.call(HUD, "session.close", new HashMap<>()); }

        void set(String v) { ok("the row takes " + v, values.set(PKG, rows.row("picture_hud"), v)); }

        void run(long ms) {
            long end = u.now + ms;
            while (u.now < end) {
                u.now += Math.max(1, loop.step());
                u.hud.tick();
            }
        }

        boolean seen() { return !u.last().isEmpty() && !u.last().equals("-"); }
    }

    /** The report: once on, the line stayed after off, until the projector was started again. */
    private static void off(File module) throws Exception {
        for (boolean camera : new boolean[] {true, false}) {
            String on = camera ? "with a capture: " : "without a capture: ";
            Host h = new Host(module, camera);
            ok(on + "off until it is switched on", !h.bound);
            h.set("on");
            h.run(2000);
            ok(on + "the line is there", h.seen());
            h.set("off");
            same(on + "off takes it away at once", h.u.last(), "-");
            h.u.forget();
            h.run(8000);                                       // its loop goes on until Android has ended the service
            ok(on + "and nothing brings it back", h.u.drawn.isEmpty() && !h.u.hud.on());
            h.destroyed();

            h.set("on");
            h.run(1000);
            ok(on + "on again, the line is back", h.seen());
            h.meanwhile = () -> h.set("off");
            h.loop.step();                                     // off in the middle of the module's call
            h.destroyed();
            same(on + "off in the middle of a call: gone as well", h.u.last(), "-");

            h.set("on");
            h.run(1000);
            h.startCore();
            ok(on + "Core starts again: the module runs by itself", h.bound);
            h.run(1000);
            ok(on + "and the line is there", h.seen());
            h.set("off");
            same(on + "off after a new start of Core", h.u.last(), "-");
            HudLoop old = h.loop;
            long seq = h.u.lastSeq;
            h.startCore();
            h.u.lastSeq = seq;
            ok(on + "Core starts again after off: the module does not run", !h.bound);
            h.loop = old;
            h.run(3000);
            ok(on + "and one that still lives draws nothing", h.u.drawn.isEmpty());

            h.set("on");
            h.run(1000);
            h.u.core.clientGone(HUD);                          // its process died: ModuleRuns' kill switch
            same(on + "the module dies: gone", h.u.last(), "-");
            h.startModule();                                   // and Android binds it again
            h.run(1000);
            ok(on + "it starts again: the line is back", h.seen());
            h.set("off");
            same(on + "off after a new start of the module", h.u.last(), "-");
        }
    }

    public static void main(String[] a) throws Exception {
        words();
        theLine();
        aProjectorWithoutACapture();
        underAMenu();
        protectedVideo();
        aCaptureThatGotStuck();
        whenCoreSaysNo();
        off(new File(a[0]));
        rows(new File(a[0]));
        System.out.println((bad == 0 ? "ok   " : "FAIL ") + "PictureHudTest: " + checks + " checks, " + bad + " failed");
        System.exit(bad == 0 ? 0 : 1);
    }

    private static void words() {
        same("the whole line", HudLine.of(1, 25, 207, 553, 1000), "HDR10 | APL 2.5% P99.5 81% | Laser 553/1000 (L=0.55)");
        String[] names = {"SDR", "HDR10", "DV", null, "HLG", "HDR10+", "Vivid", null};
        for (int k = 0; k < names.length; k++) same("signal " + k, HudLine.of(k, -1, -1, -1, 0), names[k] == null ? "" : names[k]);
        same("nothing is known", HudLine.of(null, -1, -1, -1, 1000), "");
        same("a black frame with the light off is no unknown one", HudLine.of(null, 0, 0, 0, 1000), "APL 0.0% P99.5 0% | Laser 0/1000 (L=0.00)");
        same("only the level", HudLine.of(null, 1000, -1, 1000, 1000), "APL 100.0% | Laser 1000/1000 (L=1.00)");
        same("only P99.5", HudLine.of(null, -1, 255, 5, 0), "P99.5 100%");
        ok("the longest line fits", HudLine.of(5, 1000, 255, 1000, 1000).length() <= CoreProtocol.HUD_LINE_CHARS);
    }

    /** The report: a change of the switch did nothing, and the level went after two or three seconds. */
    private static void theLine() {
        Unit u = new Unit(true);
        u.run(1000);
        ok("the line is there as soon as the module runs: " + u.drawn, u.drawn.get(0).startsWith("HDR10 | APL ") && u.drawn.get(0).endsWith(" P99.5 81%"));
        ok("and the light with the next one: " + u.last(), u.last().endsWith(" P99.5 81% | Laser 553/1000 (L=0.55)"));
        u.run(3000);
        u.forget();
        u.latest = 0;
        u.run(180_000);
        ok("the level is in every line of three minutes", u.drawn.stream().allMatch(l -> l.startsWith("HDR10 | APL ") && l.contains("Laser")));
        ok("each frame of the feed is shown: " + u.drawn.size(), u.drawn.size() >= 715 && u.drawn.size() <= 721);
        ok("and as soon as it is there: " + u.latest + " ms", u.latest <= 5);
        ok("the signal is read once a second: " + u.count("signal.info"), u.count("signal.info") >= 140 && u.count("signal.info") <= 180);
        ok("nothing else is asked of Core: " + u.calls.size(), u.calls.size() == u.count("signal.info") + u.count("frames.feed") + u.count("hud.line"));
        ok("nine calls a second at most: " + u.calls.size(), u.calls.size() <= 180 * 9);
        u.hdr = 2;
        u.light = 0;
        u.run(1500);
        ok("a new signal and a new light follow: " + u.last(), u.last().startsWith("DV | ") && u.last().endsWith("Laser 0/1000 (L=0.00)"));
        u.core.call(LASER, "hud.put", new HashMap<>(Map.of(CoreProtocol.KEY_FIELDS, new String[] {"dl=DL 420/1000"})));
        u.run(500);
        ok("the other modules' fields stand behind: " + u.last(), u.last().endsWith(" | DL 420/1000"));
        u.hud.clientGone(HUD);
        same("switched off, the line is gone at once", u.last(), "-");
    }

    private static void aProjectorWithoutACapture() {
        Unit u = new Unit(false);
        u.light = -1;
        u.run(60_000);
        same("only what it can tell", u.drawn, List.of("HDR10"));
        ok("two calls a second at most: " + u.calls.size(), u.calls.size() <= 122);
        ok("no frame is asked for", u.calls.stream().noneMatch(c -> c.startsWith("frames")));
    }

    private static void underAMenu() {
        Unit u = new Unit(true);
        u.run(3000);
        String before = u.last();
        u.hud.setHidden("menu");
        same("a menu hides the line", u.last(), "-");
        u.run(600);
        ok("and lets the capture go", !u.open);
        u.forget();
        u.run(60_000);
        ok("nothing is read under a menu: " + u.calls, u.count("hud.line") == u.calls.size() && u.calls.size() <= 121);
        ok("the line is still the module's", u.hud.on() && u.drawn.isEmpty());
        u.hud.setHidden("");
        same("the menu goes, the line is back at once", u.last().split(" P99")[0].startsWith("HDR10 | APL ") && !before.isEmpty(), true);
        u.notBefore = u.now + 1500;                            // the capture opens anew and its first frame takes a while
        u.run(1500);
        ok("its numbers do not go meanwhile: " + u.drawn, u.drawn.stream().allMatch(l -> l.contains("APL")));
        int n = u.drawn.size();
        u.run(3000);
        ok("and new ones come", u.drawn.size() > n + 5 && u.last().contains("APL"));
    }

    private static void protectedVideo() {
        Unit u = new Unit(true);
        u.run(3000);
        u.refused = "secure";
        u.run(1500);
        ok("a frame that is late takes no number away: " + u.last(), u.last().contains("APL"));
        u.run(1500);
        same("protected video: the rest of the line stays", u.last(), "HDR10 | Laser 553/1000 (L=0.55)");
        u.forget();
        u.run(30_000);
        ok("the capture is left alone, it works", u.count("frames.close") == 0 && u.open);
        u.refused = "";
        u.run(700);
        ok("the film ends, the numbers are back: " + u.last(), u.last().contains("APL"));
    }

    private static void aCaptureThatGotStuck() {
        Unit u = new Unit(true);
        u.run(3000);
        u.refused = "no_video";
        u.run(4500);
        ok("some seconds without a frame are no reason", u.count("frames.close") == 0);
        u.run(1000);
        ok("then the capture is let go", u.count("frames.close") == 1 && !u.open);
        ok("without the numbers of long ago", u.last().equals("HDR10 | Laser 553/1000 (L=0.55)"));
        u.refused = "";
        u.run(2000);
        ok("long enough to end (Core looks every 250 ms), and it is opened anew: " + (u.openedAt - u.closedAt),
                u.open && u.openedAt - u.closedAt >= 1000 && u.last().contains("APL"));
        u.refused = "no_video";
        u.forget();
        u.run(20_000);
        ok("not more often than every five seconds: " + u.count("frames.close"), u.count("frames.close") >= 2 && u.count("frames.close") <= 4);
    }

    private static void whenCoreSaysNo() {
        Unit old = new Unit(true);
        old.caps.put(CoreProtocol.CAP_HUD, Unit.cap("info|put", (verb, args) -> Map.of(CoreProtocol.KEY_ON, true)));
        same("a Lumen Core with a HUD of its own", old.loop.step(), HudLoop.STOP);
        same("is asked for nothing more", old.calls, List.of("caps"));
        same("nor again", old.loop.step(), HudLoop.STOP);
        old.caps.remove(CoreProtocol.CAP_HUD);
        same("nor one without any", old.loop.step(), HudLoop.STOP);

        Unit u = new Unit(true);
        u.answers = false;
        same("Core does not answer yet: again in a second", u.loop.step(), HudLoop.RETRY_MS);
        u.answers = true;
        u.rowOn = false;
        same("Core has not noted the run yet: again in a second", u.loop.step(), HudLoop.RETRY_MS);
        ok("and the capture is not kept open for it", !u.open);
        u.rowOn = true;
        u.run(1000);
        ok("then the line comes", u.last().contains("APL"));
    }

    // ------------------------------------------------------------------ the row and its texts
    private static String read(File f) throws Exception { return new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8); }

    private static void rows(File module) throws Exception {
        ModuleRows rows = ModuleRows.parse(read(new File(module, "assets/lumen_module/rows.tsv")), read(new File(module, "assets/lumen_module/places.tsv")));
        same("one row", rows.rows().size(), 1);
        ModuleRows.Row r = rows.rows().get(0);
        ok("a switch, off until the user turns it on", r.kind == ModuleRows.Kind.TOGGLE && !r.on(r.value(null)) && r.on("on"));
        ok("for the quick menu and a remote key", r.pinnable(ModuleRows.Pin.QUICK) && r.pinnable(ModuleRows.Pin.KEYS));
        ok("the module runs while it is on", r.runs());
        same("it stands where the row of the menu stood", r.beside(), List.of("picture.super_res", "picture.noise"));
        Matcher pkg = Pattern.compile("package=\"([^\"]+)\"").matcher(read(new File(module, "AndroidManifest.xml")));
        Map<String, String> moved = new HashMap<>();
        HudHandover.move(Map.of("on", true), new ModuleSettings.Store() {
            @Override public Map<String, String> all(String p) { return new HashMap<>(); }

            @Override public boolean put(String p, String key, String value) { return moved.put(p + " " + key, value) == null; }

            @Override public boolean remove(String p, String key) { return false; }
        });
        same("Lumen Core hands the old switch to this row", moved, Map.of((pkg.find() ? pkg.group(1) : "") + " " + CoreProtocol.rowKey(r.id), "on"));
        int languages = 0;
        for (File d : new File(module, "res").listFiles()) {
            Matcher t = Pattern.compile("<string name=\"" + r.title + "\">([^<]+)</string>").matcher(read(new File(d, "strings.xml")));
            ok(d.getName() + ": the title of the row", t.find() && !t.group(1).isBlank() && (d.getName().equals("values") || !t.group(1).equals("Picture HUD")));
            languages++;
        }
        same("in as many languages as the menu", languages, 18);
    }
}
