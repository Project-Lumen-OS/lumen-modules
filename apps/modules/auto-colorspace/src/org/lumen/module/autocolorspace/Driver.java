// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.autocolorspace;

/**
 * Auto colour space over Lumen Core (plain Java, host tested): feeds the vendor's events to {@link AutoColorSpace}, runs
 * the checks it asks for and reports to it. A check reads the signal twice {@link #GAP_MS} apart (Core's colorspace.info:
 * the vendor's HDR type and colour space label, never the number in the event), goes on only when the input shows a
 * signal and both reads agree (the label flickered once mid-switch), then reads the colour space on screen and writes at
 * most one value through Core (the menu's colour space row, with every stock refusal; the answer is the read-back).
 * Core's per-input row follows the input on screen; the user's pick on it is that input's choice. A write of the user's
 * own on the colour space row turns Auto off for that picture mode. With the switch off Auto decides nothing, and every
 * slot whose value it had replaced gets the user's back: the one on screen at once, the others at the check after they
 * come on screen (the vendor writes only the slot on screen). While the signal is gone (the vendor's event "status:1") nothing
 * is read or decided: the vendor may still tell the size of the old picture then, without its HDR type and its label.
 */
public final class Driver {
    /** Between the two reads of a check (Core answers a faster read with the last one). */
    public static final long GAP_MS = 500;
    /** An EV_FEATURE of the colour space row that follows a write of Auto's own within this time is its own echo. */
    static final long ECHO_MS = 3_000;
    static final String ROW_GAMUT = "picture.gamut";
    /** The vendor's signal events (GmTvManager 0): the signal is stable, or it is gone. */
    private static final String STABLE = "0:status:3", GONE = "0:status:1";
    /** With the switch off it is looked at this often (each answer of Core also says whether there are new events). */
    static final long OFF_LOOK_MS = 1_000;

    /** Lumen Core as Auto colour space reads it (CoreReads over the module's link; a fake in the tests). */
    public interface Reads {
        long nowMs();

        /** Waits, on the driver's thread only. */
        void pause(long ms);

        /** One fresh read of the input on screen; with {@code withValue} also the colour space and picture mode; null: none. */
        AutoColorSpace.Seen read(boolean withValue);

        /** The label of the HDMI input {@code port} alone; null: not read, another input is on screen, or this Core cannot (before level 19). */
        Integer label(int port);

        /** Writes a token; null: Core did not answer. */
        Answer set(String token);

        /** The switch row (the module's own), true = on. */
        boolean enabled();

        /** The row of the colour space on this input: its value shows {@code choice} (a write of the module's own). */
        void showChoice(String choice);
    }

    /** Core's answer to a write: why it was {@code refused} (null: it is done), and what is on screen {@code after} it, null or in parts when it was not read. */
    public record Answer(String refused, AutoColorSpace.Seen after) { }

    /** Where the notices and the log lines go. */
    public interface Out {
        /** What Auto stands for now ("Auto (BT.2020)" under the row), null = nothing to show. */
        void pick(String token);

        /** Auto is on and does nothing in this picture mode, because the user picked a colour space by hand there. */
        void off();

        void line(String s);
    }

    private final Reads r;
    private final Out out;
    private final AutoColorSpace auto;
    private volatile boolean handPending;
    private volatile String ownToken;
    private volatile long ownAt = -1_000_000;
    /** The choice that the driver itself had the row of the input show: the event of that is no pick of the user. */
    private volatile String shownChoice;
    /** The vendor said that the signal is gone, and nothing since. */
    private volatile boolean gone;
    /** The switch as the driver last saw it, and when it looked. */
    private boolean on;
    private long lookedAt;
    /** The module has stopped. {@link #tick} and {@link #stop} come from two threads, one at a time. */
    private boolean ended;

    public Driver(Reads reads, Out out, Memory.Store store) {
        this.r = reads;
        this.out = out;
        this.auto = new AutoColorSpace(store);
    }

