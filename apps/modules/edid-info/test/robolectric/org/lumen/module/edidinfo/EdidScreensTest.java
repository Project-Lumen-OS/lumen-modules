// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.edidinfo;

import static com.google.common.truth.Truth.assertThat;
import static com.google.common.truth.Truth.assertWithMessage;
import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.lumen.moduleapi.CoreClient;
import org.lumen.moduleapi.CoreProtocol;
import org.lumen.moduleapi.ModuleLink;
import org.lumen.moduleweb.WebAccess;
import org.lumen.netapi.Http;
import org.lumen.testkit.FakeCore;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

/** The screens and the service of the module on Android 14, with the texts and the manifest of the package, over a Lumen Core that the test plays. */
@RunWith(RobolectricTestRunner.class)
public final class EdidScreensTest {
    private static Context app() { return RuntimeEnvironment.getApplication(); }

    @Before public void core() {
        FakeCore.install();
        Bundle inputs = new Bundle();
        inputs.putStringArray(CoreProtocol.KEY_NAMES, new String[] {"edid14_2.bin", "edid20_1.bin"});
        inputs.putIntArray(CoreProtocol.KEY_PORTS, new int[] {2, 1});
        inputs.putIntArray(CoreProtocol.KEY_SIZES, new int[] {128, 256});
        inputs.putStringArray(CoreProtocol.KEY_DATA, new String[] {"00ffffffffffff00", "00ffffffffffff01"});
        FakeCore.answers("edid.info", inputs);
        FakeCore.answers("edid.read", new Bundle(inputs));
    }

    private static void texts(View v, List<String> into) {
        if (v instanceof TextView) into.add(((TextView) v).getText().toString());
        if (v instanceof ViewGroup) for (int k = 0; k < ((ViewGroup) v).getChildCount(); k++) texts(((ViewGroup) v).getChildAt(k), into);
    }

    /** What stands on the screen when {@code line} does: Core is asked on another thread. The limit only ends a hang. */
    private static List<String> shows(Activity screen, String line) throws InterruptedException {
        long end = System.nanoTime() + Duration.ofSeconds(60).toNanos();
        for (;;) {
            shadowOf(Looper.getMainLooper()).idle();
            List<String> now = new ArrayList<>();
            texts(screen.getWindow().getDecorView(), now);
            if (now.contains(line)) return now;
            assertWithMessage("the screen shows " + now).that(System.nanoTime()).isLessThan(end);
            Thread.sleep(5);
        }
    }

    @Test public void theScreenNamesTheInputsAndTheAuthor() throws Exception {
        List<String> screen = shows(Robolectric.buildActivity(EdidScreen.class).setup().get(), "HDMI 1: edid20_1.bin, 256 bytes");
        assertThat(screen).containsAtLeast(app().getString(R.string.edid_info_name), "HDMI 2: edid14_2.bin, 128 bytes", app().getString(R.string.edid_info_credits));
        assertWithMessage("the page is off").that(screen).contains(app().getString(R.string.web_off));
    }

    /** The row "Send EDID and CEC logs for analysis": everything that would go is on the screen before the user presses. */
    @Test public void theReportIsShownBeforeItIsSent() throws Exception {
        List<String> screen = shows(Robolectric.buildActivity(EdidReportScreen.class).setup().get(), app().getString(R.string.lumen_hdmi_report_title));
        assertThat(screen).contains(app().getString(R.string.lumen_hdmi_report_send));
        assertThat(FakeCore.asked()).doesNotContain("edid.write");
    }

    /** The paths of the report come before those of the editor, which refuse every method but GET. */
    @Test public void thePageOffersTheReportAndTheFiles() {
        EdidInfoService service = Robolectric.buildService(EdidInfoService.class).get();
        WebAccess.Api api = service.api(new ModuleLink(CoreClient.port(app())));
        Http.Response text = api.handle(new Http.Request("GET", "/api/hdmi-report/text", new HashMap<>(), ""), "hdmi-report/text", "a client");
        assertThat(text.status).isEqualTo(200);
        assertThat(text.body).contains(app().getString(R.string.lumen_hdmi_report_title));
        assertWithMessage("a send without a preview").that(api.handle(new Http.Request("POST", "/api/hdmi-report/send", new HashMap<>(), "{}"), "hdmi-report/send", "a client").status).isEqualTo(400);
        assertThat(api.handle(new Http.Request("GET", "/api/files", new HashMap<>(), ""), "files", "a client").body).contains("edid20_1.bin");
        assertThat(api.handle(new Http.Request("PUT", "/api/file", new HashMap<>(), "00"), "file", "a client").status).isEqualTo(405);
    }

    /** Another app that opened them would see what only this module is given. */
    @Test public void onlyTheProjectorAppOpensTheScreensAndTheService() throws Exception {
        PackageManager packages = app().getPackageManager();
        for (Class<?> screen : new Class<?>[] {EdidScreen.class, EdidReportScreen.class}) {
            assertWithMessage(screen.getName()).that(packages.getActivityInfo(new ComponentName(app(), screen), 0).permission).isEqualTo(CoreProtocol.HOST_PERMISSION);
        }
        assertThat(packages.getServiceInfo(new ComponentName(app(), EdidInfoService.class), 0).permission).isEqualTo(CoreProtocol.HOST_PERMISSION);
    }
}
