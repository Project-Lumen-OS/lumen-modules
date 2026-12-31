// SPDX-License-Identifier: GPL-3.0-only
// ClipGuard by FenceMan (AVS Forum; github.com/peterbiancardi-fenceman/ClipGuard-Media-Player). This module is a port of
// the DBLE model of ClipGuard (unplugged-VideoRenderer Source/ClipGuard.h, branch clipguard-media-player) for Lumen OS,
// used with his permission under the GNU General Public License version 3 (LICENSE and NOTICE in this folder).
package org.lumen.module.clipguard;

import java.util.List;

/**
 * Whether ClipGuard works now, and if not why: for its screen and for the line of its row. With DBLE off, or while Dynamic laser has it, ClipGuard
 * was on and did nothing, and nobody could see that.
 *
 * <p>Only the menu knows whether the user has DBLE on, and Core reads all of its rows for an answer, on the thread that switches DBLE too, while
 * ClipGuard's loop waits and judges no frame. So it is asked at the start, {@link #SETTLE_MS} after something that may have put another picture on
 * screen, and every {@link #WATCHED_MS} while somebody looks at ClipGuard's screen. Without that the clock asks only while there is something in the
 * way, every {@link #READ_MS}: a film with DBLE on is left alone. What the user sets in the menu comes as an event. While ClipGuard itself holds DBLE
 * off the row says nothing about the user, so nobody asks. Only for somebody who looks, and once for a picture, ClipGuard lets go for the question.
 * DBLE can also read off because Dynamic laser has it: Core refuses it to ClipGuard then.
 * Plain Java, one thread.
 */
final class Status {
    enum Why {
        WORKS,
        /** The user has DBLE off in the picture on screen: there is nothing to switch. */
        DBLE_OFF,
        /** Dynamic laser holds DBLE off, and Core gives it to nobody else. */
        DYNAMIC_LASER,
        /** No new frame for {@link #BLIND_MS}: a protected video, or the capture does not answer. */
        NO_PICTURE
    }

    /** What it asks of Lumen Core (CoreLink). */
    interface Core {
        /** The DBLE switch in the menu of the projector, null when Core does not say. */
        Boolean dble();

        /** What has happened on the projector since the last question, each as {@code NAME VALUE}. */
        List<String> events();

        boolean dbleOff();

        void dbleBack();

        /** The last {@link #dbleOff} was refused, because another add-on has DBLE. */
        boolean busy();
    }

    /** The switch by its two names in the menu: on its own page, and the one row of an older firmware. */
    static final List<String> DBLE_ROWS = List.of("picture.db_page.switch", "picture.dynamic_black");
    /** The events after which another picture may be on screen, with a DBLE of its own. */
    private static final List<String> OTHER_PICTURE = List.of("source", "signal", "picture_mode", "stereo");
    static final long BLIND_MS = 3000L, SETTLE_MS = 2000L, WATCHED_MS = 5000L, READ_MS = 60_000L;
    private static final long NEVER = Long.MAX_VALUE;

    private final Core core;
    /** DBLE as the user has it, null while that is not known. */
    private Boolean dble;
    private boolean laser;
    private long frameAt, readAt, again = NEVER;

    Status(Core core, long now) {
        this.core = core;
        frameAt = now;
        readAt = now - READ_MS;
    }

    /** A new frame has come. */
    void frame(long now) { frameAt = now; }

    /**
     * One look, about once a second. {@code holds}: ClipGuard holds DBLE off now; {@code refused}: it wants to, and Core did not do it;
     * {@code watched}: somebody looks at its screen.
     */
    Why look(long now, boolean holds, boolean refused, boolean watched) {
        for (String event : core.events()) hear(event, now);
        if (refused && core.busy()) {
            laser = true;
        } else if (holds) {
            laser = false;
            if (again != NEVER) dble = null;                   // another picture: what he has there is seen after the hold
            if (watched && dble == null && (again == NEVER || now >= again)) {
                core.dbleBack();
                read(now);
                core.dbleOff();
            }
        } else if (now >= again || now - readAt >= (watched ? WATCHED_MS : free() ? NEVER : READ_MS)) {
            read(now);
        }
        if (laser) return Why.DYNAMIC_LASER;
        if (Boolean.FALSE.equals(dble)) return Why.DBLE_OFF;
        return now - frameAt >= BLIND_MS ? Why.NO_PICTURE : Why.WORKS;
    }

    /** Nothing is in the way of ClipGuard, as far as it knows. */
    private boolean free() { return !laser && Boolean.TRUE.equals(dble); }

    private void hear(String event, long now) {
        for (String row : DBLE_ROWS) {
            if (!event.startsWith("feature " + row + "=")) continue;
            dble = event.endsWith("=on");
            laser = false;
            readAt = now;
            again = NEVER;
        }
        if (OTHER_PICTURE.contains(event.split(" ", 2)[0])) again = now + SETTLE_MS;
    }

    private void read(long now) {
        Boolean on = core.dble();
        readAt = now;
        again = on == null ? now + WATCHED_MS : NEVER;
        if (on == null) return;
        // off for the user or for Dynamic laser? Asked once: a DBLE that is off is not switched by the question
        if (on) laser = false;
        else if (laser || !Boolean.FALSE.equals(dble)) laser = taken();
        dble = laser ? null : on;
    }

    /** Another add-on has DBLE now. */
    private boolean taken() {
        if (core.dbleOff()) core.dbleBack();
        return core.busy();
    }
}