    public AutoColorSpace machine() { return auto; }

    /** The module started (Android awake): checks come after a signal event, one is planned for now. */
    public synchronized void begin() {
        ended = false;
        on = r.enabled();
        lookedAt = r.nowMs();
        boolean fresh = on && auto.memory().switchedOff();  // the switch was off since the last run: Auto starts for every mode
        if (fresh) auto.switchedOn();
        if (!on) auto.memory().markSwitchedOff();
        auto.signalEvent(r.nowMs());                       // a module started mid-picture: the safety checks look at it
        out.line("begin " + (!on ? "(off)" : fresh ? "(switched on)" : "(woke)"));
    }

    /** The user turned the switch; the checks that follow finish what cannot be read or written at this moment. */
    private void turn(boolean to) {
        on = to;
        auto.signalEvent(r.nowMs());
        if (to) {
            auto.memory().switchedOff();
            auto.switchedOn();
            out.line("switched on");
            return;
        }
        auto.memory().markSwitchedOff();                  // not the sleep: the next start is a fresh one
        out.pick(null);
        if (!gone) giveBack(r.read(true), "switched off");
    }

    /** The slot {@code s} gets the user's value back when Auto had replaced it. */
    private void giveBack(AutoColorSpace.Seen s, String why) {
        AutoColorSpace.Plan p = auto.giveBack(s);
        if (p.write != null) write(p, s.value, why);
    }

    /** One write and its read-back, said in the log behind {@code why}. True: it is seen on screen. */
    private boolean write(AutoColorSpace.Plan p, String before, String why) {
        ownAt = r.nowMs();
        ownToken = p.write;
        Answer done = r.set(p.write);
        AutoColorSpace.Seen after = done == null ? null : done.after();
        AutoColorSpace.Wrote is = done != null && done.refused() != null ? auto.refused(p, r.nowMs()) : auto.applied(p, before, after, r.nowMs());
        if (is == AutoColorSpace.Wrote.REFUSED) ownToken = null;       // no echo of a write that did not take
        else ownAt = r.nowMs();                                        // a vendor that loads another input takes seconds, and the echo comes behind that
        out.line(why + ": " + p + " -> " + (done == null ? "no answer" : done.refused() != null ? "refused " + done.refused()
                : is == AutoColorSpace.Wrote.UNSEEN ? "done, not seen" : "now " + after.value));
        return is == AutoColorSpace.Wrote.KEPT;
    }

    /** A Core event (the module service's watcher thread): only marks state, never reads. */
    public void event(String name, String value) {
        long now = r.nowMs();
        if ("signal".equals(name)) {
            boolean hdr = value != null && value.startsWith("13:");
            if (value != null && value.startsWith(GONE)) gone = true;
            else if (hdr || (value != null && value.startsWith(STABLE))) gone = false;
            if (hdr) auto.hdrEvent(now);
            else auto.signalEvent(now);
        } else if ("source".equals(name)) {
            gone = false;                                  // another input: nobody has said anything of its signal
            auto.signalEvent(now);
        } else if ("picture_mode".equals(name)) {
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
            boolean own = val.equals(shownChoice);
            shownChoice = null;
            if (!own) pickInput = val;
        } else if (ROW_GAMUT.equals(id)) {
            if (val.equals(ownToken) && now - ownAt < ECHO_MS) ownToken = null;     // the echo of Auto's own write
            else handPending = true;
        }
    }

    private volatile String pickInput;

    /** The loop (every few hundred ms, the driver's own thread): the user's picks, then a check when one is due. */
    public synchronized void tick() {
        if (ended) return;
        long now = r.nowMs();
        if (on || now - lookedAt >= OFF_LOOK_MS) {
            lookedAt = now;
            boolean sw = r.enabled();
            if (sw != on) turn(sw);
        }
        String pick = pickInput;
        if (pick != null) {
            pickInput = null;
            if (!choose(pick) && pickInput == null) pickInput = pick;      // not read: at the next step
        }
        if (handPending) {
            handPending = false;
            byHand();
        }
        if (auto.due(now) && (on || !auto.memory().empty())) check();     // off and nothing of its own: nothing is read
        else if (on && !gone) look(auto.lookDue(now));
    }

