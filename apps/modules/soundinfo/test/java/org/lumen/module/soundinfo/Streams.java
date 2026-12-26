// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.soundinfo;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Random;

/**
 * Streams for the tests, built bit by bit from the syntax of the formats: TrueHD access units with an Evolution frame, E-AC-3 and AC-3 frames with EMDF, a DTS core with its extension
 * substream, OAMD payloads, and a Matroska file with cues, lacing and a picture track to step over.
 */
final class Streams {
    private Streams() {}

    /** Writes bits, the highest one first. */
    static final class W {
        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        int cur, n;
        long bits;

        W put(long v, int count) {
            for (int i = count - 1; i >= 0; i--) bit((int) (v >> i & 1));
            return this;
        }

        W bit(int b) {
            cur = cur << 1 | b;
            n++;
            bits++;
            if (n == 8) {
                out.write(cur);
                cur = 0;
                n = 0;
            }
            return this;
        }

        W bytes(byte[] b) {
            for (byte x : b) put(x & 0xff, 8);
            return this;
        }

        /** EMDF variable_bits(n) of a value below 2^n (one group). */
        W var(long v, int count) { return put(v, count).bit(0); }

        byte[] done() {
            while (n != 0) bit(0);
            return out.toByteArray();
        }
    }

    // ------------------------------------------------------------------ OAMD
    /**
     * An OAMD payload: a standard bed of L, R, C, LFE (LFE silent) and one moving object at x 31/62, y 0 (the front
     * wall), z +1 (the ceiling), -6 dB; in two blocks when {@code twoBlocks}, the second moving it right by 2/62.
     */
    static byte[] oamd(boolean twoBlocks, boolean ext) {
        W body = new W();
        body.bit(0);                                  // b_discard_unknown_element
        body.put(0, 2);                               // sample_offset_code
        body.put(twoBlocks ? 1 : 0, 3);               // num_obj_info_blocks - 1
        for (int b = 0; b < (twoBlocks ? 2 : 1); b++) body.put(0, 6).put(0, 2);
        body.bit(1);                                  // b_reserved_data_not_present
        int blocks = twoBlocks ? 2 : 1;
        for (int o = 0; o < 5; o++) {
            for (int b = 0; b < blocks; b++) {
                body.bit(0);                          // active
                if (b > 0) body.put(2, 2);            // basic info status: as before
                else {
                    if (o == 3) body.put(1, 2);       // LFE: gain code 1 = silent
                    else if (o < 3) body.put(0, 2);   // 0 dB
                    else body.put(2, 2).put(20, 6);   // 14 - 20 = -6 dB
                    body.bit(1);                      // default priority
                }
                if (o == 4) {
                    if (b == 0) {
                        body.put(31, 6).put(0, 6).bit(1).put(15, 4);   // x, y, +z
                        body.bit(0);                  // no distance
                        body.put(0, 3).bit(1);        // zone, elevation
                        body.put(0, 2);               // size
                        body.bit(0);                  // no screen reference
                        body.bit(0);                  // snap
                    } else {
                        body.put(3, 2);               // render status: read
                        body.put(1, 4);               // only the position
                        body.bit(1);                  // differential
                        body.put(2, 3).put(0, 3).put(0, 3);
                        body.bit(0);                  // no distance
                        body.bit(0);                  // snap
                    }
                }
                body.bit(0);                          // no additional table data
            }
        }
        W full = new W();
        long bodyBits = body.bits;
        byte[] b = body.done();
        full.put(0, 2);                               // version
        full.put(4, 5);                               // 5 objects
        full.bit(0).put(5, 4);                        // not dynamic only; beds and dynamic objects
        full.bit(0).bit(0);                           // no distribution, one bed instance
        full.bit(0).bit(1).put(7, 10);                // not LFE only; standard: L/R, C, LFE
        full.put(0, 5);                               // one dynamic object
        full.bit(0);                                  // no alternate data
        full.put(ext ? 2 : 1, 4);                     // elements
        element(full, 1, b, bodyBits);
        if (ext) {
            W e = new W();
            e.bit(0);                                 // b_discard_unknown_element
            e.bit(0);                                 // no divergence blocks
            e.bit(1);                                 // extended precision positions
            for (int blk = 0; blk < (twoBlocks ? 2 : 1); blk++) e.bit(1).put(1, 3).put(1, 2);   // object 4: x + 2/310
            long bits = e.bits;
            element(full, 5, e.done(), bits);
        }
        return full.done();
    }

    static byte[] oamd(boolean twoBlocks) { return oamd(twoBlocks, false); }

