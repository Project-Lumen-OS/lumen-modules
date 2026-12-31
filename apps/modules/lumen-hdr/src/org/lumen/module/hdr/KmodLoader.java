// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.hdr;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import org.lumen.moduleapi.CorePort;
import org.lumen.moduleapi.CoreProtocol;

/**
 * Lumen HDR through Lumen Core's capability kmod (Core API 7): the kernel module is the hub
 * client the vendor module gives (assets/lumen_kmod/kmod.rows and its .ko). Core checks it against this unit's kernel,
 * the image's root loader loads it with the Lumen kernel hub first, sets the parameters this class asks for and loads it
 * again after every power-on until Off. No adb, no root of this app, no debugging setting. Before it asks Core, the unit
 * is checked against the proven sets ({@link Support}) with the probe in this app's
 * own shell: model, kernel, the three vendor display drivers. Off = Core unloads it (the hub puts the vendor curve back
 * byte for byte); removing the module makes Core unload it too.
 *
 * <p>A request to the image's root loader costs Core's whole wait for an answer, 20 s, if the loader misses it. So all parameters
 * go in one request (Core API 15), and only those that change: against the values that the loaded module really has
 * ({@link Live}) and, before a load, against what Core got the last time ({@link Handed}; Core sets that again with the load
 * itself). The curve is then in the picture with the first HDR10 frame: the hub looks at the signal 25 times a second. The
 * screen and the service of this app each have one of these, so what changes something does it one after the other. Plain
 * Java: the host tests run it against a fake Core.
 */
final class KmodLoader {
    /** The kernel module's name in kmod.rows (its .modinfo name). */
    static final String NAME = "lumen_hdr";
    static final String PARAM = CoreProtocol.CAP_KMOD + CoreProtocol.CAPABILITY_SEPARATOR + CoreProtocol.KMOD_PARAM;
    static final String LOAD = CoreProtocol.CAP_KMOD + CoreProtocol.CAPABILITY_SEPARATOR + CoreProtocol.KMOD_LOAD;
    static final String UNLOAD = CoreProtocol.CAP_KMOD + CoreProtocol.CAPABILITY_SEPARATOR + CoreProtocol.KMOD_UNLOAD;
    static final String INFO = CoreProtocol.CAP_KMOD + CoreProtocol.CAPABILITY_SEPARATOR + CoreProtocol.KMOD_INFO;
    /** Core's state of a loaded module and of one the loader blocked after a crash (kmod.info). */
    static final String LOADED = "loaded", BLOCKED = "blocked";
    /** The module's status file (world-readable sysfs; first line "enable N mode N ... hdr10 N ... pq_active N"). */
    static final String STATS = "/sys/kernel/lumen_hdr/stats";
    /** The live value of one of its parameters (world-readable sysfs). */
    static final String LIVE = "/sys/module/" + NAME + "/parameters/";
    /**
     * The levels to choose from: the screen peak in nits that the curve is made for. Fewer nits give brighter middle tones,
     * more are closer to the film. 340 stands for 340.5, the panel value of the projector's own HDR.ini.
     */
    static final String[] LEVELS = {"150", "200", "225", "250", "275", "300", "340", "400"};
    static final String DEFAULT_LEVEL = "340";
    /** The parameter that lets the curve into the picture. At 0 the loaded module passes every picture on as the projector has it. */
    private static final String ENABLE = "enable";
    private static final Object TURN = new Object();

    /** This app's own shell (no root): runs the Support probe. */
    interface Shell {
        String run(String cmd) throws IOException;
    }

    /** The value that the loaded kernel module has for a parameter, null when it cannot be read. */
    interface Live {
        String param(String key);
    }

    /** The parameters that Core has got from this module, as one text the module keeps ("" unknown). */
    interface Handed {
        String get();

        void put(String params);
    }

    /** Why Lumen HDR is not on: the unit (a Support verdict) or Core's reason (a refusal, an error, no answer). */
    static final class Failure extends Exception {
        private static final long serialVersionUID = 1L;
        final Support.Verdict verdict;
        final String reason;

        Failure(Support.Verdict verdict, String reason) {
            super(verdict != null ? verdict.name() : reason);
            this.verdict = verdict;
            this.reason = reason == null ? "" : reason;
        }
    }

    /** What Core says about this module's kernel module now (kmod.info). */
    static final class State {
        final String profile, reason, state, why;
        final boolean on;

        State(String profile, String reason, String state, String why, boolean on) {
            this.profile = profile;
            this.reason = reason;
            this.state = state;
            this.why = why;
            this.on = on;
        }

        boolean loaded() { return LOADED.equals(state); }

        boolean blocked() { return BLOCKED.equals(state); }