    /** The label of input {@code port} alone (0: no look now), since a source that changes only its colour space comes without an event. */
    private void look(int port) {
        Integer label = port == 0 ? null : r.label(port);
        if (label != null && auto.looked(label, r.nowMs())) out.line("label " + label + " without an event");
    }

    /** The user's pick for the input on screen; false: Core gave no fresh read now, and the pick waits. */
    private boolean choose(String choice) {
        AutoColorSpace.Seen s = r.read(false);
        if (s == null) return false;
        if (s.port <= 0 || !AutoColorSpace.isChoice(choice)) {
            show(AutoColorSpace.AUTO);
            return true;
        }
        auto.memory().choose(s.port, choice);
        out.line("input " + s.port + " choice " + choice);
        auto.signalEvent(r.nowMs());
        return true;
    }

    /** The row of the input shows {@code choice}. */
    private void show(String choice) {
        shownChoice = choice;
        r.showChoice(choice);
    }

    private void byHand() {
        AutoColorSpace.Seen s = r.read(true);
        if (s == null || s.mode == null) return;
        auto.changedByHand(s.port, s.mode, s.hdr);
        if (on) out.off();
        else out.pick(null);
        out.line("colour space changed by hand: off for " + s.mode);
    }

    private static boolean same(AutoColorSpace.Seen a, AutoColorSpace.Seen b) {
        return a.port == b.port && a.hdr == b.hdr && a.label == b.label && a.present == b.present && a.closed == b.closed;
    }

    private void check() {
        if (gone) {
            out.pick(null);
            out.line("check: the signal is gone");
            return;
        }
        long ep = auto.epoch();
        AutoColorSpace.Seen a = r.read(false);
        if (a == null || a.port <= 0 || !a.present) {
            if (a != null) {                               // the home screen, the player, no signal: Auto stands for nothing
                auto.nothingOnScreen();
                out.pick(null);
            }
            out.line("check: no HDMI signal");
            return;
        }
        show(auto.memory().choice(a.port));
        if (!on && auto.memory().slotCount() == 0) return;
        r.pause(GAP_MS);
        AutoColorSpace.Seen b = r.read(true);
        if (b == null || !same(a, b)) {
            out.line("check: still changing");
            return;
        }
        if (auto.epoch() != ep) return;                    // a newer event came while reading: its checks decide
        if (!on) {
            giveBack(b, "off, " + b.mode + " hdr " + b.hdr + " on screen");
            return;
        }
        AutoColorSpace.Plan p = auto.evaluate(r.enabled(), b, r.nowMs());
        String at = "check port " + b.port + " " + b.mode + " hdr " + b.hdr + " label " + (b.label == AutoColorSpace.UNREAD ? "not read" : b.label);
        boolean stands = p.write == null || write(p, b.value, at);
        if (p.write == null) out.line(at + ": " + p);
        if (auto.memory().isOff(b.mode)) out.off();
        else out.pick(stands ? p.pick : null);             // null: Auto steers none here (Native, a fixed choice, a game, Boost), or its write is not on screen
    }

    /**
     * The module stops: the switch went off a moment ago (the slot on screen gets the user's value back), or Android sleeps
     * with the switch on, and nothing is given back (it would flash the old colour at the wake, and the checks put Auto's
     * value in again). A check that is at work ends first, and none comes after it: what it says of Auto would stay under the row.
     */
    public synchronized void stop() {
        ended = true;
        try {
            if (on && !r.enabled()) turn(false);
        } finally {
            out.pick(null);
        }
    }
}
