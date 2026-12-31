// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.hdr;

import static com.google.common.truth.Truth.assertThat;
import static com.google.common.truth.Truth.assertWithMessage;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.lumen.moduleapi.CorePort;
import org.lumen.moduleapi.CoreProtocol;

/**
 * The pause with HGiG over a played Core: the curve is out of the picture while HGiG is on, comes back after it, and never stays out because of a restart, a level that
 * was chosen, or the switch itself.
 */
class HgigPauseTest {
    /** The projector, Lumen Core and the kernel module. */
    private final Map<String, String> live = new HashMap<>(), kept = new HashMap<>();
    private int api = 19, starts, asked;
    private boolean loaded = true, hdr10 = true, readable = true, answers = true;
    private Boolean hgig = false;
    private String row = "on", handed = "", line;
    private final CorePort core = this::call;
    private KmodLoader loader;
    private HgigPause rule;

    private static Map<String, Object> ok(Object... facts) {
        Map<String, Object> m = new HashMap<>(Map.of(CoreProtocol.KEY_OK, true));
        for (int k = 0; k < facts.length; k += 2) if (facts[k + 1] != null) m.put((String) facts[k], facts[k + 1]);
        return m;
    }

    private Map<String, Object> call(String op, Map<String, Object> a) {
        switch (op) {
            case "info": return ok(CoreProtocol.KEY_API, api);
            case "rows.value": return ok(CoreProtocol.KEY_VALUE, row);
            case "signal.info":
                asked++;
                assertWithMessage("one call of the vendor, and no more").that(CorePort.texts(a, CoreProtocol.KEY_WANT)).asList().containsExactly("hgig");
                return ok(CoreProtocol.KEY_HGIG, api < 19 ? null : hgig);
            case "kmod.info":
                return ok(CoreProtocol.KEY_NAMES, new String[] {KmodLoader.NAME}, CoreProtocol.KEY_STATES, new String[] {loaded ? "loaded" : "off"},
                        CoreProtocol.KEY_REASONS, new String[] {""}, CoreProtocol.KEY_ON, loaded);
            case "kmod.param":
                starts++;
                String[] keys = CorePort.texts(a, CoreProtocol.KEY_KEYS), values = CorePort.texts(a, CoreProtocol.KEY_VALUES);
                for (int k = 0; k < keys.length; k++) kept.put(keys[k], values[k]);
                if (!answers) return ok(CoreProtocol.KEY_REFUSED, true, CoreProtocol.KEY_REASON, CoreProtocol.KMOD_LOADER);
                if (!loaded) return ok(CoreProtocol.KEY_REFUSED, true, CoreProtocol.KEY_REASON, CoreProtocol.KMOD_NOT_LOADED);
                live.putAll(kept);
                return ok();
            default: throw new AssertionError(op);
        }
    }

    @BeforeEach void start() {
        live.put("enable", "1");
        kept.put("enable", "1");
        loader = new KmodLoader(core, Units.table(), cmd -> Units.UNIT, key -> loaded && readable ? live.get(key) : null, new KmodLoader.Handed() {
            @Override public String get() { return handed; }
            @Override public void put(String params) { handed = params; }
        });
        rule = new HgigPause(core, loader, () -> loaded && readable ? new KmodLoader.Now(hdr10, hdr10) : null, text -> line = text);
    }

    private void looks(int n) { for (int i = 0; i < n; i++) rule.step(); }

    /** The curve is in the picture, or may be with the next HDR10 frame. */
    private boolean curve() { return "1".equals(live.get("enable")); }

    // ------------------------------------------------------------------ with the game menu
    @Test void theCurveWaitsWhileHgigIsOnAndComesBack() {
        looks(5);
        assertThat(curve()).isTrue();
        assertThat(line).isNull();
        hgig = true;
        looks(3);
        assertThat(curve()).isFalse();
        assertThat(line).isEqualTo(HgigPause.PAUSED);
        looks(20);
        hgig = false;
        looks(3);
        assertThat(curve()).isTrue();
        assertThat(line).isNull();
        assertWithMessage("the root loader starts once for each change").that(starts).isEqualTo(2);
    }

    @Test void oneLookAloneChangesNothing() {
        looks(2);
        for (int i = 0; i < 6; i++) {
            hgig = i % 2 == 0;
            looks(1);
        }
        assertThat(starts).isEqualTo(0);
    }

    /** The signal changes in the middle of a game, and the vendor says nothing for a while. */
    @Test void whatCoreDoesNotSayChangesNothing() {
        hgig = true;
        looks(3);
        hgig = null;
        looks(10);
        assertThat(curve()).isFalse();
        hgig = false;
        looks(1);
        hgig = null;
        looks(1);
        hgig = false;
        looks(1);
        assertWithMessage("two looks behind each other").that(curve()).isFalse();
        looks(1);
        assertThat(curve()).isTrue();
    }

    @Test void withoutHdr10NoPauseBeginsAndNobodyIsAsked() {
        hgig = true;
        hdr10 = false;
        looks(5);
        assertThat(curve()).isTrue();
        assertThat(asked + starts).isEqualTo(0);
    }

