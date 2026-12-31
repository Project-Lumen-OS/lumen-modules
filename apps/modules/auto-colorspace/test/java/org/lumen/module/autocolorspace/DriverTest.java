// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.autocolorspace;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * The driver over a vendor that the test plays: when it looks (nothing before the vendor has loaded the picture mode, one write for each event, no loop), what it never writes,
 * whose value stands in a slot, and the choice of each input.
 */
public final class DriverTest {
    private static Driver driver(Vendor v) { return Vendor.driver(v); }

    private static void run(Driver d, Vendor v, long ms) { Vendor.run(d, v, ms); }

    @Test void aModuleThatStartsInTheMiddleOfAPictureWaitsFiveSeconds() {
        // begin plans the safety checks of a module that starts mid-picture: nothing before 5 s
        Vendor v = new Vendor();
        v.hdr = 1; v.label = 1;
        Driver d = driver(v);
        d.tick();
        run(d, v, 4_000);
        assertTrue(v.reads == 0 && v.writes.isEmpty(), "module start: no read, no write before 5 s");
        run(d, v, 1_500);
        assertEquals(List.of("1:movie:1=bt2020"), v.writes, "module start: the 5 s check writes BT.2020 for HDR10 / BT.2020");
    }

    @Test void aStatusOfTheSignalIsLookedAtAfterFiveSeconds() {
        // event 0 (status 3 or any) is no trigger: only the safety checks
        Vendor v = new Vendor(); v.hdr = 0; v.label = 3;
        Driver d = driver(v);
        run(d, v, 6_000);                                          // the start's own check passes (writes bt709)
        v.writes.clear(); v.reads = 0; v.label = 1;                // the source now labels BT.2020 (a container switch)
        d.event("signal", "0:status:3");
        long t0 = v.now;
        run(d, v, 4_900);
        assertTrue(v.reads == 0 && v.writes.isEmpty(), "event 0 status:3: no read and no write before 5 s");
        run(d, v, 600);
        assertTrue(v.writes.equals(List.of("1:movie:0=bt2020")) && v.now - t0 >= 5_000, "event 0 status:3: the check at 5 s writes");
    }

    @Test void aNewHdrTypeIsReadAtOnceAndNeverTakenFromTheEvent() {
        // event 13: a check at once, whatever the number in its text says (the HDR type is read, never taken from the text)
        Vendor v = new Vendor(); v.hdr = 2; v.label = 3; v.value = "bt709";
        Driver d = driver(v);
        d.event("signal", "13:Hdrtype:0");                         // LLDV / TV-led DV: the event said 0, the vendor says 2
        d.tick();
        assertEquals(List.of("1:movie:2=bt2020"), v.writes, "event 13 Hdrtype:0 while getHdrType says Dolby Vision labelled 709: BT.2020 at once");
        v = new Vendor(); v.hdr = 0; v.label = 1; v.value = "bt2020";
        d = driver(v);
        d.event("signal", "13:Hdrtype:1");                         // stale the other way: the event says HDR10, the vendor SDR
        d.tick();
        assertTrue(v.writes.isEmpty(), "event 13 Hdrtype:1 while the vendor still reads SDR 2020: nothing to change");
    }

    @Test void aNewerEventCancelsThePendingCheck() {
        // any new event cancels what is pending
        Vendor v = new Vendor(); v.hdr = 1; v.label = 1;
        Driver d = driver(v);
        d.event("signal", "13:Hdrtype:1");
        d.event("signal", "0:status:3");                            // before the check ran: the immediate check is gone
        d.tick();
        assertTrue(v.reads == 0 && v.writes.isEmpty(), "a newer event cancels the pending check");
        run(d, v, 5_500);
        assertEquals(1, v.writes.size(), "... and the check comes 5 s after the newer event");
    }

    @Test void theLaterChecksRepeatNothing() {
        // the checks at 10 s and 20 s repeat nothing when nothing differs
        Vendor v = new Vendor(); v.hdr = 1; v.label = 1;
        Driver d = driver(v);
        d.event("signal", "13:Hdrtype:1");
        run(d, v, 25_000);
        assertEquals(1, v.writes.size(), "event 13 plus the 5, 10, 20 s checks: ONE write");
    }

    @Test void aVendorThatUndoesItGetsOneWriteForEachEvent() {
        // a vendor that puts the old value back after the write (a later reload): one write per event, no flapping
        Vendor v = new Vendor(); v.hdr = 1; v.label = 1; v.value = "native";
        Driver d = driver(v);
        d.event("signal", "13:Hdrtype:1");
        d.tick();
        v.value = "native";                                         // the vendor's second reload loads the stored slot value
        run(d, v, 25_000);
        assertEquals(1, v.writes.size(), "the vendor undoes it: still one write for that event (5 / 10 / 20 s do not write again)");
        d.event("signal", "13:Hdrtype:1");                          // the next event may write once more
        d.tick();
        assertEquals(2, v.writes.size(), "the next event writes again");
    }

    @Test void theSameEventAgainWritesNothing() {
        // repeated event 13 with nothing to change: no write, no loop
        Vendor v = new Vendor(); v.hdr = 1; v.label = 1; v.value = "bt2020";
        Driver d = driver(v);
        for (int k = 0; k < 20; k++) { d.event("signal", "13:Hdrtype:1"); d.tick(); v.now += 100; }
        assertTrue(v.writes.isEmpty(), "20 x event 13, value already right: no write");
    }