    /** An OAMD element: its id, its size in bytes (variable bits) and the body padded to that size. */
    static void element(W full, int id, byte[] b, long bodyBits) {
        full.put(id, 4);
        int bytes = (int) ((bodyBits + 7) / 8);
        full.var(bytes - 1, 4);
        for (int i = 0; i < bodyBits; i++) full.bit(b[i / 8] >> (7 - i % 8) & 1);
        for (long i = bodyBits; i < (long) bytes * 8; i++) full.bit(0);
    }

    // ------------------------------------------------------------------ EMDF / Evolution
    /** An EMDF container (no sync): version 0, key 0, one OAMD payload with a sample offset, the end mark. */
    static byte[] container(byte[] payload, int sampleOffset) {
        W w = new W();
        w.put(0, 2).put(0, 3);
        w.put(Emdf.OAMD, 5);
        w.bit(sampleOffset >= 0 ? 1 : 0);
        if (sampleOffset >= 0) w.var(sampleOffset, 11);
        w.bit(0).bit(0).bit(0);                       // duration, group, coded data
        w.bit(1);                                     // discard unknown payload
        w.var(payload.length, 8);
        w.bytes(payload);
        w.put(0, 5);                                  // end
        w.put(0, 4);                                  // protection lengths
        return w.done();
    }

    // ------------------------------------------------------------------ TrueHD
    static byte[] majorSync(boolean atmos) {
        W w = new W();
        w.put(0xF8726FBAL, 32);
        w.put(0, 4).put(0, 1).put(0, 1).put(0, 2).put(0, 2).put(0, 2).put(15, 5).put(0, 2).put(79, 13);
        w.put(0xB752, 16).put(0x1000, 16).put(0, 16);
        w.bit(1).put(1500, 15);
        w.put(1, 4).put(0, 4).put(atmos ? 0x80 : 0, 8);
        for (int i = 0; i < 8; i++) w.put(0, 8);      // channel meaning, no extension
        w.put(0, 16);                                 // CRC (not checked here)
        return w.done();
    }

    /** One access unit: [major sync], one substream of {@code segWords} words, extra data with an Evolution frame. */
    static byte[] accessUnit(boolean major, boolean atmos, byte[] evo, int segWords) {
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        byte[] ms = major ? majorSync(atmos) : new byte[0];
        body.write(ms, 0, ms.length);
        int dirAt = body.size();
        body.write(segWords >> 8 & 0x0F);
        body.write(segWords & 0xff);
        for (int i = 0; i < segWords * 2; i++) body.write(0x55);
        if (evo != null) {
            int words = (2 + evo.length + 1 + 1) / 2;
            body.write(0x00 | words >> 8 & 0x0F);     // header nibble 0 (parity not checked by the reader)
            body.write(words & 0xff);
            body.write(evo.length >> 8 & 0x0F);
            body.write(evo.length & 0xff);
            body.write(evo, 0, evo.length);
            for (int i = 2 + evo.length; i < words * 2; i++) body.write(0);
        }
        byte[] b = body.toByteArray();
        int total = 4 + b.length;
        if (total % 2 != 0) total++;
        byte[] au = new byte[total];
        int lenWords = total / 2;
        au[0] = (byte) (lenWords >> 8 & 0x0F);
        au[1] = (byte) lenWords;
        au[2] = 0x12;
        au[3] = 0x34;
        System.arraycopy(b, 0, au, 4, b.length);
        int x = 0;
        for (int i = 0; i < 4; i++) x ^= au[i] & 0xff;
        x ^= au[4 + dirAt] & 0xff;
        x ^= au[4 + dirAt + 1] & 0xff;
        int fold = (x >> 4 ^ x) & 0xF;
        au[0] |= (byte) ((0xF ^ fold) << 4);
        return au;
    }

    static byte[] trueHdStream(int units) {
        ByteArrayOutputStream s = new ByteArrayOutputStream();
        byte[] evo = container(oamd(false), 0);
        for (int i = 0; i < units; i++) {
            byte[] au = accessUnit(i % 8 == 0, true, evo, 6);
            s.write(au, 0, au.length);
        }
        return s.toByteArray();
    }

