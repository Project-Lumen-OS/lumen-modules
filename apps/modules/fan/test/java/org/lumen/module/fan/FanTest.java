// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.fan;

import static com.google.common.truth.Truth.assertThat;
import static com.google.common.truth.Truth.assertWithMessage;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.lumen.core.CoreCalls;
import org.lumen.core.FanCap;
import org.lumen.core.ModuleRowValues;
import org.lumen.core.ModuleSettings;
import org.lumen.moduleapi.CoreProtocol;
import org.lumen.moduleapi.ModuleRows;
import org.lumen.modules.testkit.ModuleFiles;

/** The row of the module on Lumen Core, over a projector that stores the step and goes back to Auto by itself when it gets too warm. The row and the fans always say the same. */
class FanTest {
    private static final String PKG = "org.lumen.module.fan";

    private static final class Unit implements FanCap.Unit {
        final List<String> sent = new ArrayList<>();
        String has = "auto", refusal;
        boolean dark, stubborn, awake = true, leaves;

        @Override public String read() { return dark ? null : has; }

        @Override public String refuses(String now) { return refusal; }

        @Override public void write(String value) {
            sent.add(value);
            if (!stubborn) has = value;
        }

        @Override public boolean awake() { return awake; }

        @Override public boolean leaves() { return leaves; }
    }

    private static final class Disk implements FanCap.Mark {
        String loan = "";

        @Override public String get() { return loan; }

        @Override public boolean set(String now) {
            loan = now;
            return true;
        }
    }

    private final Unit unit = new Unit();
    private final Disk disk = new Disk();
    private final CoreCalls.Caller module = new CoreCalls.Caller(true, false, "fan", 10050, PKG);
    private final List<String> notices = new ArrayList<>(), asked = new ArrayList<>();
    private ModuleRows.Row row;
    private ModuleRowValues values;
    private CoreCalls core;
    private Fan fan;

    @BeforeEach void aProjector() throws Exception {
        ModuleRows rows = ModuleRows.parse(ModuleFiles.text("assets/lumen_module/rows.tsv"), ModuleFiles.text("assets/lumen_module/places.tsv"));
        row = rows.row(Fan.ROW);
        Map<String, String> stored = new HashMap<>();
        values = new ModuleRowValues(new ModuleSettings.Store() {
            @Override public Map<String, String> all(String pkg) { return new HashMap<>(stored); }

            @Override public boolean put(String pkg, String k, String v) { stored.put(k, v); return true; }

            @Override public boolean remove(String pkg, String k) { stored.remove(k); return true; }
        }, p -> PKG.equals(p) ? rows : null, (k, v) -> { });
        coreStarts();
    }

    private void coreStarts() {
        core = new CoreCalls(() -> null, () -> "", () -> 0L,
                Map.of(CoreProtocol.CAP_ROWS, values, CoreProtocol.CAP_FAN, new FanCap(unit, disk, (job, afterMs) -> { if (afterMs == 0) job.run(); })));
        serviceStarts();
    }

    private void serviceStarts() {
        fan = new Fan((op, args) -> {
            if (op.startsWith("fan.")) asked.add(op);
            return core.call(module, op, args);
        }, notices::add);
    }

    private void picks(String step) { assertThat(values.set(PKG, row, step)).isTrue(); }

    private String shownInTheMenu() { return values.get(PKG, row); }

    /** Long enough for one look at the fans. */
    private void goesOn() { for (int k = 0; k <= Fan.LOOK; k++) fan.step(); }

    @Test void theRowHasTheStepsOfTheStockAndIsOnAutoAtFirst() {
        assertThat(row.kind).isEqualTo(ModuleRows.Kind.CHOICE);
        assertThat(row.tokens()).containsExactly("auto", "1", "2", "3", "4", "5", "6", "7", "8", "9", "10").inOrder();
        assertThat(row.tokens()).isEqualTo(FanCap.OPTIONS);
        assertThat(shownInTheMenu()).isEqualTo("auto");
        assertWithMessage("it runs on Auto too").that(row.runs() && row.on("auto") && row.on("1")).isTrue();
        assertThat(row.beside()).containsExactly("settings.high_altitude");
        assertWithMessage("for the quick menu and a key of the remote").that(row.pinnable(ModuleRows.Pin.QUICK) && row.pinnable(ModuleRows.Pin.KEYS)).isTrue();
    }

