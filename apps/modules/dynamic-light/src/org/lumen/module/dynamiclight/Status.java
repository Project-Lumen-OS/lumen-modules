// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.dynamiclight;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.lumen.moduleapi.CorePort;
import org.lumen.moduleapi.CoreProtocol;
import org.lumen.moduleapi.ModuleLink;

/**
 * Why Dynamic laser does not move the light now: the module says it under its row and on the picture HUD, so nobody takes a
 * pause for a fault. The rule's frame source and light ({@link CoreDynamicLight}) note here what Core answered them;
 * {@link #look} turns that into one reason. Only for a pause Core is asked more (what it is, once a second at most). A
 * reason counts when it has held for {@link #HOLD_MS} (a black frame, a cut or one late frame is none); that the rule
 * works again counts at once. Plain Java, any thread.
 */
public final class Status {
    /** The reason: its line on the HUD and the text under the row (res/values/strings.xml), null: it works. */
    public enum Why {
        WORKS(null, null),
        HDR("PAUSE HDR", "dl_note_hdr"),
        STEREO("PAUSE 3D", "dl_note_3d"),
        GAME("PAUSE GAME", "dl_note_game"),
        DBLE("PAUSE DBLE", "dl_note_dble"),
        NO_FRAMES("NO FRAMES", "dl_note_frames"),
        BUSY("BUSY", "dl_note_busy"),
        REFUSED("REFUSED", "dl_note_refused"),
        NO_LIGHT("NO LIGHT", "dl_note_none"),
        LOWEST("LOWEST", "dl_note_lowest");

        public final String hud, note;

        Why(String hud, String note) {
            this.hud = hud;
            this.note = note;
        }
    }

    static final long HOLD_MS = 3000L, ASK_MS = 1000L;

    private final ModuleLink link;
    private Boolean able;
    private boolean frames = true, paused;
    private int user = -1;
    private Why write = Why.WORKS, pause = Why.DBLE;
    private long askedAt = Long.MIN_VALUE / 2;
    private Why now = Why.WORKS, seen = Why.WORKS;
    private long seenAt;

    public Status(ModuleLink link) { this.link = link; }

    /** A frame's numbers came or did not. */
    synchronized void frame(boolean came) { frames = came; }

    /** The family said whether the rule must leave the light alone. */
    synchronized void paused(boolean p) {
        paused = p;
        if (p) write = Why.WORKS;                              // what the last write met is over
    }

    /** The user's own light, per mille of the full scale; negative: it cannot be read, so the rule changes nothing. */
    synchronized void user(int permille) {
        if (permille < 0) write = Why.REFUSED;
        else if (user < 0) write = Why.WORKS;
        user = permille;
    }

    /** How the last change of the light went: WORKS, BUSY (another module holds it) or REFUSED. */
    synchronized void write(Why w) { write = w; }

    /** The reason that counts now. */
    public synchronized Why now() { return now; }

    /** One look at {@code ms}, a few times a second: the reason that counts now. */
    public synchronized Why look(long ms) {
        Why w = why(ms);
        if (w != seen) {
            seen = w;
            seenAt = ms;
        }
        if (seen == Why.WORKS || ms - seenAt >= HOLD_MS) now = seen;
        return now;
    }

    private Why why(long ms) {
        if (able == null) able = able();
        if (Boolean.FALSE.equals(able)) return Why.NO_LIGHT;
        if (paused) {                                          // nobody captures a frame now, so the last one says nothing any more
            if (ms - askedAt >= ASK_MS) {
                askedAt = ms;
                pause = pause();
            }
            return pause;
        }
        if (!frames) return Why.NO_FRAMES;
        askedAt = Long.MIN_VALUE / 2;                          // the next pause is asked for at once
        if (write != Why.WORKS) return write;
        return user == 0 ? Why.LOWEST : Why.WORKS;
    }

    /** This unit's Core gives modules the light and the numbers of the frames; null: it does not answer yet. */
    private Boolean able() {
        Map<String, Object> r = link.call(CoreProtocol.OP_CAPS);
        if (!CorePort.ok(r)) return null;
        List<String> names = Arrays.asList(CorePort.texts(r, CoreProtocol.KEY_NAMES));
        return names.contains(CoreProtocol.CAP_LIGHT) && names.contains(CoreProtocol.CAP_FRAMES);
    }

    /**
     * What Core's pause is (light.state says only that there is one): the signal and the 3D mode are read, and what is
     * left is the projector's own dynamic black that the user turned on.
     */
    private Why pause() {
        Map<String, Object> s = link.call(CoreProtocol.CAP_SIGNAL + ".info");
        if (CorePort.i(s, CoreProtocol.KEY_HDR_TYPE, 0) > 0) return Why.HDR;
        if (CorePort.b(s, CoreProtocol.KEY_GAME)) return Why.GAME;
        String mode = CorePort.s(link.call(CoreProtocol.CAP_STEREO + "." + CoreProtocol.STEREO_INFO), CoreProtocol.KEY_VALUE);
        return mode != null && !CoreProtocol.STEREO_OFF.equals(mode) ? Why.STEREO : Why.DBLE;
    }
}
