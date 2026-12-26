// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.soundinfo;

import static com.google.common.truth.Truth.assertWithMessage;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

/** A film may be damaged, or no film at all. Whatever is in it, no parser throws, none runs out of the room, and none out of its stack. */
class DamagedStreamsTest {
    private static final int ROUNDS = 3000;
    private final Random random = new Random(20261215);

    private interface Parser {
        void read(byte[] stream) throws Exception;
    }

    /** {@code rounds} streams, each of them {@code whole} with another damage. */
    private void damaged(int rounds, byte[] whole, Parser parser) throws Exception {
        for (int round = 0; round < rounds; round++) {
            byte[] stream = damage(whole);
            try {
                parser.read(stream);
            } catch (RuntimeException | StackOverflowError e) {
                throw new AssertionError("round " + round + ", " + stream.length + " bytes", e);
            }
        }
    }

    private byte[] damage(byte[] whole) {
        byte[] b = whole.clone();
        switch (random.nextInt(4)) {
            case 0 -> { for (int k = 1 + random.nextInt(8); k > 0; k--) b[random.nextInt(b.length)] ^= (byte) (1 << random.nextInt(8)); }
            case 1 -> b = Arrays.copyOf(b, random.nextInt(b.length + 1));
            case 2 -> { for (int k = 1 + random.nextInt(32); k > 0; k--) b[random.nextInt(b.length)] = (byte) random.nextInt(256); }
            default -> {
                int at = random.nextInt(b.length);
                Arrays.fill(b, at, Math.min(b.length, at + random.nextInt(64)), (byte) 0xFF);
            }
        }
        return b;
    }

    private static void sane(List<TrueHd.Found> found) {
        for (TrueHd.Found f : found) {
            assertWithMessage("a time").that(Double.isFinite(f.t)).isTrue();
            inTheRoom(f.frame);
        }
    }

    private static void inTheRoom(Oamd.Frame frame) {
        if (frame == null) return;
        for (float[] o : frame.objects) {
            if (o == null) continue;
            boolean in = Math.abs(o[0]) <= 1 && Math.abs(o[1]) <= 1 && Math.abs(o[2]) <= 1 && o[3] >= -128 && o[3] <= 15;
            assertWithMessage("in the room: %s", Arrays.toString(o)).that(in).isTrue();
        }
    }

    @Test void trueHdInAnyPieces() throws Exception {
        damaged(ROUNDS, Streams.trueHdStream(64), stream -> {
            TrueHd.Reader r = new TrueHd.Reader();
            for (int at = 0, n; at < stream.length; at += n) {
                n = Math.min(stream.length - at, 1 + random.nextInt(700));
                r.push(at / 1000.0, stream, at, n);
            }
            sane(r.found);
        });
    }

    @Test void objects() throws Exception { damaged(ROUNDS, Streams.oamd(true), stream -> inTheRoom(Oamd.read(stream))); }

    @Test void dolbyDigitalPlus() throws Exception {
        byte[] whole = Streams.cat(Streams.eac3Frame(false, true, Streams.container(Streams.oamd(false), 3), 400), Streams.eac3Frame(true, false, null, 100));
        damaged(ROUNDS, whole, stream -> {
            Eac3.Reader r = new Eac3.Reader();
            r.push(0, stream, 0, stream.length);
            sane(r.found);
        });
    }

    @Test void dts() throws Exception { damaged(ROUNDS, Streams.dtsCore(true), stream -> Dts.read(stream, 0, stream.length)); }

    @Test void matroska() throws Exception {
        damaged(ROUNDS / 10, Streams.mkv(), stream -> {
            Mkv film = Mkv.open(new FilmTest.Memory(stream));
            if (film != null) for (Mkv.Track track : film.audio) Analyzer.read(film, track, random.nextDouble() * 2, 3);
        });
    }

    @Test void theAnswersOfKodi() throws Exception {
        byte[] whole = new Player().call("{\"id\":1,\"method\":\"Player.GetProperties\"}").getBytes(StandardCharsets.UTF_8);
        damaged(ROUNDS, whole, stream -> Kodi.parse(new String(stream, StandardCharsets.UTF_8)));
    }

    @Test void bytesThatMeanNothing() throws Exception {
        for (int round = 0; round < ROUNDS; round++) {
            byte[] noise = new byte[random.nextInt(300)];
            random.nextBytes(noise);
            Oamd.read(noise);
            Emdf.scan(noise, 0, noise.length);
            Eac3.header(noise, 0, noise.length);
        }
    }
}
