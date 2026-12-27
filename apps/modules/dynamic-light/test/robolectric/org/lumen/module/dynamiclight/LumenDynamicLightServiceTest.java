// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.dynamiclight;

import static com.google.common.truth.Truth.assertThat;
import static com.google.common.truth.Truth.assertWithMessage;

import android.os.Bundle;

import java.util.ArrayList;
import java.util.List;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.lumen.modules.testkit.Beside;
import org.lumen.testkit.FakeCore;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ServiceController;

/** The service on Android 14 over a Lumen Core that the test plays: the vendor's dynamic black is held off only while the rule acts, and nothing is held after the end. */
@RunWith(RobolectricTestRunner.class)
public final class LumenDynamicLightServiceTest {
    private ServiceController<LumenDynamicLightService> service;

    private static Bundle paused(boolean paused) {
        Bundle b = new Bundle();
        b.putBoolean("paused", paused);
        return b;
    }

    @Before public void starts() {
        FakeCore.install();
        for (String op : new String[] {"session.open", "session.close", "frames.info", "frames.close", "light.back", "dble.off", "dble.back", "settings.put", "settings.remove"}) FakeCore.answers(op, new Bundle());
        Bundle caps = new Bundle(), row = new Bundle(), user = new Bundle(), dim = new Bundle(), frame = new Bundle();
        caps.putStringArray("names", new String[] {"light", "frames", "dble"});
        caps.putStringArray("verbs", new String[] {"user|dim|back|state", "info|stats|close", "off|back"});
        FakeCore.answers("caps", caps);
        row.putString("value", "balanced");
        FakeCore.answers("rows.value", row);
        user.putInt("user", 800);
        FakeCore.answers("light.user", user);
        dim.putInt("permille", 700);
        FakeCore.answers("light.dim", dim);
        FakeCore.answers("light.state", paused(false));
        int[] dark = new int[32];
        dark[2] = 1000;
        frame.putInt("mean", 20);
        frame.putInt("high", 20);
        frame.putInt("bottom", 179);
        frame.putInt("pixels", 1000);
        frame.putIntArray("hist", dark);
        FakeCore.answers("frames.stats", frame);
        service = Robolectric.buildService(LumenDynamicLightService.class).create();
    }

    @After public void ends() {
        if (service != null) service.destroy();
    }

    /** What Core was told about the dynamic black, in its order. The renewals of the lease are one with the first. */
    private static List<String> dble() {
        List<String> out = new ArrayList<>();
        for (String said : FakeCore.asked()) if (said.startsWith("dble.") && (out.isEmpty() || !out.get(out.size() - 1).equals(said))) out.add(said);
        return out;
    }

    /** Core is told this and nothing else. */
    private static void until(String... told) throws InterruptedException { Beside.until(() -> dble().equals(List.of(told)), LumenDynamicLightServiceTest::dble); }

    @Test public void theDynamicBlackIsOffOnlyWhileTheRuleActs() throws Exception {
        until("dble.off");
        FakeCore.answers("light.state", paused(true));
        until("dble.off", "dble.back");
        FakeCore.answers("light.state", paused(false));
        until("dble.off", "dble.back", "dble.off");
        service.destroy();
        service = null;
        until("dble.off", "dble.back", "dble.off", "dble.back");
        assertWithMessage("Core gives back whatever is still held").that(FakeCore.asked()).contains("session.close");
    }

    /** Core is just starting and does not take the line under the row: it is written again, or an old reason would stay there. */
    @Test public void aLineThatCoreDidNotTakeIsWrittenAgain() throws Exception {
        service.destroy();
        FakeCore.install();
        service = Robolectric.buildService(LumenDynamicLightService.class).create();
        Beside.until(() -> FakeCore.asked().stream().filter("settings.remove note.dynamic_light"::equals).count() >= 2, FakeCore::asked);
    }

    @Test public void theFrameIsNeverAskedForOnlyItsNumbers() throws Exception {
        until("dble.off");
        for (String said : FakeCore.asked()) if (said.startsWith("frames.")) assertThat(said).isAnyOf("frames.info", "frames.stats", "frames.close");
    }
}
