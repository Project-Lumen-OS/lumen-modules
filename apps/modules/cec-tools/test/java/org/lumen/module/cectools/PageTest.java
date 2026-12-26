// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.cectools;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.lumen.moduleapi.ModuleRows;
import org.lumen.modules.testkit.ModuleFiles;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.ScriptableObject;

/** The rows of CEC tools, and its page (HDMI-CEC Inspector) as it is in the finished package: wired to the projector, with nothing from elsewhere. */
public final class PageTest {
    private static final String PAGE = ModuleFiles.read(ModuleFiles.inPackage("assets/web/index.html"));

    @Test void theMenuOpensTheToolAndItsReportAndWebAccessIsOffAtFirst() throws Exception {
        ModuleRows rows = ModuleRows.parse(ModuleFiles.text("assets/lumen_module/rows.tsv"));
        ModuleRows.Row tool = rows.row("cec_tools"), web = rows.row("cec_tools_web"), report = rows.row("cec_tools_report");
        String pkg = "org.lumen.module.cectools";
        assertEquals("general SCREEN cec_tools_name " + pkg + ".CecScreen", tool.section + " " + tool.kind + " " + tool.title + " " + tool.activity(pkg));
        assertEquals("general SCREEN lumen_hdmi_report_title " + pkg + ".CecReportScreen", report.section + " " + report.kind + " " + report.title + " " + report.activity(pkg));
        assertEquals("off", web.value(null), "nobody opens a page on the LAN without asking");
        assertEquals(List.of(web), rows.rows().stream().filter(ModuleRows.Row::runs).toList(), "the page runs only while Web access is on");
    }

    /** The page's Content-Security-Policy lets only its own files run: anything else would silently do nothing. */
    @Test void everyScriptIsAFileOfThePackageAndThePairingComesFirst() {
        List<String> scripts = new ArrayList<>();
        Matcher m = Pattern.compile("<script([^>]*)>").matcher(PAGE);
        while (m.find()) {
            Matcher src = Pattern.compile("^ src=\"([^\":]+)\"$").matcher(m.group(1));
            assertTrue(src.find(), "a script from elsewhere or inside the page: " + m.group());
            scripts.add(src.group(1));
            assertTrue(Files.isRegularFile(ModuleFiles.inPackage("assets/web/" + src.group(1))), src.group(1) + " is not in the package");
        }
        List<String> order = new ArrayList<>(scripts);
        order.retainAll(List.of("js/lumen-pair.js", "js/lumen-report.js", "js/lumen-cec.js", "js/app.js"));
        assertEquals(List.of("js/lumen-pair.js", "js/lumen-report.js", "js/lumen-cec.js", "js/app.js"), order, "the pairing, the report, the projector, then the inspector");
    }

    @Test void theInspectorSendsToTheProjector() {
        try (Context js = Context.enter()) {
            js.setLanguageVersion(Context.VERSION_ES6);
            ScriptableObject page = js.initStandardObjects();
            js.evaluateString(page, "var kept = {}, localStorage = {setItem: function (k, v) { kept[k] = v; }}, document = {readyState: 'loading', addEventListener: function () { }};", "the browser", 1, null);
            js.evaluateString(page, ModuleFiles.read(ModuleFiles.inPackage("assets/web/js/lumen-cec.js")), "lumen-cec.js", 1, null);
            assertEquals("api/cec/send 0", Context.toString(js.evaluateString(page, "kept['cec-endpoint'] + ' ' + kept['cec-simulate']", "asked", 1, null)));
        }
    }

    @Test void theAuthorIsNamedAndHisBridgeForAPcIsLeftOut() {
        assertTrue(PAGE.contains("Avalones"));
        assertTrue(ModuleFiles.strings("res/values/strings.xml").get("cec_tools_credits").contains("Avalones"));
        assertTrue(ModuleFiles.strings("res/values-ru/strings.xml").get("cec_tools_credits").contains("Avalones"));
        assertFalse(Files.exists(ModuleFiles.inPackage("assets/web/tools")));
    }
}