    // ------------------------------------------------------------------ E-AC-3, AC-3
    static byte[] eac3Frame(boolean dependent, boolean joc, byte[] emdf, int words) {
        W w = new W();
        w.put(0x0B77, 16).put(dependent ? 1 : 0, 2).put(0, 3).put(words - 1, 11);
        w.put(0, 2).put(3, 2).put(dependent ? 2 : 7, 3).bit(dependent ? 0 : 1).put(16, 5);
        w.put(27, 5).bit(0);                          // dialnorm, no compr
        if (dependent) {
            w.bit(1).put(1 << 9, 16);                 // chanmap: Lrs/Rrs
        } else {
            w.bit(0).bit(0);                          // no mixing, no informational metadata
            w.bit(1).put(0, 6).put(joc ? 1 : 0, 8);   // addbsi: one byte, flag_ec3_extension_type_a
        }
        w.put(0, 7);
        if (emdf != null) w.put(Emdf.SYNC, 16).put(emdf.length, 16).bytes(emdf);
        byte[] head = w.done();
        byte[] f = new byte[words * 2];
        System.arraycopy(head, 0, f, 0, Math.min(head.length, f.length));
        return f;
    }

    static byte[] ac3Frame() {
        W w = new W();
        w.put(0x0B77, 16).put(0, 16).put(0, 2).put(30, 6).put(8, 5).put(0, 3).put(7, 3).put(1, 2).put(1, 2).bit(1);
        byte[] head = w.done();
        byte[] f = new byte[896 * 2];
        System.arraycopy(head, 0, f, 0, head.length);
        return f;
    }

    // ------------------------------------------------------------------ DTS
    static byte[] dtsCore(boolean exss) {
        W w = new W();
        w.put(Dts.CORE_SYNC & 0xFFFFFFFFL, 32).bit(1).put(31, 5).bit(0).put(15, 7).put(1023, 14);
        w.put(9, 6).put(13, 4).put(15, 5).put(0, 1).put(0, 4).put(0, 3).put(0, 1).put(0, 1).put(1, 2);
        byte[] head = w.done();
        byte[] f = new byte[1024 + (exss ? 64 : 0)];
        System.arraycopy(head, 0, f, 0, head.length);
        if (exss) {
            put32(f, 1024, Dts.EXSS_SYNC);
            put32(f, 1024 + 20, Dts.XLL_SYNC);
        }
        return f;
    }

    static void put32(byte[] b, int at, int v) {
        b[at] = (byte) (v >>> 24);
        b[at + 1] = (byte) (v >>> 16);
        b[at + 2] = (byte) (v >>> 8);
        b[at + 3] = (byte) v;
    }

