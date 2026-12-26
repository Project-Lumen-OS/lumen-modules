// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.picturehud;

import static com.google.common.truth.Truth.assertThat;
import static com.google.common.truth.Truth.assertWithMessage;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.lumen.core.CoreSessions;
import org.lumen.core.HudHandover;
import org.lumen.core.ModuleMenuPlan;
import org.lumen.core.ModuleRowValues;
import org.lumen.core.ModuleSettings;
import org.lumen.moduleapi.CoreProtocol;
import org.lumen.moduleapi.ModuleRows;
import org.lumen.modules.testkit.ModuleFiles;

/** The switch of Picture HUD in the menu. The report: once on, the line stayed after off, until the projector was started again. */
class SwitchTest {
    private static final String PKG = "org.lumen.module.picturehud", ROW = "picture_hud";

    private static ModuleRows rows() throws ModuleRows.Bad { return ModuleRows.parse(ModuleFiles.text("assets/lumen_module/rows.tsv"), ModuleFiles.text("assets/lumen_module/places.tsv")); }

    /**
     * Lumen Core and the module as they stand on a projector: the switch in Core's store, the module bound while it is on
     * (ModuleMenuPlan.runs, the rule of ModuleRuns), its session, its loop. Either side can start again; the store stays.
     */
    private static final class Host {
        private final Map<String, String> store = new HashMap<>();
        private final ModuleRows rows = rows();
        private final ModuleRowValues values;
        private final boolean camera;
        Unit u;
        HudLoop loop;
        boolean bound;
        /** Runs between Core's look at the row and its taking of the line: the user presses off just then. */
        Runnable meanwhile;

        Host(boolean camera) throws ModuleRows.Bad {
            this.camera = camera;
            values = new ModuleRowValues(new ModuleSettings.Store() {
                @Override public Map<String, String> all(String p) { return new HashMap<>(store); }

                @Override public boolean put(String p, String k, String v) { store.put(k, v); return true; }

                @Override public boolean remove(String p, String k) { return store.remove(k) != null; }
            }, p -> rows, (k, v) -> runs());
            startCore();
        }

        /** Core starts: nothing of the last one is left but its store. */
        void startCore() {
            bound = false;
            u = new Unit(camera);
            u.row = () -> {
                boolean on = bound;
                Runnable now = meanwhile;
                meanwhile = null;
                if (now != null) now.run();
                return on;
            };
            u.caps.put(CoreProtocol.CAP_SESSION, new CoreSessions(new CoreSessions.Deaths() {
                @Override public boolean watch(Object token, Runnable died) { return true; }

                @Override public void unwatch(Object token) { }
            }, u.core::clientGone));
            runs();
        }

        /** What ModuleRuns does after every change of a row. */
        private void runs() {
            boolean want = ModuleMenuPlan.runs(List.of(new ModuleMenuPlan.Entry(PKG, 1, rows)), values::get, true).contains(PKG);
            if (want == bound) return;
            bound = want;
            if (want) startModule();
            else u.core.clientGone(Unit.HUD);
        }

        void startModule() {
            u.lastSeq = -1;
            loop = new HudLoop((op, args) -> u.call(op, args), () -> u.now);     // the Core of now, also after a new start
            u.core.call(Unit.HUD, "session.open", new HashMap<>(Map.of(CoreProtocol.KEY_TOKEN, new Object())));
        }

        /** The module's service is destroyed (ModuleService.onDestroy). */
        void destroyed() { u.core.call(Unit.HUD, "session.close", new HashMap<>()); }

        void turns(String v) { assertThat(values.set(PKG, rows.row(ROW), v)).isTrue(); }

        /** On, and the line is there. */
        void on() {
            turns("on");
            shows();
        }

        void shows() {
            u.run(loop, 1000);
            assertThat(u.last()).startsWith("HDR10");
        }

        void showsNothing(String when) { assertWithMessage(when).that(u.last()).isEqualTo("-"); }
    }

    @ParameterizedTest(name = "with a capture: {0}") @ValueSource(booleans = {true, false})
    void offTakesTheLineAwayAtOnceAndForGood(boolean camera) throws Exception {
        Host h = new Host(camera);
        assertWithMessage("it runs before it is switched on").that(h.bound).isFalse();
        h.on();
        h.turns("off");
        h.showsNothing("off");
        h.u.forget();
        h.u.run(h.loop, 8000);                                      // its loop goes on until Android has ended the service
        assertThat(h.u.drawn).isEmpty();
        assertThat(h.u.hud.on()).isFalse();
        h.destroyed();
        h.on();
    }

