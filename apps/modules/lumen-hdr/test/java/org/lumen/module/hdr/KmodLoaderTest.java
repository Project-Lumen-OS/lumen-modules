// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.hdr;

import static com.google.common.truth.Truth.assertThat;
import static com.google.common.truth.Truth.assertWithMessage;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.lumen.moduleapi.CorePort;
import org.lumen.moduleapi.CoreProtocol;

/**
 * Lumen HDR through Lumen Core: the unit is checked before Core is asked, a level is given with its parameters in the order of kmod.rows and enable last, only what changes is asked for,
 * and what Core refuses reaches the user as a reason.
 */
class KmodLoaderTest {
    private static final Support.Table TABLE = Units.table();
    private static final String UNIT = Units.UNIT;

    private static Map<String, Object> ok() { return new HashMap<>(Map.of(CoreProtocol.KEY_OK, true)); }

    private static Map<String, Object> refused(String reason) {
        Map<String, Object> m = ok();
        m.put(CoreProtocol.KEY_REFUSED, true);
        m.put(CoreProtocol.KEY_REASON, reason);
        return m;
    }

    private static Map<String, Object> error(String why) { return new HashMap<>(Map.of(CoreProtocol.KEY_OK, false, CoreProtocol.KEY_ERROR, why)); }

    /** kmod.info: this kernel module in {@code state} behind another one that is loaded. */
    private static Map<String, Object> info(String state, boolean on) {
        Map<String, Object> m = ok();
        m.put(CoreProtocol.KEY_PROFILE, "k192");
        m.put(CoreProtocol.KEY_NAMES, new String[] {"other", KmodLoader.NAME});
        m.put(CoreProtocol.KEY_STATES, new String[] {"loaded", state});
        m.put(CoreProtocol.KEY_REASONS, new String[] {"", state.equals("failed") ? "insmod" : ""});
        m.put(CoreProtocol.KEY_ON, on);
        return m;
    }

    /** The parameters of one kmod.param: a key and its value, or several of them (Core API 15). */
    private static Map<String, String> given(Map<String, Object> args) {
        if (!(args.get(CoreProtocol.KEY_KEYS) instanceof String[])) return Map.of((String) args.get(CoreProtocol.KEY_KEY), (String) args.get(CoreProtocol.KEY_VALUE));
        String[] keys = (String[]) args.get(CoreProtocol.KEY_KEYS), values = (String[]) args.get(CoreProtocol.KEY_VALUES);
        Map<String, String> all = new LinkedHashMap<>();
        for (int k = 0; k < keys.length; k++) all.put(keys[k], values[k]);
        return all;
    }

    /** A Core with the answers of the test. While the module is not loaded it keeps a parameter for the load and says so. */
    private static final class Core implements CorePort {
        final List<String> calls = new ArrayList<>();
        final Map<String, Map<String, Object>> answers = new HashMap<>(Map.of(KmodLoader.INFO, info("off", false), KmodLoader.PARAM, refused(CoreProtocol.KMOD_NOT_LOADED)));
        final Map<String, String> params = new LinkedHashMap<>();

        @Override public Map<String, Object> call(String op, Map<String, Object> args) {
            calls.add(op);
            if (KmodLoader.PARAM.equals(op)) {
                assertThat(args).containsEntry(CoreProtocol.KEY_NAME, KmodLoader.NAME);
                params.putAll(given(args));
            }
            return answers.getOrDefault(op, ok());
        }
    }

    /** The module's own memory of what Core has got. */
    private static final class Memory implements KmodLoader.Handed {
        String text = "";

        @Override public String get() { return text; }

        @Override public void put(String params) { text = params; }
    }

    private final Core core = new Core();

    private static KmodLoader loader(CorePort core, KmodLoader.Shell shell) { return new KmodLoader(core, TABLE, shell, key -> null, new Memory()); }

    private static KmodLoader.Failure fails(KmodLoader loader) { return assertThrows(KmodLoader.Failure.class, () -> loader.on("200", false)); }

    @Test void aLevelIsItsParametersThenTheLoadThenTheState() throws Exception {
        List<String> ran = new ArrayList<>();
        loader(core, cmd -> {
            ran.add(cmd);
            return UNIT;
        }).on("200", false);
        assertWithMessage("the shell of the app").that(ran).containsExactly(TABLE.probe);
        assertThat(core.params.keySet()).containsExactly("mode", "panel_dnits", "target_dnits", "meta_mode", "knee_pct", "knee_min_pct", "end_slope_pct", "enable").inOrder();
        assertThat(core.params).isEqualTo(KmodLoader.params("200"));
        assertThat(core.params).containsAtLeast("mode", "3", "panel_dnits", "2000", "target_dnits", "2000", "meta_mode", "1", "enable", "1");
        assertThat(core.calls.subList(core.calls.size() - 2, core.calls.size())).containsExactly(KmodLoader.LOAD, KmodLoader.INFO).inOrder();
    }

