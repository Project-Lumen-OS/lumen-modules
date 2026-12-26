// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.cectools;

import static com.google.common.truth.Truth.assertThat;
import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.content.ComponentName;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Arrays;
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
import org.lumen.privacy.NoContact;
import org.lumen.testkit.FakeCore;
import org.lumen.testkit.NoVirtualDevices;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/** The finished package on Android 14: who may open and start it, its two screens with their own texts, and what its page is answered. */
@RunWith(RobolectricTestRunner.class)
@Config(shadows = NoVirtualDevices.class)
public final class CecToolsTest {
    @Before public void aProjectorWithCore() {
        assertThat(NoContact.set(RuntimeEnvironment.getApplication(), false)).isTrue();
        FakeCore.install();
        Bundle info = new Bundle();
        info.putBoolean("on", true);
        FakeCore.answers("cec.info", info);
        Bundle devices = new Bundle();
        devices.putStringArray("names", new String[] {"Player"});
        devices.putIntArray("logical", new int[] {4});
        FakeCore.answers("cec.devices", devices);
    }

    /** What the screen shows once {@code last} is there: it asks Core beside the main thread. */
    private static List<String> texts(Activity screen, String last) throws InterruptedException {
        List<String> out = new ArrayList<>();
        for (int i = 0; i < 2_000 && !out.contains(last); i++) {
            shadowOf(Looper.getMainLooper()).idle();
            out.clear();
            read(screen.findViewById(android.R.id.content), out);
            Thread.sleep(10);
        }
        assertThat(out).contains(last);
        return out;
    }

    private static void read(View v, List<String> out) {
        if (v instanceof TextView) out.add(((TextView) v).getText().toString());
        else if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) read(((ViewGroup) v).getChildAt(i), out);
    }

    @Test public void onlyTheMenuOpensItsScreensAndOnlyCoreStartsItsPage() throws Exception {
        PackageManager pm = RuntimeEnvironment.getApplication().getPackageManager();
        String pkg = RuntimeEnvironment.getApplication().getPackageName();
        for (Class<?> screen : List.of(CecScreen.class, CecReportScreen.class)) {
            assertThat(pm.getActivityInfo(new ComponentName(pkg, screen.getName()), 0).permission).isEqualTo(CoreProtocol.HOST_PERMISSION);
        }
        assertThat(pm.getServiceInfo(new ComponentName(pkg, CecToolsService.class.getName()), 0).permission).isEqualTo(CoreProtocol.HOST_PERMISSION);
        assertThat(Arrays.asList(pm.getPackageInfo(pkg, PackageManager.GET_PERMISSIONS).requestedPermissions)).contains(CoreProtocol.PERMISSION);
    }

    @Test public void theScreenShowsTheBusAndTheAuthor() throws Exception {
        CecScreen screen = Robolectric.setupActivity(CecScreen.class);
        List<String> shown = texts(screen, "  4  Player");
        assertThat(shown).contains(screen.getString(R.string.cec_tools_on));
        assertThat(shown.get(shown.size() - 1)).contains("Avalones");
    }

    @Test @Config(qualifiers = "ru") public void theAuthorIsNamedInRussianToo() throws Exception {
        CecScreen screen = Robolectric.setupActivity(CecScreen.class);
        List<String> shown = texts(screen, "  4  Player");
        assertThat(shown.get(shown.size() - 1)).contains("автор Avalones");
    }

    @Test public void theReportRowOpensTheReport() throws Exception {
        CecReportScreen screen = Robolectric.setupActivity(CecReportScreen.class);
        texts(screen, screen.getString(R.string.lumen_hdmi_report_title));
    }

    @Test public void thePageIsAnsweredByTheReportAndByTheBus() {
        WebAccess.Api api = Robolectric.buildService(CecToolsService.class).get().api(new ModuleLink(CoreClient.port(RuntimeEnvironment.getApplication())));
        Http.Response report = ask(api, "hdmi-report/preview"), bus = ask(api, "cec/devices");
        assertThat(report.status).isEqualTo(200);
        assertThat(report.body).contains("Player");
        assertThat(bus.body).contains("\"logical\":[4]");
        assertThat(ask(api, "edid/read")).isNull();
    }

    private static Http.Response ask(WebAccess.Api api, String path) { return api.handle(new Http.Request("GET", "/api/" + path, new HashMap<>(), ""), path, "phone"); }
}
