// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.picturehud;

import static com.google.common.truth.Truth.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.lumen.moduleapi.CoreProtocol;

/** The words of the line. What the projector cannot tell is left out, and what it can tell is never taken for unknown. */
class HudLineTest {
    @Test void allThatIsKnownStandsInOneLine() {
        assertThat(HudLine.of(1, 25, 207, 553, 1000)).isEqualTo("HDR10 | APL 2.5% P99.5 81% | Laser 553/1000 (L=0.55)");
        assertThat(HudLine.of(5, 1000, 255, 1000, 1000).length()).isAtMost(CoreProtocol.HUD_LINE_CHARS);
    }

    @ParameterizedTest @CsvSource({"0,SDR", "1,HDR10", "2,DV", "4,HLG", "5,HDR10+", "6,Vivid"})
    void everySignalHasItsName(int type, String name) { assertThat(HudLine.of(type, -1, -1, -1, 0)).isEqualTo(name); }

    @ParameterizedTest @ValueSource(ints = {3, 7})
    void aSignalWithoutANameIsLeftOut(int type) { assertThat(HudLine.of(type, -1, -1, -1, 0)).isEmpty(); }

    @Test void whatIsNotKnownIsLeftOut() {
        assertThat(HudLine.of(null, -1, -1, -1, 1000)).isEmpty();
        assertThat(HudLine.of(null, 1000, -1, 1000, 1000)).isEqualTo("APL 100.0% | Laser 1000/1000 (L=1.00)");
        assertThat(HudLine.of(null, -1, 255, 5, 0)).isEqualTo("P99.5 100%");
    }

    @Test void aBlackFrameWithTheLightOffIsKnown() { assertThat(HudLine.of(null, 0, 0, 0, 1000)).isEqualTo("APL 0.0% P99.5 0% | Laser 0/1000 (L=0.00)"); }
}
