// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.autocolorspace;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.lumen.moduleapi.ModuleRows;
import org.lumen.modules.testkit.ModuleFiles;

/** The module's two rows as the menu reads them, and its texts in every language of the menu. */
public final class RowsAndTextsTest {
    @Test void theRowsAreASwitchThatIsOffAndAChoiceForEachInput() throws Exception {
        ModuleRows rows = ModuleRows.parse(ModuleFiles.text("assets/lumen_module/rows.tsv"), ModuleFiles.text("assets/lumen_module/places.tsv"));
        ModuleRows.Row sw = rows.row("autocs"), in = rows.row("autocs_input");
        assertTrue(sw != null && sw.kind == ModuleRows.Kind.TOGGLE
                && sw.runs() && "off".equals(sw.byDefault()), "rows: the switch is a toggle, OFF by default, and runs the service");
        assertTrue(in != null && in.kind == ModuleRows.Kind.CHOICE && in.tokens().equals(Arrays.asList(AutoColorSpace.CHOICES))
                        && "auto".equals(in.byDefault()), "rows: the input row is a choice of exactly the five choices, Auto by default");
        assertTrue(in.runs() && in.tokens().stream().allMatch(in::on), "rows: the row of the input is never off and runs the service: what Auto replaced is given back with the switch off");
        assertTrue(sw.pinnable(ModuleRows.Pin.QUICK), "rows: the switch can go on the quick menu");
        assertTrue(sw.beside().contains("picture.gamut") && in.beside().contains("picture.gamut")
                && rows.placesError() == null, "places: both beside the stock colour space row");
    }

    @Test void everyLanguageOfTheMenuHasEveryText() throws Exception {
        Set<String> english = ModuleFiles.strings("res/values/strings.xml").keySet();
        assertEquals(Set.of("acs_name", "acs_note", "acs_in_name", "acs_in_note", "acs_in_auto", "acs_in_native", "acs_fix_bt2020", "acs_fix_p3", "acs_fix_bt709", "acs_pick"), english, "the texts that the rows and the line name");
        try (Stream<Path> folders = Files.list(ModuleFiles.tree("apps/core/lumen-common-strings/res"))) {
            for (String values : folders.map(p -> p.getFileName().toString()).toList()) {
                Map<String, String> texts = ModuleFiles.strings("res/" + values + "/strings.xml");
                assertEquals(english, texts.keySet(), values);
                assertTrue(texts.get("acs_pick").contains("%s"), values + ": the line keeps the place of the colour space");
                for (String text : texts.values()) assertFalse(text.contains("\""), values + ": Android takes a double quote out of a text: " + text);
            }
        }
    }

    @Test void noTextIsOneThatTheMenuHasAlready() {
        for (String text : ModuleFiles.strings("res/values/strings.xml").values()) assertFalse(Set.of("Auto", "Native", "BT.2020", "BT.709", "DCI-P3").contains(text), text);
    }
}
