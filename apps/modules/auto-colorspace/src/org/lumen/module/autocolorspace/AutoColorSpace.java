// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.autocolorspace;

import java.util.Collection;

/**
 * "Auto colour space" for the HDMI input: the projector's colour space follows the colour space the source labels in
 * its AVI InfoFrame. Pure state machine, no Android and no clock of its own (the driver passes the time): the driver
 * feeds the vendor's events, asks {@link #due}, reads the signal twice and hands what it saw to {@link #evaluate}, and
 * reports each write with {@link #applied}. Source of the rules: an AVS forum user's measurements on a TITAN Noir Max
 * with madVR, Fire TV, Chromecast and a video processor (SDR 2020 / 709, HDR10, HDR10+, Dolby Vision TV-led and LLDV,
 * HLG), see README.md.
 *
 * <p>What it decides ({@link #pick}):
 * <ul>
 * <li>the label is followed for SDR and HDR alike: BT.2020 gives BT.2020, BT.709 gives BT.709 (HLG or HDR10 in a BT.709
 *     container is legal), DCI-P3 only when the vendor really reports it (never guessed, and only where the row has
 *     it); the one exception is Dolby Vision labelled BT.709 (TV-led, tunnelled): BT.2020;</li>
 * <li>no label (-1): SDR gives BT.709, any HDR type BT.2020; any other code (native, Adobe RGB) is not a label: no change.</li>
 * </ul>
 * <p>When it acts (each rule has a test): never before the vendor's reload. The HDR type event (13) is only the trigger
 * ({@link #hdrEvent}: a check now, its HDR number is never used); every signal event (type 0, an input or picture mode
 * change) only starts the safety checks at 5, 10 and 20 s ({@link #CHECKS_MS}); any new event cancels the pending ones
 * and starts over. The status 3 event (the signal is stable) is not a trigger: it comes before the reload. At most one
 * write per event ({@link #epoch}), whatever became of it, so a vendor or a menu that refuses it or puts the old value back
 * is asked again by the next event at the earliest; a write is only made when the colour space on screen differs. An event
 * that comes within {@link #RELOAD_MS} behind a write may be the vendor's answer to it, the reload of the picture, and is no
 * new reason for a write that did not stay ({@link #notTaken}): or each write would bring the next one.
 *
 * <p>An SDR source that changes only its colour space comes without an event. So while the label decides what an SDR input
 * shows and no check is planned, the driver looks at the label alone every {@link #LOOK_MS} ({@link #lookDue}). Another one than
 * the last decision stands on ({@link #looked}) counts as an event, with its checks: a look by itself never writes.
 *
 * <p>Whose value it is: Auto remembers, per slot (input, picture mode, HDR type) the value the user had before its first
 * write ({@link Memory}) and the value it wrote. A different value on screen than the one it wrote means the user changed
 * it: Auto is off for that picture mode and never fights the user. Turning it off gives each slot its value back, the
 * one on screen at once, the others when next active. A per-input choice overrides it: Native (external 3D LUT), which
 * Auto never changes, or a fixed colour space.
 */
public final class AutoColorSpace {
    /** The vendor's HDR types (getHdrType) and colour space codes (getHdmiColorSpaceInfo) this rule knows. */
    public static final int HDR_SDR = 0, HDR_DOLBY_VISION = 2;
    public static final int LABEL_BT2020 = 1, LABEL_P3 = 2, LABEL_BT709 = 3, LABEL_NONE = -1;

    /** The menu's colour space tokens the rule uses. */
    public static final String BT2020 = "bt2020", BT709 = "bt709", P3 = "p3", NATIVE = "native";
    /** The per-input choices of the module's row: Auto, Native for an external 3D LUT, or a fixed colour space. */
    public static final String AUTO = "auto", NATIVE_EXTERNAL = "native_ext";
    public static final String[] CHOICES = {AUTO, NATIVE_EXTERNAL, BT2020, P3, BT709};

