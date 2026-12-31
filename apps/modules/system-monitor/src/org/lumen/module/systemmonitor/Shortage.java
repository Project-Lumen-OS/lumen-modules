// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.systemmonitor;

import java.util.Map;

import org.lumen.moduleapi.CorePort;
import org.lumen.moduleapi.CoreProtocol;

/** What a projector can run short of, so that a film stutters. Plain Java. */
final class Shortage {
    /** Percent of the time that something stood still for want of memory. Android begins to close apps at 70 ms of a second (lmkd, DEF_PARTIAL_STALL). */
    static final int WAITS = 7;
    /** Percent from which on nothing is left: the whole processor, and one core, on which a single thread cannot get faster. */
    static final int PROCESSOR = 90, CORE = 95;

    private Shortage() {}

    static boolean memory(Map<String, Object> load) { return CorePort.b(load, CoreProtocol.KEY_MEM_LOW) || CorePort.i(load, CoreProtocol.KEY_MEM_WAIT, 0) >= WAITS; }

    static boolean processor(Map<String, Object> load) { return CorePort.i(load, CoreProtocol.KEY_CPU, 0) >= PROCESSOR; }

    static boolean core(Map<String, Object> load) { return CorePort.i(load, CoreProtocol.KEY_CORE, 0) >= CORE; }
}