        /** Core's word for why it is not on, "" when it is or when nothing speaks against it. */
        String trouble() {
            if (loaded() && on) return "";
            return blocked() ? BLOCKED : !why.isEmpty() ? why : reason;
        }
    }

    /** What the loaded module does now (its stats file): HDR10 on screen, the Lumen curve in force. */
    static final class Now {
        final boolean hdr10, active;

        Now(boolean hdr10, boolean active) {
            this.hdr10 = hdr10;
            this.active = active;
        }
    }

    private final CorePort core;
    private final Support.Table table;
    private final Shell shell;
    private final Live live;
    private final Handed handed;
    Support.Facts facts;

    KmodLoader(CorePort core, Support.Table table, Shell shell, Live live, Handed handed) {
        this.core = core;
        this.table = table;
        this.shell = shell;
        this.live = live;
        this.handed = handed;
    }

    /** {@code level} when it is one of {@link #LEVELS}, else {@link #DEFAULT_LEVEL}. */
    static String level(String level) { return Arrays.asList(LEVELS).contains(level) ? level : DEFAULT_LEVEL; }

    /**
     * The parameters of a level, in the order of kmod.rows (Core sets them after a load in that order: the curve's
     * settings first, enable last): the scene adaptive curve, the screen peak of the level, the stream's MaxCLL /
     * mastering peak capping the scene peak, knee 200 %, knee floor 25 %, end slope 85 %, on.
     */
    static Map<String, String> params(String level) {
        String nits = level(level), n = "340".equals(nits) ? "3405" : nits + "0";      // tenths of a nit
        Map<String, String> p = new LinkedHashMap<>();
        p.put("mode", "3");
        p.put("panel_dnits", n);
        p.put("target_dnits", n);
        p.put("meta_mode", "1");
        p.put("knee_pct", "200");
        p.put("knee_min_pct", "25");
        p.put("end_slope_pct", "85");
        p.put(ENABLE, "1");
        return p;
    }

    /** The unit against the proven sets, without root (the vendor drivers are world-readable files). */
    Support.Match check() throws Failure {
        try {
            facts = Support.parse(shell.run(table.probe));
        } catch (IOException e) {
            throw new Failure(null, "probe: " + e.getMessage());
        }
        return Support.match(table, facts);
    }

    /** Core's kmod.info for this module. */
    State state() {
        Map<String, Object> r = core.call(INFO);
        String profile = str(r, CoreProtocol.KEY_PROFILE), reason = str(r, CoreProtocol.KEY_REASON);
        int k = Arrays.asList(CorePort.texts(r, CoreProtocol.KEY_NAMES)).indexOf(NAME);
        String st = at(CorePort.texts(r, CoreProtocol.KEY_STATES), k), why = at(CorePort.texts(r, CoreProtocol.KEY_REASONS), k);
        if (!CorePort.ok(r)) reason = str(r, CoreProtocol.KEY_ERROR);
        return new State(profile, reason, st, why, CorePort.b(r, CoreProtocol.KEY_ON));
    }

    /**
     * On at a level: the unit checked against the proven sets first (nothing is asked of Core on a unit that fails it), then
     * the parameters that differ from what Core or the loaded kernel module has, and the load when it is not loaded.
     * {@code paused}: the level is for later, a pause ({@link HgigPause}) goes on. Returns Core's state after it.
     */
    State on(String level, boolean paused) throws Failure {
        Support.Match m = check();
        if (m.verdict != Support.Verdict.OK) throw new Failure(m.verdict, "");
        Map<String, String> want = params(level);
        if (paused) want.put(ENABLE, "0");
        synchronized (TURN) {
            return on(want);
        }
    }

    private State on(Map<String, String> want) throws Failure {
        State s = state();
        String before = handed.get();
        handed.put("");                                    // unknown until Core has all of them
        boolean load = !s.loaded() || !s.on;
        if (load) {
            hand(want, parse(before));
            handed.put(text(want));
            refusal(core.call(LOAD), null);
        }
        Map<String, String> now = live(want);
        if (!load || !now.isEmpty()) hand(want, now);      // unreadable right after a load: Core has set them with it
        handed.put(text(want));
        return state();
    }

    /** The curve is out of the picture and the module still loaded: what the module says itself, or what Core got last where it cannot be read. */
    boolean paused() {
        String now = live.param(ENABLE);
        return "0".equals(now != null ? now.trim() : parse(handed.get()).get(ENABLE));
    }

    /** Takes the curve out of the picture, or lets it in again. Core keeps that for the next load too, so a pause has to end with {@code false}. */
    void pause(boolean on) throws Failure {
        String v = on ? "0" : "1";
        synchronized (TURN) {
            Map<String, String> had = parse(handed.get());
            String now = live.param(ENABLE);
            if (v.equals(had.get(ENABLE)) && (now == null || v.equals(now.trim()))) return;
            handed.put("");
            hand(Map.of(ENABLE, v), Map.of());
            had.put(ENABLE, v);
            handed.put(text(had));
        }
    }

