// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.rfglasses;

import static com.google.common.truth.Truth.assertThat;
import static com.google.common.truth.Truth.assertWithMessage;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.lumen.core.CoreCalls;
import org.lumen.core.CoreEvents;
import org.lumen.core.GlassesCap;
import org.lumen.core.ModuleRowValues;
import org.lumen.core.ModuleSettings;
import org.lumen.core.StereoCap;
import org.lumen.moduleapi.CoreProtocol;
import org.lumen.moduleapi.ModuleLink;
import org.lumen.moduleapi.ModuleRows;
import org.lumen.modules.testkit.ModuleFiles;

/**
 * The rows of the module on Lumen Core, over a projector that takes its time for the glasses. The faults: a broadcast without 3D or none with it, a choice of the user that does not arrive, a
 * remote that goes away without a word or once more than it has to, and a line that says something else than what goes on.
 */
class RfGlassesTest {
    private static final String PKG = "org.lumen.module.rfglasses", SET = "glasses.set", INFO = "glasses.info";
    private static final Map<String, String> ENGLISH = ModuleFiles.strings("res/values/strings.xml");

    /** The chip and Android's Bluetooth. What is wanted begins a moment later ({@link #works}), and a start goes on until the test says that it is over. */
    private static final class Unit implements GlassesCap.Unit {
        final List<GlassesCap.Wish> wants = new ArrayList<>();
        GlassesCap.Wish wish = GlassesCap.Wish.NOTHING;
        GlassesCap.Look look = GlassesCap.Look.OFF;
        boolean awake = true;

        @Override public void want(GlassesCap.Wish now) {
            if (now.equals(wish)) return;
            wants.add(now);
            wish = now;
            if (!now.place()) look = GlassesCap.Look.OFF;
        }

        void works() {
            if (!wish.place()) return;
            if (look.state().equals(CoreProtocol.GLASSES_OFF)) is(CoreProtocol.GLASSES_STARTING, null);
            else if (look.state().equals(CoreProtocol.GLASSES_READY) || look.state().equals(CoreProtocol.GLASSES_ON)) up();
        }

        /** The start is over. */
        void up() { is(wish.broadcast() ? CoreProtocol.GLASSES_ON : CoreProtocol.GLASSES_READY, null); }

        void is(String state, String why) { look = new GlassesCap.Look(state, why); }

        @Override public GlassesCap.Look look() { return look; }

        @Override public boolean awake() { return awake; }

        @Override public boolean leaves() { return false; }
    }

    /** The 3D of the projector. */
    private static final class Picture implements StereoCap.Unit {
        String mode = "off";

        @Override public List<String> modes() { return List.of("sbs", "tb", "sbs_2d", "tb_2d"); }

        @Override public String read() { return mode; }

        @Override public String write(String m) { return CoreProtocol.STEREO_VENDOR; }

        @Override public long readMs() { return 1_000; }
    }

    private final Unit unit = new Unit();
    private final Picture picture = new Picture();
    private final CoreCalls.Caller module = new CoreCalls.Caller(true, false, "rf-glasses", 10_050, PKG), other = new CoreCalls.Caller(true, false, "other", 10_051, "org.lumen.module.other");
    private final Map<String, String> stored = new HashMap<>();
    /** What Core does later, operations that it does not answer, what the module has asked, and the notices that the user has seen. */
    private final List<Runnable> later = new ArrayList<>();
    private final Set<String> deaf = new HashSet<>();
    private final List<String> asked = new ArrayList<>(), notices = new ArrayList<>();
    private ModuleRows rows;
    private ModuleRowValues values;
    private CoreEvents events;
    private StereoCap stereo;
    private GlassesCap glasses;
    private CoreCalls core;
    private ModuleLink link;
    private RfGlasses rule;
    private long now;

    @BeforeEach void aProjector() throws Exception {
        rows = ModuleRows.parse(ModuleFiles.text("assets/lumen_module/rows.tsv"), ModuleFiles.text("assets/lumen_module/places.tsv"));
        coreStarts(true);
        serviceStarts();
    }

