// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.hdr;

import static com.google.common.truth.Truth.assertThat;
import static com.google.common.truth.Truth.assertWithMessage;
import static org.lumen.module.hdr.LoadPath.CORE_KMOD;
import static org.lumen.module.hdr.LoadPath.LEGACY_ROOT;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.lumen.moduleapi.CorePort;
import org.lumen.moduleapi.CoreProtocol;

/** Which way the kernel module goes, by what the Lumen Core of the image answers: Core itself, or the older way over adbd. */
class LoadPathTest {
    private static final Map<String, Object> KMOD = answer();

    private static Map<String, Object> answer() { return new HashMap<>(Map.of(CoreProtocol.KEY_OK, true)); }

    private static Map<String, Object> error() { return new HashMap<>(Map.of(CoreProtocol.KEY_OK, false, CoreProtocol.KEY_ERROR, "no core")); }

    /** What a Core of this level answers to "info". */
    private static Map<String, Object> core(int api, String... capabilities) {
        Map<String, Object> m = answer();
        m.put(CoreProtocol.KEY_API, api);
        m.put(CoreProtocol.KEY_CAPABILITIES, capabilities);
        return m;
    }

    private static Map<String, Object> because(String reason) {
        Map<String, Object> m = answer();
        m.put(CoreProtocol.KEY_REASON, reason);
        return m;
    }

    @Test void aCoreThatLoadsKernelModulesDoesIt() {
        assertThat(LoadPath.choose(core(7, "light", "kmod"), KMOD)).isEqualTo(CORE_KMOD);
        assertThat(LoadPath.choose(core(9, "kmod"), KMOD)).isEqualTo(CORE_KMOD);
        Map<String, Object> asLong = core(7, "kmod");
        asLong.put(CoreProtocol.KEY_API, 7L);
        assertThat(LoadPath.choose(asLong, KMOD)).isEqualTo(CORE_KMOD);
    }

    /** No profile for this kernel is no reason for the older way: Core says it, and the user reads it. */
    @Test void aCoreThatHasAReasonNotToIsAskedAllTheSame() { assertThat(LoadPath.choose(core(7, "kmod"), because(CoreProtocol.KMOD_NO_PROFILE))).isEqualTo(CORE_KMOD); }

    /** A new Core out of the Store on an older image: its root loader is not there. */
    @Test void anImageWithoutTheLoaderTakesTheOlderWay() { assertThat(LoadPath.choose(core(7, "kmod"), because(CoreProtocol.KMOD_NO_LOADER))).isEqualTo(LEGACY_ROOT); }

    @Test void anOlderCoreOrNoneTakesTheOlderWay() {
        assertThat(LoadPath.choose(null, null)).isEqualTo(LEGACY_ROOT);
        assertThat(LoadPath.choose(error(), null)).isEqualTo(LEGACY_ROOT);
        assertWithMessage("level 6, whatever it lists").that(LoadPath.choose(core(6, "kmod"), KMOD)).isEqualTo(LEGACY_ROOT);
        assertWithMessage("no kmod").that(LoadPath.choose(core(7, "light", "stereo"), KMOD)).isEqualTo(LEGACY_ROOT);
        Map<String, Object> noList = core(7);
        noList.put(CoreProtocol.KEY_CAPABILITIES, "kmod");
        assertThat(LoadPath.choose(noList, KMOD)).isEqualTo(LEGACY_ROOT);
    }

    @Test void aCoreThatDoesNotAnswerForItsLoaderTakesTheOlderWay() {
        assertThat(LoadPath.choose(core(7, "kmod"), null)).isEqualTo(LEGACY_ROOT);
        assertThat(LoadPath.choose(core(7, "kmod"), error())).isEqualTo(LEGACY_ROOT);
    }

    /** An operation that a Core does not know is an error in its log. */
    @Test void onlyACoreWithTheLoaderIsAskedForIt() {
        List<String> asked = new ArrayList<>();
        CorePort older = (op, a) -> {
            asked.add(op);
            return core(6, "light");
        };
        assertThat(LoadPath.ask(older)).isEqualTo(LEGACY_ROOT);
        assertThat(asked).containsExactly(CoreProtocol.OP_INFO);
        asked.clear();
        CorePort now = (op, a) -> {
            asked.add(op);
            return CoreProtocol.OP_INFO.equals(op) ? core(7, "kmod") : answer();
        };
        assertThat(LoadPath.ask(now)).isEqualTo(CORE_KMOD);
        assertThat(asked).containsExactly(CoreProtocol.OP_INFO, "kmod.info").inOrder();
    }
}