    @ParameterizedTest(name = "with a capture: {0}") @ValueSource(booleans = {true, false})
    void offInTheMiddleOfACallOfTheModuleIsOffToo(boolean camera) throws Exception {
        Host h = new Host(camera);
        h.on();
        h.meanwhile = () -> h.turns("off");
        h.loop.step();
        h.destroyed();
        h.showsNothing("off in the middle of a call");
    }

    @ParameterizedTest(name = "with a capture: {0}") @ValueSource(booleans = {true, false})
    void aNewStartOfCoreKeepsTheSwitch(boolean camera) throws Exception {
        Host h = new Host(camera);
        h.on();
        h.startCore();
        assertWithMessage("on: Core starts the module by itself").that(h.bound).isTrue();
        h.shows();
        h.turns("off");
        h.showsNothing("off after the new start");

        HudLoop old = h.loop;
        long seq = h.u.lastSeq;
        h.startCore();
        h.u.lastSeq = seq;
        assertWithMessage("off: the module does not run").that(h.bound).isFalse();
        h.u.run(old, 3000);
        assertWithMessage("one that still lives draws nothing").that(h.u.drawn).isEmpty();
    }

    @ParameterizedTest(name = "with a capture: {0}") @ValueSource(booleans = {true, false})
    void aModuleThatDiesTakesItsLineAndBringsItBack(boolean camera) throws Exception {
        Host h = new Host(camera);
        h.on();
        h.u.core.clientGone(Unit.HUD);                              // the kill switch of ModuleRuns
        h.showsNothing("it died");
        h.startModule();                                            // and Android binds it again
        h.shows();
        h.turns("off");
        h.showsNothing("off after the new start of the module");
    }

    // ------------------------------------------------------------------ the row and its texts
    @Test void theRowIsASwitchThatIsOffUntilTheUserTurnsItOn() throws Exception {
        assertThat(rows().rows()).hasSize(1);
        ModuleRows.Row r = rows().row(ROW);
        assertThat(r.kind).isEqualTo(ModuleRows.Kind.TOGGLE);
        assertThat(r.on(r.value(null))).isFalse();
        assertThat(r.on("on")).isTrue();
        assertThat(r.runs()).isTrue();
        assertWithMessage("for the quick menu").that(r.pinnable(ModuleRows.Pin.QUICK)).isTrue();
        assertWithMessage("for a key of the remote").that(r.pinnable(ModuleRows.Pin.KEYS)).isTrue();
        assertWithMessage("where the row of the menu stood").that(r.beside()).containsExactly("picture.super_res", "picture.noise").inOrder();
    }

    /** The HUD was a part of the projector app once. Who had it on has it on after the update, by this package and this row. */
    @Test void coreHandsItsOldSwitchToThisRow() throws Exception {
        Matcher pkg = Pattern.compile("package=\"([^\"]+)\"").matcher(ModuleFiles.text("AndroidManifest.xml"));
        assertThat(pkg.find()).isTrue();
        Map<String, String> moved = new HashMap<>();
        HudHandover.move(Map.of("on", true), new ModuleSettings.Store() {
            @Override public Map<String, String> all(String p) { return new HashMap<>(); }

            @Override public boolean put(String p, String key, String value) { return moved.put(p + " " + key, value) == null; }

            @Override public boolean remove(String p, String key) { return false; }
        });
        assertThat(moved).containsExactly(pkg.group(1) + " " + CoreProtocol.rowKey(rows().rows().get(0).id), "on");
    }

    @Test void theRowHasATitleInTheLanguagesOfTheMenu() throws IOException, ModuleRows.Bad {
        String title = rows().row(ROW).title;
        try (Stream<Path> languages = Files.list(ModuleFiles.of("res"))) {
            List<String> all = languages.map(l -> l.getFileName().toString()).toList();
            assertThat(all).hasSize(18);
            for (String language : all) {
                String text = ModuleFiles.strings("res/" + language + "/strings.xml").getOrDefault(title, "");
                assertWithMessage(language).that(text).isNotEmpty();
                if (!language.equals("values")) assertWithMessage(language + " is translated").that(text).isNotEqualTo("Picture HUD");
            }
        }
    }
}