    @Test void aLabelThatFlickersDuringTheCheckIsNotActedOn() {
        // the two reads must agree: a label that flickers mid check is not acted on
        Vendor v = new Vendor(); v.hdr = 1; v.label = 1; v.value = "native";
        Driver d = driver(v);
        final Vendor fv = v;
        final int[] n = {0};
        v.onRead = () -> { if (++n[0] == 2) fv.label = -1; };      // the second read of the check sees another label
        d.event("signal", "13:Hdrtype:1");
        d.tick();
        assertTrue(v.writes.isEmpty(), "label differs between the two reads: nothing written");
    }

    @Test void anEventDuringTheReadsLeavesTheWriteToItsOwnChecks() {
        // an event that comes while the check reads: its own checks decide
        Vendor v = new Vendor(); v.hdr = 1; v.label = 1; v.value = "native";
        Driver d = driver(v);
        final Driver fd = d;
        final int[] m = {0};
        v.onRead = () -> { if (++m[0] == 2) fd.event("signal", "0:status:1"); };
        d.event("signal", "13:Hdrtype:1");
        d.tick();
        assertTrue(v.writes.isEmpty(), "a newer event during the reads: no write from the old check");
    }

    @Test void aReadThatIsNotFreshDecidesNothing() {
        // a read Core answered with the last one (limited) is no second read
        Vendor v = new Vendor(); v.hdr = 1; v.label = 1; v.limited = true;
        Driver d = driver(v);
        d.event("signal", "13:Hdrtype:1");
        d.tick();
        assertTrue(v.writes.isEmpty(), "no fresh read: nothing written");
    }

    @Test void theInternalPlayerIsNeverWritten() {
        // the internal player and the home screen: no write, no row change, Core's reading says port 0
        Vendor v = new Vendor(); v.port = 0; v.hdr = 1; v.label = 1;
        Driver d = driver(v);
        d.event("signal", "13:Hdrtype:1");
        run(d, v, 25_000);
        assertTrue(v.writes.isEmpty() && v.choiceShown == 0, "internal player (no HDMI input on screen): never written");
    }

    @Test void anInputWithoutASignalIsNeverWritten() {
        Vendor v = new Vendor(); v.present = false; v.hdr = 1; v.label = 1;
        Driver d = driver(v);
        d.event("signal", "13:Hdrtype:1");
        run(d, v, 25_000);
        assertTrue(v.writes.isEmpty(), "an HDMI input without a signal: never written");
    }

    @Test void aGameThatKeepsTheColourSpaceOutIsNeverWritten() {
        Vendor v = new Vendor(); v.closed = true; v.hdr = 1; v.label = 1;
        Driver d = driver(v);
        d.event("signal", "13:Hdrtype:1");
        run(d, v, 25_000);
        assertTrue(v.writes.isEmpty(), "no colour space in the game menu of this stock: never written");
    }

    @Test void withTheSwitchOffNothingIsReadOrWritten() {
        Vendor v = new Vendor(); v.enabled = false; v.hdr = 1; v.label = 1;
        Driver d = driver(v);
        d.event("signal", "13:Hdrtype:1");
        run(d, v, 25_000);
        assertTrue(v.reads == 0 && v.writes.isEmpty(), "the switch off: no read, no write");
    }

    @Test void aPictureModeThatWasNotReadIsNeverWritten() {
        Vendor v = new Vendor(); v.hdr = 1; v.label = 1; v.mode = null;
        Driver d = driver(v);
        d.event("signal", "13:Hdrtype:1");
        run(d, v, 25_000);
        assertTrue(v.writes.isEmpty(), "the picture mode unread: nothing written");
    }

    @Test void aRefusalOfTheMenuIsTriedAgainOnlyByTheNextEvent() {
        // a stock refusal of the menu (office mode, Boost, a game lock): once for each event, and a new signal counts at once
        Vendor v = new Vendor(); v.hdr = 1; v.label = 1; v.refuse = "rules_not_boost";
        Driver d = driver(v);
        d.event("signal", "13:Hdrtype:1");
        run(d, v, 25_000);
        assertEquals(1, v.writes.size(), "refused by the menu: one try for that event");
        d.event("signal", "0:status:3");
        v.refuse = null;
        run(d, v, 5_500);
        assertEquals(2, v.writes.size(), "another signal a moment later: tried again");
        assertEquals("bt2020", v.value, "... and taken this time");
    }

    @Test void aWriteThatDoesNotStickCountsAsRefused() {
        // the vendor says yes but the read-back differs (a game picture that ignores it): the same
        Vendor v = new Vendor(); v.hdr = 1; v.label = 1; v.takes = "no";
        Driver d = driver(v);
        d.event("signal", "13:Hdrtype:1");
        run(d, v, 25_000);
        assertEquals(1, v.writes.size(), "read-back differs: one try for that event");
        assertTrue(v.kv.getOrDefault("slots", "").isEmpty(), "a refused write leaves nothing remembered");
    }

    /** The vendor answers each write with a reload of the picture and an event 13 a second later, which is no new signal: the minute that follows is quiet. */
    private static int writesOfAMinute(Vendor v, Driver d, Runnable reload) {
        long[] at = {Long.MAX_VALUE};
        v.writes.clear();
        v.behindWrite = () -> at[0] = v.now + 1_000;
        for (long end = v.now + 60_000; v.now < end; v.now += 250) {
            if (v.now >= at[0]) {
                at[0] = Long.MAX_VALUE;
                reload.run();
                d.event("signal", "13:Hdrtype:" + v.hdr);
            }
            d.tick();
        }
        return v.writes.size();
    }

