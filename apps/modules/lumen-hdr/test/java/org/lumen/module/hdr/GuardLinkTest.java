// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.hdr;

import static com.google.common.truth.Truth.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The two files between the app and the guard that runs as root: what the app wants, and what the guard says it has done. */
class GuardLinkTest {
    @TempDir Path dir;
    private GuardLink link;

    @BeforeEach void aLink() { link = new GuardLink(dir.toFile()); }

    private static String said(String token) { return "guard=1\nwant=200\ntoken=" + token + "\nloaded=1\nenable=1\npanel=2000\nhdr=1\npq=1\nerr=\nend=1\n"; }

    @Test void aRequestIsOneLineWithTheLevelAndItsOwnToken() throws IOException {
        String first = link.request("200");
        assertThat(Files.readString(dir.resolve("want"))).isEqualTo("200 " + first + "\n");
        assertThat(link.wanted()).isEqualTo("200");
        assertThat(link.request("off")).isNotEqualTo(first);
        assertThat(link.wanted()).isEqualTo("off");
    }

    /** The guard writes only into a file that the app has made. */
    @Test void theAppMakesTheFileOfTheAnswer() throws IOException {
        link.request("200");
        assertThat(dir.resolve("state").toFile().length()).isEqualTo(0);
        assertThat(Files.isRegularFile(dir.resolve("state"))).isTrue();
    }

    @Test void aLevelThatNobodyKnowsIsRefused() {
        assertThrows(IllegalArgumentException.class, () -> link.request("999"));
        assertThat(Files.exists(dir.resolve("want"))).isFalse();
    }

    @Test void theAnswerSaysWhatIsOnTheScreen() {
        GuardLink.State s = GuardLink.parse(said("7.1"), 5000);
        assertThat(s.on()).isTrue();
        assertThat(s.panelNits()).isEqualTo(200);
        assertThat(s.hdr10()).isTrue();
        assertThat(s.curveActive()).isTrue();
        assertThat(s.err()).isEmpty();
    }

    @Test void onlyTheWholeAnswerToThisRequestCounts() {
        GuardLink.State s = GuardLink.parse(said("7.1"), 5000);
        assertThat(s.answered("7.1")).isTrue();
        assertThat(s.answered("7.2")).isFalse();
        assertThat(s.answered("")).isFalse();
        assertThat(GuardLink.parse("guard=1\ntoken=7.1\n", 5000).answered("7.1")).isFalse();
    }

    /** The guard ends with the projector, its file does not. */
    @Test void anAnswerFromBeforeTheStartIsNotTrusted() {
        GuardLink.State s = GuardLink.parse(said("7.1"), 5000);
        assertThat(s.thisBoot(4000)).isTrue();
        assertThat(s.thisBoot(6000)).isFalse();
    }
}
