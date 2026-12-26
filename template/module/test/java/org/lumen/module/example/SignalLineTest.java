// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.example;

import static com.google.common.truth.Truth.assertThat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.lumen.moduleapi.CorePort;
import org.lumen.moduleapi.CoreProtocol;

/** The rule of the row that runs, over a Lumen Core that the test plays: what it says under its row, and how often. */
class SignalLineTest {
    /** The signal that Core sees, and what the module has told it. */
    private final Map<String, Object> signal = new HashMap<>(Map.of(CoreProtocol.KEY_OK, true));
    private final List<String> lines = new ArrayList<>();
    private final CorePort core = (op, args) -> {
        if (op.equals("settings.put")) lines.add(args.get(CoreProtocol.KEY_KEY) + "=" + args.get(CoreProtocol.KEY_VALUE));
        return op.equals("signal.info") ? signal : Map.of(CoreProtocol.KEY_OK, true);
    };

    private void hdmi(int port, int width, int height) {
        signal.put(CoreProtocol.KEY_PORT, port);
        signal.put(CoreProtocol.KEY_WIDTH, width);
        signal.put(CoreProtocol.KEY_HEIGHT, height);
    }

    @Test void theLineIsTheSignalAndCoreHearsOnlyOfAnotherOne() {
        SignalLine rule = new SignalLine(core);
        hdmi(2, 3840, 2160);
        rule.step();
        rule.step();
        hdmi(1, 1920, 1080);
        rule.step();
        assertThat(lines).containsExactly("note.example_signal=HDMI 2, 3840 x 2160", "note.example_signal=HDMI 1, 1920 x 1080").inOrder();
    }

    @Test void whatNobodyKnowsIsNotSaid() {
        assertThat(SignalLine.line(signal)).isEqualTo("-");              // over the apps of the projector
        hdmi(3, 0, 0);
        assertThat(SignalLine.line(signal)).isEqualTo("HDMI 3");
        signal.put(CoreProtocol.KEY_OK, false);
        assertThat(SignalLine.line(signal)).isEqualTo("-");              // no answer
    }
}
