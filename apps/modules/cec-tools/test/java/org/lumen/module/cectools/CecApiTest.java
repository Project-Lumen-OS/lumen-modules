// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.cectools;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.lumen.netapi.Http;

/**
 * CecApi over a Core that writes down what it is asked: each page path asks Core's capability cec and nothing else, the inspector's send
 * body becomes Core's frame, Core's refusals and a Core without cec reach the page with their reason.
 */
public final class CecApiTest {
    /** What Core was asked, with the bytes of a frame. */
    private final List<String> asked = new ArrayList<>();
    /** What Core answers. */
    private Map<String, Object> answer = Map.of("ok", true);
    private final CecApi api = new CecApi((op, args) -> {
        StringBuilder b = new StringBuilder(op);
        if (args != null && args.get("frame") instanceof int[]) for (int v : (int[]) args.get("frame")) b.append(' ').append(v);
        asked.add(b.toString());
        return answer;
    });

    private Http.Response call(String method, String path, String body) {
        return api.handle(new Http.Request(method, "/api/" + path, new HashMap<>(), body == null ? "" : body), path, "t");
    }

    private static Map<String, Object> ok(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("ok", true);
        for (int k = 0; k + 1 < kv.length; k += 2) m.put((String) kv[k], kv[k + 1]);
        return m;
    }

    @Test void thePageReadsTheBusThroughCore() {
        answer = ok("on", true, "physical", 0, "options", new String[] {"36", "89"});
        Http.Response info = call("GET", "cec/info", null);
        assertEquals(200, info.status);
        assertEquals("{\"on\":true,\"options\":[\"36\",\"89\"],\"physical\":0}", info.body);
        answer = ok("logical", new int[] {4}, "names", new String[] {"Player"});
        assertTrue(call("GET", "cec/devices", null).body.contains("\"logical\":[4]"));
        answer = ok("dirs", new String[] {"R"}, "frames", new String[] {"4F:82:10:00"});
        assertTrue(call("GET", "cec/history", null).body.contains("4F:82:10:00"));
        assertEquals(List.of("cec.info", "cec.devices", "cec.history"), asked);
    }

    @Test void theInspectorsFrameIsSent() {
        answer = ok("value", "standby");
        Http.Response sent = call("POST", "cec/send", "{\"frame\":[5,54],\"from\":0,\"to\":5}");
        assertEquals(200, sent.status);
        assertEquals("{\"value\":\"standby\"}", sent.body);
        assertEquals(List.of("cec.send 5 54"), asked);
    }

    @Test void aReadIsAGetAndASendIsAPost() {
        assertEquals(405, call("POST", "cec/info", "{}").status);
        assertEquals(405, call("PUT", "cec/history", "").status);
        assertEquals(405, call("GET", "cec/send", null).status);
        assertEquals(List.of(), asked);
    }

    @ParameterizedTest @ValueSource(strings = {"", "{}", "{\"frame\":[]}", "{\"frame\":\"05 36\"}", "{\"frame\":[256]}", "{\"frame\":[-1]}", "{\"frame\":[1.5]}",
        "{\"frame\":[1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,16,17]}", "{\"frame\":[null]}", "{\"frame\":[\"5\"]}", "[5,54]", "{\"frame\":[1e2]}", "{\"frame\":[0x05]}"})
    void aBadFrameNeverReachesCore(String body) {
        assertEquals(400, call("POST", "cec/send", body).status);
        assertEquals(List.of(), asked);
    }

    @Test void whatCoreRefusesReachesThePageWithItsReason() {
        answer = ok("refused", true, "reason", "unsupported");
        Http.Response no = call("POST", "cec/send", "{\"frame\":[4,143]}");
        assertEquals(409, no.status);
        assertTrue(no.body.contains("unsupported"), no.body);
        answer = Map.of("error", "unknown_op");
        assertEquals(501, call("GET", "cec/info", null).status, "a Core without the capability");
        answer = null;
        assertEquals(502, call("GET", "cec/info", null).status, "no Core");
    }

    @Test void anotherPathIsNotTheModules() {
        assertNull(call("GET", "cec/raw", null));
        assertNull(call("GET", "edid/read", null));
        assertEquals(List.of(), asked);
    }
}