    @Test void theReloadBehindAWriteThatDidNotStayBringsNoOtherWrite() {
        for (int hdr : new int[] {0, 1}) {
            java.util.Map<String, java.util.function.Consumer<Vendor>> vendors = java.util.Map.of(
                    "the menu refuses it", v -> v.refuse = "rules_office",
                    "the vendor does not keep it", v -> v.takes = "no");
            vendors.forEach((what, how) -> {
                Vendor v = new Vendor(); v.hdr = hdr; v.label = 1;
                how.accept(v);
                Driver d = driver(v);
                assertEquals(1, writesOfAMinute(v, d, () -> { }), what + ", HDR type " + hdr);
                v.refuse = null;
                v.takes = "yes";
                d.event("signal", "13:Hdrtype:" + hdr);
                d.tick();
                assertEquals("bt2020", v.value, what + ": a new signal is tried again");
            });
            Vendor v = new Vendor(); v.hdr = hdr; v.label = 1;
            assertEquals(2, writesOfAMinute(v, driver(v), () -> v.value = "native"), "on screen, and the reload loads the old one: once more, and no third time, HDR type " + hdr);
        }
    }

    @Test void aGiveBackThatDoesNotStayIsNoLoopEither() {
        Vendor v = new Vendor(); v.hdr = 1; v.label = 1;
        Driver d = driver(v);
        run(d, v, 21_000);
        v.takes = "no";
        v.enabled = false;
        assertEquals(1, writesOfAMinute(v, d, () -> { }), "the vendor does not take the user's value back");
        assertEquals("1.movie.1=native:bt2020", v.kv.get("slots"), "... it is still owed");
        v.takes = "yes";
        d.event("signal", "13:Hdrtype:1");
        d.tick();
        assertEquals("native", v.value, "... and given with the next signal");
    }

    @Test void aColourSpacePickedByHandTurnsAutoOffForThatPictureMode() {
        // Auto remembers the value it replaced; the user's own change turns Auto off for that picture mode
        Vendor v = new Vendor(); v.hdr = 1; v.label = 1; v.value = "bt709";
        Driver d = driver(v);
        d.event("signal", "13:Hdrtype:1");
        d.tick();
        assertTrue(v.writes.size() == 1 && v.value.equals("bt2020"), "slot HDR10: written BT.2020 over the user's BT.709");
        assertEquals("1.movie.1=bt709:bt2020", v.kv.get("slots"), "... the user's value is remembered, and so is Auto's");
        assertTrue(v.picks.contains("bt2020"), "... the line under the row shows what Auto stands for");

        // the user picks BT.709 in the menu (an event that is not Auto's own echo)
        v.value = "bt709";
        d.event("feature", "picture.gamut=bt709");
        d.tick();
        assertEquals("movie", v.kv.get("off"), "a colour space picked by hand: Auto off for that picture mode");
        assertEquals("off", v.picks.get(v.picks.size() - 1), "... and the line under the switch says so");
        v.writes.clear();
        d.event("signal", "13:Hdrtype:1");
        run(d, v, 25_000);
        assertTrue(v.writes.isEmpty(), "... and it writes nothing there any more");
        assertTrue(v.log.get(v.log.size() - 1).endsWith("(off for movie)"), "... and its log says why: " + v.log.get(v.log.size() - 1));
        assertEquals("off", v.picks.get(v.picks.size() - 1), "... the line stays through the checks");
        v.mode = "standard";
        d.event("picture_mode", "standard");
        run(d, v, 6_000);
        assertEquals("bt2020", v.picks.get(v.picks.size() - 1), "... and goes in another picture mode");
    }

    /** The line waits under the switch and would be read for a moment when he switches Auto on, which is what makes it untrue. */
    @Test void aPickByHandWithTheSwitchOffIsNotSaid() {
        Vendor v = new Vendor(); v.enabled = false;
        Driver d = driver(v);
        d.event("feature", "picture.gamut=p3");
        d.tick();
        assertEquals(List.of("null"), v.picks);
    }

    @Test void theOtherSlotsOfThatModeGetTheUsersValueBackWhenTheyAreOnScreen() {
        // another slot of the same mode (SDR) that Auto had written before: gets the user's old value back when active
        Vendor v = new Vendor(); v.hdr = 0; v.label = 3; v.value = "native"; v.mode = "movie";
        Driver d = driver(v);
        d.event("signal", "13:Hdrtype:0");
        d.tick();
        assertTrue(v.value.equals("bt709") && v.kv.get("slots").contains("1.movie.0=native:bt709"), "SDR slot: Auto wrote BT.709 over Native");
        v.hdr = 1; v.label = 1; v.value = "native";
        d.event("signal", "13:Hdrtype:1");
        d.tick();
        assertEquals("bt2020", v.value, "HDR10 slot of the same mode written too");
        v.value = "p3";                                             // the user picks P3 in the HDR10 slot
        d.event("feature", "picture.gamut=p3");
        d.tick();
        v.writes.clear();
        v.hdr = 0; v.label = 3; v.value = "bt709";                  // back to SDR: its slot still holds Auto's BT.709
        d.event("signal", "13:Hdrtype:0");
        d.tick();
        assertTrue(v.writes.equals(List.of("1:movie:0=native")) && v.value.equals("native"), "Auto is off for the mode: the SDR slot gets the user's Native back when it is next active");
        assertFalse(v.kv.get("slots").contains("1.movie.0"), "... and the slot is forgotten");
        v.writes.clear();
        d.event("signal", "13:Hdrtype:0");
        run(d, v, 25_000);
        assertTrue(v.writes.isEmpty(), "... nothing more for that slot");
    }

