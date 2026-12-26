// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.modes3d;

import static com.google.common.truth.Truth.assertThat;

import android.os.Bundle;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.lumen.modules.testkit.Beside;
import org.lumen.testkit.FakeCore;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ServiceController;

/** The service on Android 14 over a Lumen Core that the test plays: the mode of the row is set as soon as Core says which one it is, and goes off with the service. */
@RunWith(RobolectricTestRunner.class)
public final class Lumen3dServiceTest {
    private static Bundle mode(String mode) {
        Bundle b = new Bundle();
        b.putString("value", mode);
        return b;
    }

    @Test public void theModeOfTheRowIsSetWhenCoreHasStarted() throws Exception {
        FakeCore.install();
        for (String op : new String[] {"session.open", "session.close", "stereo.set", "stereo.back"}) FakeCore.answers(op, new Bundle());
        ServiceController<Lumen3dService> service = Robolectric.buildService(Lumen3dService.class).create();
        Beside.until(() -> FakeCore.asked().contains("rows.value mode_3d"), FakeCore::asked);      // no answer: Core is just starting
        FakeCore.answers("stereo.info", mode("tb"));
        FakeCore.answers("rows.value", mode("tb"));
        Beside.until(() -> FakeCore.asked().contains("stereo.set tb"), FakeCore::asked);
        Beside.until(() -> FakeCore.asked().contains("stereo.info"), FakeCore::asked);
        service.destroy();
        Beside.until(() -> FakeCore.asked().contains("session.close"), FakeCore::asked);
        assertThat(FakeCore.asked()).containsAtLeast("stereo.set tb", "stereo.back", "session.close").inOrder();
        assertThat(FakeCore.asked().stream().filter(said -> said.startsWith("stereo.set"))).hasSize(1);
        assertThat(FakeCore.asked()).doesNotContain("rows.set mode_3d off");
    }
}