    private void coreStarts(boolean hasGlasses) {
        ModuleSettings.Store disk = new ModuleSettings.Store() {
            @Override public Map<String, String> all(String pkg) { return PKG.equals(pkg) ? new HashMap<>(stored) : Map.of(); }

            @Override public boolean put(String pkg, String k, String v) { stored.put(k, v); return true; }

            @Override public boolean remove(String pkg, String k) { stored.remove(k); return true; }
        };
        events = new CoreEvents();
        values = new ModuleRowValues(disk, p -> PKG.equals(p) ? rows : null, (k, v) -> events.post(CoreProtocol.EV_FEATURE, k + "=" + v));
        stereo = new StereoCap(picture, null, events, () -> now);
        glasses = new GlassesCap(unit, events::post, (job, afterMs) -> later.add(job));
        Map<String, CoreCalls.Capability> caps = new HashMap<>(Map.of(CoreProtocol.CAP_ROWS, values, CoreProtocol.CAP_SETTINGS, new ModuleSettings(disk), CoreProtocol.CAP_EVENTS, events,
                CoreProtocol.CAP_STEREO, stereo));
        if (hasGlasses) caps.put(CoreProtocol.CAP_GLASSES, glasses);
        core = new CoreCalls(() -> null, () -> "", () -> 0L, caps);
        core.eventSeq(events::seq);
    }

    private void serviceStarts() {
        link = new ModuleLink((op, args) -> {
            asked.add(op);
            return deaf.contains(op) ? new HashMap<>(Map.of(CoreProtocol.KEY_OK, false)) : core.call(module, op, args);
        });
        link.call("info");                                                 // as the session of the service does
        rule = new RfGlasses(link, name -> Objects.requireNonNull(ENGLISH.get(name), name), notices::add);
    }

    /** A step of the module, and what comes of it in Core and on the projector before the next one. */
    private void seconds(int n) {
        for (int k = 0; k < n; k++) {
            now += RfGlasses.PACE_MS;
            rule.step();
            unit.works();
            glasses.changed(unit.look);
            for (String[] e : link.events()) rule.event(e[0], e[1]);
        }
    }

    /** The module runs, and the glasses are taken. */
    private void isUp() {
        seconds(2);
        unit.up();
        glasses.changed(unit.look);
        seconds(2);
    }

    private void picks(String row, String value) { assertThat(values.set(PKG, rows.row(row), value)).isTrue(); }

    /** The user or a player switches 3D. */
    private void shows(String mode) {
        picture.mode = mode;
        stereo.changed(mode);
    }

    /** What stands under the first row in the menu, null for its own text. */
    private String line() { return values.note(PKG, rows.row(RfGlasses.ROW)); }

    private long count(String op) { return asked.stream().filter(op::equals).count(); }

    private GlassesCap.Wish last() { return unit.wants.get(unit.wants.size() - 1); }

    private static GlassesCap.Wish ready() { return new GlassesCap.Wish(true, false, false, 1_200, 0); }

    private static GlassesCap.Wish on() { return new GlassesCap.Wish(true, true, false, 1_200, 0); }

    // ------------------------------------------------------------------ the rows
    @Test void theRowsStandBeside3dAndBeginWith3d() {
        ModuleRows.Row first = rows.row(RfGlasses.ROW), swap = rows.row(RfGlasses.SWAP), shutter = rows.row(RfGlasses.SHUTTER), timing = rows.row(RfGlasses.TIMING);
        assertThat(first.tokens()).containsExactly("off", "with_3d", "always").inOrder();
        assertThat(List.of(first.byDefault(), swap.byDefault(), shutter.byDefault(), timing.byDefault())).containsExactly("with_3d", "off", "normal", "0").inOrder();
        assertWithMessage("it runs with 3D and always").that(first.runs() && first.on("with_3d") && first.on("always") && !first.on("off")).isTrue();
        assertThat(shutter.tokens()).containsExactly("brighter", "normal", "less_ghosting").inOrder();
        assertThat(List.of(timing.min, timing.max, timing.step)).containsExactly(-2_000, 2_000, 500).inOrder();
        assertWithMessage("the menu takes the places").that(rows.placesError()).isNull();
        for (ModuleRows.Row row : rows.rows()) assertWithMessage(row.id).that(row.beside()).containsExactly("picture.3d");
        for (ModuleRows.Row row : List.of(first, swap))
            assertWithMessage(row.id + " on the quick menu and on a key of the remote").that(row.pinnable(ModuleRows.Pin.QUICK) && row.pinnable(ModuleRows.Pin.KEYS)).isTrue();
    }

