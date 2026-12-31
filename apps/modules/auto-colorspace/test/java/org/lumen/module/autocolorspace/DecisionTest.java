// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.autocolorspace;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;

import org.junit.jupiter.api.Test;

/** What Auto wants for each signal: the table of every label and HDR type, and when it decides nothing. */
public final class DecisionTest {
    private static final List<String> X50 = Vendor.X50, RS30 = Vendor.RS30, NO_P3 = Vendor.NO_P3;

    @Test void eachLabelAndHdrTypeHasItsColourSpace() {
        // {hdr, label, expected} on a row with DCI-P3 (the X50 list): the AVS measurements first
        Object[][] t = {
                // SDR
                {0, 1, "bt2020"}, {0, 3, "bt709"}, {0, -1, "bt709"}, {0, 2, "p3"},
                // HDR10, HDR10+, HLG, HDR Vivid: the label as sent; no label: BT.2020
                {1, 1, "bt2020"}, {1, 3, "bt709"}, {1, -1, "bt2020"}, {1, 2, "p3"},
                {5, 1, "bt2020"}, {5, 3, "bt709"}, {5, -1, "bt2020"},
                {4, 1, "bt2020"}, {4, 3, "bt709"}, {4, -1, "bt2020"},
                {6, 1, "bt2020"}, {6, 3, "bt709"}, {6, -1, "bt2020"},
                // Dolby Vision: TV-led (labelled 709, tunnelled) and LLDV (BT.2020 as sent)
                {2, 3, "bt2020"}, {2, 1, "bt2020"}, {2, -1, "bt2020"}, {2, 2, "p3"},
                // a code that is no label (native 4, Adobe RGB 7, unknown): leave it as it is
                {0, 4, null}, {1, 4, null}, {0, 7, null}, {2, 7, null}, {0, 5, null}, {0, 0, null},
                {0, Integer.MIN_VALUE, null}, {1, Integer.MIN_VALUE, null},
                // the HDR type unread
                {-1, 1, null}, {-1, -1, null}};
        for (Object[] r : t) {
            String got = AutoColorSpace.pick((Integer) r[0], (Integer) r[1], X50);
            assertTrue(Objects.equals(got, r[2]), "hdr " + r[0] + " label " + r[1] + " -> " + r[2]);
        }
        assertNull(AutoColorSpace.pick(0, 2, NO_P3), "DCI-P3 label on a row without DCI-P3: no change (never guessed)");
        assertNull(AutoColorSpace.pick(0, 7, RS30), "Adobe RGB never chosen (RS30 list, label 7)");
        assertNull(AutoColorSpace.pick(1, 1, Arrays.asList("native", "bt709")), "an HDR row without BT.2020: no change");
        // DCI-P3 and Adobe RGB are never the answer of "no label" or "BT.709"
        for (int hdr : new int[] {0, 1, 2, 4, 5, 6}) {
            for (int label : new int[] {-1, 1, 3}) {
                String g = AutoColorSpace.pick(hdr, label, RS30);
                assertTrue("bt2020".equals(g) || "bt709".equals(g), "hdr " + hdr + " label " + label + ": never P3, Adobe or Native");
            }
        }
    }

    @Test void nothingIsDecidedWithoutAnHdmiPictureThatWasRead() {
        Vendor v = new Vendor(); v.hdr = 1; v.label = 1; v.value = "native";
        // the machine on its own: nothing to decide for a unit that is not an HDMI input with a signal
        AutoColorSpace m = new AutoColorSpace(v);
        AutoColorSpace.Seen good = new AutoColorSpace.Seen(1, true, false, 1, 1, X50, "native", "movie");
        assertEquals("bt2020", m.evaluate(true, good, 0).write, "machine: the good case writes BT.2020");
        assertNull(m.evaluate(true, new AutoColorSpace.Seen(0, true, false, 1, 1, X50, "native", "movie"), 0).write, "machine: the internal player (port 0) decides nothing");
        assertNull(m.evaluate(true, new AutoColorSpace.Seen(1, false, false, 1, 1, X50, "native", "movie"), 0).write, "machine: no signal decides nothing");
        assertNull(m.evaluate(true, new AutoColorSpace.Seen(1, true, true, 1, 1, X50, "native", "movie"), 0).write, "machine: a game that keeps the colour space out decides nothing");
        assertNull(m.evaluate(false, good, 0).write, "machine: the switch off decides nothing");
        assertTrue(m.evaluate(true, new AutoColorSpace.Seen(1, true, false, 1, 1, X50, "native", null), 0).write == null
                        && m.evaluate(true, new AutoColorSpace.Seen(1, true, false, 1, 1, X50, null, "movie"), 0).write == null, "machine: an unread picture mode or colour space decides nothing");
        assertNull(m.evaluate(true, new AutoColorSpace.Seen(1, true, false, -1, 1, X50, "native", "movie"), 0).write, "machine: an unread HDR type decides nothing");
    }

    /** An HDR10 signal in BT.2020 on input 1, Native on screen. */
    static final AutoColorSpace.Seen seen(Boolean switchable) {
        return new AutoColorSpace.Seen(1, true, false, 1, 1, X50, "native", "movie", switchable);
    }

    /** The lens mode (dispcomm.ini LensDispSupportColorSpace {1, 0}): in Boost the vendor does not switch the colour space. */
    @Test void inBoostNothingIsWritten() {
        AutoColorSpace m = new AutoColorSpace(new Vendor());
        AutoColorSpace.Plan boost = m.evaluate(true, seen(Boolean.FALSE), 0);
        assertTrue(boost.write == null && boost.pick == null && boost.why.contains("lens mode"), "lens: the colour space is not switchable in this lens mode: nothing written, Auto stands for nothing");
        assertEquals("bt2020", m.evaluate(true, seen(Boolean.TRUE), 0).write, "lens: switchable: written as before");
        assertEquals("bt2020", m.evaluate(true, seen(null), 0).write, "lens: not told by the unit: written (the stock refusal of the row decides)");
        // a picture mode Auto is off for gives nothing back in the Boost lens mode either
        AutoColorSpace off = new AutoColorSpace(new Vendor());
        off.changedByHand(1, "movie", 1);
        assertNull(off.evaluate(true, seen(Boolean.FALSE), 0).write, "lens: no give-back write in Boost for a mode Auto is off for");
    }
}