    @Test void anotherValueWithoutAMenuEventIsNoChoiceOfTheUser() {
        // the vendor shows another value than the one Auto wrote (a reload, another app): not taken as the user's, Auto
        // writes once for the next event and stays on
        Vendor v = new Vendor(); v.hdr = 1; v.label = 1; v.value = "native";
        Driver d = driver(v);
        d.event("signal", "13:Hdrtype:1");
        d.tick();
        v.value = "bt709";                                          // no menu event arrived
        d.event("signal", "13:Hdrtype:1");
        d.tick();
        assertTrue(v.writes.size() == 2 && v.value.equals("bt2020") && v.kv.getOrDefault("off", "").isEmpty(), "a value that is not the one Auto wrote and no menu event: written again, Auto stays on");
    }

    @Test void theEchoOfItsOwnWriteIsNoChoiceOfTheUser() {
        // Auto's own write echoes as an EV_FEATURE: no hand change
        Vendor v = new Vendor(); v.hdr = 1; v.label = 1; v.value = "native";
        Driver d = driver(v);
        d.event("signal", "13:Hdrtype:1");
        d.tick();
        d.event("feature", "picture.gamut=bt2020");
        d.tick();
        assertTrue(v.kv.getOrDefault("off", "").isEmpty(), "Auto's own write comes back as an event: not taken as the user's");
    }

    @Test void anotherPictureModeStaysOnAuto() {
        // another picture mode is not touched by the first one's off state
        Vendor v = new Vendor(); v.hdr = 1; v.label = 1; v.value = "native";
        Driver d = driver(v);
        d.event("feature", "picture.gamut=p3");
        d.tick();                                                   // off for movie
        v.mode = "standard"; v.value = "native";
        d.event("signal", "13:Hdrtype:1");
        d.tick();
        assertEquals(List.of("1:standard:1=bt2020"), v.writes, "off for movie, standard still works");
    }

    @Test void theSwitchOffGivesTheSlotOnScreenBack() {
        // the switch goes off: the slot on screen gets the user's value
        Vendor v = new Vendor(); v.hdr = 1; v.label = 1; v.value = "native";
        Driver d = driver(v);
        d.event("signal", "13:Hdrtype:1");
        d.tick();
        v.enabled = false;
        v.writes.clear();
        d.stop();
        assertEquals(List.of("1:movie:1=native"), v.writes, "switch off: the slot on screen is given back its Native");
        assertEquals("1", v.kv.get("switch"), "... the next start is a fresh one");
        v.enabled = true;
        Driver again = driver(v);
        assertTrue(v.kv.get("switch").isEmpty(), "... which turns Auto on for every mode again");
    }

    @Test void aStopWritesNothingOverAValueOfTheUser() {
        // the value on screen is the user's: nothing is given back
        Vendor v = new Vendor(); v.hdr = 1; v.label = 1; v.value = "native";
        Driver d = driver(v);
        d.event("signal", "13:Hdrtype:1");
        d.tick();
        v.value = "p3";
        v.writes.clear();
        d.stop();
        assertTrue(v.writes.isEmpty(), "stop with a value that is not Auto's: nothing written");
    }

    @Test void aSleepGivesNothingBackAndForgetsNothing() {
        // sleep (the switch still on): nothing marked, nothing given back, the memory stays
        Vendor v = new Vendor(); v.hdr = 1; v.label = 1; v.value = "native";
        Driver d = driver(v);
        d.event("signal", "13:Hdrtype:1");
        d.tick();
        v.writes.clear();
        d.stop();
        assertTrue(v.writes.isEmpty() && v.kv.getOrDefault("switch", "").isEmpty(), "stop while the switch is on (sleep): no write, the next start is no fresh one");
    }

    /** The module stops in the middle of a check: what the check says of Auto does not stay under the row, and no other one comes. */
    @Test void aStopWaitsForTheCheckAtWork() throws Exception {
        Vendor v = new Vendor(); v.hdr = 1; v.label = 1; v.value = "native";
        Driver d = driver(v);
        Thread[] stop = {null};
        v.onRead = () -> {
            v.onRead = null;
            stop[0] = new Thread(d::stop);
            stop[0].start();
            while (stop[0].isAlive() && stop[0].getState() != Thread.State.BLOCKED) Thread.onSpinWait();
        };
        d.event("signal", "13:Hdrtype:1");
        d.tick();
        stop[0].join(60_000);
        assertEquals("null", v.picks.get(v.picks.size() - 1), "the last word is that Auto stands for nothing");
        int reads = v.reads;
        d.event("signal", "13:Hdrtype:1");
        run(d, v, 5_000);
        assertEquals(reads, v.reads, "nothing is read after the stop");
    }

