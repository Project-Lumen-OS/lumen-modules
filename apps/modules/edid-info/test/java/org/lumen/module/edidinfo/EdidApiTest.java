// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.edidinfo;

import static com.google.common.truth.Truth.assertThat;
import static com.google.common.truth.Truth.assertWithMessage;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.lumen.moduleapi.CoreProtocol;
import org.lumen.netapi.Http;

/** The page asks for the EDID of the inputs, and nothing of it is ever written: whatever comes, Core is only asked for edid.info and edid.read. */
class EdidApiTest {
    private final List<String> asked = new ArrayList<>();
    private Map<String, Object> answer = files();
    private final EdidApi api = new EdidApi((op, args) -> {
        asked.add(op);
        return answer;
    });

    /** What Core says of two inputs, without the bytes. */
    private static Map<String, Object> files() {
        return new HashMap<>(Map.of(CoreProtocol.KEY_OK, true, CoreProtocol.KEY_NAMES, new String[] {"edid14_2.bin", "edid20_1.bin"},
                CoreProtocol.KEY_PORTS, new int[] {2, 1}, CoreProtocol.KEY_SIZES, new int[] {256, 256}));
    }

    private static Map<String, Object> filesWithBytes() {
        Map<String, Object> m = files();
        m.put(CoreProtocol.KEY_DATA, new String[] {"00ffffffffffff00", "00ffffffffffff01"});
        return m;
    }

    private Http.Response call(String method, String target, String body) {
        int query = target.indexOf('?');
        return api.handle(new Http.Request(method, "/api/" + target, new HashMap<>(), body), query < 0 ? target : target.substring(0, query), "a client");
    }

    private Http.Response get(String target) { return call("GET", target, ""); }

    @AfterEach void nothingButTheReadsReachesCore() {
        for (String op : asked) assertThat(op).isAnyOf("edid.info", "edid.read");
    }

    @Test void theListHasTheFormThatTheEditorKnowsFromItsOwnServer() {
        Http.Response r = get("files");
        assertThat(r.status).isEqualTo(200);
        assertThat(r.body).isEqualTo("[{\"name\":\"edid14_2.bin\",\"size\":256,\"mtime\":0,\"port\":2},{\"name\":\"edid20_1.bin\",\"size\":256,\"mtime\":0,\"port\":1}]");
        assertThat(get("edid/info").status).isEqualTo(200);
    }

    @Test void aFileIsGivenByItsNameAndNoOther() {
        answer = filesWithBytes();
        Http.Response r = get("file?name=edid20_1.bin");
        assertThat(r.status).isEqualTo(200);
        assertThat(r.body).isEqualTo("{\"name\":\"edid20_1.bin\",\"port\":1,\"hex\":\"00ffffffffffff01\"}");
        assertThat(get("file?name=../../etc/passwd").status).isEqualTo(404);
        assertThat(get("file?name=edid20_9.bin").status).isEqualTo(404);
        assertThat(get("file").status).isEqualTo(400);
    }

    /** The editor has Save and Save report. */
    @ParameterizedTest @ValueSource(strings = {"PUT", "POST", "DELETE", "PATCH"})
    void aWriteIsRefusedBeforeCoreHearsOfIt(String method) {
        for (String path : new String[] {"file?name=edid20_1.bin", "report?name=edid20_1.bin", "files", "edid/info", "edid/write"}) {
            Http.Response r = call(method, path, "00ff");
            assertWithMessage(path).that(r.status).isEqualTo(405);
            assertWithMessage(path).that(r.body).contains("read_only");
        }
        assertThat(asked).isEmpty();
    }

    @Test void aCoreWithoutTheEdidIsTold() {
        answer = new HashMap<>(Map.of(CoreProtocol.KEY_ERROR, CoreProtocol.ERR_UNKNOWN_OP));
        assertThat(get("files").status).isEqualTo(501);
        assertThat(get("file?name=edid20_1.bin").status).isEqualTo(501);
        answer = null;
        assertThat(get("files").status).isEqualTo(502);
    }

    /** An answer without its lists is passed on as it is. */
    @Test void halfAnAnswerBreaksNothing() {
        answer = new HashMap<>(Map.of(CoreProtocol.KEY_OK, true));
        assertThat(get("files").status).isEqualTo(200);
        answer = files();
        assertThat(get("file?name=edid20_1.bin").status).isEqualTo(502);
    }

    @Test void aPathOfAnotherModuleIsNotAnswered() { assertThat(get("cec/info")).isNull(); }
}