    /** Hands Core the parameters that {@code has} does not have at this value, in their order and in one request. */
    private void hand(Map<String, String> want, Map<String, String> has) throws Failure {
        List<String> keys = new ArrayList<>(), values = new ArrayList<>();
        for (Map.Entry<String, String> e : want.entrySet()) {
            if (e.getValue().equals(has.get(e.getKey()))) continue;
            keys.add(e.getKey());
            values.add(e.getValue());
        }
        if (keys.isEmpty()) return;
        refusal(core.call(PARAM, CoreProtocol.KEY_NAME, NAME, CoreProtocol.KEY_KEYS, keys.toArray(new String[0]),
                CoreProtocol.KEY_VALUES, values.toArray(new String[0])), CoreProtocol.KMOD_NOT_LOADED);
    }

    /** The loaded module's own values of the parameters in {@code want}, empty when one cannot be read. */
    private Map<String, String> live(Map<String, String> want) {
        Map<String, String> v = new HashMap<>();
        for (String key : want.keySet()) {
            String x = live.param(key);
            if (x == null) return new HashMap<>();
            v.put(key, x.trim());
        }
        return v;
    }

    private static String text(Map<String, String> params) {
        return params.entrySet().stream().map(e -> e.getKey() + "=" + e.getValue()).collect(Collectors.joining(" "));
    }

    private static Map<String, String> parse(String params) {
        Map<String, String> v = new HashMap<>();
        for (String p : params == null ? new String[0] : params.split(" ")) {
            int eq = p.indexOf('=');
            if (eq > 0) v.put(p.substring(0, eq), p.substring(eq + 1));
        }
        return v;
    }

    /** Off: Core unloads it (and the hub when nothing else needs it) and no longer loads it after a power-on. */
    State off() throws Failure {
        synchronized (TURN) {
            refusal(core.call(UNLOAD), null);
        }
        return state();
    }

    /** A failed call or a refusal (but {@code allowed}) as a Failure. */
    private static void refusal(Map<String, Object> r, String allowed) throws Failure {
        if (!CorePort.ok(r)) throw new Failure(null, str(r, CoreProtocol.KEY_ERROR));
        if (!CorePort.b(r, CoreProtocol.KEY_REFUSED)) return;
        String why = str(r, CoreProtocol.KEY_REASON);
        if (allowed != null && allowed.equals(why)) return;
        throw new Failure(null, why);
    }

    /**
     * The Support verdict a Core reason stands for, for the user's message: the kernel (no profile or build for it, the
     * file does not fit it, no hub of the API), module loading off; null for the others (shown as they are).
     */
    static Support.Verdict verdictOf(String reason) {
        if (reason == null) return null;
        return switch (reason) {
            case CoreProtocol.KMOD_MODULES_DISABLED -> Support.Verdict.MODULES_DISABLED;
            case CoreProtocol.KMOD_NO_PROFILE, CoreProtocol.KMOD_NO_BUILD, CoreProtocol.KMOD_ARCH, CoreProtocol.KMOD_STRUCT_MODULE,
                    CoreProtocol.KMOD_MODULE_LAYOUT, CoreProtocol.KMOD_VERMAGIC, CoreProtocol.KMOD_NO_HUB, CoreProtocol.KMOD_API,
                    CoreProtocol.KMOD_REFERENCE -> Support.Verdict.KERNEL;
            default -> reason.startsWith("hub_") ? Support.Verdict.KERNEL : null;
        };
    }

    /** The stats file's first line read, null when it is not the module's (absent, unreadable, another format). */
    static Now now(String stats) {
        if (stats == null) return null;
        String[] w = stats.split("\n", 2)[0].trim().split(" +");
        Map<String, String> v = new HashMap<>();
        for (int k = 0; k + 1 < w.length; k += 2) v.put(w[k], w[k + 1]);
        if (!v.containsKey("hdr10") || !v.containsKey("pq_active") || !v.containsKey("enable")) return null;
        boolean hdr10 = "1".equals(v.get("hdr10"));
        return new Now(hdr10, hdr10 && "1".equals(v.get("enable")) && "1".equals(v.get("pq_active")));
    }

    /** The entry of a list of Core at {@code k}, "" when it has none. */
    private static String at(String[] list, int k) { return k >= 0 && k < list.length ? Objects.requireNonNullElse(list[k], "") : ""; }

    private static String str(Map<String, Object> r, String k) {
        return Objects.requireNonNullElse(CorePort.s(r, k), "");
    }
}
