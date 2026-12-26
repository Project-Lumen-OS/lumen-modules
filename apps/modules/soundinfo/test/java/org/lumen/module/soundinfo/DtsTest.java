// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.soundinfo;

import static com.google.common.truth.Truth.assertThat;

import org.junit.jupiter.api.Test;

/** DTS: its core, and the extension that makes it lossless. */
class DtsTest {
    @Test void theCoreNamesTheTrack() {
        byte[] core = Streams.dtsCore(false);
        Dts.Info i = Dts.read(core, 0, core.length);
        assertThat(i.layout()).isEqualTo("5.1");
        assertThat(i.rate).isEqualTo(48_000);
        assertThat(i.bitrate).isEqualTo(768_000);
        assertThat(i.kind).isEqualTo(Dts.Kind.CORE);
    }

    @Test void theLosslessExtensionMakesItMasterAudio() {
        byte[] both = Streams.dtsCore(true);
        assertThat(Dts.read(both, 0, both.length).kind).isEqualTo(Dts.Kind.MA);
    }

    @Test void whereNoneIsNoneIsFound() { assertThat(Dts.read(new byte[256], 0, 256)).isNull(); }
}
