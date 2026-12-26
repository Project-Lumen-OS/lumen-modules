// SPDX-License-Identifier: GPL-3.0-only
package org.lumen.module.clipguard;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.lumen.modules.testkit.ModuleFiles;

/** What the screen promises: only a text can say it, and a wrong one sends the user to look for a fault that is none. */
public final class TextsTest {
    private static String text(String folder, String name) { return ModuleFiles.strings("res/" + folder + "/strings.xml").getOrDefault(name, ""); }

    @Test void theHelpSaysThatThePictureStaysAsItIs() {
        String en = text("values", "clipguard_help"), ru = text("values-ru", "clipguard_help");
        assertTrue(en.contains("does not change the picture"), en);
        assertTrue(ru.contains("Картинку он не меняет"), ru);
    }

    @Test void theScreenSaysThatDbleHasToBeOn() {
        String en = text("values", "clipguard_needs");
        assertTrue(en.contains("needs DBLE on"), en);
    }
}
