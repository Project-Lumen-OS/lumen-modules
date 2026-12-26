// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.example;

import static com.google.common.truth.Truth.assertThat;

import android.os.Bundle;

import java.util.List;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.lumen.modules.testkit.Beside;
import org.lumen.testkit.FakeCore;
import org.lumen.testkit.NoVirtualDevices;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/** The screen on Android 14 with the texts of the package, over a Lumen Core that the test plays (FakeCore). */
@RunWith(RobolectricTestRunner.class)
@Config(shadows = NoVirtualDevices.class)
public final class ExampleActivityTest {
    @Before public void core() { FakeCore.install(); }

    private static List<String> opened() { return Beside.texts(Robolectric.setupActivity(ExampleActivity.class)); }

    @Test public void itShowsWhatCoreAnswers() {
        Bundle info = new Bundle();
        info.putString("model", "XGIMI Z9X");
        info.putString("lumen", "1.0.10");
        info.putInt("api", 9);
        FakeCore.answers("info", info);
        assertThat(opened()).containsAtLeast("Model: XGIMI Z9X", "Lumen OS: 1.0.10", "Lumen Core API: 9").inOrder();
        assertThat(FakeCore.asked()).containsExactly("info");
    }

    @Test public void withoutCoreItSaysSo() {
        assertThat(opened()).contains("Lumen Core does not answer. Is this a Lumen OS projector and a signed module?");
    }
}
