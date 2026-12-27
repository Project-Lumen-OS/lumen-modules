// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.picturehud;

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

/** The service on Android 14 over a Lumen Core that the test plays: it hands Core the line until its end and nothing after it, and does no work where Core draws none. */
@RunWith(RobolectricTestRunner.class)
public final class PictureHudServiceTest {
    private static final String WORK = "LumenPictureHud-work";

    @Before public void core() {
        FakeCore.install();
        for (String op : new String[] {"session.open", "session.close"}) FakeCore.answers(op, new Bundle());
    }

    private static void has(String capability, String verbs) {
        Bundle caps = new Bundle();
        caps.putStringArray("names", new String[] {capability});
        caps.putStringArray("verbs", new String[] {verbs});
        FakeCore.answers("caps", caps);
    }

    private static long lines() { return FakeCore.asked().stream().filter(said -> said.startsWith("hud.line")).count(); }

    private static boolean works() { return Thread.getAllStackTraces().keySet().stream().anyMatch(t -> t.getName().equals(WORK) && t.isAlive()); }

    @Test public void theLineIsHandedOverUntilTheEnd() throws Exception {
        has("hud", "info|put|line");
        Bundle signal = new Bundle(), shown = new Bundle();
        signal.putInt("hdr_type", 2);
        FakeCore.answers("signal.info", signal);
        shown.putBoolean("shown", true);
        FakeCore.answers("hud.line", shown);
        ServiceController<PictureHudService> service = Robolectric.buildService(PictureHudService.class).create();
        Beside.until(() -> lines() >= 2, FakeCore::asked);
        service.destroy();
        Beside.until(() -> !works(), FakeCore::asked);
        assertThat(FakeCore.asked().get(FakeCore.asked().size() - 1)).isEqualTo("session.close");
    }

    @Test public void aCoreThatDrawsNoLineIsAskedOnce() throws Exception {
        has("light", "dim");
        ServiceController<PictureHudService> service = Robolectric.buildService(PictureHudService.class).create();
        Beside.until(() -> FakeCore.asked().contains("caps") && !works(), FakeCore::asked);
        assertThat(lines()).isEqualTo(0);
        service.destroy();
    }
}
