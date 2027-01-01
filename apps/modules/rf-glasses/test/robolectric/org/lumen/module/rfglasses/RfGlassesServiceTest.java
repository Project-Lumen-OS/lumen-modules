// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.rfglasses;

import static com.google.common.truth.Truth.assertThat;

import android.os.Bundle;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.lumen.modules.testkit.Beside;
import org.lumen.testkit.FakeCore;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ServiceController;

/** The service on Android 14 over a Lumen Core that the test plays: the glasses are told while there is 3D, the line under the row is the text of the package, and Core alone decides about the end. */
@RunWith(RobolectricTestRunner.class)
public final class RfGlassesServiceTest {
    private static Bundle with(String key, String value) {
        Bundle b = new Bundle();
        b.putString(key, value);
        return b;
    }

    @Test public void itTellsTheGlassesAndGivesNothingBackItself() throws Exception {
        FakeCore.install();
        for (String op : new String[] {"session.open", "session.close", "settings.put", "settings.remove"}) FakeCore.answers(op, new Bundle());
        ServiceController<RfGlassesService> service = Robolectric.buildService(RfGlassesService.class).create();
        Beside.until(() -> FakeCore.asked().contains("rows.value rf_glasses"), FakeCore::asked);          // no answer: Core is just starting
        FakeCore.answers("stereo.info", with("value", "sbs"));
        FakeCore.answers("glasses.set", with("state", "starting"));
        Bundle on = with("state", "on");
        on.putString("value", "on");
        on.putBoolean("held", true);
        FakeCore.answers("glasses.info", on);
        FakeCore.answers("rows.value", with("value", "0"));                // one answer for all four rows: neither off nor always, and no fine timing
        Beside.until(() -> FakeCore.asked().contains("settings.put note.rf_glasses Broadcasting to the glasses"), FakeCore::asked);
        service.destroy();
        Beside.until(() -> FakeCore.asked().contains("session.close"), FakeCore::asked);
        assertThat(FakeCore.asked()).containsAtLeast("glasses.set on", "settings.remove note.rf_glasses", "session.close").inOrder();
        assertThat(FakeCore.asked().stream().filter(said -> said.startsWith("glasses.set"))).hasSize(1);
        assertThat(FakeCore.asked()).doesNotContain("glasses.back");
    }
}
