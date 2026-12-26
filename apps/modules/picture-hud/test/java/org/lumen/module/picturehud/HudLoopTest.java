// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.picturehud;

import static com.google.common.truth.Truth.assertThat;
import static com.google.common.truth.Truth.assertWithMessage;

import com.google.common.collect.Range;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.lumen.moduleapi.CoreProtocol;

/** Picture HUD against Lumen Core itself: what the line says and that it keeps saying it, what is read and how often, under a menu, with protected video, with a capture that got stuck and with an older Core. */
class HudLoopTest {
    private static final String WITHOUT_NUMBERS = "HDR10 | Laser 553/1000 (L=0.55)";
    private final Unit u = new Unit(true);

    /** The report: a change of the switch did nothing, and the level went after two or three seconds. */
    @Test void theLineIsThereAtOnceAndStays() {
        u.run(1000);
        assertThat(u.drawn.get(0)).matches("HDR10 \\| APL [0-9.]+% P99.5 81%");
        assertWithMessage("the light comes with the next one").that(u.last()).matches("HDR10 \\| APL [0-9.]+% P99.5 81% \\| Laser 553/1000 \\(L=0.55\\)");
        u.run(3000);
        u.forget();
        u.run(180_000);
        for (String line : u.drawn) assertThat(line).matches("HDR10 \\| APL .*Laser.*");
    }

    @Test void eachFrameIsShownAsSoonAsItComesAndNothingElseIsRead() {
        u.run(4000);
        u.forget();
        u.latest = 0;
        u.run(180_000);
        assertWithMessage("four lines a second").that(u.drawn.size()).isIn(Range.closed(715, 721));
        assertWithMessage("ms from a frame to its line").that(u.latest).isAtMost(5);
        assertWithMessage("the signal, once a second").that(u.count("signal.info")).isIn(Range.closed(140L, 180L));
        assertThat(u.count("signal.info") + u.count("frames.feed") + u.count("hud.line")).isEqualTo(u.calls.size());
        assertWithMessage("calls, nine in each second and in the one at the edge").that(u.calls.size()).isAtMost(181 * 9);
    }

    @Test void theLineFollowsTheSignalAndTheLight() {
        u.run(1000);
        u.hdr = 2;
        u.light = 0;
        u.run(1500);
        assertThat(u.last()).startsWith("DV | ");
        assertThat(u.last()).endsWith("Laser 0/1000 (L=0.00)");
    }

    @Test void whatOtherModulesSayStandsBehindIt() {
        u.run(1000);
        u.core.call(Unit.LASER, "hud.put", new HashMap<>(Map.of(CoreProtocol.KEY_FIELDS, new String[] {"dl=DL 420/1000"})));
        u.run(500);
        assertThat(u.last()).endsWith(" | DL 420/1000");
        u.hud.clientGone(Unit.HUD);
        assertWithMessage("switched off, all of it is gone").that(u.last()).isEqualTo("-");
    }

    @Test void aProjectorWithoutACaptureShowsWhatItKnowsAndRests() {
        Unit without = new Unit(false);
        without.light = -1;
        without.run(60_000);
        assertThat(without.drawn).containsExactly("HDR10");
        assertWithMessage("calls, two a second at most").that(without.calls.size()).isAtMost(122);
        assertThat(without.count("frames.feed")).isEqualTo(0);
    }

    // ------------------------------------------------------------------ a menu
    @Test void underAMenuNothingIsRead() {
        u.run(3000);
        u.hud.setHidden("menu");
        assertThat(u.last()).isEqualTo("-");
        u.run(600);
        assertWithMessage("the capture is let go").that(u.open).isFalse();
        u.forget();
        u.run(60_000);
        assertThat(u.count("hud.line")).isEqualTo(u.calls.size());
        assertThat(u.calls.size()).isAtMost(121);
        assertWithMessage("the line is still the module's").that(u.hud.on()).isTrue();
        assertThat(u.drawn).isEmpty();
    }

    @Test void afterAMenuTheLineIsBackAtOnceWithItsNumbers() {
        u.run(3000);
        u.hud.setHidden("menu");
        u.run(60_000);
        u.forget();
        u.hud.setHidden("");
        assertThat(u.last()).startsWith("HDR10 | APL ");
        u.notBefore = u.now + 1500;                                 // the capture opens anew and its first frame takes a while
        u.run(1500);
        for (String line : u.drawn) assertThat(line).contains("APL");
        int before = u.drawn.size();
        u.run(3000);
        assertWithMessage("new numbers come").that(u.drawn.size()).isGreaterThan(before + 5);
        assertThat(u.last()).contains("APL");
    }

    // ------------------------------------------------------------------ the capture
    @Test void protectedVideoTakesOnlyTheNumbersAway() {
        u.run(3000);
        u.refused = "secure";
        u.run(1500);
        assertWithMessage("a frame that is late takes no number away").that(u.last()).contains("APL");
        u.run(1500);
        assertThat(u.last()).isEqualTo(WITHOUT_NUMBERS);
        u.forget();
        u.run(30_000);
        assertWithMessage("the capture works, it is left alone").that(u.count("frames.close")).isEqualTo(0);
        assertThat(u.open).isTrue();
        u.refused = "";
        u.run(700);
        assertWithMessage("the film ends").that(u.last()).contains("APL");
    }

    /** Core looks every 250 ms whether anybody wants the capture: it has ended when it is asked for again. */
    @Test void aCaptureThatGotStuckIsOpenedAnew() {
        u.run(3000);
        u.refused = "no_video";
        u.run(4500);
        assertWithMessage("some seconds without a frame are no reason").that(u.count("frames.close")).isEqualTo(0);
        u.run(1000);
        assertThat(u.count("frames.close")).isEqualTo(1);
        assertThat(u.open).isFalse();
        assertThat(u.last()).isEqualTo(WITHOUT_NUMBERS);
        u.refused = "";
        u.run(2000);
        assertThat(u.open).isTrue();
        assertThat(u.openedAt - u.closedAt).isAtLeast(1000);
        assertThat(u.last()).contains("APL");
    }

    @Test void aCaptureThatStaysStuckIsNotOpenedAllTheTime() {
        u.run(3000);
        u.refused = "no_video";
        u.run(5500);
        u.forget();
        u.run(20_000);
        assertThat(u.count("frames.close")).isIn(Range.closed(2L, 4L));
    }

    // ------------------------------------------------------------------ Core says no
    @Test void aCoreThatDrawsNoLineForAModuleIsLeftInPeace() {
        u.caps.put(CoreProtocol.CAP_HUD, Unit.cap("info|put", (verb, args) -> Map.of(CoreProtocol.KEY_ON, true)));
        assertWithMessage("a HUD of its own").that(u.loop.step()).isEqualTo(HudLoop.STOP);
        assertThat(u.calls).containsExactly("caps");
        assertThat(u.loop.step()).isEqualTo(HudLoop.STOP);
        u.caps.remove(CoreProtocol.CAP_HUD);
        assertWithMessage("none at all").that(u.loop.step()).isEqualTo(HudLoop.STOP);
    }

    @Test void aCoreThatStartsIsAskedAgainInASecond() {
        u.answers = false;
        assertThat(u.loop.step()).isEqualTo(HudLoop.RETRY_MS);
        u.answers = true;
        u.rowOn = false;
        assertWithMessage("it has not noted that the module runs").that(u.loop.step()).isEqualTo(HudLoop.RETRY_MS);
        assertWithMessage("the capture is not kept for that").that(u.open).isFalse();
        u.rowOn = true;
        u.run(1000);
        assertThat(u.last()).contains("APL");
    }
}
