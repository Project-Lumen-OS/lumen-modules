// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.soundinfo;

import static com.google.common.truth.Truth.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** What Kodi says about the film that it plays, and the way its answers come over the socket. */
class KodiTest {
    private final Player player = new Player();
    private final Kodi kodi = new Kodi(player);

    @Test void theFilmItsPlaceAndItsTrackAreRead() {
        Kodi.Now now = kodi.now();
        assertThat(now.file).isEqualTo(player.file);
        assertThat(now.seconds).isWithin(1e-9).of(1.5);
        assertThat(now.audioIndex).isEqualTo(1);
        assertThat(now.codec).isEqualTo("truehd");
        assertThat(now.channels).isEqualTo(8);
    }

    @Test void whyThereIsNoFilmIsKnown() {
        player.plays = false;
        assertThat(kodi.now()).isNull();
        assertThat(kodi.missing).isEqualTo(Kodi.Missing.NOT_PLAYING);
        player.answers = false;
        assertThat(kodi.now()).isNull();
        assertThat(kodi.missing).isEqualTo(Kodi.Missing.NO_ANSWER);
    }

    @Test void aFileOfTheProjectorOrOfAStickIsRead() { assertThat(Kodi.localFile("/storage/1234-ABCD/a.mkv")).isTrue(); }

    @ParameterizedTest @ValueSource(strings = {"smb://nas/a.mkv", "special://home/a.mkv", "/storage/../data/x", ""})
    void anyOtherAddressIsNot(String file) { assertThat(Kodi.localFile(file)).isFalse(); }

    /** Kodi sends what happens between its answers, and an answer comes in pieces. */
    @Test void anAnswerIsFoundBehindANotification() {
        String two = "{\"jsonrpc\":\"2.0\",\"method\":\"Player.OnPause\",\"params\":{\"data\":\"}\"}}{\"id\":3,\"result\":[]}";
        String answer = two.substring(KodiSocket.objectEnd(two, 0));
        assertThat(answer).startsWith("{\"id\"");
        assertThat(KodiSocket.idOf(answer)).isEqualTo("3");
        assertThat(KodiSocket.objectEnd("{\"a\":[1,2", 0)).isEqualTo(-1);
        assertThat(KodiSocket.objectEnd("{\"a\":\"\\\"}\"}", 0)).isEqualTo(11);
    }

    @Test void onlyWholeAndFlatJsonIsRead() {
        assertThat(Kodi.parse("\"\\u00e9\"")).isEqualTo("\u00e9");
        assertThat(Kodi.parse("{} x")).isNull();
        assertThat(Kodi.parse("[".repeat(300) + "1" + "]".repeat(300))).isNull();
        assertThat(Kodi.parse("[".repeat(30) + "1" + "]".repeat(30))).isNotNull();
    }
}
