// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.soundinfo;

import static com.google.common.truth.Truth.assertThat;
import static com.google.common.truth.Truth.assertWithMessage;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.lumen.scopes.Plot;

/** The drawing of the room with a dot for each object. */
class RoomTest {
    /** Twenty moments: one object goes to the right, one stands still, and one jumps in the 18th and is silent in the 19th. */
    private static List<Window.Moment> moments() {
        List<Window.Moment> all = new ArrayList<>();
        for (int k = 0; k < 20; k++) {
            float[] goes = {-0.5f + k * 0.02f, 0, 0, 0}, stands = {0.5f, 0.5f, 0, 0}, jumps = k == 19 ? null : new float[] {k == 18 ? 0.9f : 0f, 0, 0, 0};
            all.add(new Window.Moment(k * 0.1, new float[][] {goes, stands, jumps}, new float[0]));
        }
        return all;
    }

    /** {x, y, size} of a place on the drawing. */
    private static float[] at(float x, float y, float z) { return Room.project(x, y, z, Room.W, Room.H); }

    @Test void theWallOfTheScreenIsFartherAwayAndTheCeilingAbove() {
        float[] screen = at(0, 1, 0), back = at(0, -1, 0);
        assertThat(screen[2]).isLessThan(back[2]);
        assertThat(screen[1]).isLessThan(back[1]);
        assertThat(at(0, 0, 1)[1]).isLessThan(at(0, 0, 0)[1]);
    }

    @Test void aDotIsAsLargeAsItsSoundAndNeverGoes() {
        assertThat(Room.dotRadius(0, 4)).isWithin(1e-6f).of(4);
        assertThat(Room.dotRadius(Float.NEGATIVE_INFINITY, 4)).isWithin(1e-6f).of(1.4f);
    }

    @Test void onlyWhatMovesHasATrail() {
        Room.Motion[] now = Room.motionAt(moments(), 19);
        assertThat(now[0].moving).isTrue();
        assertThat(now[0].trail.size()).isGreaterThan(2);
        assertThat(now[1].moving).isFalse();
        assertThat(now[1].trail).isEmpty();
        assertWithMessage("a silent one").that(now[2].moving).isFalse();
        assertWithMessage("no moment").that(Room.motionAt(moments(), -1)).isEmpty();
    }

    /** The mixer cut to another scene. */
    @Test void aJumpIsNoMove() { assertThat(Room.motionAt(moments(), 18)[2].moving).isFalse(); }

    @Test void theRoomIsDrawn() {
        Window w = new Window(0, 10);
        w.channels = new String[] {"L", "R"};
        w.places = Room.places(w.channels);
        Plot drawing = Room.draw(w, moments().get(19), Room.motionAt(moments(), 19));
        assertThat(drawing.px).hasLength(Room.W * Room.H);
        int lit = 0;
        for (byte b : drawing.px) if (b != 0) lit++;
        assertThat(lit).isGreaterThan(200);
    }
}
