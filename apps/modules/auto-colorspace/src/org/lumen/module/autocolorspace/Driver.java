// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.autocolorspace;

/**
 * Auto colour space over Lumen Core (plain Java, host tested): feeds the vendor's events to {@link AutoColorSpace}, runs
 * the checks it asks for and reports to it. A check reads the signal twice {@link #GAP_MS} apart (Core's colorspace.info:
 * the vendor's HDR type and colour space label, never the number in the event), goes on only when the input shows a
 * signal and both reads agree (the label flickered once mid-switch), then reads the colour space on screen and writes at
 * most one value through Core (the menu's colour space row, with every stock refusal; the answer is the read-back).
 * Core's per-input row follows the input on screen; the user's pick on it is that input's choice. A write of the user's
 * own on the colour space row turns Auto off for that picture mode.
 */
public final class Driver {
    /** Between the two reads of a check (Core answers a faster read with the last one). */
    public static final long GAP_MS = 500;
    /** An EV_FEATURE of the colour space row that follows a write of Auto's own within this time is its own echo. */
    static final long ECHO_MS = 3_000;
    static final String ROW_GAMUT = "picture.gamut";

    /** Lumen Core as Auto colour space reads it (CoreReads over the module's link; a fake in the tests). */
    public interface Reads {
        long nowMs();

        /** Waits, on the driver's thread only. */
        void pause(long ms);

        /** One fresh read of the input on screen; with {@code withValue} also the colour space and picture mode; null: none. */
        AutoColorSpace.Seen read(boolean withValue);

        /** Writes a token: {null, value read back} when done, {reason, value read back or null} when refused. */
        String[] set(String token);

        /** The switch row (the module's own), true = on. */
        boolean enabled();

        /** The row of the colour space on this input: its value shows {@code choice} (a write of the module's own). */
        void showChoice(String choice);
    }

    /** Where the notices and the log lines go. */
    public interface Out {
        /** What Auto stands for now ("Auto (BT.2020)" under the row), null = nothing to show. */
        void pick(String token);

        void line(String s);
    }

    private final Reads r;
    private final Out out;
    private final AutoColorSpace auto;
    private volatile boolean handPending;
    private String ownToken;
    private long ownAt = -1_000_000;

    public Driver(Reads reads, Out out, Memory.Store store) {
        this.r = reads;
        this.out = out;
        this.auto = new AutoColorSpace(store);
    }

    public AutoColorSpace machine() { return auto; }

    /** The module started (Android awake, the switch on): checks come after a signal event, one is planned for now. */
    public void begin() {
        boolean fresh = auto.memory().switchedOff();      // the switch was off since the last run: Auto starts for every mode
        if (fresh) auto.switchedOn();
        auto.signalEvent(r.nowMs());                       // a module started mid-picture: the safety checks look at it
        out.line("begin " + (fresh ? "(switched on)" : "(woke)"));
    }

    /** A Core event (the module service's watcher thread): only marks state, never reads. */
    public void event(String name, String value) {
        long now = r.nowMs();
        if ("signal".equals(name)) {
            if (value != null && value.startsWith("13:")) auto.hdrEvent(now);
            else auto.signalEvent(now);
        } else if ("source".equals(name) || "picture_mode".equals(name)) {
            auto.signalEvent(now);
        } else if ("feature".equals(name) && value != null) {
            feature(value, now);
        }
    }

    private void feature(String v, long now) {
        int eq = v.indexOf('=');
        if (eq <= 0) return;
        String id = v.substring(0, eq), val = v.substring(eq + 1);
        if (id.endsWith("/autocs_input")) {
            pickInput = val;
        } else if (ROW_GAMUT.equals(id)) {
            if (val.equals(ownToken) && now - ownAt < ECHO_MS) ownToken = null;     // the echo of Auto's own write
            else handPending = true;
        }
    }

    private volatile String pickInput;

