// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.systemmonitor;

import android.os.Bundle;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.lumen.modules.testkit.Beside;
import org.lumen.testkit.FakeCore;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ServiceController;

/** The service on Android 14 over a Lumen Core that the test plays: it hands Core a card with the texts of the package, and leaves nothing behind. */
@RunWith(RobolectricTestRunner.class)
public final class SystemMonitorServiceTest {
    @Test public void theCardIsHandedOverUntilTheEnd() throws Exception {
        FakeCore.install();
        for (String op : new String[] {"session.open", "session.close", "settings.put", "settings.remove"}) FakeCore.answers(op, new Bundle());
        Bundle load = new Bundle(), shown = new Bundle(), row = new Bundle();
        load.putInt("cpu", 43);
        load.putInt("temp_soc", 71);
        FakeCore.answers("system.load", load);
        shown.putBoolean("shown", true);
        FakeCore.answers("overlay.show", shown);
        row.putString("value", "1");                                       // one answer for all three rows: a pace of a second, and the small look
        FakeCore.answers("rows.value", row);
        ServiceController<SystemMonitorService> service = Robolectric.buildService(SystemMonitorService.class).create();
        Beside.until(() -> FakeCore.asked().stream().filter(said -> said.startsWith("overlay.show")).count() >= 2, FakeCore::asked);
        service.destroy();
        Beside.until(() -> FakeCore.asked().contains("session.close"), FakeCore::asked);
    }
}