    @Test void eachStepIsSentOnce() {
        for (String step : row.tokens().subList(1, 11)) {
            picks(step);
            goesOn();
            goesOn();
            assertThat(unit.has).isEqualTo(step);
        }
        assertThat(unit.sent).containsExactlyElementsIn(row.tokens().subList(1, 11)).inOrder();
        assertThat(notices).isEmpty();
    }

    @Test void onAutoTheModuleAsksOnceAndSendsNothing() {
        goesOn();
        goesOn();
        assertThat(asked).containsExactly("fan.set");
        assertThat(unit.sent).isEmpty();
        assertThat(shownInTheMenu()).isEqualTo("auto");
    }

    /** From the hidden page of the stock, or from Lumen OS Live when the power was cut. The row says it, and the user can choose Auto. */
    @Test void aStepThatIsOlderThanTheModuleShows() {
        for (boolean removed : new boolean[] {false, true}) {
            unit.has = "1";
            unit.sent.clear();
            serviceStarts();
            goesOn();
            assertThat(shownInTheMenu()).isEqualTo("1");
            assertThat(unit.sent).isEmpty();
            if (removed) core.clientGone(module);
            else picks("auto");
            goesOn();
            assertThat(unit.has).isEqualTo("auto");
            if (!removed) assertThat(shownInTheMenu()).isEqualTo("auto");
        }
        assertThat(notices).isEmpty();
    }

    /** The projector does not take Auto. The row keeps what the user wants, and Core alone tries again. */
    @Test void anAutoThatTheProjectorDoesNotTake() {
        picks("3");
        fan.step();
        unit.stubborn = true;
        picks("auto");
        goesOn();
        assertThat(unit.sent).containsExactly("3", "auto").inOrder();
        assertThat(shownInTheMenu()).isEqualTo("auto");
        assertThat(notices).isEmpty();
    }

    /** The heat protection: the row goes back to Auto with the fans, and the step comes back only when the user chooses it. */
    @Test void aProjectorThatGotTooWarmStaysOnAuto() {
        picks("2");
        fan.step();
        unit.has = "auto";
        goesOn();
        assertThat(shownInTheMenu()).isEqualTo("auto");
        assertThat(notices).isEmpty();
        goesOn();
        serviceStarts();
        goesOn();
        assertThat(unit.sent).containsExactly("2");
        picks("2");
        fan.step();
        assertThat(unit.sent).containsExactly("2", "2");
    }

    /** ... also when the process of the module ends in the ten seconds before its next look. */
    @Test void aStepThatWentWhileTheModuleDiedIsNotSentAgain() {
        picks("2");
        fan.step();
        unit.has = "auto";
        core.clientGone(module);
        serviceStarts();
        goesOn();
        assertThat(unit.sent).containsExactly("2");
        assertThat(shownInTheMenu()).isEqualTo("auto");
        picks("2");
        fan.step();
        assertThat(unit.sent).containsExactly("2", "2");
    }

    /** Lumen OS Live ends: the system of XGIMI gets Auto, and the row keeps its step for the next start of Live. */
    @Test void theRowKeepsItsStepWhenLiveEnds() {
        picks("6");
        fan.step();
        unit.leaves = true;
        goesOn();
        goesOn();
        assertThat(unit.has).isEqualTo("auto");
        assertThat(shownInTheMenu()).isEqualTo("6");
        unit.leaves = false;
        coreStarts();
        goesOn();
        assertThat(unit.sent).containsExactly("6", "auto", "6").inOrder();
        assertThat(shownInTheMenu()).isEqualTo("6");
        assertThat(notices).isEmpty();
    }

