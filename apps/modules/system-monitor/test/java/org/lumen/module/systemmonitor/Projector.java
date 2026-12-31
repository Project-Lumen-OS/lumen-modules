// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.systemmonitor;

import java.nio.file.NoSuchFileException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.lumen.core.CoreCalls;
import org.lumen.core.ModuleRowValues;
import org.lumen.core.ModuleSettings;
import org.lumen.core.OverlayCap;
import org.lumen.core.SystemCap;
import org.lumen.moduleapi.CorePort;
import org.lumen.moduleapi.CoreProtocol;
import org.lumen.moduleapi.ModuleRows;
import org.lumen.modules.testkit.ModuleFiles;
import org.lumen.scopes.Words;
import org.lumen.sensors.SystemLoad;

/**
 * Lumen Core itself (CoreCalls with its capabilities system, overlay, rows and settings) on a projector whose kernel and Android the test plays: what its processor does, what it has
 * of memory, who runs on it. The clock only moves between two steps of the module.
 */
final class Projector implements CorePort, SystemCap.Unit, ModuleSettings.Store {
    static final String PKG = "org.lumen.module.systemmonitor";
    static final CoreCalls.Caller MONITOR = new CoreCalls.Caller(true, false, "monitor", 10_050, PKG),
            OTHER = new CoreCalls.Caller(true, false, "waveform", 10_051, "org.lumen.module.waveform");
    static final int PLAYER = 10_123, LAMPA = 10_124;

    /** Percent: what each core does, what waits for memory and for the storage. */
    int[] cores = {20, 20, 20, 20};
    int memoryWaits, storageWaits;
    /** Percent of waiting for memory at which this projector closes apps. */
    int closesAppsAt = 7;
    int free = 1_200, swapped = 100, celsius = 61, downKbit = 8_000, upKbit = 250;
    boolean low, answers = true;
    long now = 100_000;

    private final long[] busy = new long[4], idle = new long[4];
    private long waitedForMemory, waitedForStorage, down, up, player;
    /** What the module has asked of Core, and the cards on the screen, null when one goes. */
    final List<String> calls = new ArrayList<>();
    final List<Map<String, Object>> cards = new ArrayList<>();
    final Map<String, String> store = new HashMap<>();
    final Map<String, CoreCalls.Capability> caps = new LinkedHashMap<>();
    final OverlayCap overlay = new OverlayCap(() -> now, c -> true, cards::add);
    private final CoreCalls core = new CoreCalls(() -> null, () -> "", () -> 0L, caps);
    final ModuleRowValues rows;
    final ModuleRows declared;
    final Monitor monitor;

    Projector(String look) throws ModuleRows.Bad {
        declared = ModuleRows.parse(ModuleFiles.text("assets/lumen_module/rows.tsv"), ModuleFiles.text("assets/lumen_module/places.tsv"));
        rows = new ModuleRowValues(this, p -> declared, (key, value) -> { });
        SystemLoad.Files kernel = this::file;
        caps.put(CoreProtocol.CAP_SYSTEM, new SystemCap(new SystemLoad(kernel, () -> now), kernel, this, () -> now));
        caps.put(CoreProtocol.CAP_OVERLAY, overlay);
        caps.put(CoreProtocol.CAP_ROWS, rows);
        caps.put(CoreProtocol.CAP_SETTINGS, new ModuleSettings(this));
        rows.set(PKG, declared.row(Monitor.ROW), look);
        monitor = new Monitor(this, english(), () -> now, PKG);
    }

    static Words english() { return words("values"); }

    /** The texts of the package in one language. The one of the shared texts that the card has is a name, and stands here as it is in English. */
    static Words words(String language) {
        Map<String, String> own = ModuleFiles.strings("res/" + language + "/strings.xml");
        return (key, args) -> key.equals("lumen_system") ? "System" : String.format(own.get(key), args);
    }

