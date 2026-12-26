// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.edidinfo;

import static com.google.common.truth.Truth.assertThat;
import static com.google.common.truth.Truth.assertWithMessage;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.lumen.moduleapi.ModuleRows;
import org.lumen.modules.testkit.ModuleFiles;
import org.lumen.moduleweb.WebAccess;
import org.lumen.netapi.Http;
import org.lumen.netapi.Pairing;

/** HDMI Edid Center as this module carries it: its rows in the menu, the page out of the finished package, whose work it is, and what of the tool stays outside. */
class EdidPageTest {
    /** The files of the package as its recipe puts them together. */
    private static final Path PACKAGE = ModuleFiles.tree("build/modules/edid-info/tree");
    private static final String INDEX = ModuleFiles.text("assets/web/index.html");

    // ------------------------------------------------------------------ the menu
    private final ModuleRows rows;

    EdidPageTest() throws ModuleRows.Bad { rows = ModuleRows.parse(ModuleFiles.text("assets/lumen_module/rows.tsv")); }

    @Test void theRowsOpenTheScreensOfTheModule() {
        ModuleRows.Row screen = rows.row("edid_info"), report = rows.row("edid_info_report");
        assertThat(List.of(screen.section, screen.title, screen.target)).containsExactly("general", "edid_info_name", ".EdidScreen").inOrder();
        assertThat(List.of(report.section, report.title, report.target)).containsExactly("general", "lumen_hdmi_report_title", ".EdidReportScreen").inOrder();
    }

    /** Nothing listens on the network until the user turns it on. */
    @Test void thePageIsServedOnlyWhileItsRowIsOn() {
        ModuleRows.Row web = rows.row("edid_info_web");
        assertThat(web.kind).isEqualTo(ModuleRows.Kind.TOGGLE);
        assertThat(web.on(web.value(null))).isFalse();
        assertThat(web.runs()).isTrue();
    }

    // ------------------------------------------------------------------ the page
    private static List<String> all(String pattern) {
        List<String> out = new ArrayList<>();
        Matcher m = Pattern.compile(pattern).matcher(INDEX);
        while (m.find()) out.add(m.group(1));
        return out;
    }

    /** The server of the module over the files of the package. */
    private static Http.Response get(String target) {
        Map<String, String> store = new HashMap<>();
        Pairing pairing = new Pairing(new Pairing.Store() {
            @Override public String get(String key) { return store.get(key); }

            @Override public void put(String key, String value) { store.put(key, value); }
        }, new SecureRandom(), () -> 0L);
        return new WebAccess(pairing, name -> {
            Path file = PACKAGE.resolve("assets/web").resolve(name);
            return Files.isRegularFile(file) ? ModuleFiles.read(file) : null;
        }, (request, path, client) -> null, null).handle(new Http.Request("GET", target, new HashMap<>(), ""));
    }

    @Test void everythingThatThePageLoadsIsInThePackage() {
        assertThat(get("/").status).isEqualTo(200);
        List<String> loads = all("<(?:script|link)[^>]*(?:src|href)=\"([^\"]+)\"");
        loads.removeIf(address -> address.startsWith("data:"));
        assertThat(loads).containsAtLeast("css/style.css", "js/lumen-pair.js", "js/lumen-report.js", "js/lumen-edid.js", "js/app.js");
        for (String file : loads) assertWithMessage(file).that(get("/" + file).status).isEqualTo(200);
    }

    /** The answers of the server forbid any other script (WebAccess.CSP), so one would only be missing. */
    @Test void thePageRunsNoScriptFromElsewhereAndNoneInItself() {
        for (String script : all("<script([^>]*)>")) assertThat(script).matches(" src=\"js/[a-z-]+\\.js\"");
        assertThat(INDEX).doesNotContainMatch("<script[^>]*>[^<]");
    }

    /** The pairing gives each request its token, the button of the report asks for it, and the editor is given the files of the projector. */
    @Test void thePairingComesFirstAndTheEditorLast() {
        List<String> scripts = all("<script src=\"js/([^\"]+)\"");
        assertThat(scripts.subList(scripts.indexOf("lumen-pair.js"), scripts.size())).containsExactly("lumen-pair.js", "lumen-report.js", "lumen-edid.js", "app.js").inOrder();
    }

    // ------------------------------------------------------------------ whose work it is, and what stays outside
    @Test void theAuthorIsNamedOnThePageAndOnTheScreen() {
        assertThat(INDEX).contains("Avalones");
        for (String language : new String[] {"values", "values-ru"}) assertWithMessage(language).that(ModuleFiles.strings("res/" + language + "/strings.xml").get("edid_info_credits")).contains("Avalones");
    }

    /** edid-decode is under the licence of MIT, which goes with every copy. */
    @ParameterizedTest @ValueSource(strings = {"edid.js", "edid-text.js", "data-tables.js", "edid-tables-gen.js"})
    void theFilesOutOfEdidDecodeKeepItsLicence(String file) {
        List<String> head = ModuleFiles.text("assets/web/js/" + file).lines().limit(3).toList();
        assertThat(head.get(0)).contains("SPDX-License-" + "Identifier: MIT");
        assertThat(String.join("\n", head)).contains("Red Hat");
        assertThat(ModuleFiles.read(PACKAGE.resolve("assets/licenses/edid-decode.txt"))).contains("Permission is hereby granted, free of charge");
    }

    /** The tool has a collection of EDID files of other makers, reference sources and a server for a PC. None of it may be given away here. */
    @Test void nothingElseOfTheToolIsInTheModule() throws IOException {
        try (Stream<Path> files = Stream.concat(Files.walk(PACKAGE), Files.walk(ModuleFiles.of("")))) {
            for (Path file : files.toList()) {
                assertWithMessage("%s", file).that(file.getFileName().toString().toLowerCase()).doesNotContainMatch("\\.(bin|inf|py)$|^(collection|samples|_ref|tools)$");
            }
        }
        try (Stream<Path> files = Files.walk(PACKAGE.resolve("assets"))) {
            for (Path file : files.filter(Files::isRegularFile).filter(f -> !f.toString().endsWith(".ttf")).toList()) {
                assertWithMessage("a path or a tool of the author's PC in %s", file).that(ModuleFiles.read(file)).doesNotContainMatch("(?i)deep[s]eek|C:\\\\|_Edid/decode");
            }
        }
    }
}
