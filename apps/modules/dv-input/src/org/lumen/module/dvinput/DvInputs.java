// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.dvinput;

import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.lumen.moduleapi.CorePort;
import org.lumen.moduleapi.CoreProtocol;
import org.lumen.moduleapi.ModuleRows;

/**
 * The rule of Dolby Vision on this input (plain Java over Lumen Core, host tested). The user's choice is kept per HDMI
 * input in the module's settings store in Core (key {@link #KEY}: the inputs whose Dolby Vision is off, "1,3"); the one
 * menu row stands for the HDMI input on screen:
 * <ul>
 *   <li>the module starts (Android awake): the whole list goes to Core ({@code hdmi_dv.set off=[...]}, one bind), and the
 *       row shows the choice of the input on screen;</li>
 *   <li>the user picks On or Off on the row: that input's choice changes, is kept, and goes to Core (Core reloads the
 *       input on screen, so the player reads its EDID again); no HDMI input with Dolby Vision on screen, or a refusal of
 *       Core: a short notice, and the row shows the input's choice again;</li>
 *   <li>another input comes on screen ({@link #poll}, every {@link #POLL_MS}): the row shows that input's choice;</li>
 *   <li>Core lost the list (its app restarted while this module ran): it gets the list again.</li>
 * </ul>
 * The module stopping gives every input the stock EDID back (Core's kill switch does it too); the kept choices stay for
 * the next start. Only inputs whose stock files carry the Dolby block ({@code hdmi_dv.info} ports) take Off.
 */
public final class DvInputs {
    /** The row this module declares (assets/lumen_module/rows.tsv) and its two tokens. */
    public static final String ROW = "dv_input", ON = "dv", OFF = "hdr10";
    /** The settings key of the inputs whose Dolby Vision is off ("1,3"; empty or absent: none). */
    public static final String KEY = "off";
    /** How often the row follows the input on screen and the list is checked against Core. */
    public static final long POLL_MS = 2_000;
    /** Notices: no HDMI input with Dolby Vision on screen; Core refused or failed. */
    public static final String NOTICE_NONE = "dvin_none", NOTICE_FAILED = "dvin_failed";

    /** What the user sees: a short notice, as a string resource name of this module. */
    public interface Notice {
        void show(String stringName);
    }

    private final CorePort core;
    private final Notice notice;
    private final String pkg;
    /** the user's choice: the inputs whose Dolby Vision is off */
    private final Set<Integer> off = new TreeSet<>();
    /** the input the row stands for now (-1 before the first poll) */
    private volatile int shown = -1;
    /** the row value this module wrote itself (its own event comes back once and is not a user's choice) */
    private String wrote;

    public DvInputs(CorePort core, Notice notice, String pkg) {
        this.core = core;
        this.notice = notice;
        this.pkg = pkg;
    }

    /** The module started: the kept list goes to Core, the row follows the input on screen. Off the main thread. */
    public synchronized void begin() {
        String kept = core.setting(KEY);
        off.clear();
        off.addAll(parse(kept == null ? "" : kept));
        Set<Integer> ports = ints(info().get(CoreProtocol.KEY_PORTS));
        if (!ports.isEmpty() && off.retainAll(ports)) keep();
        if (!off.isEmpty()) {
            send();
            retry = RETRY_POLLS;                                // a refusal is not asked again at the next poll
        }
        poll();
    }

    /** A Core event (the module service's watcher thread): the user's pick on the row, an input change. */
    public synchronized void event(String name, String value) {
        String v = ModuleRows.Row.chosen(pkg, ROW, name, value);
        if (v != null) {
            if (v.equals(wrote)) {
                wrote = null;                                   // the module's own write coming back
                return;
            }
            pick(v);
        } else if (CoreProtocol.EV_SOURCE.equals(name)) {
            poll();
        }
    }

