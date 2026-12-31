// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.systemmonitor;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.lumen.moduleapi.CorePort;
import org.lumen.moduleapi.CoreProtocol;
import org.lumen.scopes.Card;
import org.lumen.scopes.Fmt;
import org.lumen.scopes.Words;

/**
 * What stands on the card. Its title is the answer to the question why a film stutters: what is short now, or was a while ago. Below it come three short lines with the numbers. The
 * full look says more in them, and has three more: the most of the last five minutes, and who takes the most. What this projector does not tell is left out, never shown as a zero. Plain Java.
 */
final class MonitorCard {
    /** A longer name of an app would leave no room for the next one. */
    private static final int NAME = 18;

    private final Words words;

    MonitorCard(Words words) { this.words = words; }

    /** @param apps who takes the most, null for the small look */
    Card of(Map<String, Object> load, Map<String, Object> apps, Past past, long now) {
        Card c = new Card().title(title(load, past.memoryWasShort(now)));
        c.line(line("sysmon_processor", percent(load, CoreProtocol.KEY_CPU), core(CorePort.i(load, CoreProtocol.KEY_CORE, -1)), degrees(CorePort.i(load, CoreProtocol.KEY_TEMP_SOC, -1))));
        c.line(memory(load, apps != null));
        c.line(joined(" \u00b7 ", line("sysmon_network", network(load)), apps == null ? null : storage(load)));
        if (apps == null) return c;
        c.line(line("sysmon_past", percent(past.most(Past.Moment::cpu)), core(past.most(Past.Moment::core)), degrees(past.most(Past.Moment::temp))));
        c.line(who("sysmon_busiest", apps, CoreProtocol.KEY_CPU_APPS, CoreProtocol.KEY_CPU_SHARES, "sysmon_percent"));
        c.line(who("sysmon_largest", apps, CoreProtocol.KEY_MEM_APPS, CoreProtocol.KEY_MEM_SIZES, "sysmon_mb"));
        return c;
    }

    private String title(Map<String, Object> load, int minutes) {
        if (Shortage.memory(load)) return words.text("sysmon_memory_short");
        if (Shortage.processor(load)) return words.text("sysmon_processor_full");
        if (Shortage.storage(load)) return words.text("sysmon_storage_slow");
        if (Shortage.core(load)) return words.text("sysmon_core_full");
        return minutes > 0 ? words.text("sysmon_memory_was_short", String.valueOf(minutes)) : words.text("sysmon_fine");
    }

    /** The parts that there are in the text {@code name}, null without one. */
    private String line(String name, String... parts) {
        String said = joined(", ", parts);
        return said == null ? null : words.text(name, said);
    }

    private static String joined(String by, String... parts) {
        List<String> there = Arrays.stream(parts).filter(Objects::nonNull).toList();
        return there.isEmpty() ? null : String.join(by, there);
    }

    private String percent(Map<String, Object> load, String key) { return percent(CorePort.i(load, key, -1)); }

    private String percent(int n) { return n < 0 ? null : words.text("sysmon_percent", String.valueOf(n)); }

    private String core(int n) { return n < 0 ? null : words.text("sysmon_core", percent(n)); }

    private static String degrees(int n) { return n < 0 ? null : n + " \u00b0C"; }

    /** The small card has only what an app can still get, and stays small. */
    private String memory(Map<String, Object> load, boolean all) {
        int total = CorePort.i(load, CoreProtocol.KEY_MEM_TOTAL, 0), free = CorePort.i(load, CoreProtocol.KEY_MEM_FREE, -1);
        if (total <= 0 || free < 0) return null;
        if (!all) return line("sysmon_memory", words.text("sysmon_free", words.text("sysmon_mb", tens(free))));
        int swap = CorePort.i(load, CoreProtocol.KEY_SWAP_TOTAL, 0) - CorePort.i(load, CoreProtocol.KEY_SWAP_FREE, 0);
        return line("sysmon_memory", words.text("sysmon_mb", tens(total - free)), words.text("sysmon_free", tens(free)), swap > 0 ? words.text("sysmon_swap", tens(swap)) : null);
    }

    /** Whole tens: the last digit changes with every look and says nothing. */
    private static String tens(int mb) { return String.valueOf((mb + 5) / 10 * 10); }

    private String network(Map<String, Object> load) {
        int down = CorePort.i(load, CoreProtocol.KEY_NET_DOWN, -1), up = CorePort.i(load, CoreProtocol.KEY_NET_UP, -1);
        return down < 0 || up < 0 ? null : words.text("sysmon_speed", megabits(down), megabits(up));
    }

    /** Whole ones: a tenth says nothing about a film, and each language writes it in its own way. */
    private static String megabits(int kbits) { return kbits > 0 && kbits < 1_000 ? "<1" : String.valueOf(Math.round(kbits / 1_000.0)); }

    private String storage(Map<String, Object> load) {
        int waits = CorePort.i(load, CoreProtocol.KEY_DISK_WAIT, -1);
        return waits < 0 ? null : words.text("sysmon_storage", percent(waits));
    }

    /** As many of them as fit into a line. */
    private String who(String name, Map<String, Object> apps, String names, String numbers, String unit) {
        String[] who = CorePort.texts(apps, names);
        int[] much = CorePort.numbers(apps, numbers);
        String said = null;
        for (int k = 0; k < Math.min(who.length, much.length); k++) {
            String one = (who[k].isEmpty() ? words.text("lumen_system") : Fmt.cut(who[k], NAME)) + " " + words.text(unit, String.valueOf(much[k]));
            String more = words.text(name, said == null ? one : said + ", " + one);
            if (more.length() > CoreProtocol.CARD_LINE_CHARS) break;
            said = said == null ? one : said + ", " + one;
        }
        return said == null ? null : words.text(name, said);
    }
}