    @Test void eachInputHasItsOwnChoice() {
        // per input: Auto, Native for an external LUT, a fixed colour space; each input its own
        Vendor v = new Vendor(); v.port = 2; v.hdr = 1; v.label = 1; v.value = "bt709";
        Driver d = driver(v);
        d.event("feature", "org.lumen.module.autocolorspace/autocs_input=native_ext");
        d.tick();
        assertEquals("2=native_ext", v.kv.get("inputs"), "choice Native (external 3D LUT) kept for input 2");
        v.now += 6_000;
        d.event("signal", "13:Hdrtype:1");
        d.tick();
        assertEquals(List.of("2:movie:1=native"), v.writes, "input 2 on Native (external 3D LUT): the slot gets Native, whatever the label says");
        v.port = 1; v.value = "native"; v.writes.clear();
        d.event("signal", "13:Hdrtype:1");
        d.tick();
        assertEquals(List.of("1:movie:1=bt2020"), v.writes, "input 1 is still Auto: BT.2020 for the HDR10 label");
        assertEquals("auto", v.shownChoice, "the row follows the input on screen");
        v.port = 3; v.value = "native"; v.writes.clear();
        d.event("feature", "org.lumen.module.autocolorspace/autocs_input=bt709");
        d.tick();
        v.now += 6_000;
        d.event("signal", "13:Hdrtype:1");
        d.tick();
        assertEquals(List.of("3:movie:1=bt709"), v.writes, "fixed BT.709 on input 3 whatever the label");
        assertEquals("2=native_ext,3=bt709", v.kv.get("inputs"), "choices are kept per input");
    }

    @Test void aSlotThatHoldsNativeAlreadyIsNotWritten() {
        // Auto does not write on an input whose slot already holds the external LUT value
        Vendor v = new Vendor(); v.port = 2; v.hdr = 0; v.label = 3; v.value = "native";
        Driver d = driver(v);
        d.event("feature", "org.lumen.module.autocolorspace/autocs_input=native_ext");
        d.tick();
        d.event("signal", "13:Hdrtype:0");
        d.tick();
        assertTrue(v.writes.isEmpty(), "Native already on screen on the external-LUT input: nothing written");
    }

    @Test void anUnknownChoiceStoresNothing() {
        // a choice that is none of ours is dropped
        Vendor v = new Vendor(); v.port = 2;
        Driver d = driver(v);
        d.event("feature", "org.lumen.module.autocolorspace/autocs_input=srgb");
        d.tick();
        assertTrue(v.kv.getOrDefault("inputs", "").isEmpty(), "an unknown choice stores nothing");
    }

    @Test void onlyTextsOfItsOwnAreReadFromTheMemory() {
        Vendor v = new Vendor(); v.kv.put("inputs", "2=native_ext,9=bt709,1=junk,3=p3");
        Memory m = new Memory(v);
        assertTrue(m.choice(2).equals("native_ext") && m.choice(3).equals("p3")
                && m.choice(1).equals("auto"), "stored choices: only inputs 1..4 with a known token");
        v = new Vendor(); v.kv.put("slots", "1.movie.1=Bad Text:x");
        assertTrue(new Memory(v).slotCount() == 0, "a stored text that is not ours: nothing remembered");
    }

    @Test void theLaterChecksWriteWhenTheSignalWasStillChanging() {
        // the 10 s and the 20 s safety checks write when the earlier ones saw a signal that was still changing
        for (long until : new long[] {9_000, 19_000}) {
            Vendor v = new Vendor(); v.hdr = 1; v.label = 1; v.value = "native";
            final Vendor fv = v;
            final long[] start = {v.now};
            Driver d = driver(v);
            d.event("signal", "0:status:3");
            final long stop = until;
            v.onRead = () -> fv.label = (fv.now < start[0] + stop && fv.reads % 2 == 1) ? -1 : 1;
            run(d, v, until + 500);
            assertTrue(v.writes.isEmpty(), "the label still flickers until " + until + " ms: no write before the check after it");
            run(d, v, 1_800);
            assertEquals(List.of("1:movie:1=bt2020"), v.writes, "... the safety check at " + (until == 9_000 ? "10" : "20") + " s writes once");
        }
    }

    @Test void theTwoReadsOfACheckAreHalfASecondApart() {
        // the two reads of a check are GAP_MS apart
        Vendor v = new Vendor(); v.hdr = 1; v.label = 1; v.value = "native";
        Driver d = driver(v);
        d.event("signal", "13:Hdrtype:1");
        d.tick();
        assertTrue(v.readAt.size() >= 2 && v.readAt.get(1) - v.readAt.get(0) >= Driver.GAP_MS, "the two reads of a check are 500 ms apart");
    }

    @Test void theSameValuePickedByHandLaterIsAChoice() {
        // the user's own pick of the same value, long after Auto's write, is a pick by hand, not an echo
        Vendor v = new Vendor(); v.hdr = 1; v.label = 1; v.value = "native";
        Driver d = driver(v);
        d.event("signal", "13:Hdrtype:1");
        d.tick();
        v.now += 10_000;
        d.event("feature", "picture.gamut=bt2020");
        d.tick();
        assertEquals("movie", v.kv.get("off"), "the same value picked by hand 10 s after Auto's write: Auto off for the mode");
    }

    @Test void theFirstValueOfTheUserIsTheOneToGiveBack() {
        // the user's value stays the first one when the vendor's reload put another one in between
        Vendor v = new Vendor(); v.hdr = 1; v.label = 1; v.value = "native";
        Driver d = driver(v);
        d.event("signal", "13:Hdrtype:1");
        d.tick();
        v.value = "p3";                                              // a reload loaded another stored value, no menu event
        d.event("signal", "13:Hdrtype:1");
        d.tick();
        assertEquals("1.movie.1=native:bt2020", v.kv.get("slots"), "the second write keeps the user's first value as the one to give back");
    }

