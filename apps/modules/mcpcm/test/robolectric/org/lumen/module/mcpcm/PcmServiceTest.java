// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.mcpcm;

import static com.google.common.truth.Truth.assertThat;
import static org.robolectric.Shadows.shadowOf;

import android.app.Application;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.lumen.modules.testkit.Beside;
import org.lumen.testkit.FakeCore;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ServiceController;

/**
 * The service on Android 14 over a played Core. The faults: a Core that has started anew knows no session of the module and keeps the changed EDID when the module dies; the
 * service ends although the user has just chosen again; after an update of the module nothing runs until the next restart.
 */
@RunWith(RobolectricTestRunner.class)
public final class PcmServiceTest {
    private ServiceController<PcmService> service;

    private static Application app() { return RuntimeEnvironment.getApplication(); }

    private static void choose(Pcm.Choice c) { app().getSharedPreferences(PcmService.PREFS, Context.MODE_PRIVATE).edit().putString(PcmService.CHOICE, c.token).commit(); }

    private static Bundle audio(boolean held, int channels) {
        Bundle b = new Bundle();
        b.putBoolean("earc", true);
        b.putBoolean("held", held);
        b.putInt("channels", channels);
        return b;
    }

    @Before public void core() {
        FakeCore.install();
        PcmService.last = new Pcm.State();
        FakeCore.answers("session.open", new Bundle());
        FakeCore.answers("session.close", new Bundle());
        FakeCore.answers("hdmi_audio.info", audio(false, 2));
        FakeCore.answers("hdmi_audio.pcm", audio(true, 6));
        FakeCore.answers("hdmi_audio.back", audio(false, 2));
    }

    @After public void stop() {
        if (service != null) service.destroy();
    }

    private void start(int id) {
        if (service == null) service = Robolectric.buildService(PcmService.class, new Intent(app(), PcmService.class)).create();
        service.startCommand(0, id);
    }

    @Test public void theSessionIsOpenBeforeTheInputsChangeAndClosedAtTheEnd() throws Exception {
        choose(Pcm.Choice.CH_51);
        start(1);
        Beside.until(() -> FakeCore.asked().contains("hdmi_audio.pcm"), FakeCore::asked);
        assertThat(FakeCore.asked()).containsAtLeast("hdmi_audio.info", "session.open", "hdmi_audio.pcm").inOrder();
        assertThat(PcmService.last.channels).isAnyOf(2, 6);
        service.destroy();
        service = null;
        Beside.until(() -> FakeCore.asked().contains("session.close"), FakeCore::asked);
    }

    @Test public void offGivesTheInputsBackAndEndsTheService() throws Exception {
        choose(Pcm.Choice.OFF);
        FakeCore.answers("hdmi_audio.info", audio(true, 6));
        start(7);
        Beside.until(() -> FakeCore.asked().contains("session.close"), FakeCore::asked);
        assertThat(FakeCore.asked()).containsAtLeast("hdmi_audio.back", "session.close").inOrder();
        assertThat(shadowOf(service.get()).getStopSelfId()).isEqualTo(7);          // the start that it has seen, and none that is still on its way
        choose(Pcm.Choice.CH_71);                                                   // chosen again: another thread takes over
        start(8);
        Beside.until(() -> FakeCore.asked().contains("hdmi_audio.pcm"), FakeCore::asked);
    }

    @Test public void itRunsAgainAfterABootAndAfterAnUpdateOfTheModule() {
        for (String action : new String[] {Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED}) {
            choose(Pcm.Choice.OFF);
            new BootReceiver().onReceive(app(), new Intent(action));
            assertThat(shadowOf(app()).getNextStartedService()).isNull();
            choose(Pcm.Choice.CH_51);
            new BootReceiver().onReceive(app(), new Intent(action));
            assertThat(shadowOf(app()).getNextStartedService().getComponent().getClassName()).isEqualTo(PcmService.class.getName());
        }
    }
}