    @Test void theLinesAreInRussianToo() { assertThat(ModuleFiles.strings("res/values-ru/strings.xml").keySet()).isEqualTo(ENGLISH.keySet()); }

    // ------------------------------------------------------------------ when the glasses are told
    @Test void with3dTheyAreTakenAtOnceAndToldOnlyWhileThereIs3d() {
        seconds(3);
        assertThat(unit.wants).containsExactly(ready());
        assertThat(line()).isEqualTo("Starting");
        unit.up();
        seconds(3);
        assertThat(line()).isEqualTo("Waiting for 3D");
        shows("sbs");
        seconds(3);
        assertThat(line()).isEqualTo("Broadcasting to the glasses");
        shows("off");
        seconds(3);
        assertThat(line()).isEqualTo("Waiting for 3D");
        assertThat(unit.wants).containsExactly(ready(), on(), ready()).inOrder();
    }

    @Test void alwaysDoesNotAskFor3d() {
        picks(RfGlasses.ROW, "always");
        isUp();
        shows("tb");
        seconds(3);
        shows("off");
        seconds(3);
        assertThat(unit.wants).containsExactly(on());
        assertThat(line()).isEqualTo("Broadcasting to the glasses");
        picks(RfGlasses.ROW, "with_3d");
        seconds(1);
        assertThat(last()).isEqualTo(ready());
    }

    @Test void the3dThatWasThereBeforeTheModuleCounts() {
        picture.mode = "tb";
        seconds(1);
        assertThat(unit.wants).containsExactly(on());
    }

    @Test void a3dThatNoEventHasToldIsFound() {
        isUp();
        picture.mode = "sbs";
        seconds(RfGlasses.STEREO_STEPS);
        assertThat(last()).isEqualTo(on());
    }

    /** "3D to 2D": a film in 3D that is shown flat, and nobody wears glasses. */
    @ParameterizedTest @ValueSource(strings = {"sbs_2d", "tb_2d"})
    void a3dThatIsShownFlatIsNone(String flat) {
        picture.mode = flat;
        isUp();
        seconds(RfGlasses.STEREO_STEPS);
        assertWithMessage("it was there before the module").that(unit.wants).containsExactly(ready());
        shows("sbs");
        seconds(2);
        deaf.add("stereo.info");
        shows(flat);
        seconds(2);
        assertWithMessage("the event alone says it").that(unit.wants).containsExactly(ready(), on(), ready()).inOrder();
        deaf.clear();
        seconds(2 * RfGlasses.STEREO_STEPS);
        assertThat(last()).isEqualTo(ready());
        assertThat(line()).isEqualTo("Waiting for 3D");
    }

    /** The projector is busy and does not say for a while what it shows: nothing begins by itself, and a film goes on. */
    @Test void withoutAnAnswerWhatWasKnownCounts() {
        isUp();
        deaf.add("stereo.info");
        seconds(2 * RfGlasses.STEREO_STEPS);
        assertThat(unit.wants).containsExactly(ready());
        shows("sbs");
        seconds(3 * RfGlasses.STEREO_STEPS);
        assertThat(unit.wants).containsExactly(ready(), on()).inOrder();
    }

