// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.soundinfo;

import static com.google.common.truth.Truth.assertThat;

import java.io.ByteArrayOutputStream;

import org.junit.jupiter.api.Test;

/** Dolby Digital Plus (E-AC-3), with Atmos and with more channels in a frame of its own, and Dolby Digital (AC-3). */
class DolbyDigitalTest {
    private static final byte[] ATMOS = Streams.eac3Frame(false, true, Streams.container(Streams.oamd(false), -1), 400);

    private static Eac3.Reader read(double t, byte[]... frames) {
        ByteArrayOutputStream all = new ByteArrayOutputStream();
        for (byte[] f : frames) all.write(f, 0, f.length);
        Eac3.Reader r = new Eac3.Reader();
        r.push(t, all.toByteArray(), 0, all.size());
        return r;
    }

    @Test void aFrameNamesItsKindAndItsRate() {
        Eac3.Frame f = Eac3.header(ATMOS, 0, ATMOS.length);
        assertThat(f.eac3).isTrue();
        assertThat(f.joc).isTrue();
        assertThat(f.samples()).isEqualTo(1536);
        assertThat(f.bitrate).isEqualTo(800L * 8 * 48_000 / 1536);
    }

    @Test void theChannelsOfASecondFrameCountAndEveryFrameHasItsObjects() {
        Eac3.Reader r = read(5.0, ATMOS, Streams.eac3Frame(true, false, null, 100), ATMOS);
        assertThat(r.info.eac3).isTrue();
        assertThat(r.info.joc).isTrue();
        assertThat(r.info.layout()).isEqualTo("7.1");
        assertThat(r.found).hasSize(2);
        assertThat(r.found.get(1).t).isWithin(1e-9).of(5.0 + 1536 / 48_000.0);
    }

    @Test void withoutTheFlagThereIsNoAtmos() {
        Eac3.Reader r = read(0, Streams.eac3Frame(false, false, null, 400));
        assertThat(r.info.joc).isFalse();
        assertThat(r.found).isEmpty();
    }

    @Test void dolbyDigitalIsReadToo() {
        byte[] frame = Streams.ac3Frame();
        Eac3.Frame f = Eac3.header(frame, 0, frame.length);
        assertThat(f.eac3).isFalse();
        assertThat(f.bitrate).isEqualTo(448_000);
        assertThat(f.size).isEqualTo(1792);
        Eac3.Reader r = read(0, frame);
        assertThat(r.info.layout()).isEqualTo("5.1");
        assertThat(r.info.eac3).isFalse();
    }
}