    /**
     * Every {@link #POLL_MS}: the row shows the choice of the input on screen. Core not holding the kept list (its app
     * restarted) gets it again, at most once per {@link #RETRY_POLLS} polls (a bridge that fails is not asked every
     * time).
     */
    public synchronized void poll() {
        Map<String, Object> r = info();
        if (!CorePort.ok(r)) return;
        if (retry > 0) retry--;
        if (!off.isEmpty() && !CorePort.b(r, CoreProtocol.KEY_HELD) && retry == 0) {
            retry = RETRY_POLLS;
            send();
        }
        int port = CorePort.i(r, CoreProtocol.KEY_PORT, 0);
        if (port == shown) return;
        shown = port;
        row(port > 0 && off.contains(port) ? OFF : ON);
    }

    /** Polls between two tries to give Core the list again. */
    static final int RETRY_POLLS = 30;
    private int retry;

    /**
     * The module stops. Nothing to call: the session's close is Core's kill switch, which gives every input the stock
     * EDID back on Core's own worker (a call here would wait for the bridge on the module's main thread, and so would the
     * monitor of this object, which a bind at work holds for seconds).
     */
    public void end() {
        shown = -1;
    }

    /** The inputs whose Dolby Vision the user turned off (the tests and the log). */
    public synchronized Set<Integer> off() {
        return new TreeSet<>(off);
    }

    private void pick(String value) {
        Map<String, Object> r = info();
        int port = CorePort.i(r, CoreProtocol.KEY_PORT, 0);
        Set<Integer> ports = ints(r.get(CoreProtocol.KEY_PORTS));
        shown = port;
        if (!CorePort.ok(r) || port <= 0 || !ports.contains(port)) {
            notice.show(NOTICE_NONE);
            row(port > 0 && off.contains(port) ? OFF : ON);
            return;
        }
        boolean wantOff = OFF.equals(value);
        if (wantOff == off.contains(port)) return;
        if (wantOff) off.add(port);
        else off.remove(port);
        if (!send()) {
            if (wantOff) off.remove(port);                      // as it was: Core did not take it
            else off.add(port);
            retry = RETRY_POLLS;                                // a failing bridge is not asked again at the next poll
            notice.show(NOTICE_FAILED);
            row(off.contains(port) ? OFF : ON);
            return;
        }
        keep();          // kept for the next start
    }

    /** The whole list to Core; true when Core took it. */
    private boolean send() {
        int[] p = new int[off.size()];
        int k = 0;
        for (int x : off) p[k++] = x;
        Map<String, Object> r = core.call(CoreProtocol.CAP_HDMI_DV + "." + CoreProtocol.HDMI_DV_SET, CoreProtocol.KEY_OFF, p);
        return CorePort.ok(r) && !CorePort.b(r, CoreProtocol.KEY_REFUSED);
    }

    private Map<String, Object> info() {
        return core.call(CoreProtocol.CAP_HDMI_DV + "." + CoreProtocol.HDMI_DV_INFO);
    }

    /** Keeps the user's list for the next start. */
    private void keep() {
        StringBuilder s = new StringBuilder();
        for (int x : off) s.append(s.length() == 0 ? "" : ",").append(x);
        core.setting(KEY, s.toString());
    }

    /** The row shows {@code value} (a write of the module's own: its event is not taken as the user's). */
    private void row(String value) {
        if (value.equals(core.row(ROW))) return;
        wrote = value;
        if (!core.row(ROW, value)) wrote = null;
    }

    /** "1,3" -> {1, 3}; anything but inputs 1..4 is dropped. */
    static Set<Integer> parse(String s) {
        Set<Integer> out = new TreeSet<>();
        for (String t : s.split(",")) {
            t = t.trim();
            if (t.length() == 1 && t.charAt(0) >= '1' && t.charAt(0) <= '4') out.add(t.charAt(0) - '0');
        }
        return out;
    }

    private static Set<Integer> ints(Object o) {
        Set<Integer> s = new TreeSet<>();
        if (o instanceof int[]) for (int x : (int[]) o) s.add(x);
        return s;
    }
}
