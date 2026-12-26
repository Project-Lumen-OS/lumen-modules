// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.soundinfo;

import static com.google.common.truth.Truth.assertThat;
import static com.google.common.truth.Truth.assertWithMessage;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

/** The objects of Atmos: where they are in the room (OAMD), and the container that brings them (EMDF). */
class ObjectAudioTest {
    // ------------------------------------------------------------------ OAMD
    @Test void aBedAndAMovingObjectAreRead() {
        Oamd.Frame f = Oamd.read(Streams.oamd(false));
        assertThat(f.objectCount).isEqualTo(5);
        assertWithMessage("of them the bed").that(f.fixedCount).isEqualTo(4);
        assertThat(f.bedLabels).isEqualTo(new int[] {0, 1, 2, 3});
        assertThat(f.bedOn).isEqualTo(new boolean[] {true, true, true, false});
        assertThat(f.bedGain).isEqualTo(new int[] {0, 0, 0, -128});
        assertThat(f.objects).hasLength(1);
        assertWithMessage("in the middle, at the screen wall, under the ceiling, -6 dB").that(f.objects[0]).usingTolerance(1e-6).containsExactly(new float[] {0, 1, 1, -6}).inOrder();
    }

    @Test void aSecondBlockMovesTheObjectByItsDifference() {
        assertThat(Oamd.read(Streams.oamd(true)).objects[0][0]).isWithin(1e-5f).of(2 / 31f);
    }

    @Test void theExtendedElementMakesAPlaceMoreExact() {
        float[] o = Oamd.read(Streams.oamd(true, true)).objects[0];
        assertThat(o[0]).isWithin(1e-5f).of(2 / 31f + 4 / 310f);
        assertThat(o[1]).isWithin(1e-6f).of(1);
    }

    @Test void whatIsNoWholePayloadIsNothing() {
        assertWithMessage("another version").that(Oamd.read(new byte[] {(byte) 0x40, 0, 0, 0})).isNull();
        assertThat(Oamd.read(new byte[0])).isNull();
        assertThat(Oamd.read(Arrays.copyOf(Streams.oamd(false), 6))).isNull();
    }

    // ------------------------------------------------------------------ EMDF
    @Test void aContainerIsFoundAtAnyBit() {
        byte[] c = Streams.container(Streams.oamd(false), 24);
        Streams.W w = new Streams.W();
        w.put(5, 3);                                                // three bits in
        w.put(Emdf.SYNC, 16).put(0xFFFF, 16);                       // a sync that leads nowhere: too long
        w.put(Emdf.SYNC, 16).put(c.length, 16).bytes(c);
        w.put(0, 13);
        byte[] frame = w.done();
        List<Emdf.Payload> found = Emdf.scan(frame, 0, frame.length);
        assertThat(found).hasSize(1);
        assertThat(found.get(0).sampleOffset).isEqualTo(24);
        assertThat(Oamd.read(found.get(0).bytes)).isNotNull();
    }

    @Test void whereNoneIsNoneIsFound() {
        assertThat(Emdf.scan(new byte[64], 0, 64)).isEmpty();
        assertWithMessage("past the end").that(Emdf.scan(new byte[8], 4, 8)).isEmpty();
    }
}