    // ------------------------------------------------------------------ what the user has chosen
    @Test void eachRowArrives() {
        picks(RfGlasses.ROW, "always");
        isUp();
        picks(RfGlasses.SWAP, "on");
        seconds(1);
        picks(RfGlasses.SHUTTER, "brighter");
        seconds(1);
        picks(RfGlasses.SHUTTER, "less_ghosting");
        seconds(1);
        picks(RfGlasses.TIMING, "-2000");
        seconds(1);
        picks(RfGlasses.TIMING, "1500");
        picks(RfGlasses.SHUTTER, "normal");
        seconds(1);
        assertThat(unit.wants).containsExactly(on(), new GlassesCap.Wish(true, true, true, 1_200, 0), new GlassesCap.Wish(true, true, true, 500, 0), new GlassesCap.Wish(true, true, true, 2_000, 0),
                new GlassesCap.Wish(true, true, true, 2_000, -2_000), new GlassesCap.Wish(true, true, true, 1_200, 1_500)).inOrder();
    }

    @Test void whatCoreHasTakenIsNotSentAgain() {
        isUp();
        seconds(56);
        assertThat(count(SET)).isEqualTo(1);
        assertWithMessage("a look now and then").that(count(INFO)).isAtMost(60 / RfGlasses.LOOK_STEPS + 3);
        assertThat(count("stereo.info")).isEqualTo(60 / RfGlasses.STEREO_STEPS);
    }

    // ------------------------------------------------------------------ Core refuses, or is not there
    @Test void anotherModuleHasThem() {
        core.call(other, SET, new HashMap<>(Map.of(CoreProtocol.KEY_VALUE, CoreProtocol.GLASSES_ON)));
        unit.up();
        glasses.changed(unit.look);
        serviceStarts();
        seconds(RfGlasses.LOOK_STEPS);
        assertThat(line()).isEqualTo("Another add-on has the glasses");
        assertThat(count(SET)).isEqualTo(1);
        seconds(1);
        assertThat(count(SET)).isEqualTo(2);
        picks(RfGlasses.SWAP, "on");
        core.clientGone(other);
        seconds(3);
        assertWithMessage("as soon as they are free").that(last()).isEqualTo(new GlassesCap.Wish(true, false, true, 1_200, 0));
        assertThat(line()).isEqualTo("Waiting for 3D");
        assertWithMessage("the other one had taken them, so the remote has not gone for this one").that(notices).isEmpty();
    }

    @Test void whileAndroidGoesToSleepItAsksAgain() {
        unit.awake = false;
        seconds(3);
        assertThat(count(SET)).isEqualTo(3);
        assertThat(unit.wants).isEmpty();
        assertThat(line()).isNull();
        unit.awake = true;
        seconds(1);
        assertThat(unit.wants).containsExactly(ready());
    }

    @Test void aProjectorThatCannotDoItIsAskedOnce() {
        coreStarts(false);
        serviceStarts();
        seconds(30);
        assertThat(count(SET)).isEqualTo(1);
        assertThat(line()).isEqualTo("This projector cannot do it");
    }

    @Test void nothingIsAskedForBeforeCoreKnowsTheRows() {
        deaf.add("rows.value");
        seconds(3);
        assertThat(count(SET) + count(INFO) + count("stereo.info")).isEqualTo(0);
        deaf.clear();
        seconds(1);
        assertThat(unit.wants).containsExactly(ready());
    }

    @Test void nothingIsAskedForWhenTheRowGoesOff() {
        isUp();
        picks(RfGlasses.ROW, "off");
        asked.clear();
        seconds(RfGlasses.LOOK_STEPS);
        assertThat(count(SET) + count(INFO)).isEqualTo(0);
    }

    /** Core knows nothing of the glasses any more, and its events count from the beginning. */
    @Test void aCoreThatHasStartedAnewHearsItAgain() {
        picks(RfGlasses.ROW, "always");
        isUp();
        unit.want(GlassesCap.Wish.NOTHING);
        unit.wants.clear();
        coreStarts(true);
        seconds(RfGlasses.LOOK_STEPS + 2);
        assertThat(unit.wants).containsExactly(on());
        assertThat(line()).isEqualTo("Starting");
        assertWithMessage("the remote goes away again").that(notices).containsExactly("rfg_remote", "rfg_remote");
    }

