// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.modes3d;

import static com.google.common.truth.Truth.assertThat;
import static com.google.common.truth.Truth.assertWithMessage;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.lumen.core.CoreCalls;
import org.lumen.core.CoreEvents;
import org.lumen.core.ModuleRowValues;
import org.lumen.core.ModuleSettings;
import org.lumen.core.StereoCap;
import org.lumen.moduleapi.CoreProtocol;
import org.lumen.moduleapi.ModuleLink;
import org.lumen.moduleapi.ModuleRows;
import org.lumen.modules.testkit.ModuleFiles;

/**
 * The 3D row of the module on Lumen Core, over a projector that takes 3D only while a video plays, as the vendor does. The row and the picture always say the same: the mode of the row is
 * shown, and the row goes back to off when the projector refuses or when the 3D ends without the user.
 */
class Modes3dTest {
    private static final String PKG = "org.lumen.module.modes3d";

    private static final class Unit implements StereoCap.Unit {
        final List<String> sent = new ArrayList<>();
        String mode = "off";
        boolean video = true, stuck;

        @Override public List<String> modes() { return List.of("sbs", "tb"); }

        @Override public String read() { return mode; }

        @Override public String write(String m) {
            if (!"off".equals(m) && !video) return CoreProtocol.STEREO_NO_VIDEO;
            if ("off".equals(m) && stuck) return CoreProtocol.STEREO_VENDOR;
            sent.add(m);
            mode = m;
            return null;
        }

        @Override public long readMs() { return 5_000; }
    }

    private final Unit unit = new Unit();
    private final CoreEvents events = new CoreEvents();
    private final StereoCap stereo = new StereoCap(unit, null, events, () -> 0L);
    private final CoreCalls.Caller module = new CoreCalls.Caller(true, false, "modes3d", 10050, PKG);
    /** Rows that the menu has to read again. */
    private final List<String> menuReads = new ArrayList<>();
    private final List<String> notices = new ArrayList<>();
    private ModuleRows.Row row;
    private ModuleRowValues values;
    private CoreCalls core;
    private ModuleLink link;
    private Modes3d rule;

    @BeforeEach void aProjector() throws Exception {
        ModuleRows rows = ModuleRows.parse(ModuleFiles.text("assets/lumen_module/rows.tsv"));
        row = rows.row(Modes3d.ROW);
        Map<String, String> stored = new HashMap<>();
        values = new ModuleRowValues(new ModuleSettings.Store() {
            @Override public Map<String, String> all(String pkg) { return new HashMap<>(stored); }

            @Override public boolean put(String pkg, String k, String v) { stored.put(k, v); return true; }

            @Override public boolean remove(String pkg, String k) { stored.remove(k); return true; }
        }, p -> PKG.equals(p) ? rows : null, (k, v) -> events.post(CoreProtocol.EV_FEATURE, k + "=" + v));
        values.onModuleWrite(menuReads::add);
        core = new CoreCalls(() -> null, () -> "", () -> 0L, Map.of(CoreProtocol.CAP_ROWS, values, CoreProtocol.CAP_STEREO, stereo, CoreProtocol.CAP_EVENTS, events));
        core.eventSeq(events::seq);
        link = new ModuleLink((op, args) -> core.call(module, op, args));
        rule = new Modes3d(link, notices::add, PKG);
    }

    /** The user picks a mode while the module does not run: Core starts it. */
    private void startsWith(String mode) {
        picks(mode);
        link.call("info");
        rule.begin();
    }

    private void picks(String mode) { assertThat(values.set(PKG, row, mode)).isTrue(); }

    /** What the service does every POLL_MS, and the events that came meanwhile. */
    private void goesOn() {
        rule.poll();
        for (String[] e : link.events()) rule.event(e[0], e[1]);
    }

    private String shownInTheMenu() { return values.get(PKG, row); }

