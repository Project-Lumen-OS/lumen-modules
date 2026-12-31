// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.systemmonitor;

import static com.google.common.truth.Truth.assertThat;
import static com.google.common.truth.Truth.assertWithMessage;

import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.lumen.moduleapi.CorePort;
import org.lumen.moduleapi.CoreProtocol;
import org.lumen.modules.testkit.ModuleFiles;

/** The card in every language: Core takes at most 32 characters for the title and 48 for a line, and a line that is cut has lost its last number. */
class MonitorCardTest {
    private static final Map<String, Object> MOST = Map.ofEntries(Map.entry(CoreProtocol.KEY_CPU, 100), Map.entry(CoreProtocol.KEY_CORE, 100), Map.entry(CoreProtocol.KEY_TEMP_SOC, 100),
            Map.entry(CoreProtocol.KEY_MEM_TOTAL, 7_900), Map.entry(CoreProtocol.KEY_MEM_FREE, 3_950), Map.entry(CoreProtocol.KEY_SWAP_TOTAL, 3_950), Map.entry(CoreProtocol.KEY_SWAP_FREE, 0),
            Map.entry(CoreProtocol.KEY_DISK_WAIT, 100), Map.entry(CoreProtocol.KEY_NET_DOWN, 999_000), Map.entry(CoreProtocol.KEY_NET_UP, 999_000));
    private static final Map<String, Object> APPS = Map.of(CoreProtocol.KEY_CPU_APPS, new String[] {"Lumen Play", "", "Lampa"}, CoreProtocol.KEY_CPU_SHARES, new int[] {41, 12, 5},
            CoreProtocol.KEY_MEM_APPS, new String[] {"A name that is longer than its place", "Lampa", "Lumen Home"}, CoreProtocol.KEY_MEM_SIZES, new int[] {1_512, 310, 210});

    private static Past past(Map<String, Object> load) {
        Past p = new Past();
        p.add(0, load);
        return p;
    }

    private static Map<String, Object> with(String key, Object value) {
        Map<String, Object> m = new HashMap<>(MOST);
        m.put(CoreProtocol.KEY_CPU, 10);
        m.put(CoreProtocol.KEY_CORE, 10);
        m.put(CoreProtocol.KEY_DISK_WAIT, 10);
        m.put(key, value);
        return m;
    }

    @Test void nothingIsCutInAnyLanguage() throws IOException {
        List<String> languages;
        try (Stream<java.nio.file.Path> all = Files.list(ModuleFiles.of("res"))) {
            languages = all.map(l -> l.getFileName().toString()).filter(l -> l.startsWith("values")).sorted().toList();
        }
        assertThat(languages).hasSize(18);
        for (String language : languages) {
            MonitorCard card = new MonitorCard(Projector.words(language));
            assertThat(card.of(MOST, APPS, past(MOST), 0).lines()).hasSize(6);
            List<String> said = new ArrayList<>(card.of(MOST, APPS, past(MOST), 0).lines().subList(0, 4));
            for (Map<String, Object> load : List.of(MOST, with(CoreProtocol.KEY_DISK_WAIT, 100), with(CoreProtocol.KEY_CORE, 100), with(CoreProtocol.KEY_MEM_LOW, true), with("x", 0)))
                said.add("title " + CorePort.s(card.of(load, null, new Past(), 0).args(), CoreProtocol.KEY_TITLE));
            said.add("title " + CorePort.s(card.of(with("x", 0), null, past(with(CoreProtocol.KEY_MEM_LOW, true)), 240_001).args(), CoreProtocol.KEY_TITLE));
            for (String line : said) {
                assertWithMessage(language).that(line).doesNotContain("\u2026");
                assertWithMessage(language + ": " + line).that(line.length()).isAtMost(CoreProtocol.CARD_LINE_CHARS);
            }
        }
    }

    @Test void theNamesAreCutAndWhatDoesNotFitIsLeftOutAsAWhole() {
        List<String> lines = new MonitorCard(Projector.english()).of(MOST, APPS, past(MOST), 0).lines();
        assertThat(lines.get(4)).isEqualTo("Busiest: Lumen Play 41%, System 12%, Lampa 5%");
        assertThat(lines.get(5)).isEqualTo("Largest: A name that is lo\u2026 1512 MB");
    }

    @Test void theNetworkIsInWholeMegabitsAndALittleIsNotNothing() {
        MonitorCard card = new MonitorCard(Projector.english());
        assertThat(card.of(Map.of(CoreProtocol.KEY_NET_DOWN, 312_400, CoreProtocol.KEY_NET_UP, 1_000), null, new Past(), 0).lines()).containsExactly("Network: \u2193 312 \u2191 1 Mbit/s");
        assertThat(card.of(Map.of(CoreProtocol.KEY_NET_DOWN, 999, CoreProtocol.KEY_NET_UP, 0), null, new Past(), 0).lines()).containsExactly("Network: \u2193 <1 \u2191 0 Mbit/s");
    }
}
