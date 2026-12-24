// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.picturehud;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.function.LongSupplier;

import org.lumen.moduleapi.CorePort;
import org.lumen.moduleapi.CoreProtocol;

/**
 * Picture HUD's work while Lumen Core runs it (its row on, Android awake): read the signal once a second, the numbers of
 * the frame as Core's analysis feed gives them (four a second, only where the projector has a frame capture) and hand
 * Core the line; Core draws it, answers whether it is seen and how bright the light is now. Everything is read, nothing
 * of the picture or the light is ever written.
 *
 * <ul>
 * <li>A menu over the picture: Core hides the line. Nothing is read then and the feed is let go; Core only hears twice a
 *     second that the module is still there, and says when the menu is gone.</li>
 * <li>The numbers of a frame stay for {@link #FRESH_MS} when no newer frame comes (protected video): then they go and
 *     the rest of the line stays.</li>
 * <li>A capture that gives nothing for {@link #STUCK_MS} though the video is not protected is let go for a moment, so
 *     that it is opened anew.</li>
 * </ul>
 * Plain Java: {@link #step} is the body of the loop and answers how long to wait before the next one.
 */
final class HudLoop {
    static final long SIGNAL_MS = 1000, HIDDEN_MS = 500, RETRY_MS = 1000, FRESH_MS = 2000, STUCK_MS = 5000, REOPEN_MS = 1000;
    /** The pace beside a capture: a little faster than its feed, so the loop soon waits for each frame and shows it at once. */
    static final long PACE_MS = CoreProtocol.CARD_RATE_MS - 20;
    /** {@link #step}'s answer: this Core draws no line for a module, there is nothing to do. */
    static final long STOP = -1;

    private final CorePort core;
    private final LongSupplier clock;
    private boolean started, feed, hidden, feeding;
    private Integer hdrType;
    private int apl = -1, p995 = -1, light = -1, full = -1;
    private long seq = -1, signalAt = Long.MIN_VALUE / 2, feedAt, aliveAt, closedAt = Long.MIN_VALUE / 2;
    private String line = "";

    HudLoop(CorePort core, LongSupplier clock) {
        this.core = core;
        this.clock = clock;
    }

    long step() {
        long began = clock.getAsLong();
        if (!started) {
            Map<String, Object> caps = core.call(CoreProtocol.OP_CAPS, new HashMap<>());
            if (!CorePort.ok(caps)) return RETRY_MS;
            if (!has(caps, CoreProtocol.CAP_HUD, CoreProtocol.HUD_LINE)) return STOP;
            feed = has(caps, CoreProtocol.CAP_FRAMES, CoreProtocol.FRAMES_FEED);
            feedAt = aliveAt = began;
            started = true;
        }
        if (!hidden) {
            if (began - signalAt >= SIGNAL_MS) signal(began);
            if (feed && began - closedAt >= REOPEN_MS) frame();
            line = HudLine.of(hdrType, apl, p995, light, full);
        }
        Map<String, Object> a = new HashMap<>();
        a.put(CoreProtocol.KEY_TEXT, line);
        Map<String, Object> r = core.call(CoreProtocol.CAP_HUD + "." + CoreProtocol.HUD_LINE, a);
        long now = clock.getAsLong();
        if (!CorePort.ok(r) || CorePort.b(r, CoreProtocol.KEY_REFUSED)) {      // Core starts, or another module has the line
            closeFeed();
            return RETRY_MS;
        }
        light = CorePort.i(r, CoreProtocol.KEY_LIGHT, -1);
        full = CorePort.i(r, CoreProtocol.KEY_LIGHT_FULL, -1);
        boolean was = hidden;
        hidden = !CorePort.b(r, CoreProtocol.KEY_SHOWN);
        if (hidden) {
            closeFeed();
            return HIDDEN_MS;
        }
        if (was) feedAt = aliveAt = now;                       // the numbers from before the menu, until the first new ones
        return Math.max(0, began + (feed ? PACE_MS : SIGNAL_MS) - now);
    }

    private void signal(long now) {
        signalAt = now;
        Object t = core.call(CoreProtocol.CAP_SIGNAL + ".info", new HashMap<>()).get(CoreProtocol.KEY_HDR_TYPE);
        hdrType = t instanceof Integer ? (Integer) t : null;
    }

    /** The next frame's numbers; Core waits for it, so the loop runs at the feed's own pace and misses none. */
    private void frame() {
        Map<String, Object> a = new HashMap<>();
        a.put(CoreProtocol.KEY_WANT, new String[] {CoreProtocol.FEED_STATS});
        a.put(CoreProtocol.KEY_AFTER, seq);
        a.put(CoreProtocol.KEY_WAIT_MS, CoreProtocol.FEED_WAIT_MS);
        Map<String, Object> r = core.call(CoreProtocol.CAP_FRAMES + "." + CoreProtocol.FRAMES_FEED, a);
        feeding = true;
        long now = clock.getAsLong();
        if (CorePort.ok(r) && r.get(CoreProtocol.KEY_APL) instanceof Integer && r.get(CoreProtocol.KEY_SEQ) instanceof Long) {
            seq = (Long) r.get(CoreProtocol.KEY_SEQ);
            apl = (Integer) r.get(CoreProtocol.KEY_APL);
            p995 = CorePort.i(r, CoreProtocol.KEY_P995, -1);
            feedAt = aliveAt = now;
            return;
        }
        if (now - feedAt > FRESH_MS) apl = p995 = -1;
        if (CoreProtocol.WHY_SECURE.equals(r.get(CoreProtocol.KEY_REFUSED))) aliveAt = now;      // it works, the film is protected
        if (now - aliveAt > STUCK_MS) {
            closeFeed();
            closedAt = aliveAt = now;
        }
    }

    /** Lets the capture go (it ends with its last client). */
    private void closeFeed() {
        if (!feeding) return;
        feeding = false;
        core.call(CoreProtocol.CAP_FRAMES + ".close", new HashMap<>());
    }

    /** This Core has the capability {@code name} with {@code verb} (caps: names, and their verbs joined by '|'). */
    private static boolean has(Map<String, Object> caps, String name, String verb) {
        String[] names = (String[]) caps.get(CoreProtocol.KEY_NAMES), verbs = (String[]) caps.get(CoreProtocol.KEY_VERBS);
        int i = Arrays.asList(names).indexOf(name);
        return i >= 0 && Arrays.asList(verbs[i].split("\\|")).contains(verb);
    }
}
