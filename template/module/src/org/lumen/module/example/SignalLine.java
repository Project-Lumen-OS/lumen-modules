// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.example;

import java.util.Map;

import org.lumen.moduleapi.CorePort;
import org.lumen.moduleapi.CoreProtocol;

/**
 * The rule of a module that runs: once a second it asks Lumen Core which signal is on the screen, and says it under its row in the menu. Plain
 * Java over {@link CorePort}, so its test hands it a Core of its own.
 */
final class SignalLine {
    /** The row that switches it (assets/lumen_module/rows.tsv). */
    static final String ROW = "example_signal";
    static final long STEP_MS = 1_000;

    private final CorePort core;
    /** What stands under the row, null when Core has not taken it. */
    private String said;
    private boolean ended;

    SignalLine(CorePort core) { this.core = core; }

    /** One step. Core hears of the line only when it is another one, or when it did not take the last. */
    void step() { say(line(core.call(CoreProtocol.CAP_SIGNAL + ".info"))); }

    private synchronized void say(String line) {
        if (ended || line.equals(said)) return;
        said = core.setting(CoreProtocol.noteKey(ROW), line) ? line : null;
    }

    /** The row has its own text again. A step that is still at work says nothing after that. */
    synchronized void end() {
        ended = true;
        core.note(ROW, null);
    }

    /** "HDMI 2, 3840 x 2160", or a dash over the apps of the projector and without an answer. What Core does not know is left out, never guessed. */
    static String line(Map<String, Object> signal) {
        int port = CorePort.ok(signal) ? CorePort.i(signal, CoreProtocol.KEY_PORT, 0) : 0;
        if (port == 0) return "-";
        int width = CorePort.i(signal, CoreProtocol.KEY_WIDTH, 0), height = CorePort.i(signal, CoreProtocol.KEY_HEIGHT, 0);
        return "HDMI " + port + (width > 0 && height > 0 ? ", " + width + " x " + height : "");
    }
}