    /** The screen goes dark and comes back before the service has ended: Core has ended the broadcast, and nobody else begins it again. */
    @Test void aDarkMomentDoesNotEndTheBroadcast() {
        shows("sbs");
        isUp();
        glasses.asleep();
        seconds(4);
        assertThat(unit.wants).containsExactly(on(), ready(), on()).inOrder();
        assertThat(line()).isEqualTo("Broadcasting to the glasses");
    }

    // ------------------------------------------------------------------ what the user hears
    @ParameterizedTest(name = "{0} {1}")
    @CsvSource(delimiter = '|', nullValues = "-", value = {
        "starting|-|Starting",
        "other_firmware|-|The Bluetooth chip has another firmware, so it cannot do this. Nothing was changed",
        "failed|restart|Restart the projector, then it works again",
        "failed|bluetooth|Bluetooth is off or did not start. It goes on by itself when Bluetooth is on",
        "failed|no_chip|Could not start. Switch it off and on again",
        "failed|chip|Could not start. Switch it off and on again",
        "failed|service|Could not start. Switch it off and on again",
    })
    void theLineSaysWhatGoesOn(String state, String why, String line) {
        seconds(1);
        unit.is(state, why);
        seconds(2);
        assertThat(line()).isEqualTo(line);
        unit.up();
        seconds(3);
        assertWithMessage("it follows when that has passed").that(line()).isEqualTo("Waiting for 3D");
    }

    @Test void theRemoteIsToldOnce() {
        isUp();
        shows("sbs");
        seconds(3);
        shows("off");
        seconds(RfGlasses.LOOK_STEPS);
        assertThat(notices).containsExactly("rfg_remote");
        assertThat(ENGLISH).containsKey("rfg_remote");
    }

    /** ... and not for a start of the chip alone, which leaves the remote where it is. */
    @Test void aChipThatStartsAnewTakesNoRemoteAway() {
        isUp();
        unit.is(CoreProtocol.GLASSES_STARTING, null);
        seconds(3);
        assertThat(line()).isEqualTo("Starting");
        assertThat(notices).containsExactly("rfg_remote");
    }

    @Test void onAnotherFirmwareNothingStartsAnewAndNobodySaysSo() {
        rule.step();
        unit.is(CoreProtocol.GLASSES_OTHER_FIRMWARE, null);
        seconds(3);
        assertThat(notices).isEmpty();
    }

    /** The line says "Switch it off and on again", and the user does that faster than Core gives the glasses back. */
    @Test void aNewTryAfterAFailureTakesTheRemoteAwayAgain() {
        isUp();
        unit.is(CoreProtocol.GLASSES_FAILED, CoreProtocol.GLASSES_CHIP);
        seconds(2);
        rule.end();
        core.clientGone(module);
        serviceStarts();
        seconds(3);
        assertThat(line()).isEqualTo("Starting");
        assertThat(notices).containsExactly("rfg_remote", "rfg_remote");
    }

    // ------------------------------------------------------------------ the end
    /** A sleep and an update of the module end its run too. Core keeps the place for it then, so the module must not give it back by itself. */
    @Test void aModuleThatIsBackFindsTheGlassesAsTheyWere() {
        shows("sbs");
        isUp();
        rule.end();
        assertWithMessage("the row has its own text again").that(line()).isNull();
        core.clientGone(module);
        assertWithMessage("the broadcast has ended with it").that(last()).isEqualTo(ready());
        serviceStarts();
        seconds(3);
        assertThat(unit.wants).containsExactly(on(), ready(), on()).inOrder();
        assertThat(notices).containsExactly("rfg_remote");
        assertThat(count("glasses.back")).isEqualTo(0);
    }

    @Test void aModuleThatStaysAwayLeavesNothing() {
        isUp();
        rule.end();
        core.clientGone(module);
        while (!later.isEmpty()) later.remove(0).run();
        assertThat(last()).isEqualTo(GlassesCap.Wish.NOTHING);
    }

    @Test void aStepThatIsStillAtWorkSaysNothingAfterTheEnd() {
        isUp();
        rule.end();
        unit.is(CoreProtocol.GLASSES_STARTING, null);
        seconds(2);
        assertThat(line()).isNull();
    }
}
