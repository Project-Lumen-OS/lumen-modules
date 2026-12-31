// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.blackframe;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.lumen.aipq.BlackFrame;
import org.lumen.moduleapi.ModuleRows;

/**
 * What the user chose on the two rows under the switch: how black a frame has to be, and how the light goes. A choice is
 * only rows for the rule's one tuning (BlackFrame.Tuning.parse), read after the shared black_frame.tsv: the rule, its
 * session and what brings the light back are the same for every choice. Plain Java.
 *
 * <p>The sensitivities, in codes of a captured frame (0..255 full range, 640 x 360, the brightest channel of a pixel). The capture is the
 * end of the picture's way, very likely behind the tone mapping, so a code is the same light on the wall in SDR, HDR10 and Dolby Vision:
 * (code / 255) ^ 2.2 of white, one number for all of them.
 * <ul>
 * <li>{@code black} (the default): nothing in the picture that an eye could find.
 *     <ul>
 *     <li>None above 3. The capture adds no noise: in the problem reports with a black picture every pixel reads 0, on one projector some
 *         read 1 in blue. A video of limited range is expanded before it, so its 16 reads 0. What is left is the smallest step of an 8 bit
 *         video, 1.2 in brightness and 2.1 in color, together 3.3. Code 3 is 1/17500 of white, less than what a projector with a contrast
 *         of 10000:1 shows as black. In 10 bit that step is 0.8, and in HDR10 less.</li>
 *     <li>512 pixels per 1920 x 1080 (56 of the capture) at 2 and 3: two blocks of 16 x 16 whose color a codec left one step off. More of
 *         them are a picture, a very dark one.</li>
 *     <li>0 and 1 are black however many they are: 1 is what rounding makes of black, and 1/196000 of white.</li>
 *     <li>The capture makes one pixel of 36, so it weakens a small light: a white one of a single 4K pixel reads 7, one of a 1920 x 1080
 *         film reads a ninth of its code. So every star of such a film above code 35, 1.3 % of white, keeps the light on by itself, and
 *         fainter ones when there are more than 56. If the capture picks pixels instead of taking their mean, a single one can be missed,
 *         and no number here helps.</li>
 *     </ul>
 *     Where a source lifts its black (a wrong range, a Dolby Vision black floor) the light stays on, which is the harmless side. So it does
 *     in a film whose black has grain: weak grain in an H.264 stream leaves 8000 pixels above 1. That film is what the next one is for.</li>
 * <li>{@code near}, the first one of 3.4: a pixel up to 4 is black; 2000 brighter ones per 1920 x 1080 (222 of the capture) may be noise,
 *     none of them above 12. A film's black stays at 0 to 5; one with strong grain has at most 220 pixels above 4, none above 11. But a
 *     room at codes 1 to 4 counts as black here too, and so does a lamp of 2 % of the width at code 12. A dark room (0 to 7) has over 10000
 *     pixels above 4 and a dim lamp over 1000, stars, a logo and a subtitle are above 12: those are pictures.</li>
 * <li>{@code dark}: the shared preset "video_black" (up to 16, 2000 pixels up to 64), the only one until 3.3: also a dark
 *     scene with that dim lamp in it (about 200 pixels above 16) counts as black.</li>
 * </ul>
 * The speeds: {@code fade} dims the light before it goes and lets it rise again (the shared rows); {@code instant}
 * switches it at the second black frame, without a dim, and so without a rise when it comes back.
 */
public final class Choice {
    /** The rows of the menu (assets/lumen_module/rows.tsv). */
    public static final String LEVEL = "black_frame_level", SPEED = "black_frame_speed";

    private static final Map<String, List<String>> LEVELS = Map.of(
            "black", List.of("level true_black 1 3 512", "preset true_black"),
            "near", List.of("level near_black 4 12 2000", "preset near_black"),
            "dark", List.of("preset video_black"));
    private static final Map<String, List<String>> SPEEDS = Map.of(
            "fade", List.of(),
            "instant", List.of("frames 2", "fade_out_ms 0"));

    private Choice() {}

    /** The Core event {@code name}, {@code value} says that the user of module {@code pkg} chose on one of the two rows. */
    public static boolean made(String pkg, String name, String value) {
        return ModuleRows.Row.chosen(pkg, LEVEL, name, value) != null || ModuleRows.Row.chosen(pkg, SPEED, name, value) != null;
    }

    /** The tuning for the values of the two rows; a value that is unread (null) or unknown is the row's default. */
    public static BlackFrame.Tuning tuning(List<String> shared, String level, String speed, List<String> problems) {
        List<String> rows = new ArrayList<>(shared);
        rows.addAll(LEVELS.getOrDefault(String.valueOf(level), LEVELS.get("black")));
        rows.addAll(SPEEDS.getOrDefault(String.valueOf(speed), SPEEDS.get("fade")));
        return BlackFrame.Tuning.parse(rows, problems);
    }
}