    /** ... also when that happened while nobody looked: over a sleep or a restart. */
    @Test void aStepThatIsGoneAfterASleepOrARestartIsNotSentAgain() {
        for (boolean restart : new boolean[] {false, true}) {
            unit.sent.clear();
            picks("2");
            fan.step();
            unit.awake = false;
            core.clientGone(module);
            unit.awake = true;
            unit.has = "auto";
            if (restart) coreStarts();
            else serviceStarts();
            goesOn();
            assertThat(unit.sent).containsExactly("2");
            assertThat(shownInTheMenu()).isEqualTo("auto");
        }
        assertThat(notices).isEmpty();
    }

    @Test void theStepStaysOverASleepAndARestart() {
        picks("7");
        fan.step();
        unit.awake = false;
        core.clientGone(module);
        assertThat(unit.has).isEqualTo("7");
        unit.awake = true;
        serviceStarts();
        goesOn();
        coreStarts();
        goesOn();
        assertThat(unit.sent).containsExactly("7");
        assertThat(shownInTheMenu()).isEqualTo("7");
        core.clientGone(module);
        assertWithMessage("it was switched off").that(unit.has).isEqualTo("auto");
    }

    /** The user was in the system of XGIMI meanwhile and chose there. */
    @Test void aChoiceInTheStockCounts() {
        picks("7");
        fan.step();
        unit.has = "4";
        coreStarts();
        goesOn();
        assertThat(shownInTheMenu()).isEqualTo("4");
        assertThat(unit.sent).containsExactly("7");
        core.clientGone(module);
        assertThat(unit.has).isEqualTo("auto");
    }

    @Test void inPerformanceTheRowGoesBackAndSaysWhy() {
        picks("3");
        fan.step();
        unit.refusal = CoreProtocol.FAN_PERFORMANCE;
        picks("9");
        goesOn();
        assertThat(shownInTheMenu()).isEqualTo("3");
        assertThat(notices).containsExactly("fan_performance");
        core.clientGone(module);
        serviceStarts();
        goesOn();
        assertThat(shownInTheMenu()).isEqualTo("auto");
        assertThat(unit.sent).containsExactly("3", "auto").inOrder();
    }

    @Test void aStepThatTheProjectorDoesNotTake() {
        unit.stubborn = true;
        picks("3");
        goesOn();
        assertThat(shownInTheMenu()).isEqualTo("auto");
        assertThat(notices).containsExactly("fan_refused");
        assertThat(unit.sent).containsExactly("3");
    }

    /** Core is just starting, or the screen is dark: the choice stays and is sent later, and nobody is bothered. */
    @Test void aCoreThatCannotSayYetIsAskedAgain() {
        boolean[] there = {false};
        fan = new Fan((op, args) -> there[0] ? core.call(module, op, args) : Map.of(CoreProtocol.KEY_OK, false), notices::add);
        picks("5");
        goesOn();
        there[0] = true;
        unit.dark = true;
        goesOn();
        assertThat(unit.sent).isEmpty();
        assertThat(shownInTheMenu()).isEqualTo("5");
        unit.dark = false;
        fan.step();
        assertThat(unit.sent).containsExactly("5");
        unit.dark = true;
        goesOn();
        assertWithMessage("a dark screen is no Auto").that(shownInTheMenu()).isEqualTo("5");
        assertThat(notices).isEmpty();
    }

    /** A firmware whose files nobody has read: Core has no fan there. Nobody hears of it who has not chosen a step. */
    @Test void whereCoreHasNoFanTheRowSaysSo() {
        core = new CoreCalls(() -> null, () -> "", () -> 0L, Map.of(CoreProtocol.CAP_ROWS, values));
        goesOn();
        assertThat(notices).isEmpty();
        picks("5");
        goesOn();
        assertThat(shownInTheMenu()).isEqualTo("auto");
        assertThat(notices).containsExactly("fan_none");
    }

    @Test void everyNoticeHasItsText() throws Exception {
        for (String values : new String[] {"res/values/strings.xml", "res/values-ru/strings.xml"}) {
            assertThat(ModuleFiles.strings(values).keySet()).containsAtLeast("fan_performance", "fan_refused", "fan_none", "fan_about");
        }
    }
}
