// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.soundinfo;

import static com.google.common.truth.Truth.assertThat;
import static com.google.common.truth.Truth.assertWithMessage;

import java.io.FileNotFoundException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.lumen.core.OverlayCap;
import org.lumen.moduleapi.CoreProtocol;

/** The whole rule over a Kodi that the test plays and the overlay of Lumen Core itself: the card follows the film, and says why when there is none. */
class SoundInfoTest {
    private final Player player = new Player();
    /** What stood on the screen, null for no card. */
    private final List<Map<String, Object>> drawn = new ArrayList<>();
    private final List<String> opened = new ArrayList<>();
    private long now = 1_000_000;
    private int calls;
    private final OverlayCap overlay = new OverlayCap(() -> now, client -> true, drawn::add);
    private SoundInfo rule = rule(path -> new FilmTest.Memory(Streams.mkv()));

    private SoundInfo rule(SoundInfo.Files files) {
        return new SoundInfo((op, args) -> {
            calls++;
            return overlay.call(op.substring(op.indexOf('.') + 1), args == null ? new HashMap<>() : args, "the module");
        }, new Kodi(player), path -> {
            opened.add(path);
            return files.open(path);
        }, Player.TEXTS, Runnable::run, () -> now);
    }

    /** {@code ms} go by, then the rule looks. */
    private void ticks(long... ms) {
        for (long wait : ms) {
            now += wait;
            rule.tick();
        }
    }

    private Map<String, Object> card() { return drawn.isEmpty() ? null : drawn.get(drawn.size() - 1); }

    private String line() { return ((String[]) card().get(CoreProtocol.KEY_TEXT))[0]; }

    @Test void theCardShowsTheMomentOfTheFilm() {
        ticks(0, 300);
        assertThat(opened).containsExactly(player.file);
        assertThat(card().get(CoreProtocol.KEY_TITLE)).isEqualTo("Dolby TrueHD + Atmos");
        assertWithMessage("L, R and C sound, the LFE does not").that((int[]) card().get(CoreProtocol.KEY_BARS)).isEqualTo(new int[] {60, 60, 60, 0});
        assertWithMessage("the room").that(card().get(CoreProtocol.KEY_IMG)).isInstanceOf(byte[].class);
    }

    @Test void coreHearsOnlyOfAnotherCard() {
        ticks(0, 300);
        int before = calls;
        ticks(0);
        assertWithMessage("sooner than Core takes one").that(calls).isEqualTo(before);
        ticks(300);
        assertWithMessage("the same card").that(calls).isEqualTo(before);
    }

    @Test void whatIsMissingIsSaidForSomeSecondsAndThenTheFilmIsFree() {
        player.answers = false;
        ticks(0);
        assertThat(line()).isEqualTo("Kodi: allow remote control on this system");
        ticks(SoundInfo.STATUS_MS + 1500);
        assertThat(card()).isNull();
        player.answers = true;
        ticks(2000, 300);
        assertThat(card().get(CoreProtocol.KEY_TITLE)).isEqualTo("Dolby TrueHD + Atmos");
    }

    @Test void aFilmOnTheNetworkIsNotOpened() {
        player.file = "smb://nas/film.mkv";
        ticks(0);
        assertThat(line()).isEqualTo("Network files are not read yet");
        assertThat(opened).isEmpty();
    }

    @Test void anotherFilmIsOpenedAndTheEndTakesTheCardAway() {
        ticks(0, 300);
        player.file = "/storage/emulated/0/Movies/other.mkv";
        ticks(1000);
        assertThat(opened).hasSize(2);
        rule.end();
        assertThat(card()).isNull();
    }

    /** A film that knows whether it is open. */
    private static final class Film implements Mkv.Source, java.io.Closeable {
        final Mkv.Source bytes;
        boolean open = true;

        Film(byte[] bytes) { this.bytes = new FilmTest.Memory(bytes); }

        @Override public long size() throws java.io.IOException { return bytes.size(); }

        @Override public int read(long pos, byte[] b, int off, int len) throws java.io.IOException {
            if (!open) throw new java.io.IOException("closed");
            return bytes.read(pos, b, off, len);
        }

        @Override public void close() { open = false; }
    }

    /** Opening a film takes a while. Whoever changes it or turns the row off meanwhile leaves no file open, and the numbers of one film never stand over another. */
    @Test void aFilmThatNobodyWaitsForAnyMoreIsLetGo() {
        List<Film> films = new ArrayList<>();
        List<Runnable> reader = new ArrayList<>();
        rule = new SoundInfo((op, args) -> overlay.call(op.substring(op.indexOf('.') + 1), args == null ? new HashMap<>() : args, "the module"), new Kodi(player), path -> {
            films.add(new Film(Streams.mkv()));
            return films.get(films.size() - 1);
        }, Player.TEXTS, reader::add, () -> now);
        ticks(0);
        player.file = "/storage/emulated/0/Movies/other.mkv";
        ticks(1000);
        assertThat(reader).hasSize(2);
        reader.remove(1).run();                                                      // the second one is open first
        reader.remove(0).run();
        assertThat(films.stream().map(f -> f.open).toList()).containsExactly(true, false).inOrder();
        ticks(300);
        reader.remove(0).run();                                                      // its first ten seconds
        ticks(300);
        assertThat(card().get(CoreProtocol.KEY_TITLE)).isEqualTo("Dolby TrueHD + Atmos");
        rule.end();
        assertThat(films.get(0).open).isFalse();

        ticks(1000);                                                                 // the row goes off while a film is being opened
        rule.end();
        reader.remove(0).run();
        assertThat(films).hasSize(3);
        assertThat(films.get(2).open).isFalse();
    }

    /** A download that is not whole ends in the middle of a number. That must not end the process of the module, which Core would start again and again. */
    @Test void aDamagedFilmIsSaid() {
        rule = rule(path -> new Mkv.Source() {
            @Override public long size() { return 1_000; }

            @Override public int read(long pos, byte[] b, int off, int len) { throw new ArrayIndexOutOfBoundsException("cut off"); }
        });
        ticks(0, 300);
        assertThat(line()).isEqualTo(Player.TEXTS.get("si_st_track"));
    }

    @Test void aFileThatMayNotBeReadIsSaid() {
        rule = rule(path -> { throw new FileNotFoundException(path + " (Permission denied)"); });
        ticks(0, 300);
        assertThat(line()).isEqualTo("Sound info needs file access to the film");
    }
}
