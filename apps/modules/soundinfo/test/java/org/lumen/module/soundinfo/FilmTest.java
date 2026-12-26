// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.soundinfo;

import static com.google.common.truth.Truth.assertThat;
import static com.google.common.truth.Truth.assertWithMessage;

import com.google.common.collect.Range;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** A film in Matroska: the sound is found in it without reading the picture, and a stretch of it becomes the moments that are shown. */
class FilmTest {
    private final Memory file = new Memory(Streams.mkv());
    private Mkv film;

    /** A file that counts what is read of it. */
    static final class Memory implements Mkv.Source {
        private final byte[] b;
        long read;

        Memory(byte[] b) { this.b = b; }

        @Override public long size() { return b.length; }

        @Override public int read(long pos, byte[] d, int off, int len) {
            if (pos < 0 || pos >= b.length) return -1;
            int n = (int) Math.min(len, b.length - pos);
            System.arraycopy(b, (int) pos, d, off, n);
            read += n;
            return n;
        }
    }

    @BeforeEach void opens() throws IOException { film = Mkv.open(file); }

    /** When the blocks of a track from {@code from} on come. */
    private List<Double> blocks(int track, double from) throws IOException {
        List<Double> at = new ArrayList<>();
        film.read(film.audio.get(track), from, 10, (t, data, off, n) -> at.add(t));
        return at;
    }

    @Test void theSoundTracksAreListedInTheirOrder() throws IOException {
        assertThat(film.audio).hasSize(2);
        assertThat(film.audio.get(0).codec).isEqualTo("A_PCM/INT/LIT");
        assertWithMessage("the number by which Kodi names it").that(film.audio.get(1).audioIndex).isEqualTo(1);
        assertThat(film.durationS).isWithin(1e-9).of(2.0);
        assertWithMessage("no Matroska").that(Mkv.open(new Memory(new byte[64]))).isNull();
    }

    /** A film is read from USB beside the player: its picture is a hundred times its sound. */
    @Test void thePictureIsSteppedOver() throws IOException {
        file.read = 0;
        assertThat(blocks(0, 0)).containsExactly(0.0, 1.0).inOrder();
        assertThat(file.read).isLessThan(2 * Streams.pcmSecond().length + 20_000L);
    }

    @Test void aCueLeadsIntoTheMiddleOfTheFilm() throws IOException {
        assertThat(film.clusterFor(1.5)).isGreaterThan(film.clusterFor(0.5));
        assertThat(blocks(0, 1.2)).containsExactly(1.0);
    }

    /** The left channel is a constant half of the full scale, the right one is silent. The second block is laced: its sizes are no samples. */
    @Test void theLevelsOfPcmAreMeasured() throws IOException {
        Window w = Analyzer.read(film, film.audio.get(0), 0, 2);
        assertThat(w.measured).isTrue();
        assertThat(w.channels).isEqualTo(new String[] {"L", "R"});
        assertWithMessage("twelve moments a second").that(w.moments.size()).isIn(Range.closed(22, 26));
        for (Window.Moment m : List.of(w.moments.get(3), w.moments.get(w.indexAt(1.5)))) {
            assertThat(m.levels[0]).isWithin(0.01f).of(-6.0206f);
            assertThat(m.levels[1]).isEqualTo(Levels.SILENT);
        }
    }

    @Test void trueHdHasAMomentForEveryUnitAndTheChannelsOfItsBed() throws IOException {
        Window w = Analyzer.read(film, film.audio.get(1), 0, 2);
        assertThat(w.codec).isEqualTo(Window.Codec.TRUEHD);
        assertThat(w.objects).isTrue();
        assertThat(w.layout).isEqualTo("7.1");
        assertThat(w.channels).isEqualTo(new String[] {"L", "R", "C", "LFE"});
        assertWithMessage("moments of both clusters, those of the laced frames too").that(w.moments).hasSize(2400);
        assertThat(w.moments.get(w.indexAt(1.5)).t).isWithin(0.01).of(1.5);
    }
}
