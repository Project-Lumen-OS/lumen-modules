// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.example;

import static com.google.common.truth.Truth.assertThat;
import static com.google.common.truth.Truth.assertWithMessage;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.lumen.moduleapi.ModuleRows;
import org.lumen.modules.testkit.ModuleFiles;

/** The rule of the example module, which is plain Java, and its row in the menu. */
class InfoTest {
    @Test void coresAnswerIsThreeLines() {
        assertThat(Info.lines("XGIMI Z9X", "1.0.10", 9)).asList().containsExactly("Model: XGIMI Z9X", "Lumen OS: 1.0.10", "Lumen Core API: 9").inOrder();
    }

    @Test void whatCoreDoesNotSayIsAQuestionMark() {
        assertThat(Info.lines(null, "", 1)).asList().containsExactly("Model: ?", "Lumen OS: ?", "Lumen Core API: 1").inOrder();
    }

    @Test void anOlderCoreIsToldInOneLine() {
        assertThat(Info.lines("m", "v", 0)).asList().containsExactly("Lumen Core API 0: this module needs 1 or newer");
    }

    /** Only the projector app may open the screen: another app would get what Lumen Core gives this module. */
    @Test void theRowOpensTheScreenAndNobodyElseDoes() throws Exception {
        ModuleRows.Row row = ModuleRows.parse(ModuleFiles.text("assets/lumen_module/rows.tsv")).row("example");
        assertThat(row.section).isEqualTo("developer");
        assertThat(row.title).isEqualTo("example_title");
        assertThat(row.target).isEqualTo(".ExampleActivity");
        Matcher screen = Pattern.compile("<activity[^>]*android:name=\"\\.ExampleActivity\"[^>]*>").matcher(ModuleFiles.text("AndroidManifest.xml"));
        assertWithMessage("the screen is in the manifest").that(screen.find()).isTrue();
        assertThat(screen.group()).contains("android:permission=\"org.lumen.permission.MODULE_HOST\"");
    }
}
