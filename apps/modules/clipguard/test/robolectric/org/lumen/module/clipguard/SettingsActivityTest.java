// SPDX-License-Identifier: GPL-3.0-only
package org.lumen.module.clipguard;

import static com.google.common.truth.Truth.assertThat;
import static com.google.common.truth.Truth.assertWithMessage;
import static org.robolectric.Shadows.shadowOf;

import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.lumen.testkit.NoVirtualDevices;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/** The module's screen on Android 14 with its own texts: a user with the remote sees one switch, and reaches the end of the column. */
@RunWith(RobolectricTestRunner.class)
@Config(shadows = NoVirtualDevices.class)
public final class SettingsActivityTest {
    private SettingsActivity screen;

    @Before public void open() {
        PlayedCore.install();
        screen = Robolectric.buildActivity(SettingsActivity.class).setup().get();
    }

    private ViewGroup content() { return screen.findViewById(android.R.id.content); }

    /** The views of a kind that the user can see. */
    private <T extends View> List<T> shown(Class<T> kind) {
        List<T> out = new ArrayList<>();
        look(content(), kind, out);
        return out;
    }

    private static <T extends View> void look(View v, Class<T> kind, List<T> out) {
        if (v.getVisibility() != View.VISIBLE) return;
        if (kind.isInstance(v)) out.add(kind.cast(v));
        if (v instanceof ViewGroup) for (int k = 0; k < ((ViewGroup) v).getChildCount(); k++) look(((ViewGroup) v).getChildAt(k), kind, out);
    }

    @Test public void theWholeColumnScrolls() {
        assertThat(content().getChildCount()).isEqualTo(1);
        assertThat(content().getChildAt(0)).isInstanceOf(ScrollView.class);
        assertThat(((ScrollView) content().getChildAt(0)).getChildCount()).isEqualTo(1);
    }

    @Test public void theOneSwitchStartsClipGuard() {
        List<Switch> all = shown(Switch.class);
        assertThat(all).hasSize(1);
        assertWithMessage("off until the user wants it").that(all.get(0).isChecked()).isFalse();
        all.get(0).performClick();
        assertThat(GuardService.mode(screen)).isEqualTo(Guard.Mode.CUT);
        assertThat(shadowOf(RuntimeEnvironment.getApplication()).getNextStartedService().getComponent().getClassName()).isEqualTo(GuardService.class.getName());
        all.get(0).performClick();
        assertThat(GuardService.on(screen)).isFalse();
    }

    @Test public void theRulesAndValuesOpenOnlyWhenAskedFor() {
        assertThat(shown(RadioGroup.class)).isEmpty();
        Button more = shown(Button.class).stream().filter(b -> b.getText().toString().equals(screen.getString(R.string.clipguard_advanced))).findFirst().get();
        more.performClick();
        assertThat(shown(RadioGroup.class)).hasSize(2);
    }

    @Test public void theHelpStandsOnTheScreen() {
        List<String> texts = new ArrayList<>();
        for (TextView t : shown(TextView.class)) texts.add(t.getText().toString());
        assertThat(texts).contains(screen.getString(R.string.clipguard_help));
        assertThat(texts).contains(screen.getString(R.string.clipguard_needs));
    }
}
