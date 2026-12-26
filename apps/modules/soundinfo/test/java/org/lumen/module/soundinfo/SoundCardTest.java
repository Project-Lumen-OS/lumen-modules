// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.soundinfo;

import static com.google.common.truth.Truth.assertThat;
import static com.google.common.truth.Truth.assertWithMessage;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.lumen.core.OverlayCap;
import org.lumen.moduleapi.CoreProtocol;
import org.lumen.moduleapi.ModuleRows;
import org.lumen.modules.testkit.ModuleFiles;
import org.lumen.scopes.Fmt;

/** The card over the film: Lumen Core takes every one, and it says plainly what is measured and what is only read. Beside it the texts and the rows of the module. */
class SoundCardTest {
    /** Core draws the card, or refuses it for its size. */
    private static Map<String, Object> drawn(Map<String, Object> card) {
        Map<String, Object> said = new OverlayCap(() -> 0L, client -> true, c -> { }).call(CoreProtocol.OVERLAY_SHOW, card, "a module");
        assertWithMessage("%s", said).that(said).containsEntry(CoreProtocol.KEY_SHOWN, true);
        return card;
    }

    private static List<String> lines(Map<String, Object> card) { return Arrays.asList((String[]) card.get(CoreProtocol.KEY_TEXT)); }

    @Test void theLargestCardFits() {
        Window w = new Window(0, 10);
        w.codec = Window.Codec.TRUEHD;
        w.objects = true;
        w.layout = "7.1";
        w.rate = 48_000;
        w.bitrate = 18_000_000;
        w.peakRate = true;
        w.channels = Arrays.copyOf(Oamd.LABELS, 16);
        w.places = Room.places(w.channels);
        w.maxObjects = 118;
        float[][] objects = new float[118][];
        for (int i = 0; i < objects.length; i++) objects[i] = new float[] {i / 59f - 1, 0.3f, 0.5f, -3};
        float[] levels = new float[16];
        w.moments.add(new Window.Moment(1, objects, levels));

        Map<String, Object> card = drawn(SoundCard.of(w, 0, levels, Player.TEXTS));
        assertThat(card.get(CoreProtocol.KEY_TITLE)).isEqualTo("Dolby TrueHD + Atmos");
        assertThat(lines(card).subList(0, 2)).containsExactly("7.1, objects: 118, 48 kHz, peak 18.0 Mbit/s", "Sounding now: 118, moving: 0").inOrder();
        assertThat(lines(card)).contains("Gains from the mix data, not measured");
        assertWithMessage("a bar for each channel").that((int[]) card.get(CoreProtocol.KEY_BARS)).hasLength(16);
    }

    @Test void dtsSaysThatItsObjectsAreNotRead() {
        Window w = new Window(0, 10);
        w.codec = Window.Codec.DTS;
        w.dts = Dts.Kind.MA;
        assertThat(SoundCard.title(w)).isEqualTo("DTS-HD MA");
        assertThat(lines(drawn(SoundCard.of(w, -1, null, Player.TEXTS)))).contains("DTS:X objects are not read");
    }

    @Test void aCodecThatNobodyKnowsFitsTheTitleToo() {
        Window w = new Window(0, 1);
        w.codecId = "A_SOME_VERY_LONG_CODEC_NAME_THAT_GOES_ON_AND_ON";
        assertThat((String) drawn(SoundCard.of(w, -1, null, Player.TEXTS)).get(CoreProtocol.KEY_TITLE)).startsWith("SOME_VERY_LONG");
        drawn(SoundCard.status(Player.TEXTS.get("si_st_kodi"), Player.TEXTS));
        assertThat(Fmt.cut("abcdefgh", 5)).isEqualTo("abcd\u2026");
    }

    @Test void numbersAreWrittenAsShortAsTheyAre() {
        assertThat(SoundCard.khz(48_000)).isEqualTo("48");
        assertThat(SoundCard.khz(44_100)).isEqualTo("44.1");
        assertThat(SoundCard.mbps(640_000)).isEqualTo("0.64");
        assertThat(SoundCard.mbps(18_000_000)).isEqualTo("18.0");
    }

    // ------------------------------------------------------------------ the texts
    /** Core cuts nothing: a line that is too long makes it refuse the whole card. */
    @ParameterizedTest @ValueSource(strings = {"values", "values-ru"})
    void everyLineOfTheCardFitsInItsLanguage(String language) {
        Map<String, String> texts = ModuleFiles.strings("res/" + language + "/strings.xml");
        assertThat(texts.keySet()).containsExactlyElementsIn(ModuleFiles.strings("res/values/strings.xml").keySet());
        assertThat(texts.keySet()).containsAtLeast("soundinfo_name", "soundinfo_summary", "soundinfo_access", "soundinfo_access_summary", "soundinfo_access_on", "soundinfo_access_off",
                "soundinfo_kodi_hint", "soundinfo_what", "si_st_kodi_off", "si_st_kodi", "si_st_net", "si_st_access", "si_st_format", "si_st_track", "si_st_reading");
        texts.forEach((name, text) -> {
            if (!name.startsWith("si_")) return;
            String written = text.replace("%1$d", "118").replace("%2$d", "118").replace("%1$s", "10.5");
            assertWithMessage(name).that(written.length()).isAtMost(CoreProtocol.CARD_LINE_CHARS);
            assertWithMessage(name).that(written).doesNotContain("%");
        });
    }

    // ------------------------------------------------------------------ the rows
    @Test void theSwitchIsOffUntilTheUserTurnsItOnAndTheOtherRowOpensTheScreen() throws Exception {
        ModuleRows rows = ModuleRows.parse(ModuleFiles.text("assets/lumen_module/rows.tsv"));
        ModuleRows.Row on = rows.row("soundinfo"), access = rows.row("soundinfo_access");
        assertThat(on.section).isEqualTo("sound");
        assertThat(on.kind).isEqualTo(ModuleRows.Kind.TOGGLE);
        assertThat(on.runs()).isTrue();
        assertThat(on.on(on.value(null))).isFalse();
        assertThat(access.kind).isEqualTo(ModuleRows.Kind.SCREEN);
        assertThat(access.target).isEqualTo(".SettingsActivity");
    }
}
