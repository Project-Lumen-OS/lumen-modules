// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.soundinfo;

import static com.google.common.truth.Truth.assertThat;
import static com.google.common.truth.Truth.assertWithMessage;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** The meters: a level in dB, its bar, and how a bar falls. */
class LevelsTest {
    @Test void aLevelIsItsPowerInDecibels() {
        assertThat(Levels.rmsDb(10, 10)).isWithin(1e-6f).of(0);
        assertThat(Levels.rmsDb(0, 10)).isEqualTo(Levels.SILENT);
        assertWithMessage("no sample at all").that(Levels.rmsDb(1, 0)).isEqualTo(Levels.SILENT);
    }

    @ParameterizedTest @CsvSource({"-6.02,54", "3,60", "-75,0", "-Infinity,0", "NaN,0"})
    void aBarHasSixtySteps(float db, int bar) {
        assertThat(Levels.bar(db)).isEqualTo(bar);
        assertThat(Levels.RANGE_DB).isEqualTo(60);
        assertThat(Levels.bar(Levels.SILENT)).isEqualTo(0);
    }

    @Test void aBarRisesAtOnceAndFallsSlowly() {
        assertThat(Levels.fall(-40f, -3f, 10)).isEqualTo(-3f);
        assertWithMessage("24 dB in a second").that(Levels.fall(-3f, -50f, 500)).isWithin(1e-4f).of(-15f);
        assertWithMessage("not below the new level").that(Levels.fall(-3f, -10f, 5000)).isEqualTo(-10f);
        assertThat(Levels.fall(-50f, Levels.SILENT, 1000)).isEqualTo(Levels.SILENT);
    }
}
