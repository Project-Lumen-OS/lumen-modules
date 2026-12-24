// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.picturehud;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The words of the line: {@code HDR10 | APL 2.5% P99.5 81% | Laser 553/1000 (L=0.55)}. The same in every language (names
 * of signals and measures). What the projector cannot tell is left out, never shown empty or as a zero. Plain Java.
 */
final class HudLine {
    private static final String SEP = " | ";

    private HudLine() {}

    /**
     * @param hdrType    the signal reader's kind ({@link #signal}), null unread
     * @param aplPermille the frame's mean Y' in per mille of 255, negative unknown
     * @param p995       the Y' code below which 99.5 % of the frame's pixels lie (0..255), negative unknown
     * @param light      the light on screen of {@code full}, negative unknown
     */
    static String of(Integer hdrType, int aplPermille, int p995, int light, int full) {
        List<String> parts = new ArrayList<>();
        String signal = signal(hdrType), frame = frame(aplPermille, p995);
        if (signal != null) parts.add(signal);
        if (frame != null) parts.add(frame);
        if (light >= 0 && full > 0) parts.add(String.format(Locale.ROOT, "Laser %d/%d (L=%.2f)", light, full, (double) light / full));
        return String.join(SEP, parts);
    }

    /** "APL 2.5% P99.5 81%", one of the two when the other is unknown, null without both. */
    private static String frame(int aplPermille, int p995) {
        String apl = aplPermille < 0 ? null : String.format(Locale.ROOT, "APL %.1f%%", aplPermille / 10.0);
        String p = p995 < 0 ? null : "P99.5 " + Math.round(p995 * 100.0 / 255) + "%";
        if (apl == null) return p;
        return p == null ? apl : apl + " " + p;
    }

    /**
     * The signal's name from signal.info hdr_type (0 SDR, 1 HDR10, 2 Dolby Vision, 4 HLG, 5 HDR10+, 6 HDR Vivid); null
     * when unread or a kind without a name.
     */
    private static String signal(Integer hdrType) {
        if (hdrType == null) return null;
        switch (hdrType) {
            case 0: return "SDR";
            case 1: return "HDR10";
            case 2: return "DV";
            case 4: return "HLG";
            case 5: return "HDR10+";
            case 6: return "Vivid";
            default: return null;
        }
    }
}