    /** The checks after any signal event: after the longest reload measured (3.1 s), then two safety checks. */
    public static final long[] CHECKS_MS = {5_000L, 10_000L, 20_000L};
    /** The vendor's own reload behind a write, with the event it may send, is over by then (the longest one measured took 3.1 s). */
    public static final long RELOAD_MS = 5_000L;
    /** Between two looks at the label alone: one short vendor call in ten seconds, also while a game runs. */
    public static final long LOOK_MS = 10_000L;
    /** A label that Core could not read in time, for one while the vendor loads a picture mode. */
    public static final int UNREAD = Integer.MIN_VALUE;
    private static final String GIVE_BACK = "give back";

    /** What became of a write. */
    public enum Wrote {
        /** It is on screen. */
        KEPT,
        /** The menu refused it, or the vendor did not keep it. */
        REFUSED,
        /** Done, and nobody saw it: the user left the input at that moment, or another slot is on screen. */
        UNSEEN
    }

    /** What one check saw (the driver's two equal reads and the value read after them). */
    public static final class Seen {
        public final int port, hdr, label;
        /** {@code closed}: a game is on, and the projector's own game menu has no colour space, or Core is too old to say so. */
        public final boolean present, closed;
        /** The row's tokens on this unit, the colour space on screen and the picture mode token (null: unread). */
        public final Collection<String> options;
        public final String value, mode;
        /**
         * The vendor switches the colour space in the lens mode on now: false in the 5-segment Boost mode
         * (LensDispSupportColorSpace {1, 0}), null = the unit does not tell (then the stock refusal of the write decides).
         */
        public final Boolean switchable;

        public Seen(int port, boolean present, boolean closed, int hdr, int label, Collection<String> options, String value,
                    String mode) {
            this(port, present, closed, hdr, label, options, value, mode, null);
        }

        public Seen(int port, boolean present, boolean closed, int hdr, int label, Collection<String> options, String value,
                    String mode, Boolean switchable) {
            this.port = port;
            this.present = present;
            this.closed = closed;
            this.hdr = hdr;
            this.label = label;
            this.options = options;
            this.value = value;
            this.mode = mode;
            this.switchable = switchable;
        }

        /** The vendor's slot that this was seen in, null when a part of it was not read. */
        String slot() { return port <= 0 || mode == null || hdr < 0 ? null : Memory.slot(port, mode, hdr); }
    }

    /** What to do now. */
    public static final class Plan {
        public static final Plan NONE = new Plan(null, null, null, null);
        /** The token to write, null = nothing. */
        public final String write;
        /** Why nothing, or why this write (the log line). */
        public final String why;
        final String slot;
        /** The colour space Auto stands for now (written, or already on screen), null when it decides nothing here. */
        public final String pick;

        Plan(String write, String why, String slot, String pick) {
            this.write = write;
            this.why = why;
            this.slot = slot;
            this.pick = pick;
        }

        Plan why(String w) { return new Plan(null, w, null, null); }

        @Override public String toString() { return (write == null ? "-" : "write " + write) + (why == null ? "" : " (" + why + ")"); }
    }

    private final Memory memory;
    private long[] pending = new long[0];
    private boolean immediate;
    private long epoch;
    private long wroteEpoch = -1;
    /** The last write (slot and colour space) and its time, null once an event came that is no answer to it, and whether it is not made again until then. */
    private String asked;
    private long askedAt;
    private boolean spent;
    /** The SDR input whose label Auto follows now, 0 none, when to look at it next, and the label of the last decision since the last event. */
    private int lookPort;
    private long lookAt;
    private int answered = UNREAD;

    public AutoColorSpace(Memory.Store store) { this.memory = new Memory(store); }

    Memory memory() { return memory; }

    // ---- when
    /** Any signal event but the HDR type: cancels what was pending and plans the checks at 5, 10 and 20 s. */
    public synchronized void signalEvent(long now) {
        epoch++;
        if (now - askedAt >= RELOAD_MS) asked = null;
        answered = UNREAD;
        immediate = false;
        pending = new long[CHECKS_MS.length];
        for (int i = 0; i < pending.length; i++) pending[i] = now + CHECKS_MS[i];
    }

