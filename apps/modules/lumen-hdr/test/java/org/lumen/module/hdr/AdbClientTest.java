// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.hdr;

import static com.google.common.truth.Truth.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigInteger;
import java.nio.channels.Channels;
import java.nio.channels.Pipe;
import java.nio.charset.StandardCharsets;
import java.security.interfaces.RSAPublicKey;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The client against an adbd that the test plays: a key that it knows, one that it does not, its services, its refusals. */
class AdbClientTest {
    private static final String NAME = "lumen-hdr@projector";
    private static final byte[] TOKEN = new byte[20];
    private static AdbKey key;

    @BeforeAll static void aKey() throws Exception {
        Arrays.fill(TOKEN, (byte) 7);
        key = AdbKey.generate();
    }

    /** Two pipes of NIO: the piped streams of java.io break when a thread that wrote ends. */
    private static final class Adbd {
        final List<String> got = new ArrayList<>();
        private final InputStream fromClient, toClient;
        private final OutputStream toServer, fromServer;

        Adbd() throws IOException {
            Pipe up = Pipe.open(), down = Pipe.open();
            toServer = Channels.newOutputStream(up.sink());
            fromClient = Channels.newInputStream(up.source());
            fromServer = Channels.newOutputStream(down.sink());
            toClient = Channels.newInputStream(down.source());
        }

        AdbClient client() { return new AdbClient(toClient, toServer, () -> { }, null); }

        AdbProtocol.Message read() throws IOException {
            AdbProtocol.Message m = AdbProtocol.read(fromClient);
            got.add(AdbProtocol.name(m.command) + " " + m.arg0 + " " + m.arg1);
            return m;
        }

        void send(int command, int arg0, int arg1, byte[] data) throws IOException {
            fromServer.write(AdbProtocol.encode(command, arg0, arg1, data));
            fromServer.flush();
        }

        void send(int command, int arg0, int arg1, String text) throws IOException { send(command, arg0, arg1, text.getBytes(StandardCharsets.UTF_8)); }

        void token() throws IOException { send(AdbProtocol.AUTH, 1, 0, TOKEN); }

        void connected() throws IOException { send(AdbProtocol.CNXN, AdbProtocol.VERSION, 4096, "device::ro.product.name=x50"); }

        void goesAway() throws IOException { fromServer.close(); }
    }

    private interface Script {
        void run() throws IOException;
    }

    /** adbd does this beside the client; {@code join()} gives what went wrong there. */
    private static CompletableFuture<Void> meanwhile(Script script) {
        CompletableFuture<Void> done = new CompletableFuture<>();
        Thread t = new Thread(() -> {
            try {
                script.run();
                done.complete(null);
            } catch (Throwable e) {
                done.completeExceptionally(e);
            }
        }, "adbd");
        t.setDaemon(true);
        t.start();
        return done;
    }

    private Adbd adbd;
    private AdbClient client;
    private final AtomicBoolean asked = new AtomicBoolean();

    @BeforeEach void connects() throws IOException {
        adbd = new Adbd();
        client = adbd.client();
    }

    private static boolean verifies(RSAPublicKey pub, byte[] signature) {
        byte[] block = AdbKey.fixed(new BigInteger(1, signature).modPow(pub.getPublicExponent(), pub.getModulus()), 256, false);
        return block[0] == 0 && block[1] == 1 && Arrays.equals(Arrays.copyOfRange(block, 236, 256), TOKEN);
    }

    @Test void aKeyThatAdbdKnowsNeedsNoQuestionOnTheScreen() throws Exception {
        CompletableFuture<Void> server = meanwhile(() -> {
            assertThat(adbd.read().command).isEqualTo(AdbProtocol.CNXN);
            adbd.token();
            AdbProtocol.Message answer = adbd.read();
            assertThat(answer.command).isEqualTo(AdbProtocol.AUTH);
            assertThat(answer.arg0).isEqualTo(AdbProtocol.AUTH_SIGNATURE);
            assertThat(verifies(key.pub, answer.data)).isTrue();
            adbd.connected();
        });
        client.handshake(key, NAME, () -> asked.set(true), 1000);
        server.join();
        assertThat(client.banner).startsWith("device::");
        assertThat(asked.get()).isFalse();
    }

    @Test void aKeyThatAdbdDoesNotKnowIsOfferedAndTheUserIsTold() throws Exception {
        CompletableFuture<Void> server = meanwhile(() -> {
            adbd.read();
            adbd.token();
            adbd.read();
            adbd.token();
            AdbProtocol.Message offer = adbd.read();
            assertThat(offer.arg0).isEqualTo(AdbProtocol.AUTH_RSAPUBLICKEY);
            assertThat(offer.data).isEqualTo(key.publicPayload(NAME));
            adbd.connected();
        });
        client.handshake(key, NAME, () -> asked.set(true), 1000);
        server.join();
        assertThat(asked.get()).isTrue();
    }

    @Test void aKeyThatTheUserDoesNotAllowIsRefused() {
        CompletableFuture<Void> server = meanwhile(() -> {
            adbd.read();
            for (int i = 0; i < 2; i++) {
                adbd.token();
                adbd.read();
            }
            adbd.token();
        });
        assertThrows(AdbClient.AuthRefused.class, () -> client.handshake(key, NAME, null, 1000));
        server.join();
    }

    @Test void theOutputOfAShellIsCollectedAndEachPieceAnswered() throws Exception {
        CompletableFuture<Void> server = meanwhile(() -> {
            int local = adbd.read().arg0;
            adbd.send(AdbProtocol.OKAY, 99, local, "");
            for (String piece : new String[] {"uid=", "0\n"}) {
                adbd.send(AdbProtocol.WRTE, 99, local, piece);
                adbd.read();
            }
            adbd.send(AdbProtocol.CLSE, 99, local, "");
            adbd.read();
        });
        assertThat(client.shell("id -u")).isEqualTo("uid=0\n");
        server.join();
        assertThat(adbd.got).containsExactly("OPEN 1 0", "OKAY 1 99", "OKAY 1 99", "CLSE 1 99").inOrder();
    }

    @Test void rootEndsWithTheRestartOfAdbd() throws Exception {
        CompletableFuture<Void> server = meanwhile(() -> {
            int local = adbd.read().arg0;
            adbd.send(AdbProtocol.OKAY, 5, local, "");
            adbd.send(AdbProtocol.WRTE, 5, local, "restarting adbd as root\n");
            adbd.read();
            adbd.goesAway();
        });
        assertThat(client.service("root:")).isEqualTo("restarting adbd as root\n");
        server.join();
    }

    @Test void aServiceThatAdbdRefusesIsAnError() {
        CompletableFuture<Void> server = meanwhile(() -> adbd.send(AdbProtocol.CLSE, 0, adbd.read().arg0, ""));
        IOException e = assertThrows(IOException.class, () -> client.shell("x"));
        server.join();
        assertThat(e).hasMessageThat().contains("refused");
    }
}
