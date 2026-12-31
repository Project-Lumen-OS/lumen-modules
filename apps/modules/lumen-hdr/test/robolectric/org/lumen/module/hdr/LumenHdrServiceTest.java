// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.hdr;

import static com.google.common.truth.Truth.assertThat;

import android.os.Bundle;

import java.util.List;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.lumen.modules.testkit.Beside;
import org.lumen.testkit.FakeCore;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ServiceController;

/** The service of the row Pause with HGiG on Android 14 over a Lumen Core that the test plays: it pauses, says so under its row, and ends the pause before its session closes. */
@RunWith(RobolectricTestRunner.class)
public final class LumenHdrServiceTest {
    private static Bundle bundle(String key, Object value) {
        Bundle b = new Bundle();
        if (value instanceof Integer) b.putInt(key, (Integer) value);
        else b.putBoolean(key, (Boolean) value);
        return b;
    }

    @Test public void theEndOfTheServiceEndsThePause() throws Exception {
        FakeCore.install();
        for (String op : new String[] {"session.open", "session.close", "settings.put", "settings.remove", "kmod.param"}) FakeCore.answers(op, new Bundle());
        FakeCore.answers("info", bundle("api", 19));
        FakeCore.answers("signal.info", bundle("hgig", true));
        Bundle loaded = bundle("on", true);
        loaded.putStringArray("names", new String[] {KmodLoader.NAME});
        loaded.putStringArray("states", new String[] {"loaded"});
        loaded.putStringArray("reasons", new String[] {""});
        FakeCore.answers("kmod.info", loaded);
        ServiceController<LumenHdrService> service = Robolectric.buildService(LumenHdrService.class).create();
        String note = "settings.put note.hgig_pause " + RuntimeEnvironment.getApplication().getString(R.string.hgig_paused);
        Beside.until(() -> FakeCore.asked().contains(note), FakeCore::asked);
        assertThat(sets()).hasSize(1);
        service.destroy();
        Beside.until(() -> FakeCore.asked().contains("session.close"), FakeCore::asked);
        assertThat(sets()).hasSize(2);
        List<String> all = FakeCore.asked();
        assertThat(all.lastIndexOf("kmod.param")).isLessThan(all.indexOf("session.close"));
        assertThat(all.lastIndexOf("settings.remove note.hgig_pause")).isGreaterThan(all.lastIndexOf(note));
    }

    private static List<String> sets() { return FakeCore.asked().stream().filter("kmod.param"::equals).toList(); }
}