    // ------------------------------------------------------------------ the levels
    @ParameterizedTest @CsvSource({"150,1500", "200,2000", "225,2250", "250,2500", "275,2750", "300,3000", "340,3405", "400,4000"})
    void aLevelIsThePeakOfTheScreen(String level, String tenths) {
        assertThat(KmodLoader.params(level)).containsAtLeast("panel_dnits", tenths, "target_dnits", tenths);
        assertWithMessage("it can be chosen").that(KmodLoader.LEVELS).asList().contains(level);
    }

    @Test void theLevelsGoUpInStepsThatOneSeesButDoesNotMiss() {
        int last = 0;
        for (String level : KmodLoader.LEVELS) {
            int nits = Integer.parseInt(level);
            assertThat(nits).isGreaterThan(last);
            if (nits > 200 && nits <= 340) assertWithMessage("from " + last + " to " + nits).that(nits - last).isAtMost(50);
            last = nits;
        }
    }

    /** A choice of an older version stays, and nothing becomes a level that nobody chose. */
    @ParameterizedTest @NullSource @ValueSource(strings = {"200", "340", "x"})
    void aChoiceStaysAndAnythingElseIsTheDefault(String level) {
        String now = "200".equals(level) ? "200" : "340";
        assertThat(KmodLoader.level(level)).isEqualTo(now);
        assertThat(KmodLoader.params(level)).isEqualTo(KmodLoader.params(now));
    }

    // ------------------------------------------------------------------ what stops it
    @ParameterizedTest @CsvSource({"MODEL,M0001,M0009", "KERNEL,g0123abcd,g9999abcd", "DRIVER,drv_kdrv_xc=a,drv_kdrv_xc=d", "MODULES_DISABLED,mdis=0,mdis=1"})
    void aUnitThatIsNotProvenIsRefusedBeforeCoreIsAsked(Support.Verdict why, String is, String would) {
        assertThat(fails(loader(core, cmd -> UNIT.replace(is, would))).verdict).isEqualTo(why);
        assertThat(core.calls).isEmpty();
    }

    @Test void driversThatTheAppCannotReadStopItToo() {
        assertThat(fails(loader(core, cmd -> Units.withoutDrivers(UNIT))).verdict).isEqualTo(Support.Verdict.DRIVER);
        assertThat(core.calls).isEmpty();
    }

    @Test void aProbeThatDoesNotRunStopsIt() {
        assertThat(fails(loader(core, cmd -> { throw new IOException("sh gone"); })).reason).startsWith("probe:");
        assertThat(core.calls).isEmpty();
    }

    @Test void aParameterThatCoreRefusesStopsItBeforeTheLoad() {
        core.answers.put(KmodLoader.PARAM, refused(CoreProtocol.KMOD_PARAM_KEY));
        KmodLoader.Failure f = fails(loader(core, cmd -> UNIT));
        assertThat(f.verdict).isNull();
        assertThat(f.reason).isEqualTo(CoreProtocol.KMOD_PARAM_KEY);
        assertThat(core.calls).doesNotContain(KmodLoader.LOAD);
    }

    @Test void aLoadThatCoreRefusesOrDoesNotAnswerHasItsReason() {
        core.answers.put(KmodLoader.LOAD, refused(CoreProtocol.KMOD_NO_BUILD));
        assertThat(fails(loader(core, cmd -> UNIT)).reason).isEqualTo(CoreProtocol.KMOD_NO_BUILD);
        core.answers.put(KmodLoader.LOAD, error("no answer"));
        assertThat(fails(loader(core, cmd -> UNIT)).reason).isEqualTo("no answer");
    }

    @Test void offIsAnUnloadAndItsRefusalIsTold() throws Exception {
        KmodLoader k = loader(core, cmd -> UNIT);
        KmodLoader.State s = k.off();
        assertThat(core.calls).containsExactly(KmodLoader.UNLOAD, KmodLoader.INFO).inOrder();
        assertThat(s.loaded() || s.on).isFalse();
        core.answers.put(KmodLoader.UNLOAD, refused(CoreProtocol.KMOD_LOADER));
        assertThat(assertThrows(KmodLoader.Failure.class, k::off).reason).isEqualTo(CoreProtocol.KMOD_LOADER);
    }

    // ------------------------------------------------------------------ what Core says
    private KmodLoader.State state(Map<String, Object> info) {
        core.answers.put(KmodLoader.INFO, info);
        return loader(core, cmd -> UNIT).state();
    }

