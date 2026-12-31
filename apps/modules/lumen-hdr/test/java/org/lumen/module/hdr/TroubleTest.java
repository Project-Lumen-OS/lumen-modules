// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.hdr;

import static com.google.common.truth.Truth.assertThat;
import static com.google.common.truth.Truth.assertWithMessage;

import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.lumen.moduleapi.CoreProtocol;
import org.lumen.modules.testkit.ModuleFiles;

/** A tester saw "off" and no reason. Each word that the loader can say has a text about what to do. */
class TroubleTest {
    @ParameterizedTest @CsvSource({"blocked,BLOCKED", "disabled,LOCKED", "loader,NO_ANSWER", "insmod,REFUSED", "busy,REFUSED", "oops,KERNEL_ERROR", "unknown_symbol,KERNEL_ERROR",
            "no_loader,OLD_SYSTEM", "sha,DAMAGED", "param,DAMAGED", "not_ready,NO_CORE", "nobody_knows,OTHER", "'',OTHER"})
    void aReasonLeadsToWhatTheUserCanDo(String reason, Trouble trouble) { assertThat(Trouble.of(reason)).isEqualTo(trouble); }

    /** The words of the loader itself, read out of it: a failure after the files were in has a text of its own, and not the last resort. */
    @Test void everyFailureOfTheRootLoaderIsKnown() {
        String sh = ModuleFiles.read(ModuleFiles.tree("platform/image/lumen_kmod.sh"));
        Set<String> words = new TreeSet<>();
        for (String said : new String[] {"answer failed ([a-z_]+)", "\\) echo ([a-z_]+) ;;", ":-([a-z_]+)\\}\""}) {
            Matcher m = Pattern.compile(said).matcher(sh);
            while (m.find()) words.add(m.group(1));
        }
        words.remove("stage");                                       // no room for a copy of 20 KB: nothing that a user could do
        assertThat(words).containsAtLeast("insmod", "oops", "bug", CoreProtocol.KMOD_PARAM_KEY);
        for (String word : words) assertWithMessage(word).that(Trouble.of(word)).isNotEqualTo(Trouble.OTHER);
    }
}
