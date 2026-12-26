// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.mcpcm;

import static com.google.common.truth.Truth.assertThat;
import static com.google.common.truth.Truth.assertWithMessage;
import static org.lumen.module.mcpcm.Pcm.Action.ASK;
import static org.lumen.module.mcpcm.Pcm.Action.BACK;
import static org.lumen.module.mcpcm.Pcm.Action.NONE;
import static org.lumen.module.mcpcm.Pcm.Action.STOP;
import static org.lumen.module.mcpcm.Pcm.Choice.CH_51;
import static org.lumen.module.mcpcm.Pcm.Choice.CH_71;
import static org.lumen.module.mcpcm.Pcm.Choice.OFF;

import org.junit.jupiter.api.Test;
import org.lumen.moduleapi.ModuleRows;
import org.lumen.modules.testkit.ModuleFiles;

/** More than two channels from the HDMI inputs: the one step that follows from the user's choice and from what Core says of the inputs, and the words on the screen. */
class PcmTest {
    /** What Core said last. */
    private final Pcm.State core = new Pcm.State();

    PcmTest() { core.core = core.earc = true; }

    private void holds(int channels) {
        core.held = true;
        core.channels = channels;
    }

    @Test void aChoiceIsStoredByItsNameAndAnUnknownNameIsOff() {
        for (Pcm.Choice c : Pcm.Choice.values()) assertThat(Pcm.Choice.of(c.token)).isEqualTo(c);
        assertThat(Pcm.Choice.of("9.1")).isEqualTo(OFF);
        assertThat(new String[] {OFF.token, CH_51.token, CH_71.token}).isEqualTo(new String[] {"off", "5.1", "7.1"});
        assertThat(new int[] {OFF.channels, CH_51.channels, CH_71.channels}).isEqualTo(new int[] {0, 6, 8});
    }

    @Test void offGivesTheInputsBackAndEnds() {
        assertThat(Pcm.step(OFF, core)).isEqualTo(STOP);
        holds(6);
        assertThat(Pcm.step(OFF, core)).isEqualTo(BACK);
        assertWithMessage("no Core").that(Pcm.step(OFF, new Pcm.State())).isEqualTo(STOP);
    }

    @Test void aChoiceIsAskedForUntilTheInputsHaveIt() {
        assertThat(Pcm.step(CH_51, core)).isEqualTo(ASK);
        holds(6);
        assertThat(Pcm.step(CH_51, core)).isEqualTo(NONE);
        assertWithMessage("another choice").that(Pcm.step(CH_71, core)).isEqualTo(ASK);
    }

    /** Core offers it only through eARC, and takes it back when the eARC goes: it is asked again when it comes. */
    @Test void withoutEarcOrCoreAndWhileAnotherModuleHasItItWaits() {
        core.earc = false;
        assertWithMessage("no eARC").that(Pcm.step(CH_51, core)).isEqualTo(NONE);
        core.earc = true;
        core.busy = true;
        assertWithMessage("another module has the inputs").that(Pcm.step(CH_51, core)).isEqualTo(NONE);
        core.busy = false;
        core.core = false;
        assertWithMessage("no Core").that(Pcm.step(CH_51, core)).isEqualTo(NONE);
    }

    @Test void theScreenSaysWhatIsTheCase() {
        assertThat(Pcm.status(CH_71, core)).isEqualTo(Pcm.Status.NO_EARC);
        core.refused = true;
        assertThat(Pcm.status(CH_71, core)).isEqualTo(Pcm.Status.REFUSED);
        core.refused = core.earc = false;
        assertThat(Pcm.status(CH_71, core)).isEqualTo(Pcm.Status.NO_EARC);
        core.earc = core.busy = true;
        assertThat(Pcm.status(CH_71, core)).isEqualTo(Pcm.Status.BUSY);
        core.busy = false;
        holds(6);
        assertThat(Pcm.status(CH_51, core)).isEqualTo(Pcm.Status.ON);
        assertThat(Pcm.status(OFF, core)).isEqualTo(Pcm.Status.OFF);
        assertThat(Pcm.status(CH_51, new Pcm.State())).isEqualTo(Pcm.Status.NO_CORE);
    }

    /** That only the menu can open the screen is asked of every module (:checks, ModulesTest). */
    @Test void itsRowOnTheSoundPageOpensItsScreen() throws Exception {
        ModuleRows.Row row = ModuleRows.parse(ModuleFiles.text("assets/lumen_module/rows.tsv")).row("mcpcm");
        assertThat(row.section).isEqualTo("sound");
        assertThat(row.title).isEqualTo("mcpcm_name");
        assertThat(row.target).isEqualTo(".SettingsActivity");
    }
}
