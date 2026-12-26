// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.soundinfo;

import static com.google.common.truth.Truth.assertThat;
import static com.google.common.truth.Truth.assertWithMessage;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

/**
 * The objects of real TrueHD tracks as another reader, the crate truehd, has them. Nobody may give such tracks away, so they are no part of this repository: SOUNDINFO_REF_DIR is a folder with
 * them, and beside each FILE its dump as FILE.ref.txt.
 */
@EnabledIfEnvironmentVariable(named = "SOUNDINFO_REF_DIR", matches = ".+")
class RealFilmsTest {
    @Test void everyObjectIsWhereTheOtherReaderHasIt() throws IOException {
        List<Path> dumps;
        try (Stream<Path> files = Files.list(Path.of(System.getenv("SOUNDINFO_REF_DIR")))) {
            dumps = files.filter(f -> f.toString().endsWith(".ref.txt")).sorted().toList();
        }
        assertThat(dumps).isNotEmpty();
        for (Path dump : dumps) {
            byte[] track = Files.readAllBytes(Path.of(dump.toString().replace(".ref.txt", "")));
            TrueHd.Reader r = new TrueHd.Reader();
            r.push(0, track, 0, track.length);
            List<String> theirs = Files.readAllLines(dump).stream().filter(l -> l.startsWith("au=")).map(String::trim).toList();
            assertWithMessage("%s", dump.getFileName()).that(r.found.stream().map(RealFilmsTest::line).toList()).containsExactlyElementsIn(theirs).inOrder();
        }
    }

    /** One payload in the words of the dump. */
    private static String line(TrueHd.Found f) {
        return "au=" + f.unit + " off=" + f.offset + " n=" + f.frame.objectCount + " beds=" + f.frame.fixedCount + " bed="
                + Arrays.stream(f.frame.bedLabels).mapToObj(String::valueOf).collect(Collectors.joining(","))
                + Arrays.stream(f.frame.objects).map(o -> o == null ? " -" : String.format(Locale.ROOT, " %.3f,%.3f,%.3f,%d", o[0], o[1], o[2], (int) o[3])).collect(Collectors.joining());
    }
}
