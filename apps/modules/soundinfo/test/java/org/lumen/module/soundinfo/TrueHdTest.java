// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.soundinfo;

import static com.google.common.truth.Truth.assertThat;
import static com.google.common.truth.Truth.assertWithMessage;

import java.util.Random;

import org.junit.jupiter.api.Test;

/** Dolby TrueHD: what its major sync says of the track, and the walk over its access units, each with the objects of its moment. */
class TrueHdTest {
    private static final byte[] STREAM = Streams.trueHdStream(20);

    private static TrueHd.Reader read(byte[] stream) {
        TrueHd.Reader r = new TrueHd.Reader();
        r.push(10.0, stream, 0, stream.length);
        return r;
    }

    @Test void theMajorSyncNamesTheTrack() {
        TrueHd.Info i = TrueHd.majorSync(Streams.majorSync(true), 0);
        assertThat(i.rate).isEqualTo(48_000);
        assertThat(i.layout()).isEqualTo("7.1");
        assertThat(i.peakBitrate).isEqualTo((1500L * 48_000 + 8) >> 4);
        assertThat(i.atmos).isTrue();
        assertThat(TrueHd.majorSync(Streams.majorSync(false), 0).atmos).isFalse();
        assertThat(TrueHd.majorSyncLength(Streams.majorSync(true), 0)).isEqualTo(28);
    }

    @Test void everyUnitHasItsObjectsAtItsTime() {
        TrueHd.Reader r = read(STREAM);
        assertThat(r.found).hasSize(20);
        assertThat(r.found.get(0).t).isWithin(1e-9).of(10.0);
        assertThat(r.found.get(5).t).isWithin(1e-9).of(10.0 + 5 / 1200.0);
    }

    /** A block of a film ends anywhere. */
    @Test void theStreamMayComeInAnyPieces() {
        TrueHd.Reader r = new TrueHd.Reader();
        int half = STREAM.length / 2 + 3;
        r.push(0, STREAM, 0, 7);
        r.push(0, STREAM, 7, half - 7);
        r.push(0, STREAM, half, STREAM.length - half);
        assertThat(r.found).hasSize(20);
    }

    @Test void whatStandsBeforeTheFirstSyncIsPassedOver() {
        byte[] junk = new byte[333 + STREAM.length];
        new Random(7).nextBytes(junk);
        System.arraycopy(STREAM, 0, junk, 333, STREAM.length);
        assertThat(read(junk).found.size()).isAtLeast(19);
    }

    @Test void aBrokenUnitIsDroppedUntilTheNextMajorSync() {
        byte[] bad = STREAM.clone();
        bad[2] ^= 0x10;
        int found = read(bad).found.size();
        assertWithMessage("of 20 units, the first eight are up to the next sync").that(found).isLessThan(20);
        assertThat(found).isAtLeast(12);
    }
}