    /** The vendor's HDR type event (13), sent after its picture reload: a check now (and the safety checks). */
    public synchronized void hdrEvent(long now) {
        signalEvent(now);
        immediate = true;
    }

    /** True once for each check that is due: the HDR type event's, then the timers'. */
    public synchronized boolean due(long now) {
        if (immediate) {
            immediate = false;
            return true;
        }
        boolean any = false;
        long[] keep = new long[pending.length];
        int n = 0;
        for (long t : pending) {
            if (t <= now) any = true;
            else keep[n++] = t;
        }
        if (any) pending = java.util.Arrays.copyOf(keep, n);
        return any;
    }

    /** The input whose label is to be looked at now, 0 for none. The checks of an event read it themselves. */
    public synchronized int lookDue(long now) {
        if (lookPort == 0 || immediate || pending.length > 0 || now < lookAt) return 0;
        lookAt = now + LOOK_MS;
        return lookPort;
    }

    /** What a look saw. True: no decision stands on this label, and its checks are planned as after an event of the vendor. */
    public synchronized boolean looked(int label, long now) {
        if (label == answered) return false;
        signalEvent(now);
        return true;
    }

    /** No HDMI picture is on screen: there is no label to look at. */
    public synchronized void nothingOnScreen() { lookPort = 0; }

    /** Changes with every event: a check that began before the latest event does not write. */
    public synchronized long epoch() { return epoch; }

    // ---- what
    /** The colour space to show for a label and an HDR type, null = leave it as it is. */
    public static String pick(int hdr, int label, Collection<String> options) {
        if (hdr < 0) return null;
        String want;
        switch (label) {
            case LABEL_BT2020: want = BT2020; break;
            case LABEL_BT709: want = hdr == HDR_DOLBY_VISION ? BT2020 : BT709; break;
            case LABEL_P3: want = P3; break;
            case LABEL_NONE: want = hdr != HDR_SDR ? BT2020 : BT709; break;
            default: return null;
        }
        return options.contains(want) ? want : null;
    }

    /** A choice of the module's row. */
    public static boolean isChoice(String c) {
        for (String x : CHOICES) if (x.equals(c)) return true;
        return false;
    }

    /** The checks' decision for what was seen; {@code now} is the clock of the driver. */
    public synchronized Plan evaluate(boolean enabled, Seen s, long now) {
        lookPort = 0;
        if (!enabled) return Plan.NONE.why("off");
        if (s.port <= 0) return Plan.NONE.why("not an HDMI input");
        if (!s.present) return Plan.NONE.why("no signal");
        if (s.closed) return Plan.NONE.why("game picture");
        if (s.mode == null || s.value == null) return Plan.NONE.why("colour space or picture mode not read");
        if (s.hdr < 0) return Plan.NONE.why("HDR type not read");
        // the lens mode (dispcomm.ini LensDispSupportColorSpace {1, 0}): the vendor does not switch the colour space in the
        // 5-segment Boost mode and keeps one per lens mode; a write there would be refused or lost, so none is made
        if (Boolean.FALSE.equals(s.switchable)) return Plan.NONE.why("colour space not switchable in this lens mode");
        String slot = s.slot();
        if (memory.isOff(s.mode)) return restore(s, slot);
        // Not the value Auto wrote (the vendor loaded another, or the user changed it): not told to be the user's here. Only
        // the colour space row's own event ({@link #changedByHand}) turns Auto off for a picture mode, so a vendor reload
        // that shows another value for a moment never switches Auto off by itself; the write below is once per event.
        String choice = memory.choice(s.port);
        if (AUTO.equals(choice) && s.hdr == HDR_SDR) {
            lookPort = s.port;
            lookAt = now + LOOK_MS;
        }
        String want;
        if (AutoColorSpace.NATIVE_EXTERNAL.equals(choice)) want = NATIVE;
        else if (AUTO.equals(choice)) want = pick(s.hdr, s.label, s.options);
        else want = choice;
        boolean other = want != null && s.options.contains(want) && !want.equals(s.value);
        // a source that changes once more behind the write of this event: the decision stands on the label of before, so the next look finds this one
        if (other && wroteEpoch == epoch) return Plan.NONE.why("one write per event");
        answered = s.label;
        if (want == null || !s.options.contains(want)) return Plan.NONE.why(s.label == UNREAD ? "label not read" : "no change for label " + s.label);
        if (!other) return new Plan(null, "same", null, AUTO.equals(choice) ? want : null);
        if (notTaken(slot, want)) return Plan.NONE.why("not taken a moment ago");
        return new Plan(want, "label " + s.label + " hdr " + s.hdr, slot, AUTO.equals(choice) ? want : null);
    }

