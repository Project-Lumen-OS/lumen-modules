// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.hdr;

import static com.google.common.truth.Truth.assertThat;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.KeyFactory;
import java.security.Signature;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.RSAPublicKeySpec;
import java.util.Base64;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The app's own key for the adbd of the unit: adbd has to take its text and its signatures. */
class AdbKeyTest {
    /** test/fixtures/README.md: the public half of a throwaway key, and the text that {@code adb keygen} wrote for it. */
    @Test void thePublicKeyHasTheTextOfAdb() throws Exception {
        BigInteger n = null, e = null;
        for (String line : Units.fixture("adb_testkey.modulus").split("\n")) {
            if (line.startsWith("n=")) n = new BigInteger(line.substring(2).trim(), 16);
            if (line.startsWith("e=")) e = new BigInteger(line.substring(2).trim());
        }
        RSAPublicKey key = (RSAPublicKey) KeyFactory.getInstance("RSA").generatePublic(new RSAPublicKeySpec(n, e));
        assertThat(Base64.getEncoder().encodeToString(AdbKey.encodePublic(key))).isEqualTo(Units.fixture("adb_testkey.pub").trim().split(" ")[0]);
    }

    /** adbd takes its token for a SHA-1 digest: PKCS#1 v1.5 over the DigestInfo of SHA-1 and the token. */
    @Test void aTokenIsSignedAsAdbdChecksIt() throws Exception {
        AdbKey key = AdbKey.generate();
        byte[] token = new byte[20];
        for (int i = 0; i < token.length; i++) token[i] = (byte) (i * 13 + 5);
        byte[] signature = key.sign(token);
        assertThat(signature).hasLength(256);

        byte[] info = {0x30, 0x21, 0x30, 0x09, 0x06, 0x05, 0x2b, 0x0e, 0x03, 0x02, 0x1a, 0x05, 0x00, 0x04, 0x14};
        Signature javas = Signature.getInstance("NONEwithRSA");
        javas.initSign(key.priv);
        javas.update(info);
        javas.update(token);
        assertThat(signature).isEqualTo(javas.sign());
        Signature check = Signature.getInstance("NONEwithRSA");
        check.initVerify(key.pub);
        check.update(info);
        check.update(token);
        assertThat(check.verify(signature)).isTrue();
    }

    @Test void adbdIsGivenTheKeyWithAName() throws Exception {
        AdbKey key = AdbKey.generate();
        assertThat(new String(key.publicPayload("lumen-hdr@projector"), StandardCharsets.US_ASCII))
                .isEqualTo(Base64.getEncoder().encodeToString(AdbKey.encodePublic(key.pub)) + " lumen-hdr@projector\0");
    }

    /** A new key would be a new question on the screen. */
    @Test void aKeyIsMadeOnceAndKept(@TempDir Path dir) throws Exception {
        AdbKey first = AdbKey.loadOrCreate(dir.toFile()), second = AdbKey.loadOrCreate(dir.toFile());
        assertThat(second.pub.getModulus()).isEqualTo(first.pub.getModulus());
        assertThat(second.priv.getPrivateExponent()).isEqualTo(first.priv.getPrivateExponent());
        assertThat(first.pub.getModulus().bitLength()).isEqualTo(2048);
        assertThat(first.pub.getPublicExponent()).isEqualTo(BigInteger.valueOf(65537));
    }
}