    /** A game in HDR10, the menu of the console in SDR, the next game: the curve would lie over its first seconds. */
    @Test void thePauseOutlastsTheMenuOfAConsole() throws Exception {
        hgig = true;
        looks(3);
        for (int game = 0; game < 3; game++) {
            hdr10 = !hdr10;
            looks(5);
            assertThat(curve()).isFalse();
        }
        loader.on("300", HgigPause.due(core));
        looks(3);
        assertWithMessage("a level that is chosen in that menu").that(curve()).isFalse();
        assertThat(starts).isEqualTo(2);
    }

    /** The vendor drops HGiG with the game mode and with the input. That is heard without HDR10 too, so the next film begins with the curve. */
    @Test void hgigThatGoesOffWithoutHdr10EndsThePause() {
        hgig = true;
        looks(3);
        hdr10 = false;
        hgig = false;
        looks(2);
        assertThat(curve()).isTrue();
        assertThat(line).isNull();
    }

    /** Two looks close to each other, and a long while between those that find nothing new. */
    @Test void aFilmIsLookedAtSeldom() {
        assertThat(rule.step()).isEqualTo(HgigPause.LOOK_MS);
        hgig = true;
        assertThat(rule.step()).isEqualTo(HgigPause.SURE_MS);
        assertThat(rule.step()).isEqualTo(HgigPause.LOOK_MS);
        assertThat(rule.step()).isEqualTo(HgigPause.LOOK_MS);
        hgig = null;
        assertWithMessage("a vendor that says nothing").that(rule.step()).isEqualTo(HgigPause.LOOK_MS);
        assertThat(HgigPause.LOOK_MS).isGreaterThan(HgigPause.SURE_MS);
    }

    @Test void nothingIsAskedWhileLumenHdrIsOff() {
        loaded = false;
        hgig = true;
        assertThat(rule.step()).isEqualTo(HgigPause.IDLE_MS);
        looks(10);
        assertThat(asked + starts).isEqualTo(0);
    }

    // ------------------------------------------------------------------ what must not stay behind
    /** Core sets what it got last with every load, so a pause at a power cut came back with the start. */
    @Test void aPauseThatWasLeftBehindEndsAtTheStart() {
        live.put("enable", "0");
        kept.put("enable", "0");
        hdr10 = false;
        looks(2);
        assertThat(curve()).isTrue();
        assertThat(kept).containsEntry("enable", "1");
    }

    /** The switch is the way to have Lumen HDR with HGiG: turned off in the middle of a pause, the curve is back. */
    @Test void theRowTurnedOffBringsTheCurveBackAtOnce() {
        hgig = true;
        looks(3);
        assertThat(curve()).isFalse();
        rule.end();
        assertThat(curve()).isTrue();
        assertThat(kept).containsEntry("enable", "1");
        looks(5);
        assertWithMessage("a step that was still at work").that(curve()).isTrue();
    }

    /** Off in the middle of a pause: nothing is loaded, but Core would set the pause with the next load. */
    @Test void theEndReachesWhatCoreKeepsToo() {
        hgig = true;
        looks(3);
        loaded = false;
        rule.end();
        assertThat(kept).containsEntry("enable", "1");
    }

    @Test void anEndWithoutAPauseStartsNothing() {
        looks(3);
        rule.end();
        assertThat(starts).isEqualTo(0);
    }

    @Test void aLoaderThatDoesNotAnswerIsLeftAloneForAWhile() {
        looks(1);
        hgig = true;
        answers = false;
        assertThat(rule.step()).isEqualTo(HgigPause.SURE_MS);
        assertThat(rule.step()).isEqualTo(HgigPause.AGAIN_MS);
        answers = true;
        looks(3);
        assertThat(curve()).isFalse();
    }

    // ------------------------------------------------------------------ a level that is chosen meanwhile
    @Test void aLevelChosenDuringThePauseDoesNotEndIt() throws Exception {
        hgig = true;
        looks(3);
        loader.on("300", HgigPause.due(core));
        assertThat(live).containsAtLeast("panel_dnits", "3000", "enable", "0");
        looks(3);
        hgig = false;
        looks(3);
        assertThat(live).containsAtLeast("panel_dnits", "3000", "enable", "1");
    }

    @Test void withTheRowOffOrWithoutHgigALevelIsOnAtOnce() {
        hgig = true;
        assertThat(HgigPause.due(core)).isTrue();
        row = "off";
        assertThat(HgigPause.due(core)).isFalse();
        row = "on";
        for (Boolean says : new Boolean[] {false, null}) {
            hgig = says;
            assertThat(HgigPause.due(core)).isFalse();
        }
    }

    // ------------------------------------------------------------------ other projectors
    /** A Core before level 19 does not know the word: Lumen HDR as it was, the row says why it does nothing, and a pause from a newer Core ends. */
    @Test void anOlderCoreChangesNothing() {
        api = 18;
        hgig = true;
        live.put("enable", "0");
        looks(3);
        assertThat(curve()).isTrue();
        assertThat(line).isEqualTo(HgigPause.OLD_CORE);
        looks(5);
        assertThat(asked).isEqualTo(0);
        assertThat(starts).isEqualTo(1);
        assertThat(HgigPause.due(core)).isFalse();
    }

    /** The app may not read the files of the kernel module: Core says that it is loaded, and the module remembers what it has set. */
    @Test void itWorksWithoutTheFilesOfTheKernelModule() {
        readable = false;
        hgig = true;
        looks(3);
        assertThat(curve()).isFalse();
        hgig = false;
        looks(3);
        assertThat(curve()).isTrue();
    }
}
