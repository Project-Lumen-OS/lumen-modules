// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.autocolorspace;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The vendor as the module meets it: an input with its signal, the colour space and the picture mode, a memory, a clock that only the test moves, and all that was written. */
final class Vendor implements Driver.Reads, Memory.Store, Driver.Out {
    long now = 1_000_000;
    int port = 1, hdr = 0, label = -1;
    boolean present = true, closed = false, enabled = true, limited;
    /** Core has colorspace.label, and how often the label alone was asked for */
    boolean labels = true;
    int looks;
    List<String> options = X50;
    String value = "native", mode = "movie";
    String refuse, takes = "yes";
    /** the lens mode lets the vendor switch the colour space (null = not told), given with the value */
    Boolean switchable;
    final List<String> writes = new ArrayList<>(), log = new ArrayList<>(), picks = new ArrayList<>();
    final List<Long> readAt = new ArrayList<>();
    int reads, valueReads, choiceShown;
    String shownChoice;
    /** what happens between a write and its read-back (the user leaves the input) */
    Runnable behindWrite;
    /** a hook before every read (a signal that changes while the check reads it) */
    Runnable onRead;
    final Map<String, String> kv = new HashMap<>();

    @Override public long nowMs() { return now; }
    @Override public void pause(long ms) { now += ms; }

    @Override public AutoColorSpace.Seen read(boolean withValue) {
        if (onRead != null) onRead.run();
        reads++;
        readAt.add(now);
        if (withValue) valueReads++;
        return limited ? null : seen(withValue);
    }

    private AutoColorSpace.Seen seen(boolean withValue) {
        if (port == 0) return new AutoColorSpace.Seen(0, false, false, -1, AutoColorSpace.UNREAD, options, null, null);
        return new AutoColorSpace.Seen(port, present, closed, hdr, label, options, withValue ? value : null,
                withValue ? mode : null, withValue ? switchable : null);
    }

    @Override public Integer label(int of) {
        looks++;
        return labels && of == port ? label : null;
    }

    @Override public Driver.Answer set(String token) {
        writes.add(port + ":" + mode + ":" + hdr + "=" + token);
        if (refuse != null) return new Driver.Answer(refuse, null);
        if ("yes".equals(takes)) value = token;
        if (behindWrite != null) behindWrite.run();
        return new Driver.Answer(null, seen(true));
    }

    @Override public boolean enabled() { return enabled; }
    @Override public void showChoice(String c) { shownChoice = c; choiceShown++; }
    @Override public String get(String k) { return kv.get(k); }
    @Override public boolean put(String k, String v) { kv.put(k, v); return true; }
    @Override public void pick(String token) { picks.add(String.valueOf(token)); }
    @Override public void off() { picks.add("off"); }
    @Override public void line(String s) { log.add(s); }

    static final List<String> X50 = Arrays.asList("native", "bt2020", "p3", "bt709");
    static final List<String> RS30 = Arrays.asList("native", "bt2020", "adobe", "p3", "bt709");
    static final List<String> NO_P3 = Arrays.asList("native", "bt2020", "bt709");

    /** The module started on this vendor. */
    static Driver driver(Vendor v) {
        Driver d = new Driver(v, v, v);
        d.begin();
        return d;
    }

    /** Runs ticks every 250 ms for {@code ms} of the fake clock. */
    static void run(Driver d, Vendor v, long ms) {
        long end = v.now + ms;
        while (v.now < end) {
            d.tick();
            v.now += 250;
        }
    }
}