    private String file(String path) throws NoSuchFileException {
        switch (path) {
            case "/proc/stat": {
                StringBuilder b = new StringBuilder();
                long allBusy = 0, allIdle = 0;
                for (int k = 0; k < busy.length; k++) {
                    b.append("cpu").append(k).append(' ').append(busy[k]).append(" 0 0 ").append(idle[k]).append(" 0 0 0 0 0 0\n");
                    allBusy += busy[k];
                    allIdle += idle[k];
                }
                return "cpu  " + allBusy + " 0 0 " + allIdle + " 0 0 0 0 0 0\n" + b;
            }
            case "/proc/meminfo": return "MemTotal: " + 2_950 * 1024 + " kB\nMemAvailable: " + free * 1024 + " kB\nSwapTotal: 1048576 kB\nSwapFree: " + (1024 - swapped) * 1024 + " kB\n";
            case "/proc/pressure/memory": return "some avg10=0.00 avg60=0.00 avg300=0.00 total=" + waitedForMemory + "\n";
            case "/proc/pressure/io": return "some avg10=0.00 avg60=0.00 avg300=0.00 total=" + waitedForStorage + "\n";
            case "/sys/class/thermal/thermal_zone0/temp": return celsius * 1000 + "\n";
            case "/proc/net/dev": return " wlan0: " + down + " 1 0 0 0 0 0 0 " + up + " 1 0 0 0 0 0 0\n";
            case "/proc/uid_cputime/show_uid_stat": return "1000: 0 0\n" + PLAYER + ": " + player + " 0\n";
            default: throw new NoSuchFileException(path);
        }
    }

    /** Time goes by, and the projector does what it does. */
    void pass(long ms) {
        now += ms;
        for (int k = 0; k < cores.length; k++) {
            busy[k] += ms * cores[k] / 100;
            idle[k] += ms * (100 - cores[k]) / 100;
        }
        waitedForMemory += ms * 10 * memoryWaits;
        waitedForStorage += ms * 10 * storageWaits;
        down += ms * downKbit / 8;
        up += ms * upKbit / 8;
        player += ms * 1_000 * 4 * 12 / 100;                                // the player takes 12 percent of the four cores
    }

    /** The module works for {@code ms}. */
    void run(long ms) {
        for (long end = now + ms; now < end; ) {
            long wait = monitor.step();
            if (wait == Monitor.STOP) return;
            pass(wait);
        }
    }

    @Override public Map<String, Object> call(String op, Map<String, Object> args) {
        calls.add(op);
        return answers ? core.call(MONITOR, op, args) : new HashMap<>(Map.of(CoreProtocol.KEY_OK, false));
    }

    Map<String, Object> other(String op, Map<String, Object> args) { return core.call(OTHER, op, args); }

    /** The user changes a row, and the module hears of it as it does from Core. */
    void chooses(String row, String value) {
        rows.set(PKG, declared.row(row), value);
        monitor.event(CoreProtocol.EV_FEATURE, PKG + "/" + row + "=" + value);
    }

    Map<String, Object> card() { return cards.isEmpty() ? null : cards.get(cards.size() - 1); }

    String title() { return CorePort.s(card(), CoreProtocol.KEY_TITLE); }

    List<String> lines() { return List.of(CorePort.texts(card(), CoreProtocol.KEY_TEXT)); }

    long count(String op) { return calls.stream().filter(op::equals).count(); }

    // ------------------------------------------------------------------ Android
    @Override public boolean lowMemory() { return low; }

    @Override public int closesAppsAt() { return closesAppsAt; }

    @Override public String processes() {
        return "    Proc # 1: fg     T/A/TOP  LCMNFUA  t: 0 4321:org.lumen.play/u0a123 (top-activity)\n        state: cur=TOP  set=TOP  lastPss=512MB lastSwapPss=0.00\n"
                + "    Proc # 2: prev   b/ /LAST  -------  t: 0 4400:top.rootu.lampa/u0a124 (previous)\n        state: cur=LAST set=LAST lastPss=310MB lastSwapPss=0.00\n";
    }

    @Override public String name(int uid) { return uid == PLAYER ? "Lumen Play" : uid == LAMPA ? "Lampa" : null; }

    // ------------------------------------------------------------------ Core's store
    @Override public Map<String, String> all(String pkg) { return new HashMap<>(store); }

    @Override public boolean put(String pkg, String key, String value) {
        store.put(key, value);
        return true;
    }

    @Override public boolean remove(String pkg, String key) { return store.remove(key) != null; }
}
