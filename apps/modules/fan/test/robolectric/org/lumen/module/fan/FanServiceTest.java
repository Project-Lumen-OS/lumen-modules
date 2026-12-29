// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.fan;

import static com.google.common.truth.Truth.assertThat;

import android.os.Bundle;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.lumen.modules.testkit.Beside;
import org.lumen.testkit.FakeCore;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ServiceController;

/** The service on Android 14 over a Lumen Core that the test plays: the step of the row is set as soon as Core says which one it is, and at the end Core alone decides what becomes of it. */
@RunWith(RobolectricTestRunner.class)
public final class FanServiceTest {
    private static Bundle value(String value) {
        Bundle b = new Bundle();
        b.putString("value", value);
        return b;
    }

    @Test public void theStepOfTheRowIsSetWhenCoreHasStarted() throws Exception {
        FakeCore.install();
        for (String op : new String[] {"session.open", "session.close"}) FakeCore.answers(op, new Bundle());
        FakeCore.answers("fan.set", value("4"));
        ServiceController<FanService> service = Robolectric.buildService(FanService.class).create();
        Beside.until(() -> FakeCore.asked().contains("rows.value fan"), FakeCore::asked);          // no answer: Core is just starting
        FakeCore.answers("rows.value", value("4"));
        Beside.until(() -> FakeCore.asked().contains("fan.set 4"), FakeCore::asked);
        service.destroy();
        Beside.until(() -> FakeCore.asked().contains("session.close"), FakeCore::asked);
        assertThat(FakeCore.asked().stream().filter(said -> said.startsWith("fan.set"))).containsExactly("fan.set 4");
        assertThat(FakeCore.asked().stream().filter(said -> said.startsWith("rows.set"))).isEmpty();
    }
}
