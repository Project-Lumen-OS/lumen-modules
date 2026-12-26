// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.edidinfo;

import static com.google.common.truth.Truth.assertThat;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.lumen.modules.testkit.ModuleFiles;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.ScriptableObject;

/**
 * js/lumen-edid.js between the editor and the projector, in a browser that the test plays: the editor gets the bytes of a file, and its Save never leaves the page. A write that did would be refused
 * by the module as well (EdidApiTest), but the user would only see an error.
 */
class EdidPageScriptTest {
    /** What the script uses of a browser. {@code sent} is what went on to the projector, {@code notes} what the page says. */
    private static final String BROWSER = """
            var window = this, sent = [], notes = [], ready = [], answer = '{}', status = 200;
            var location = { origin: 'http://192.168.1.5:8765', href: 'http://192.168.1.5:8765/' };
            function URL(address) {
              var m = /^(https?:\\/\\/[^\\/]+)?\\/?([^?#]*)/.exec(address);
              this.origin = m[1] || location.origin;
              this.pathname = '/' + m[2];
            }
            function Response(body, init) { this.body = body; this.status = init.status; this.ok = init.status < 300; }
            Response.prototype.json = function () { return Promise.resolve(JSON.parse(this.body)); };
            window.fetch = function (address, init) {
              sent.push(((init && init.method) || 'GET') + ' ' + address);
              return Promise.resolve(new Response(answer, { status: status }));
            };
            var bar = { nextSibling: null, parentNode: { insertBefore: function (n) { shown[n.id] = n; notes.push(n); } } }, shown = { topbar: bar };
            var document = {
              getElementById: function (id) { return shown[id] || null; },
              createElement: function () { return { style: {} }; },
              addEventListener: function (name, does) { if (name === 'DOMContentLoaded') ready.push(does); }
            };
            var got = null;
            function editor(address, init) { got = null; window.fetch(address, init).then(function (r) { got = r; }); }
            """;

    private Context js;
    private ScriptableObject page;

    @BeforeEach void opens() {
        js = Context.enter();
        js.setLanguageVersion(Context.VERSION_ES6);
        page = js.initStandardObjects();
        run(BROWSER);
        run(ModuleFiles.text("assets/web/js/lumen-edid.js"));
    }

    @AfterEach void closes() { Context.exit(); }

    /** The value of {@code script} as a text, after all that it has promised. */
    private String run(String script) {
        Object value = js.evaluateString(page, script, "test", 1, null);
        js.processMicrotasks();
        return Context.toString(value);
    }

    @Test void aSaveOfTheEditorNeverLeavesThePage() {
        for (String write : new String[] {"'/api/file?name=edid20_1.bin', {method: 'PUT', body: 'x'}", "'/api/report?name=edid20_1.bin', {method: 'post'}", "'/api/files', {method: 'DELETE'}"}) {
            run("editor(" + write + ")");
            assertThat(run("got.status")).isEqualTo("405");
        }
        assertThat(run("sent.length")).isEqualTo("0");
        assertThat(run("notes.length + ' ' + notes[0].textContent")).startsWith("1 Read only on the projector");
    }

    @Test void aFileOfTheProjectorComesAsItsBytes() {
        run("answer = '{\"name\":\"edid20_1.bin\",\"port\":1,\"hex\":\"00ffAB01\"}'; editor('/api/file?name=edid20_1.bin')");
        assertThat(run("sent.join()")).isEqualTo("GET /api/file?name=edid20_1.bin");
        assertThat(run("got.status + ' ' + Array.prototype.join.call(got.body, ' ')")).isEqualTo("200 0 255 171 1");
    }

    @Test void anErrorOfTheProjectorReachesTheEditorAsItIs() {
        run("status = 404; answer = '{\"error\":{}}'; editor('/api/file?name=none.bin')");
        assertThat(run("got.status + got.body")).isEqualTo("404{\"error\":{}}");
    }

    @Test void everythingElseGoesItsWay() {
        run("answer = '[]'; editor('/api/files')");
        assertThat(run("got.body")).isEqualTo("[]");
        run("editor('js/sample.txt', {method: 'POST'})");
        run("editor('https://example.org/api/file', {method: 'PUT'})");
        assertThat(run("sent.join()")).isEqualTo("GET /api/files,POST js/sample.txt,PUT https://example.org/api/file");
    }

    @Test void thePageSaysThatItOnlyReads() {
        run("ready.forEach(function (does) { does(); })");
        assertThat(run("notes[0].textContent")).contains("read only");
    }
}