    @Test void theStateIsThatOfThisModuleAndNotOfAnotherOne() {
        KmodLoader.State s = state(info("loaded", true));
        assertThat(s.loaded() && s.on).isTrue();
        assertThat(s.profile).isEqualTo("k192");
        assertWithMessage("the other one is loaded").that(state(info("off", false)).loaded()).isFalse();
        Map<String, Object> without = ok();
        without.put(CoreProtocol.KEY_NAMES, new String[] {"other"});
        without.put(CoreProtocol.KEY_STATES, new String[] {"loaded"});
        assertThat(state(without).loaded()).isFalse();
    }

    @Test void aModuleThatDoesNotRunSaysWhy() {
        KmodLoader.State crashed = state(info("blocked", true)), failed = state(info("failed", false)), silent = state(error("gone"));
        assertThat(crashed.blocked() && !crashed.loaded()).isTrue();
        assertThat(failed.state).isEqualTo("failed");
        assertThat(failed.trouble()).isEqualTo("insmod");
        assertThat(crashed.trouble()).isEqualTo(CoreProtocol.KMOD_BLOCKED);
        assertThat(silent.trouble()).isEqualTo("gone");
        assertWithMessage("nothing speaks against it").that(state(info("off", false)).trouble()).isEmpty();
        Map<String, Object> elsewhere = info("loaded", true);
        elsewhere.put(CoreProtocol.KEY_REASON, CoreProtocol.KMOD_DISABLED);
        assertWithMessage("it is on").that(state(elsewhere).trouble()).isEmpty();
        assertThat(silent.loaded()).isFalse();
        assertThat(silent.reason).isEqualTo("gone");
    }

    @ParameterizedTest @ValueSource(strings = {CoreProtocol.KMOD_NO_PROFILE, CoreProtocol.KMOD_NO_BUILD, CoreProtocol.KMOD_ARCH, CoreProtocol.KMOD_STRUCT_MODULE, CoreProtocol.KMOD_MODULE_LAYOUT,
            CoreProtocol.KMOD_VERMAGIC, CoreProtocol.KMOD_NO_HUB, CoreProtocol.KMOD_API, CoreProtocol.KMOD_REFERENCE, "hub_sha"})
    void aKernelThatDoesNotFitIsAnotherKernelForTheUser(String reason) { assertThat(KmodLoader.verdictOf(reason)).isEqualTo(Support.Verdict.KERNEL); }

    @Test void aKernelThatTakesNoModulesHasItsOwnText() { assertThat(KmodLoader.verdictOf(CoreProtocol.KMOD_MODULES_DISABLED)).isEqualTo(Support.Verdict.MODULES_DISABLED); }

    @ParameterizedTest @NullSource @ValueSource(strings = {CoreProtocol.KMOD_BLOCKED, "insmod", "oops", CoreProtocol.KMOD_SHA, ""})
    void anyOtherReasonIsShownAsItIs(String reason) { assertThat(KmodLoader.verdictOf(reason)).isNull(); }

    // ------------------------------------------------------------------ what the kernel module says
    @Test void theStatusFileSaysWhetherTheCurveIsInForce() {
        String line = "enable 1 mode 3 hdr_type 2 hdr10_type -1 hdr10 1 set 1 written 1 pq_active 1 refused 0\ncalls 9\n";
        assertThat(says(line)).isEqualTo("HDR10, in force");
        assertThat(says(line.replace("pq_active 1", "pq_active 0"))).isEqualTo("HDR10");
        assertThat(says(line.replace("hdr10 1", "hdr10 0"))).isEqualTo("");
        assertThat(says(line.replace("enable 1", "enable 0"))).isEqualTo("HDR10");
        for (String other : new String[] {null, "", "calls 9 hdr10_calls 1\n"}) assertWithMessage("%s", other).that(KmodLoader.now(other)).isNull();
    }

    private static String says(String stats) {
        KmodLoader.Now n = KmodLoader.now(stats);
        return (n.hdr10 ? "HDR10" : "") + (n.active ? ", in force" : "");
    }

    /**
     * The report: "it takes a few minutes". Each parameter costs the root loader of the image its time, and a load sets what Core has kept. So a level is given only the parameters that change,
     * and the picture has all of them all the same.
     */
    @Nested class WhatTheLoaderIsGiven {
        private final Map<String, String> kept = new HashMap<>(), live = new HashMap<>();
        private final Memory memory = new Memory();
        private boolean loaded, wanted;
        private int parameters, loads;
        /** A parameter that the load does not take over. */
        private String dropped;
        private final KmodLoader loader = new KmodLoader(this::core, TABLE, cmd -> UNIT, live::get, memory);