    // ------------------------------------------------------------------ Matroska
    static byte[] el(int id, byte[] body) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        int n = id > 0xFFFFFF ? 4 : id > 0xFFFF ? 3 : id > 0xFF ? 2 : 1;
        for (int i = n - 1; i >= 0; i--) o.write(id >>> (8 * i) & 0xff);
        o.write(0x01);                                // 8-byte size
        for (int i = 6; i >= 0; i--) o.write((int) ((long) body.length >>> (8 * i)) & 0xff);
        o.write(body, 0, body.length);
        return o.toByteArray();
    }

    static byte[] uint(int id, long v) {
        byte[] b = new byte[8];
        for (int i = 0; i < 8; i++) b[i] = (byte) (v >>> (8 * (7 - i)));
        return el(id, b);
    }

    static byte[] flt(int id, double v) {
        long x = Double.doubleToLongBits(v);
        byte[] b = new byte[8];
        for (int i = 0; i < 8; i++) b[i] = (byte) (x >>> (8 * (7 - i)));
        return el(id, b);
    }

    static byte[] cat(byte[]... parts) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        for (byte[] p : parts) o.write(p, 0, p.length);
        return o.toByteArray();
    }

    static byte[] simpleBlock(int track, int tc, int flags, byte[] data) {
        return el(Mkv.SIMPLE_BLOCK, cat(new byte[] {(byte) (0x80 | track), (byte) (tc >> 8), (byte) tc, (byte) flags}, data));
    }

    /** 1 s of 16-bit stereo PCM at 48 kHz: left a constant half scale (-6.02 dB RMS), right silent. */
    static byte[] pcmSecond() {
        byte[] b = new byte[48_000 * 4];
        for (int i = 0; i < 48_000; i++) {
            b[i * 4] = 0x00;
            b[i * 4 + 1] = 0x40;
        }
        return b;
    }

    /** A Matroska file: a picture track (stepped over), a PCM track and a TrueHD track; two clusters with cues. */
    static byte[] mkv() {
        byte[] info = el(Mkv.INFO, cat(uint(Mkv.TIMESTAMP_SCALE, 1_000_000), flt(Mkv.DURATION, 2000)));
        byte[] video = el(Mkv.TRACK_ENTRY, cat(uint(Mkv.TRACK_NUMBER, 1), uint(Mkv.TRACK_TYPE, 1),
                el(Mkv.CODEC_ID, "V_MPEG4/ISO/AVC".getBytes(StandardCharsets.US_ASCII))));
        byte[] pcm = el(Mkv.TRACK_ENTRY, cat(uint(Mkv.TRACK_NUMBER, 2), uint(Mkv.TRACK_TYPE, 2),
                el(Mkv.CODEC_ID, "A_PCM/INT/LIT".getBytes(StandardCharsets.US_ASCII)),
                el(Mkv.AUDIO, cat(flt(Mkv.SAMPLING_FREQUENCY, 48_000), uint(Mkv.CHANNELS, 2), uint(Mkv.BIT_DEPTH, 16)))));
        byte[] thd = el(Mkv.TRACK_ENTRY, cat(uint(Mkv.TRACK_NUMBER, 3), uint(Mkv.TRACK_TYPE, 2),
                el(Mkv.CODEC_ID, "A_TRUEHD".getBytes(StandardCharsets.US_ASCII)),
                el(Mkv.AUDIO, cat(flt(Mkv.SAMPLING_FREQUENCY, 48_000), uint(Mkv.CHANNELS, 8)))));
        byte[] tracks = el(Mkv.TRACKS, cat(video, pcm, thd));
        byte[] stream = trueHdStream(2400);           // 2 s of access units
        int half = stream.length / 2;
        // cut at an access unit boundary near the middle
        int cutAt = 0;
        for (int p = 0; p < half; ) {
            int len = ((stream[p] & 0x0F) << 8 | stream[p + 1] & 0xff) * 2;
            p += len;
            cutAt = p;
        }
        byte[] pic = new byte[50_000];
        new Random(1).nextBytes(pic);
        byte[] second = pcmSecond();
        byte[] xiph = cat(new byte[] {1, (byte) 255, (byte) 255, 10}, Arrays.copyOfRange(stream, cutAt,
                stream.length));                       // two laced frames: the lace sizes are taken off
        byte[] c0 = el(Mkv.CLUSTER, cat(uint(Mkv.CLUSTER_TIMESTAMP, 0), simpleBlock(1, 0, 0x80, pic),
                simpleBlock(2, 0, 0x80, second),
                el(Mkv.BLOCK_GROUP, el(Mkv.BLOCK, cat(new byte[] {(byte) 0x83, 0, 0, 0},
                        Arrays.copyOf(stream, cutAt))))));
        byte[] c1 = el(Mkv.CLUSTER, cat(uint(Mkv.CLUSTER_TIMESTAMP, 1000), simpleBlock(1, 0, 0x80, pic),
                simpleBlock(2, 0, 0x82, cat(new byte[] {1, (byte) 255, (byte) 255, 10}, second)),   // Xiph laced PCM
                simpleBlock(3, 0, 0x82, xiph)));
        byte[] cuesDummy = cues(0, 0);
        long c0Pos = info.length + tracks.length + cuesDummy.length;
        byte[] cues = cues(c0Pos, c0Pos + c0.length);
        byte[] segment = el(Mkv.SEGMENT, cat(info, tracks, cues, c0, c1));
        byte[] ebml = el(Mkv.EBML, el(0x4282, "matroska".getBytes(StandardCharsets.US_ASCII)));
        return cat(ebml, segment);
    }

    static byte[] cues(long a, long b) {
        byte[] p0 = el(Mkv.CUE_POINT, cat(uint(Mkv.CUE_TIME, 0), el(Mkv.CUE_TRACK_POSITIONS,
                cat(uint(0xF7, 1), uint(Mkv.CUE_CLUSTER_POSITION, a)))));
        byte[] p1 = el(Mkv.CUE_POINT, cat(uint(Mkv.CUE_TIME, 1000), el(Mkv.CUE_TRACK_POSITIONS,
                cat(uint(0xF7, 1), uint(Mkv.CUE_CLUSTER_POSITION, b)))));
        return el(Mkv.CUES, cat(p0, p1));
    }

    static final class Mem implements Mkv.Source {
        final byte[] b;
        int reads;
        long bytes;

        Mem(byte[] b) { this.b = b; }

        @Override public long size() { return b.length; }

        @Override public int read(long pos, byte[] d, int off, int len) {
            if (pos < 0 || pos >= b.length) return -1;
            int n = (int) Math.min(len, b.length - pos);
            System.arraycopy(b, (int) pos, d, off, n);
            reads++;
            bytes += n;
            return n;
        }
    }
}
