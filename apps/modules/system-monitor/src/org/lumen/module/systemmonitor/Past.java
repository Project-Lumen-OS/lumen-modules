// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.systemmonitor;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.function.ToIntFunction;

import org.lumen.moduleapi.CorePort;
import org.lumen.moduleapi.CoreProtocol;

/** The last five minutes that the card has seen. A film that stutters is fine again before anybody has looked, so the card also says what was. Plain Java. */
final class Past {
    static final long KEPT_MS = 5 * 60_000;

    /** One look; -1 for what the projector did not say. */
    record Moment(long at, int cpu, int core, int temp, boolean shortOfMemory) { }

    private final Deque<Moment> moments = new ArrayDeque<>();

    void add(long now, Map<String, Object> load) {
        moments.addLast(new Moment(now, CorePort.i(load, CoreProtocol.KEY_CPU, -1), CorePort.i(load, CoreProtocol.KEY_CORE, -1), CorePort.i(load, CoreProtocol.KEY_TEMP_SOC, -1),
                Shortage.memory(load)));
        while (now - moments.getFirst().at() > KEPT_MS) moments.removeFirst();
    }

    /** The highest one of them, -1 when there is none. */
    int most(ToIntFunction<Moment> what) { return moments.stream().mapToInt(what).max().orElse(-1); }

    /** Minutes since the memory was short the last time, at least 1; 0 when it was not. */
    int memoryWasShort(long now) {
        long last = moments.stream().filter(Moment::shortOfMemory).mapToLong(Moment::at).max().orElse(-1);
        return last < 0 ? 0 : (int) Math.max(1, (now - last + 59_999) / 60_000);
    }
}