    /** The loop (every few hundred ms, the driver's own thread): the user's picks, then a check when one is due. */
    public void tick() {
        long now = r.nowMs();
        if (!r.enabled()) return;
        String pick = pickInput;
        if (pick != null) {
            pickInput = null;
            choose(pick);
        }
        if (handPending) {
            handPending = false;
            byHand();
        }
        if (auto.due(now)) check();
    }

    private void choose(String choice) {
        AutoColorSpace.Seen s = r.read(false);
        if (s == null || s.port <= 0 || !AutoColorSpace.isChoice(choice)) {
            r.showChoice(AutoColorSpace.AUTO);
            return;
        }
        auto.memory().choose(s.port, choice);
        out.line("input " + s.port + " choice " + choice);
        auto.signalEvent(r.nowMs());
    }

    private void byHand() {
        AutoColorSpace.Seen s = r.read(true);
        if (s == null || s.mode == null) return;
        auto.changedByHand(s.port, s.mode, s.hdr);
        out.pick(null);
        out.line("colour space changed by hand: off for " + s.mode);
    }

    private static boolean same(AutoColorSpace.Seen a, AutoColorSpace.Seen b) {
        return a.port == b.port && a.hdr == b.hdr && a.label == b.label && a.present == b.present && a.game == b.game;
    }

    private void check() {
        long ep = auto.epoch();
        AutoColorSpace.Seen a = r.read(false);
        if (a == null || a.port <= 0 || !a.present) {
            out.line("check: no HDMI signal");
            return;
        }
        r.showChoice(auto.memory().choice(a.port));
        r.pause(GAP_MS);
        AutoColorSpace.Seen b = r.read(true);
        if (b == null || !same(a, b)) {
            out.line("check: still changing");
            return;
        }
        if (auto.epoch() != ep) return;                    // a newer event came while reading: its checks decide
        long now = r.nowMs();
        AutoColorSpace.Plan p = auto.evaluate(r.enabled(), b, now);
        if (p.pick != null) out.pick(p.pick);
        else if (Boolean.FALSE.equals(b.switchable)) out.pick(null);    // the lens mode holds another colour space: Auto steers none
        if (p.write == null) {
            out.line("check port " + b.port + " " + b.mode + " hdr " + b.hdr + " label " + b.label + ": " + p);
            return;
        }
        ownToken = p.write;
        ownAt = now;
        String[] done = r.set(p.write);
        String back = done == null ? null : done.length > 1 ? done[1] : null;
        auto.applied(p, b.value, done != null && done[0] == null ? back : null, r.nowMs());
        out.line("check port " + b.port + " " + b.mode + " hdr " + b.hdr + " label " + b.label + ": " + p + " -> "
                + (done == null ? "no answer" : done[0] != null ? "refused " + done[0] : "now " + back));
        if (done == null || done[0] != null || !p.write.equals(back)) ownToken = null;
        else if (p.pick == null) out.pick(null);
    }

    /**
     * The row went off or the module stops. Switch off: the colour space on screen gets the user's value back (the other
     * slots when next active). The sleep, with the switch still on: nothing is given back (it would flash the old colour
     * at the wake, and the checks put Auto's value in again).
     */
    public void stop() {
        try {
            if (r.enabled()) return;
            auto.memory().markSwitchedOff();                  // not the sleep: the next start is a fresh one
            AutoColorSpace.Seen s = r.read(true);
            AutoColorSpace.Plan p = auto.giveBack(s, r.nowMs());
            if (p.write != null) {
                ownToken = p.write;
                ownAt = r.nowMs();
                String[] done = r.set(p.write);
                auto.applied(p, s.value, done != null && done[0] == null && done.length > 1 ? done[1] : null, r.nowMs());
                out.line("stop: " + p + " -> " + (done == null ? "no answer" : done[0] != null ? "refused " + done[0] : "now " + done[1]));
            }
        } finally {
            out.pick(null);
        }
    }
}
