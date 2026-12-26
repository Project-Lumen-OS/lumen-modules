// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.example;

import android.os.Bundle;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.lumen.modules.testkit.Beside;
import org.lumen.testkit.FakeCore;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ServiceController;

/** The service from the moment that Lumen Core binds it to its end: it says its line, and takes it away. */
@RunWith(RobolectricTestRunner.class)
public final class ExampleServiceTest {
    @Test public void itSaysTheSignalWhileItRunsAndLeavesNothing() throws Exception {
        FakeCore.install();
        for (String op : new String[] {"session.open", "session.close", "settings.put", "settings.remove"}) FakeCore.answers(op, new Bundle());
        Bundle signal = new Bundle();
        signal.putInt("port", 2);
        FakeCore.answers("signal.info", signal);
        ServiceController<ExampleService> service = Robolectric.buildService(ExampleService.class).create();
        Beside.until(() -> FakeCore.asked().contains("settings.put note.example_signal HDMI 2"), FakeCore::asked);
        service.destroy();
        Beside.until(() -> FakeCore.asked().contains("settings.remove note.example_signal") && FakeCore.asked().contains("session.close"), FakeCore::asked);
    }
}