    @Test void aSlotWithAnotherValueBelongsToTheUser() {
        // a slot whose value is no longer Auto's is the user's, never written back
        Vendor v = new Vendor(); v.hdr = 0; v.label = 3; v.value = "native";
        Driver d = driver(v);
        d.event("signal", "13:Hdrtype:0");
        d.tick();
        v.hdr = 1; v.label = 1; v.value = "native";
        d.event("signal", "13:Hdrtype:1");
        d.tick();
        d.event("feature", "picture.gamut=p3");                        // off for movie
        d.tick();
        v.hdr = 0; v.label = 3; v.value = "p3"; v.writes.clear();    // the SDR slot now shows p3: not Auto's bt709
        d.event("signal", "13:Hdrtype:0");
        d.tick();
        assertTrue(v.writes.isEmpty() && !v.kv.get("slots").contains("1.movie.0"), "Auto off, the slot shows a value that is not Auto's: nothing written, slot forgotten");
    }

    @Test void switchedOnAgainAutoIsOnForEveryPictureMode() {
        // the switch back on after it was off gives every picture mode back
        Vendor v = new Vendor(); v.hdr = 1; v.label = 1; v.value = "native";
        Driver d = driver(v);
        d.event("signal", "13:Hdrtype:1");
        d.tick();
        d.event("feature", "picture.gamut=p3");
        d.tick();
        assertEquals("movie", v.kv.get("off"), "(setup) off for movie");
        v.enabled = false;
        d.stop();
        v.enabled = true;
        driver(v);
        assertTrue(v.kv.getOrDefault("off", "").isEmpty(), "switched on again: Auto is on for every picture mode");
    }

    @Test void theMemoryIsBounded() {
        // the memory is bounded and reads only inputs 1..4
        Memory mem = new Memory(new Vendor());
        for (int i = 0; i < 130; i++) mem.wrote("1.m" + i + ".0", "native", "bt2020", true);
        assertTrue(mem.slotCount() == Memory.MAX_SLOTS, "the slot memory keeps at most " + Memory.MAX_SLOTS);
        Vendor st = new Vendor();
        st.kv.put("inputs", "9=bt709,2=native_ext");
        Memory many = new Memory(st);
        assertTrue(many.choice(9).equals("auto") && many.choice(2).equals("native_ext"), "a stored choice of an input that is not 1..4 is dropped");
    }

    @Test void aChoiceForTheInputIsLookedAtWithoutAnotherEvent() {
        // a pick on the input row is looked at without waiting for another event
        Vendor v = new Vendor(); v.port = 2; v.hdr = 1; v.label = 1; v.value = "bt2020";
        Driver d = driver(v);
        run(d, v, 26_000);                                           // the start's checks are used up
        d.event("feature", "org.lumen.module.autocolorspace/autocs_input=native_ext");
        v.writes.clear();
        run(d, v, 6_000);
        assertEquals(List.of("2:movie:1=native"), v.writes, "a new choice for the input: its own check follows, Native written");
    }

    @Test void inBoostTheDriverWritesNothingAndSaysWhy() {
        // the driver end to end: Boost writes nothing and clears the pick; the next event after Boost writes once
        Vendor v = new Vendor(); v.hdr = 1; v.label = 1; v.value = "native"; v.switchable = Boolean.FALSE;
        Driver d = driver(v);
        d.event("signal", "13:Hdrtype:1");
        d.tick();
        assertTrue(v.writes.isEmpty(), "lens: the driver in Boost writes nothing");
        assertEquals(List.of("null"), v.picks, "lens: ... and clears what Auto stands for");
        assertTrue(v.log.stream().anyMatch(s -> s.contains("not switchable in this lens mode")), "lens: ... and says why in its log");
        v.switchable = Boolean.TRUE;
        v.now += 6_000;
        d.event("signal", "13:Hdrtype:1");
        d.tick();
        assertEquals(List.of("1:movie:1=bt2020"), v.writes, "lens: back in the 3-segment mode the next event writes once");
        assertEquals("bt2020", v.picks.get(v.picks.size() - 1), "lens: ... and Auto stands for BT.2020 again");
    }

    /** The source changes from BT.709 to BT.2020 at the same rate, and the vendor sends no event: the look at the label finds it. */
    @Test void aLabelThatChangesWithoutAnEventIsFollowed() {
        Vendor v = new Vendor(); v.label = 3; v.value = "bt709";
        Driver d = driver(v);
        run(d, v, 21_000);
        int reads = v.reads;
        run(d, v, 60_000);
        assertEquals(6, v.looks, "one look in ten seconds");
        assertTrue(v.reads == reads && v.writes.isEmpty(), "... and nothing else while the label stays");
        v.label = 1;
        run(d, v, 16_000);
        assertEquals(List.of("1:movie:0=bt2020"), v.writes, "BT.2020 without an event: written after the look and its check");
        v.label = 3;
        run(d, v, 5_000);
        assertEquals(1, v.writes.size(), "the source goes back behind the write of that event: not twice in one event");
        run(d, v, 36_000);
        assertEquals(List.of("1:movie:0=bt2020", "1:movie:0=bt709"), v.writes, "... but it is not forgotten either");
        assertEquals("bt709", v.picks.get(v.picks.size() - 1), "... and Auto stands for BT.709");
    }

