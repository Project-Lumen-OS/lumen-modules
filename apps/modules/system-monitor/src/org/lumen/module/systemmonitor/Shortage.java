// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.systemmonitor;

import java.util.Map;

import org.lumen.moduleapi.CorePort;
import org.lumen.moduleapi.CoreProtocol;

/** What a projector can run short of, so that a film stutters. Plain Java. */
final class Shortage {
    /** Percent from which on nothing is left: the whole processor, and one core, on which a single thread cannot get faster. */
    static final int PROCESSOR = 90, CORE = 95;
    /** Percent of the time that something waited for the storage: from half of it on, a film or the cache of a player there waits too. */
    static final int STORAGE = 50;

    private Shortage() {}

    /** Lumen Core says it: how long this projector lets everything wait for memory before Android closes an app is not the same on each one. */
    static boolean memory(Map<String, Object> load) { return CorePort.b(load, CoreProtocol.KEY_MEM_LOW); }

    static boolean processor(Map<String, Object> load) { return CorePort.i(load, CoreProtocol.KEY_CPU, 0) >= PROCESSOR; }

    static boolean storage(Map<String, Object> load) { return CorePort.i(load, CoreProtocol.KEY_DISK_WAIT, 0) >= STORAGE; }

    static boolean core(Map<String, Object> load) { return CorePort.i(load, CoreProtocol.KEY_CORE, 0) >= CORE; }
}
