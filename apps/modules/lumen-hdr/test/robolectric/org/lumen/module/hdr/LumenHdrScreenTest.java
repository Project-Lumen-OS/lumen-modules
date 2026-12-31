// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.hdr;

import static com.google.common.truth.Truth.assertThat;
import static com.google.common.truth.Truth.assertWithMessage;
import static org.robolectric.Shadows.shadowOf;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.lumen.modules.testkit.Beside;
import org.lumen.testkit.FakeCore;
import org.lumen.testkit.NoVirtualDevices;
import org.lumen.ui.page.PaneRow;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

/**
 * The screen on Android 14 with its own texts, on the 1920 x 1080 of the projector. A tester pressed level after level and saw nothing happen: what did happen stood on lines without a height.
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w1920dp-h1080dp-mdpi", shadows = NoVirtualDevices.class)
public final class LumenHdrScreenTest {
    private MainActivity screen;

    @Before public void core() {
        FakeCore.install();
        says("off", "", false);
    }

    /** What Core says of the kernel module from now on. */
    private static void says(String state, String why, boolean on) {
        Bundle b = new Bundle();
        b.putStringArray("names", new String[] {KmodLoader.NAME});
        b.putStringArray("states", new String[] {state});
        b.putStringArray("reasons", new String[] {why});
        b.putBoolean("on", on);
        FakeCore.answers("kmod.info", b);
    }

    private static SharedPreferences.Editor prefs() { return RuntimeEnvironment.getApplication().getSharedPreferences("lumen_hdr", Context.MODE_PRIVATE).edit(); }

    private void open() { screen = Robolectric.buildActivity(MainActivity.class).setup().get(); }

    /** Core is asked beside the main thread, once a second. */
    private void line(String text) throws InterruptedException {
        Beside.until(() -> {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(500));
            return Beside.texts(screen).contains(text);
        }, () -> Beside.texts(screen));
    }

    private static <T extends View> List<T> all(View v, Class<T> type) {
        List<T> out = new ArrayList<>();
        if (type.isInstance(v)) out.add(type.cast(v));
        for (int i = 0; v instanceof ViewGroup && i < ((ViewGroup) v).getChildCount(); i++) out.addAll(all(((ViewGroup) v).getChildAt(i), type));
        return out;
    }

    private View content() { return screen.findViewById(android.R.id.content); }

    /** The row whose radio button is the full one. */
    private List<String> marked() {
        List<String> out = new ArrayList<>();
        for (PaneRow r : all(content(), PaneRow.class)) {
            for (ImageView i : all(r, ImageView.class)) {
                if (i.getDrawable() != null && shadowOf(i.getDrawable()).getCreatedFromResId() == org.lumen.icons.R.drawable.lumen_ic_radio_on) out.add(r.title().toString());
            }
        }
        return out;
    }

    @Test public void everyRowHasRoom() {
        open();
        List<PaneRow> rows = all(content(), PaneRow.class);
        assertThat(rows).hasSize(KmodLoader.LEVELS.length + 2);
        for (PaneRow r : rows) assertWithMessage("%s", r.title()).that(r.getHeight()).isAtLeast(100);
        for (TextView t : all(content(), TextView.class)) if (t.getVisibility() == View.VISIBLE) assertWithMessage("%s", t.getText()).that(t.getHeight()).isGreaterThan(0);
    }

    @Test public void theMarkIsOnWhatIsInForce() throws Exception {
        open();
        assertWithMessage("Core has not answered yet").that(marked()).isEmpty();
        marked(screen.getString(R.string.btn_off));
        prefs().putString("level", "250").commit();
        says("loaded", "", true);
        marked(screen.getString(R.string.btn_level, 250));
        line(screen.getString(R.string.st_on, 250));
    }

    private void marked(String row) throws InterruptedException {
        Beside.until(() -> {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(500));
            return marked().equals(List.of(row));
        }, this::marked);
    }

    /** The longest text of the guide too stands over the line at the bottom, whole, in both languages. */
    @Test public void theReasonStandsWhereOneSeesIt() throws Exception {
        for (String language : new String[] {"+en", "+ru"}) {
            RuntimeEnvironment.setQualifiers(language);
            says("off", "", false);
            open();
            Object[][] all = {{"insmod", R.string.t_refused}, {"loader", R.string.t_no_answer}, {"disabled", R.string.t_locked}, {"oops", R.string.t_kernel_error},
                    {"sha", R.string.e_apk}, {"param", R.string.t_setting}, {"no_loader", R.string.t_old_system}, {"kernel_log", R.string.t_other}};
            for (Object[] c : all) {
                says("failed", (String) c[0], false);
                whole(screen.getString((Integer) c[1]) + " (" + c[0] + ")");
            }
            says("failed", "vermagic", false);
            whole(screen.getString(R.string.unsupported, screen.getString(R.string.why_kernel)) + " (vermagic)");
            assertThat(marked()).containsExactly(screen.getString(R.string.btn_off));
        }
    }

    private void whole(String text) throws InterruptedException {
        line(text);
        int[] at = new int[2];
        int foot = 0;
        TextView reason = null;
        for (TextView t : all(content(), TextView.class)) {
            if (text.contentEquals(t.getText())) reason = t;
            if (t.getText().toString().startsWith("Lumen HDR 1.")) {
                t.getLocationInWindow(at);
                foot = at[1];
            }
        }
        reason.getLocationInWindow(at);
        assertWithMessage(text).that(reason.getHeight()).isAtLeast(reason.getLayout().getHeight());
        assertWithMessage(text).that(at[1] + reason.getHeight()).isAtMost(foot);
    }

    /** This computer has no shell of Android, so the check of the projector fails: a press that comes to nothing says so. */
    @Test public void aPressThatFailsSaysWhy() throws Exception {
        open();
        line(screen.getString(R.string.st_off));
        for (PaneRow r : all(content(), PaneRow.class)) if (r.title().toString().equals(screen.getString(R.string.btn_200))) r.performClick();
        Beside.until(() -> {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(500));
            return Beside.texts(screen).stream().anyMatch(t -> t.startsWith(screen.getString(R.string.t_other) + " (probe: "));
        }, () -> Beside.texts(screen));
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(10));
        assertWithMessage("it stays until the next press").that(Beside.texts(screen).stream().anyMatch(t -> t.contains("(probe: "))).isTrue();
    }

    @Test public void aPauseIsNoFault() throws Exception {
        prefs().putString("level", "200").putString("handed", "enable=0").commit();
        says("loaded", "", true);
        open();
        line(screen.getString(R.string.st_paused));
        line(screen.getString(R.string.now_paused));
        assertWithMessage("the level that comes back").that(marked()).containsExactly(screen.getString(R.string.btn_200));
    }
}