    /** A projector that refuses the new colour space is not asked for it every ten seconds. */
    @Test void aLookAsksForNoSecondWrite() {
        Vendor v = new Vendor(); v.label = 3; v.value = "bt709"; v.refuse = "rules_office";
        Driver d = driver(v);
        run(d, v, 21_000);
        v.label = 1;
        run(d, v, 300_000);
        assertEquals(1, v.writes.size(), "one try for the label that the look found");
        assertTrue(v.reads <= 12, "the checks of the start and of that look: " + v.reads);
    }

    @Test void aLookIsMadeOnlyWhereTheLabelDecidesAnSdrPicture() {
        java.util.Map<String, java.util.function.Consumer<Vendor>> without = java.util.Map.of(
                "HDR has its event", v -> { v.hdr = 1; v.label = 1; },
                "the home screen", v -> v.port = 0,
                "no signal", v -> v.present = false,
                "the switch off", v -> v.enabled = false,
                "an input with a choice of its own", v -> v.kv.put("inputs", "1=native_ext"),
                "a picture mode that the user has taken", v -> v.kv.put("off", "movie"),
                "a game that keeps the colour space out", v -> v.closed = true);
        without.forEach((what, how) -> {
            Vendor v = new Vendor(); v.label = 3; v.value = "bt709";
            how.accept(v);
            run(driver(v), v, 90_000);
            assertEquals(0, v.looks, what);
        });
        java.util.Map<String, java.util.function.BiConsumer<Vendor, Driver>> until = java.util.Map.of(
                "the signal goes", (v, d) -> d.event("signal", "0:status:1"),
                "the user goes to the home screen", (v, d) -> { v.port = 0; d.event("source", "0"); },
                "the user picks a colour space by hand", (v, d) -> { v.value = "p3"; d.event("feature", "picture.gamut=p3"); },
                "the switch goes off", (v, d) -> v.enabled = false);
        until.forEach((what, how) -> {
            Vendor v = new Vendor(); v.label = 3; v.value = "bt709";
            Driver d = driver(v);
            run(d, v, 21_000);
            how.accept(v, d);
            run(d, v, 90_000);
            assertEquals(0, v.looks, what);
        });
    }

    /** An event of the vendor comes just before a look: the look would find a label that no check has seen yet, and put the check off. */
    @Test void aLookNeverDelaysTheCheckOfAnEvent() {
        Vendor v = new Vendor(); v.label = 3; v.value = "bt709";
        Driver d = driver(v);
        run(d, v, 30_000);
        v.label = 1;
        d.event("signal", "0:status:3");
        run(d, v, 5_500);
        assertEquals(List.of("1:movie:0=bt2020"), v.writes, "five seconds after the event");
    }

    /** A source that is not done at any of the three checks: the next look brings them again, also when the label is the one of before. */
    @Test void aSignalThatSettlesLateIsNotLeftAlone() {
        Vendor v = new Vendor(); v.label = 3; v.value = "bt709";
        Driver d = driver(v);
        run(d, v, 21_000);
        long late = v.now + 22_000;
        v.onRead = () -> v.hdr = v.now < late && v.reads % 2 == 1 ? 1 : 0;
        v.mode = "standard"; v.value = "native";
        d.event("picture_mode", "standard");
        run(d, v, 22_000);
        assertTrue(v.writes.isEmpty(), "(setup) still changing at 5, 10 and 20 s");
        run(d, v, 16_000);
        assertEquals(List.of("1:standard:0=bt709"), v.writes);
    }

    /** Lumen Core before level 19 knows nothing of the label alone: Auto waits for an event, as version 1.1 did. */
    @Test void anOlderCoreIsNoFault() {
        Vendor v = new Vendor(); v.label = 3; v.value = "bt709"; v.labels = false;
        Driver d = driver(v);
        run(d, v, 21_000);
        int reads = v.reads;
        v.label = 1;
        run(d, v, 60_000);
        assertTrue(v.reads == reads && v.writes.isEmpty(), "no answer to the look: nothing follows from it");
        d.event("signal", "0:status:3");
        run(d, v, 6_000);
        assertEquals(List.of("1:movie:0=bt2020"), v.writes, "... and the next event is followed as ever");
    }

    /** The user leaves the input in the second of the write: it landed, nobody saw it, and his own value must not be lost. */
    @Test void aWriteThatNobodySawIsRememberedAndNoRefusal() {
        for (int to : new int[] {0, 2}) {
            Vendor v = new Vendor(); v.label = 1; v.value = "p3";
            Driver d = driver(v);
            v.behindWrite = () -> { v.port = to; v.now += 3_500; };          // the vendor loads the other source first
            run(d, v, 6_000);
            assertEquals(List.of("1:movie:0=bt2020"), v.writes, "(setup) written while the user goes to " + to);
            assertEquals("1.movie.0=p3:bt2020", v.kv.get("slots"), "the value of the user is remembered");
            assertEquals("null", v.picks.get(v.picks.size() - 1), "... and nothing is said of the screen that nobody saw");
            d.event("feature", "picture.gamut=bt2020");
            d.tick();
            assertTrue(v.kv.getOrDefault("off", "").isEmpty(), "the echo of that write is no choice of the user");
            v.behindWrite = null;
            v.port = 1;
            d.event("source", "hdmi1");
            run(d, v, 6_000);
            assertEquals(1, v.writes.size(), "back on the input: it has its colour space already");
            v.enabled = false;
            d.tick();
            assertEquals("p3", v.value, "switched off: the user has his own back");
        }
    }

