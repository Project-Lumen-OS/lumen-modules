// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.blackframe;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.lumen.aipq.BlackFrame;
import org.lumen.moduleapi.CoreProtocol;
import org.lumen.moduleapi.ModuleRows;

/**
 * What the user chose on the two rows under the switch: how black a frame has to be, and how the light goes. A choice is
 * only rows for the rule's one tuning (BlackFrame.Tuning.parse), read after the shared black_frame.tsv: the rule, its
 * session and what brings the light back are the same for every choice. Plain Java.
 *
 * <p>The sensitivities, in codes of a captured frame (0..255 full range, 640 x 360), measured on pictures encoded as for
 * a disc and for a stream (H.264 3 and 8 Mbit/s, HEVC 10 bit):
 * <ul>
 * <li>{@code black} (the default): a pixel up to 4 is black; 2000 brighter ones per 1920 x 1080 (222 of the capture) may
 *     be noise, none of them above 12. A film's black stays at 0 to 5; one with strong grain has at most 220 pixels above
 *     4, none above 11. A dark room (0 to 7) has over 10000 pixels above 4 and a dim lamp over 1000, stars, a logo and a
 *     subtitle are above 12: those are pictures.</li>
 * <li>{@code near}: up to 8, as many noise pixels, none above 32: also that dark room counts as black, not the lamp.</li>
 * <li>{@code dark}: the shared preset "video_black" (up to 16, 2000 pixels up to 64), the only one until 3.3: also a dark
 *     scene with that lamp in it (about 200 pixels above 16) counts as black.</li>
 * </ul>
 * The speeds: {@code fade} dims the light before it goes and lets it rise again (the shared rows); {@code instant}
 * switches it at the second black frame, without a dim, and so without a rise when it comes back.
 */
public final class Choice {
    /** The rows of the menu (assets/lumen_module/rows.tsv). */
    public static final String LEVEL = "black_frame_level", SPEED = "black_frame_speed";

    private static final Map<String, List<String>> LEVELS = Map.of(
            "black", List.of("level true_black 4 12 2000", "preset true_black"),
            "near", List.of("level near_black 8 32 2000", "preset near_black"),
            "dark", List.of("preset video_black"));
    private static final Map<String, List<String>> SPEEDS = Map.of(
            "fade", List.of(),
            "instant", List.of("frames 2", "fade_out_ms 0"));

    private Choice() {}

    /** The Core event {@code name}, {@code value} says that the user of module {@code pkg} chose on one of the two rows. */
    public static boolean made(String pkg, String name, String value) {
        return CoreProtocol.EV_FEATURE.equals(name) && (value.startsWith(ModuleRows.Row.key(pkg, LEVEL) + "=")
                || value.startsWith(ModuleRows.Row.key(pkg, SPEED) + "="));
    }

    /** The tuning for the values of the two rows; a value that is unread (null) or unknown is the row's default. */
    public static BlackFrame.Tuning tuning(List<String> shared, String level, String speed, List<String> problems) {
        List<String> rows = new ArrayList<>(shared);
        rows.addAll(LEVELS.getOrDefault(String.valueOf(level), LEVELS.get("black")));
        rows.addAll(SPEEDS.getOrDefault(String.valueOf(speed), SPEEDS.get("fade")));
        return BlackFrame.Tuning.parse(rows, problems);
    }
}
