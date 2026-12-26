// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.example;

import static com.google.common.truth.Truth.assertThat;

import android.app.Activity;
import android.os.Bundle;
import android.view.ViewGroup;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.lumen.testkit.FakeCore;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;

/** The screen on Android 14 with the texts of the package, over a Lumen Core that the test plays (FakeCore). */
@RunWith(RobolectricTestRunner.class)
public final class ExampleActivityTest {
    @Before public void core() { FakeCore.install(); }

    private static List<String> opened() {
        Activity screen = Robolectric.buildActivity(ExampleActivity.class).setup().get();
        ViewGroup column = (ViewGroup) ((ViewGroup) screen.findViewById(android.R.id.content)).getChildAt(0);
        List<String> lines = new ArrayList<>();
        for (int k = 0; k < column.getChildCount(); k++) lines.add(((TextView) column.getChildAt(k)).getText().toString());
        return lines;
    }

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
