// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.hdr;

import static com.google.common.truth.Truth.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import org.junit.jupiter.api.Test;

/** The wire format of adb. */
class AdbProtocolTest {
    private static final byte[] OPEN = AdbProtocol.encode(AdbProtocol.OPEN, 7, 0, "shell:id\0".getBytes(StandardCharsets.US_ASCII));

    @Test void aMessageIsAHeaderOf24BytesAndItsPayload() {
        assertThat(OPEN).hasLength(24 + 9);
        assertThat(new String(OPEN, 0, 4, StandardCharsets.US_ASCII)).isEqualTo("OPEN");
        assertThat(Arrays.copyOfRange(OPEN, 20, 24)).isEqualTo(new byte[] {~'O', ~'P', ~'E', ~'N'});
        assertThat(AdbProtocol.sum(new byte[] {(byte) 0xff, 1})).isEqualTo(256);
    }

    @Test void whatIsWrittenIsReadAgain() throws IOException {
        AdbProtocol.Message m = AdbProtocol.read(new ByteArrayInputStream(OPEN));
        assertThat(m.command).isEqualTo(AdbProtocol.OPEN);
        assertThat(m.arg0).isEqualTo(7);
        assertThat(new String(m.data, StandardCharsets.US_ASCII)).isEqualTo("shell:id\0");
    }

    @Test void aBrokenHeaderIsRefused() {
        byte[] broken = OPEN.clone();
        broken[20] ^= 1;
        assertThrows(IOException.class, () -> AdbProtocol.read(new ByteArrayInputStream(broken)));
    }
}
