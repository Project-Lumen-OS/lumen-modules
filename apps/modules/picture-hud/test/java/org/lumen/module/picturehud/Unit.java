// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.picturehud;

import static com.google.common.truth.Truth.assertThat;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

import org.lumen.core.CoreCalls;
import org.lumen.core.CoreEvents;
import org.lumen.core.HudCap;
import org.lumen.moduleapi.CorePort;
import org.lumen.moduleapi.CoreProtocol;

/** Lumen Core itself (CoreCalls and the capability hud) on a projector whose signal, capture and light the test plays. The clock only moves when the module waits, in a call or between two steps. */
final class Unit implements HudCap.Light, HudCap.Sink, CorePort {
    static final CoreCalls.Caller HUD = new CoreCalls.Caller(true, false, "hud", 10050, "org.lumen.module.picturehud"),
            LASER = new CoreCalls.Caller(true, false, "dl", 10051, "org.lumen.module.dynamiclight");
    /** The capture gives a frame this often. */
    private static final long FRAME_MS = 250;

    final Map<String, CoreCalls.Capability> caps = new HashMap<>();
    final CoreCalls core = new CoreCalls(() -> null, () -> "", () -> 0L, caps);
    /** What stood on the screen, "-" for no line, and what the module has asked of Core. */
    final List<String> drawn = new ArrayList<>(), calls = new ArrayList<>();
    long now = 10_130;
    int hdr = 1, light = 553;
    boolean answers = true, rowOn = true;
    BooleanSupplier row = () -> rowOn;
    final HudCap hud = new HudCap(new CoreEvents(), () -> now, c -> row.getAsBoolean(), this, this);
    final HudLoop loop = new HudLoop(this, () -> now);

    /** The capture: "" it works, "secure" or "no_video" it gives nothing and says so. */
    String refused = "";
    boolean open;
    long openedAt, closedAt;
    /** The first frame comes no sooner; the number of the last one; and how old one was at most when it was answered. */
    long notBefore, lastSeq = -1, latest;
    private final List<String> wrong = new ArrayList<>();

    Unit(boolean camera) {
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

    /** The feed waits for the next frame as long as the module allows. */
    private Map<String, Object> frames(String verb, Map<String, Object> args) {
        Map<String, Object> r = new HashMap<>();
        if (verb.equals("close")) {
            open = false;
            closedAt = now;
            return r;
        }
        if (!open) openedAt = now;
        open = true;
        if (!Arrays.equals((String[]) args.get(CoreProtocol.KEY_WANT), new String[] {"stats"})) wrong.add("more than the numbers is asked for");
        long after = (Long) args.get(CoreProtocol.KEY_AFTER), until = now + (Integer) args.get(CoreProtocol.KEY_WAIT_MS);
        if (after != lastSeq) wrong.add("the frame after " + after + " is asked for, the last one was " + lastSeq);
        long due = Math.max(notBefore, Math.max(now, (after + 1) * FRAME_MS));
        if (!refused.isEmpty() || due > until) {
            now = until;
            if (!refused.isEmpty()) r.put(CoreProtocol.KEY_REFUSED, refused);
            r.put(CoreProtocol.KEY_SEQ, after);
            return r;
        }
        now = due;
        lastSeq = now / FRAME_MS;
        latest = Math.max(latest, now - lastSeq * FRAME_MS);
        r.put(CoreProtocol.KEY_SEQ, lastSeq);
        r.put(CoreProtocol.KEY_APL, (int) (lastSeq % 1000));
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
    void run(long ms) { run(loop, ms); }

    void run(HudLoop loop, long ms) {
        for (long end = now + ms; now < end; hud.tick()) {              // the tick: Core's own watch over a module that hangs
            long wait = loop.step();
            if (wait == HudLoop.STOP) break;
            now += Math.max(wait, 1);
        }
        assertThat(wrong).isEmpty();
    }

    String last() { return drawn.isEmpty() ? "" : drawn.get(drawn.size() - 1); }

    long count(String op) { return calls.stream().filter(op::equals).count(); }

    void forget() {
        calls.clear();
        drawn.clear();
    }
}