    /** The slot is the user's again: give back what Auto replaced, only while the value on screen is Auto's own. */
    private Plan restore(Seen s, String slot) {
        String manual = memory.manual(slot);
        if (!memory.has(slot)) return Plan.NONE.why("off for " + s.mode);
        if (!memory.owns(slot, s.value)) {
            memory.forget(slot);
            return Plan.NONE.why("changed by hand");
        }
        if (manual == null || manual.equals(s.value) || !s.options.contains(manual)) {
            memory.forget(slot);
            return Plan.NONE.why("nothing to give back");
        }
        if (wroteEpoch == epoch) return Plan.NONE.why("one write per event");
        if (notTaken(slot, manual)) return Plan.NONE.why("not given back a moment ago");
        return new Plan(manual, GIVE_BACK, slot, null);
    }

    /**
     * This write did not stay, and nothing came since but what may be the vendor's reload behind it. A refused one is not made
     * again then. One that was on screen, and that the reload took away, is made once more: that reload may have been the one
     * of the signal, which was still under way.
     */
    private boolean notTaken(String slot, String want) { return spent && (slot + "=" + want).equals(asked); }

    private void done(Plan p, boolean taken, long now) {
        String write = p.slot + "=" + p.write;
        wroteEpoch = epoch;
        spent = !taken || write.equals(asked);
        asked = write;
        askedAt = now;
    }

    /** The switch is off: the slot on screen gets its value back now, when Auto had replaced it. */
    public synchronized Plan giveBack(Seen s) {
        if (s == null || !s.present || s.value == null || s.slot() == null) return Plan.NONE.why("not read");
        if (s.closed || Boolean.FALSE.equals(s.switchable)) return Plan.NONE.why("not now");     // a later check of the slot
        wroteEpoch = -1;                                              // the user's own act: not one of the event's writes
        return restore(s, s.slot());
    }

    /**
     * The driver's report of a write that was done, and {@code after}, what is on screen behind it (null: not read). One write
     * per event is spent whatever the answer. A write that nobody saw is kept in mind as Auto's, beside the one before it, or the
     * value that the user had there would be lost: {@link #restore} compares with the screen before it gives anything back, so it
     * comes back whether the vendor took that write or not.
     */
    public synchronized Wrote applied(Plan p, String before, Seen after, long now) {
        boolean seen = after != null && after.value != null && p.slot.equals(after.slot());
        if (seen && !p.write.equals(after.value)) return refused(p, now);
        done(p, true, now);
        if (!GIVE_BACK.equals(p.why)) memory.wrote(p.slot, before, p.write, seen);
        else if (seen) memory.forget(p.slot);
        return seen ? Wrote.KEPT : Wrote.UNSEEN;
    }

    /** The driver's report of a write that the menu or the vendor refused. */
    public synchronized Wrote refused(Plan p, long now) {
        done(p, false, now);
        return Wrote.REFUSED;
    }

    /** The user wrote the colour space row himself (not Auto): Auto is off for that picture mode, nothing is given back. */
    public synchronized void changedByHand(int port, String mode, int hdr) {
        if (mode == null) return;
        memory.turnOff(mode);
        lookPort = 0;                                                 // no event follows, and the label decides nothing here now
        if (port > 0 && hdr >= 0) memory.forget(Memory.slot(port, mode, hdr));
    }

    /** The row's switch went on: Auto is on for every picture mode again, nothing is waiting from before. */
    public synchronized void switchedOn() {
        memory.turnOnAll();
        wroteEpoch = -1;
        asked = null;
    }
}
