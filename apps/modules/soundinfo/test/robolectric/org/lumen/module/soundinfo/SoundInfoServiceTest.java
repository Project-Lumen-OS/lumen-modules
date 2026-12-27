// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.soundinfo;

import static com.google.common.truth.Truth.assertThat;

import android.os.Bundle;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.lumen.modules.testkit.Beside;
import org.lumen.testkit.FakeCore;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ServiceController;

/** The service on Android 14 over a Lumen Core that the test plays, without a Kodi on this computer: it waits for a Core that is just starting, says what is missing, and leaves no card. */
@RunWith(RobolectricTestRunner.class)
public final class SoundInfoServiceTest {
    private static final String WORK = "LumenSoundInfo-work";

    @Before public void core() {
        FakeCore.install();
        for (String op : new String[] {"session.open", "session.close", "overlay.show", "overlay.hide"}) FakeCore.answers(op, new Bundle());
    }

    private static void level(int api) {
        Bundle info = new Bundle();
        info.putInt("api", api);
        FakeCore.answers("info", info);
    }

    private static boolean works() { return Thread.getAllStackTraces().keySet().stream().anyMatch(t -> t.getName().equals(WORK) && t.isAlive()); }

    @Test public void itWaitsForCoreAndTakesItsCardAway() throws Exception {
        ServiceController<SoundInfoService> service = Robolectric.buildService(SoundInfoService.class).create();
        Beside.until(() -> FakeCore.asked().contains("info"), FakeCore::asked);
        level(SoundInfoService.OVERLAY_API);
        Beside.until(() -> FakeCore.asked().contains("overlay.show"), FakeCore::asked);
        service.destroy();
        Beside.until(() -> !works(), FakeCore::asked);
        assertThat(FakeCore.asked()).containsAtLeast("overlay.show", "overlay.hide", "session.close").inOrder();
        assertThat(FakeCore.asked().get(FakeCore.asked().size() - 1)).isEqualTo("session.close");
    }

    @Test public void aCoreWithoutCardsIsAskedForNone() throws Exception {
        level(SoundInfoService.OVERLAY_API - 1);
        ServiceController<SoundInfoService> service = Robolectric.buildService(SoundInfoService.class).create();
        Beside.until(() -> FakeCore.asked().contains("info") && !works(), FakeCore::asked);
        assertThat(FakeCore.asked()).doesNotContain("overlay.show");
        service.destroy();
    }
}