    /** Auto had written into that slot before: whether the write that nobody saw landed or not, the user has his own back. */
    @Test void aWriteThatNobodySawDoesNotReplaceTheOneBefore() {
        for (String takes : new String[] {"yes", "no"}) {
            Vendor v = new Vendor(); v.label = 3;
            Driver d = driver(v);
            run(d, v, 21_000);
            assertEquals("1.movie.0=native:bt709", v.kv.get("slots"), "(setup) BT.709 over the user's Native");
            for (int time = 0; time < 2; time++) {
                v.port = 1;
                v.label = 1;
                v.value = "bt709";
                v.takes = takes;
                v.behindWrite = () -> v.port = 0;
                d.event("signal", "0:status:3");
                run(d, v, 6_000);
                assertEquals("1.movie.0=native:bt709.bt2020", v.kv.get("slots"), "nobody saw BT.2020: the slot holds one of the two");
            }
            v.takes = "yes";
            v.behindWrite = null;
            v.port = 1;
            d.stop();
            d = driver(v);                                         // a sleep between: the memory is read again
            v.enabled = false;
            run(d, v, 6_000);
            assertEquals("native", v.value, "switched off, taken " + takes + ": the user's own is back");
            assertTrue(v.kv.get("slots").isEmpty(), "... and nothing is owed");
        }
    }

    @Test void aWriteThatWasSeenIsTheOnlyOneOfAuto() {
        Vendor v = new Vendor(); v.label = 3;
        Driver d = driver(v);
        run(d, v, 21_000);
        v.label = 1;
        d.event("signal", "0:status:3");
        run(d, v, 6_000);
        assertEquals("1.movie.0=native:bt2020", v.kv.get("slots"), "BT.709 before, BT.2020 now, both seen");
        v = new Vendor();
        Memory m = new Memory(v);
        m.wrote("1.movie.0", "native", "bt709", true);
        m.wrote("1.movie.0", "bt709", "bt2020", false);
        assertTrue(m.owns("1.movie.0", "bt709") && m.owns("1.movie.0", "bt2020") && !m.owns("1.movie.0", "native"), "one of the two");
        m.wrote("1.movie.0", "bt709", "bt2020", true);
        assertEquals("1.movie.0=native:bt2020", v.kv.get("slots"), "seen: BT.709 there would be the user's now");
    }

    @Test void aGiveBackThatNobodySawIsLookedAtAgain() {
        Vendor v = new Vendor(); v.label = 1; v.value = "p3";
        Driver d = driver(v);
        run(d, v, 6_000);
        v.takes = "no";
        v.behindWrite = () -> v.port = 0;
        v.enabled = false;
        d.tick();
        assertEquals("1.movie.0=p3:bt2020", v.kv.get("slots"), "nobody saw the user's value come back: it is still owed");
        v.takes = "yes";
        v.behindWrite = null;
        v.port = 1;
        d.event("source", "hdmi1");
        run(d, v, 6_000);
        assertTrue("p3".equals(v.value) && v.kv.get("slots").isEmpty(), "... and given at the next look");
    }

    /** The PC drops its signal for a while: the vendor still tells the old size, and no label, which means BT.709 for SDR. */
    @Test void nothingIsDecidedWhileTheSignalIsGone() {
        Vendor v = new Vendor(); v.label = 1; v.value = "bt2020";
        Driver d = driver(v);
        run(d, v, 21_000);
        int reads = v.reads;
        d.event("signal", "0:status:1");
        v.label = -1;
        run(d, v, 25_000);
        assertTrue(v.writes.isEmpty() && v.reads == reads, "gone for 25 s: nothing read, nothing written");
        assertEquals("null", v.picks.get(v.picks.size() - 1), "... and no line stands under the switch");
        d.event("signal", "0:status:3");
        v.label = 1;
        run(d, v, 6_000);
        assertTrue(v.writes.isEmpty() && "bt2020".equals(v.picks.get(v.picks.size() - 1)), "back: BT.2020 was never left");
        for (String[] event : new String[][] {{"signal", "13:Hdrtype:0"}, {"source", "hdmi2"}}) {
            d.event("signal", "0:status:1");
            v.value = "native";
            v.writes.clear();
            d.event(event[0], event[1]);
            run(d, v, 6_000);
            assertEquals(1, v.writes.size(), event[0] + ": the picture is there again");
        }
    }

    @Test void switchedOffWithoutASignalTheValueComesBackWithIt() {
        Vendor v = new Vendor(); v.hdr = 1; v.label = 1; v.value = "p3";
        Driver d = driver(v);
        run(d, v, 21_000);
        d.event("signal", "0:status:1");
        v.writes.clear();
        v.enabled = false;
        run(d, v, 25_000);
        assertTrue(v.writes.isEmpty(), "the vendor names no HDR type now: it would be the slot of another signal");
        d.event("signal", "0:status:3");
        run(d, v, 6_000);
        assertEquals("p3", v.value, "the signal is back: so is the user's value");
    }

    @Test void aUnitThatDoesNotTellItsLensModeIsWritten() {
        // the unit that does not tell never blocks
        Vendor v = new Vendor(); v.hdr = 1; v.label = 1; v.value = "native";
        Driver d = driver(v);
        d.event("signal", "13:Hdrtype:1");
        d.tick();
        assertEquals(List.of("1:movie:1=bt2020"), v.writes, "lens: a unit that does not tell the lens mode writes");
    }
}