    @Test void theRowIsAChoiceThatIsOffUntilTheUserPicks() {
        assertThat(row.kind).isEqualTo(ModuleRows.Kind.CHOICE);
        assertThat(row.tokens()).containsExactly("off", "sbs", "tb").inOrder();
        assertThat(row.value(null)).isEqualTo("off");
        assertWithMessage("it runs while a mode is picked").that(row.runs()).isTrue();
        assertWithMessage("for the quick menu and a key of the remote").that(row.pinnable(ModuleRows.Pin.QUICK) && row.pinnable(ModuleRows.Pin.KEYS)).isTrue();
    }

    @Test void theModeOfTheRowIsShownOnce() {
        startsWith("sbs");
        assertThat(unit.mode).isEqualTo("sbs");
        goesOn();
        assertWithMessage("its own events are no news").that(unit.sent).containsExactly("sbs");
        picks("tb");
        goesOn();
        assertThat(unit.sent).containsExactly("sbs", "tb").inOrder();
    }

    @Test void threeDThatEndsByItselfPutsTheRowBackToOff() {
        startsWith("tb");
        unit.mode = "off";                                          // the video ends, and the projector says so
        stereo.changed("off");
        goesOn();
        assertThat(shownInTheMenu()).isEqualTo("off");
        assertWithMessage("the menu reads the row again").that(menuReads).containsExactly(PKG + "/mode_3d");
        rule.end();
        assertWithMessage("nothing is left to give back").that(unit.sent).containsExactly("tb");
    }

    @Test void aRefusalIsToldAndTheRowGoesBackToOff() {
        unit.video = false;
        startsWith("sbs");
        assertThat(notices).containsExactly("lumen_m_3d_no_video");
        assertThat(shownInTheMenu()).isEqualTo("off");
        assertThat(unit.sent).isEmpty();
    }

    /** Core starts anew under the module: no answer is no refusal, so the choice of the user stays and is set later. */
    @Test void aCoreThatDoesNotAnswerIsAskedAgain() {
        boolean[] there = {false};
        rule = new Modes3d((op, args) -> there[0] ? core.call(module, op, args) : Map.of(CoreProtocol.KEY_OK, false), notices::add, PKG);
        picks("tb");
        assertThat(rule.begin()).isFalse();
        rule.event(CoreProtocol.EV_FEATURE, PKG + "/mode_3d=sbs");
        rule.poll();
        assertThat(unit.sent).isEmpty();
        there[0] = true;
        rule.poll();
        rule.poll();
        assertThat(unit.sent).containsExactly("sbs");
        assertThat(notices).isEmpty();
        assertThat(shownInTheMenu()).isEqualTo("tb");                  // nobody has written it
    }

    /** The projector refuses the off, which Core owes from then on: the row says what the user chose, and his next pick is set and stays. */
    @Test void aRefusedOffIsCoresAndTheNextPickCounts() {
        startsWith("tb");
        unit.stuck = true;
        picks("off");
        goesOn();
        assertThat(shownInTheMenu()).isEqualTo("off");
        assertThat(unit.mode).isEqualTo("tb");
        picks("tb");
        goesOn();
        goesOn();
        assertThat(shownInTheMenu()).isEqualTo("tb");
        assertThat(notices).isEmpty();
        unit.stuck = false;
        rule.end();
        assertThat(unit.mode).isEqualTo("off");
    }

    /** The texts of the stock menu. */
    @ParameterizedTest @CsvSource({"hdr,lumen_m_3d_hdr", "uhd,lumen_m_3d_4k", "lumen_m_3d_game,lumen_m_3d_game", "vendor,lumen_m_3d_no_video"})
    void everyReasonHasAText(String reason, String text) throws Exception {
        assertThat(Modes3d.text(reason)).isEqualTo(text);
        assertThat(ModuleFiles.read(ModuleFiles.inPackage("res/values/lumen_strings_3d.xml"))).contains("name=\"" + text + "\"");
    }

    @Test void theEndOfTheModuleIsTheEndOfTheThreeD() {
        startsWith("tb");
        rule.end();
        assertThat(unit.mode).isEqualTo("off");
        rule = new Modes3d(link, notices::add, PKG);
        rule.begin();
        assertThat(unit.mode).isEqualTo("tb");
        core.clientGone(module);
        assertWithMessage("it died").that(unit.mode).isEqualTo("off");
    }
}