        private Map<String, Object> core(String op, Map<String, Object> a) {
            if (KmodLoader.PARAM.equals(op)) {
                parameters += given(a).size();
                kept.putAll(given(a));
                if (!loaded) return refused(CoreProtocol.KMOD_NOT_LOADED);
                live.putAll(given(a));
                return ok();
            }
            if (KmodLoader.LOAD.equals(op)) {
                loads++;
                loaded = wanted = true;
                for (String key : KmodLoader.params("200").keySet()) live.put(key, "0\n");      // its own start values
                live.putAll(kept);
                if (dropped != null) live.put(dropped, "0");
                return ok();
            }
            if (KmodLoader.UNLOAD.equals(op)) {
                loaded = wanted = false;
                live.clear();
                return ok();
            }
            return info(loaded ? "loaded" : "off", wanted);
        }

        /** The level is chosen: it is in force, and that took so many parameters and loads. */
        private void level(KmodLoader by, String level, int parameters, int loads) throws Exception {
            this.parameters = this.loads = 0;
            by.on(level, false);
            assertWithMessage("parameters").that(this.parameters).isEqualTo(parameters);
            assertWithMessage("loads").that(this.loads).isEqualTo(loads);
            inForce(level);
        }

        private void inForce(String level) { assertThat(live).isEqualTo(KmodLoader.params(level)); }

        @Test void onlyWhatChangesIsAskedFor() throws Exception {
            level(loader, "200", 8, 1);
            level(loader, "250", 2, 0);
            level(loader, "250", 0, 0);
            loader.off();
            level(loader, "250", 0, 1);
            loader.off();
            level(loader, "340", 2, 1);
        }

        /** After an update from a version that remembered nothing, the module that runs says itself what it has. */
        @Test void aModuleThatRunsAlreadyIsRead() throws Exception {
            loader.on("340", false);
            memory.text = "";
            level(loader, "300", 2, 0);
        }

        @Test void aModuleThatCannotBeReadGetsEverythingOnce() throws Exception {
            loader.on("340", false);
            level(new KmodLoader(this::core, TABLE, cmd -> UNIT, key -> null, memory), "225", 8, 0);
        }

        @Test void whatTheLoadedModuleLacksAfterAllIsSet() throws Exception {
            loader.on("225", false);
            loader.off();
            kept.clear();                                           // Core has forgotten them, this app has not
            loader.on("225", false);
            inForce("225");
            loader.off();
            dropped = "panel_dnits";
            loader.on("225", false);
            inForce("225");
        }

        /** The curve waits for HGiG: the module stays loaded, a level that is chosen meanwhile is for later, and the end is one parameter. */
        @Test void aPauseIsOneParameterAndOutlivesALevel() throws Exception {
            loader.on("200", false);
            assertThat(loader.paused()).isFalse();
            parameters = 0;
            loader.pause(true);
            loader.pause(true);
            assertThat(parameters).isEqualTo(1);
            assertThat(loader.paused()).isTrue();
            loader.on("300", true);
            assertThat(live).containsAtLeast("panel_dnits", "3000", "enable", "0");
            loader.pause(false);
            inForce("300");
            assertWithMessage("for the next load").that(kept).containsEntry("enable", "1");
        }

        /** Off during a pause, and on again after it: Core had kept the pause for the next load. */
        @Test void aPauseDoesNotWaitInCoreForTheNextLoad() throws Exception {
            loader.on("200", false);
            loader.pause(true);
            loader.off();
            loader.on("200", false);
            inForce("200");
            loader.pause(true);
            loader.off();
            loader.pause(false);
            assertThat(kept).containsEntry("enable", "1");
        }

        /** A module that cannot be read: what Core got last counts. */
        @Test void aPauseIsRememberedWhereTheModuleCannotBeRead() throws Exception {
            KmodLoader blind = new KmodLoader(this::core, TABLE, cmd -> UNIT, key -> null, memory);
            blind.on("200", false);
            blind.pause(true);
            assertThat(blind.paused()).isTrue();
            assertThat(live).containsEntry("enable", "0");
            blind.pause(false);
            assertThat(blind.paused()).isFalse();
            inForce("200");
        }

        @Test void afterAFailureInTheMiddleEverythingIsGivenAgain() throws Exception {
            loader.on("225", false);
            loader.off();
            CorePort breaks = (op, a) -> KmodLoader.PARAM.equals(op) && given(a).containsKey("target_dnits") ? error("gone") : core(op, a);
            KmodLoader broken = new KmodLoader(breaks, TABLE, cmd -> UNIT, live::get, memory);
            assertThrows(KmodLoader.Failure.class, () -> broken.on("200", false));
            new KmodLoader(this::core, TABLE, cmd -> UNIT, key -> null, memory).on("200", false);
            inForce("200");
        }
    }
}
