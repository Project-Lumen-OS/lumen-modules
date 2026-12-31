// SPDX-License-Identifier: GPL-3.0-only
package org.lumen.module.clipguard;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.lumen.module.clipguard.Status.Why;

/** What ClipGuard says about itself, over a projector whose menu, films and Dynamic laser the test plays. */
public final class StatusTest {
    private static final class Unit implements Status.Core {
        /** DBLE as the user has it in the picture on screen, null when the menu does not say. */
        Boolean menu = true;
        /** Dynamic laser has DBLE, and the menu shows it off. */
        boolean laser;
        /** A bright scene: the rules of ClipGuard want DBLE off. */
        boolean bright;
        boolean film = true, watched;
        final List<String> news = new ArrayList<>();
        int reads, asked, backs;
        private boolean busy, holds;
        private long now = 1_000_000;
        private final Status status = new Status(this, now);

        @Override public Boolean dble() {
            assertFalse(holds, "the menu says nothing about the user while ClipGuard holds DBLE off");
            reads++;
            return menu == null ? null : menu && !laser;
        }

        @Override public List<String> events() {
            List<String> all = new ArrayList<>(news);
            news.clear();
            return all;
        }

        @Override public boolean dbleOff() {
            asked++;
            busy = laser;
            holds = !laser;
            return holds;
        }

        @Override public void dbleBack() {
            backs++;
            holds = false;
        }

        @Override public boolean busy() { return busy; }

        /** So many seconds pass, with a look in each. */
        Why after(int seconds) {
            Why why = null;
            for (int k = 0; k < seconds; k++) {
                now += 1000;
                if (film) status.frame(now);
                holds = bright && dbleOff();
                why = status.look(now, holds, bright && !holds, watched);
            }
            return why;
        }
    }

    private final Unit u = new Unit();

    @Test void aDbleThatTheUserHasOffIsNamed() {
        u.menu = false;
        assertEquals(Why.DBLE_OFF, u.after(1));
        u.after(200);
        assertEquals(1, u.asked, "only once whether another add-on has it");
        assertEquals(1, u.backs, "what was taken for the question is given back");
        assertEquals(4, u.reads, "the menu once a minute, for something is in the way");
        u.bright = true;
        assertEquals(Why.DBLE_OFF, u.after(20), "holding a DBLE that is off is no work");
    }

    @ParameterizedTest @ValueSource(strings = {"picture.db_page.switch", "picture.dynamic_black"})
    void theChoiceInTheMenuCountsAtOnce(String row) {
        u.bright = true;
        assertEquals(Why.WORKS, u.after(5));
        u.news.add("feature " + row + "=off");
        assertEquals(Why.DBLE_OFF, u.after(1), "also while ClipGuard holds DBLE off");
        u.news.add("feature " + row + "=on");
        assertEquals(Why.WORKS, u.after(1));
        u.news.add("feature picture.dynamic_contrast=off");
        assertEquals(Why.WORKS, u.after(1), "another row");
    }

    @Test void dynamicLaserIsNamedInADarkSceneToo() {
        u.laser = true;
        assertEquals(Why.DYNAMIC_LASER, u.after(1));
        u.laser = false;
        u.watched = true;
        assertEquals(Why.WORKS, u.after(5), "it has let go, and somebody looks");
        u.watched = false;
        u.laser = u.bright = true;
        assertEquals(Why.DYNAMIC_LASER, u.after(1), "a scene in which ClipGuard wants DBLE off");
        u.bright = false;
        assertEquals(Why.DYNAMIC_LASER, u.after(100), "the scene after it");
        u.laser = false;
        u.bright = true;
        assertEquals(Why.WORKS, u.after(1), "ClipGuard has got it");
    }

    @Test void afterDynamicLaserTheUsersOwnOffIsNamed() {
        u.laser = true;
        u.menu = false;
        assertEquals(Why.DYNAMIC_LASER, u.after(1));
        u.laser = false;
        assertEquals(Why.DBLE_OFF, u.after(60));
    }

    @Test void aVideoThatNobodyMayReadIsNamed() {
        u.after(1);
        u.film = false;
        assertEquals(Why.WORKS, u.after(2), "a source that changes has no picture for a moment");
        assertEquals(Why.NO_PICTURE, u.after(1));
        u.film = true;
        assertEquals(Why.WORKS, u.after(1));
    }

    /** Core reads the whole menu for this question, so nobody asks without a reason. */
    @ParameterizedTest @ValueSource(strings = {"source hdmi1", "signal 0:status:1", "picture_mode movie", "stereo sbs"})
    void anotherPictureIsLookedAtOnceItStands(String event) {
        u.after(50);
        assertEquals(1, u.reads);
        u.news.add(event);
        u.menu = false;
        assertEquals(Why.WORKS, u.after(2));
        assertEquals(Why.DBLE_OFF, u.after(1));
        assertEquals(2, u.reads);
        u.bright = true;
        u.news.add(event);
        assertEquals(Why.WORKS, u.after(5), "nobody knows yet what the user has in this one");
        u.bright = false;
        assertEquals(Why.DBLE_OFF, u.after(1), "the hold is over");
        assertEquals(3, u.reads);
    }

    /** Each read of the menu holds up the loop that judges the frames. */
    @Test void aFilmWithDbleOnIsNotHeldUpForAQuestion() {
        assertEquals(Why.WORKS, u.after(3600));
        assertEquals(1, u.reads);
        u.watched = true;
        u.after(10);
        assertEquals(3, u.reads, "somebody looks");
    }

    /** A bright film in another picture mode, in which the user has DBLE off: who opens the screen must not read that ClipGuard works. */
    @Test void whoLooksIsToldInAHoldToo() {
        u.bright = true;
        u.after(5);
        u.news.add("picture_mode movie");
        u.menu = false;
        u.watched = true;
        assertEquals(Why.WORKS, u.after(2), "the picture does not stand yet");
        assertEquals(0, u.reads);
        assertEquals(Why.DBLE_OFF, u.after(1));
        assertTrue(u.holds, "the scene is bright, so it is taken again after the question");
        int backs = u.backs;
        assertEquals(Why.DBLE_OFF, u.after(30));
        assertEquals(backs, u.backs, "one question for a picture");
        u.news.add("picture_mode standard");
        u.menu = true;
        assertEquals(Why.WORKS, u.after(30));
        assertEquals(2, u.reads);
        assertTrue(u.holds);
    }

    @Test void aMenuThatDoesNotAnswerIsAskedAgain() {
        u.menu = null;
        assertEquals(Why.WORKS, u.after(4));
        assertEquals(1, u.reads);
        u.menu = false;
        assertEquals(Why.DBLE_OFF, u.after(2));
    }
}
