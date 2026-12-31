// SPDX-License-Identifier: GPL-3.0-only
package org.lumen.module.clipguard;

import static com.google.common.truth.Truth.assertThat;
import static com.google.common.truth.Truth.assertWithMessage;
import static org.robolectric.Shadows.shadowOf;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import java.time.Duration;
import java.util.List;
import java.util.function.BooleanSupplier;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ServiceController;
import org.robolectric.shadows.ShadowSystemClock;

/** The service on Android 14 over a played Core: what its loop reads again while it runs, how it waits, and what the one switch leaves behind. */
@RunWith(RobolectricTestRunner.class)
public final class GuardServiceTest {
    private ServiceController<GuardService> service;

    private static Context app() { return RuntimeEnvironment.getApplication(); }

    private static SharedPreferences prefs() { return app().getSharedPreferences(GuardService.PREFS, Context.MODE_PRIVATE); }

    /** The loop is a thread of its own. The limit only ends a hang. */
    private static void until(String what, BooleanSupplier done) throws InterruptedException {
        long end = System.nanoTime() + Duration.ofSeconds(20).toNanos();
        while (!done.getAsBoolean()) {
            assertWithMessage(what + ", Core was asked " + PlayedCore.ASKED).that(System.nanoTime()).isLessThan(end);
            Thread.sleep(2);
        }
    }

    @Before public void core() { PlayedCore.install(); }

    @After public void stop() throws Exception {
        if (service != null) service.destroy();
        until("the loop has ended", () -> GuardService.status() == null);
    }

    private void start() {
        prefs().edit().putString(GuardService.MODE, Guard.Mode.CUT.token).commit();
        service = Robolectric.buildService(GuardService.class, new Intent(app(), GuardService.class)).create().startCommand(0, 1);
    }

    @Test public void theSignalAndTheDbleStrengthAreReadAgainEverySecond() throws Exception {
        start();
        until("the first look", () -> PlayedCore.asked("signal.info") == 1 && PlayedCore.asked("frames.info") == 1 && PlayedCore.asked("frames.stats") > 3);
        for (int second = 2; second <= 3; second++) {
            int n = second;
            ShadowSystemClock.advanceBy(Duration.ofMillis(GuardService.RELOAD_MS));
            until("the look of second " + n, () -> PlayedCore.asked("signal.info") == n && PlayedCore.asked("frames.info") == n);
        }
        long frames = PlayedCore.asked("frames.stats");
        until("more frames", () -> PlayedCore.asked("frames.stats") > frames + 3);
        assertWithMessage("no look before the next second").that(PlayedCore.asked("signal.info")).isEqualTo(3);
    }

    @Test public void theLoopWaitsForTheNextFrameInCoreAndNotByItself() throws Exception {
        PlayedCore.film = true;
        start();
        until("a film of 200 frames", () -> PlayedCore.WAITED.size() > 200);
        List<Long> film = List.copyOf(PlayedCore.WAITED);
        assertWithMessage("waits between frames 100 and 200").that(film.get(200) - film.get(100)).isLessThan(20L);
        PlayedCore.film = false;                                    // no new frame: it must not ask without a pause
        int from = PlayedCore.WAITED.size();
        until("20 questions without a new frame", () -> PlayedCore.WAITED.size() > from + 22);
        assertWithMessage("waits without a new frame").that(PlayedCore.WAITED.get(from + 22) - PlayedCore.WAITED.get(from + 2)).isAtLeast(20L);
    }

    @Test public void theSwitchOffEndsTheSceneRulesToo() {
        prefs().edit().putString(GuardService.MODE, "cut").putString(GuardService.RULE, "dark").putBoolean(GuardService.GATE, true).putBoolean(GuardService.HOLD, true).commit();
        GuardService.switchTo(app(), false);
        assertThat(GuardService.on(app())).isFalse();
        assertThat(prefs().getBoolean(GuardService.GATE, false)).isFalse();
        assertThat(prefs().getBoolean(GuardService.HOLD, false)).isFalse();
        assertThat(shadowOf(RuntimeEnvironment.getApplication()).getNextStoppedService().getComponent().getClassName()).isEqualTo(GuardService.class.getName());
        GuardService.switchTo(app(), true);
        assertWithMessage("the rule that was picked stays for the next on").that(GuardService.mode(app())).isEqualTo(Guard.Mode.DARK);
        assertThat(shadowOf(RuntimeEnvironment.getApplication()).getNextStartedService().getComponent().getClassName()).isEqualTo(GuardService.class.getName());
    }

    /** Who has used the highlight rule without ever picking one: the new default is not for him. */
    @Test public void theRuleAtWorkStaysOverOffAndOn() {
        prefs().edit().putString(GuardService.MODE, "cut").commit();
        assertThat(GuardService.rule(app())).isEqualTo(Guard.Mode.CUT);
        GuardService.switchTo(app(), false);
        GuardService.switchTo(app(), true);
        assertThat(GuardService.mode(app())).isEqualTo(Guard.Mode.CUT);
    }

    @Test public void itSaysWhyItDoesNothing() throws Exception {
        PlayedCore.menu = "off";
        PlayedCore.film = true;
        start();
        until("DBLE is off in the menu", () -> GuardService.status() == Status.Why.DBLE_OFF);
        until("the row has the line", () -> app().getString(R.string.clipguard_status_off).equals(PlayedCore.note));
        PlayedCore.happens("feature", "picture.db_page.switch=on");
        ShadowSystemClock.advanceBy(Duration.ofMillis(GuardService.RELOAD_MS));
        until("the user turns it on", () -> GuardService.status() == Status.Why.WORKS);
        until("the row has its own text", () -> PlayedCore.note == null);
        PlayedCore.busy = true;
        PlayedCore.menu = "off";
        PlayedCore.happens("source", "hdmi1");
        until("Dynamic laser has it", () -> {
            ShadowSystemClock.advanceBy(Duration.ofMillis(GuardService.RELOAD_MS));
            return GuardService.status() == Status.Why.DYNAMIC_LASER;
        });
        until("the row has the line", () -> app().getString(R.string.clipguard_status_laser).equals(PlayedCore.note));
        service.destroy();
        service = null;
        until("nothing is said after the end", () -> GuardService.status() == null && PlayedCore.note == null);
    }

    @Test public void theEndOfTheServiceClosesItsSession() throws Exception {
        start();
        until("the loop runs", () -> PlayedCore.asked("frames.stats") > 3);
        service.destroy();
        service = null;
        until("the session is closed", () -> PlayedCore.asked("session.close") == 1);
    }
}
