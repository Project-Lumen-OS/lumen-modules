// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.systemmonitor;

import static com.google.common.truth.Truth.assertThat;
import static com.google.common.truth.Truth.assertWithMessage;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.lumen.moduleapi.CorePort;
import org.lumen.moduleapi.CoreProtocol;
import org.lumen.moduleapi.ModuleRows;

/**
 * System monitor over the real Lumen Core, on a projector that the test plays. The faults: a card that does not say why the film stuttered, one that costs something while nobody
 * sees it, and one that is late or gone after the user has done something.
 */
class MonitorTest {
    private static final String LOAD = "system.load", APPS = "system.apps", SHOW = "overlay.show";

    // ------------------------------------------------------------------ what it says
    @Test void theSmallCardHasThreeLines() throws Exception {
        Projector p = new Projector("small");
        p.cores = new int[] {60, 40, 20, 40};
        p.run(3_000);
        assertThat(p.title()).isEqualTo("Nothing is short");
        assertThat(p.lines()).containsExactly("Processor: 40%, core 60%, 61 \u00b0C", "Memory: free 1200 MB", "Network: \u2193 8 \u2191 <1 Mbit/s").inOrder();
        for (Map<String, Object> card : p.cards) assertWithMessage("no card before there is a load to say").that(CorePort.texts(card, CoreProtocol.KEY_TEXT)).hasLength(3);
        assertWithMessage("who takes the most costs more, and nobody sees it here").that(p.count(APPS)).isEqualTo(0);
    }

    @Test void theFullCardAlsoSaysWhatWasAndWhoItIs() throws Exception {
        Projector p = new Projector("full");
        p.storageWaits = 12;
        p.run(10_000);
        assertThat(p.lines()).containsExactly("Processor: 20%, core 20%, 61 \u00b0C", "Memory: 1750 MB, free 1200, swap 100", "Network: \u2193 8 \u2191 <1 Mbit/s \u00b7 Storage wait 12%",
                "Peak in 5 min: 20%, core 20%, 61 \u00b0C", "Busiest: Lumen Play 12%", "Largest: Lumen Play 512 MB, Lampa 310 MB").inOrder();
    }

    @Test void theTitleSaysWhatIsShort() throws Exception {
        Projector p = new Projector("small");
        p.cores = new int[] {100, 10, 10, 10};
        p.run(4_000);
        assertThat(p.title()).isEqualTo("One core is at its limit");
        p.storageWaits = 49;
        p.run(4_000);
        assertThat(p.title()).isEqualTo("One core is at its limit");
        p.storageWaits = 50;
        p.run(4_000);
        assertWithMessage("a slow USB stick, on the small card too").that(p.title()).isEqualTo("The storage is too slow");
        p.cores = new int[] {100, 95, 90, 95};
        p.run(4_000);
        assertThat(p.title()).isEqualTo("The processor is at its limit");
        p.memoryWaits = 9;
        p.run(4_000);
        assertWithMessage("memory goes first: without it the processor is busy with making room").that(p.title()).isEqualTo("Memory is short");
    }

    @Test void memoryIsShortWhenAndroidSaysSoToo() throws Exception {
        Projector p = new Projector("small");
        p.memoryWaits = 6;
        p.run(3_000);
        assertThat(p.title()).isEqualTo("Nothing is short");
        p.low = true;
        p.run(3_000);
        assertThat(p.title()).isEqualTo("Memory is short");
    }

    /** A projector with little memory waits for some of it all the time, and Android does nothing about it before a fifth of the time is gone. */
    @Test void aProjectorWithLittleMemoryIsNotShortOfItAllTheTime() throws Exception {
        Projector p = new Projector("small");
        p.closesAppsAt = 20;
        p.memoryWaits = 15;
        p.run(5_000);
        assertThat(p.title()).isEqualTo("Nothing is short");
        p.memoryWaits = 20;
        p.run(5_000);
        assertThat(p.title()).isEqualTo("Memory is short");
    }

    @Test void whatIsOverBeforeAnybodyLooksStaysFiveMinutes() throws Exception {
        Projector p = new Projector("full");
        p.memoryWaits = 30;
        p.run(4_000);
        p.memoryWaits = 0;
        p.run(90_000);
        p.cores = new int[] {97, 97, 97, 97};
        p.memoryWaits = 30;
        p.celsius = 83;
        p.run(4_000);
        p.cores = new int[] {20, 20, 20, 20};
        p.memoryWaits = 0;
        p.celsius = 61;
        p.run(100_000);
        assertWithMessage("the last time").that(p.title()).isEqualTo("Memory was short 2 min ago");
        assertThat(p.lines()).contains("Peak in 5 min: 97%, core 97%, 83 \u00b0C");
        p.run(Past.KEPT_MS);
        assertThat(p.title()).isEqualTo("Nothing is short");
        assertThat(p.lines()).contains("Peak in 5 min: 20%, core 20%, 61 \u00b0C");
    }

    // ------------------------------------------------------------------ what it costs
    @Test void eachLookIsOneQuestionAndOneCardAtThePaceOfTheRow() throws Exception {
        for (String pace : new String[] {"1", "2", "5"}) {
            Projector p = new Projector("small");
            p.chooses(Monitor.PACE, pace);
            p.run(5_000);
            p.calls.clear();
            p.run(60_000);
            assertWithMessage(pace).that(p.count(LOAD)).isEqualTo(60 / Integer.parseInt(pace));
            assertWithMessage(pace).that(p.count(SHOW)).isEqualTo(p.count(LOAD));
        }
    }

    @Test void whoTakesTheMostIsAskedEveryFiveSecondsAtMost() throws Exception {
        Projector p = new Projector("full");
        p.chooses(Monitor.PACE, "1");
        p.run(5_000);
        p.calls.clear();
        p.run(60_000);
        assertThat(p.count(APPS)).isEqualTo(12);
    }

    /** When the memory is short Android may take seconds for its list, and just then the card has to be there. */
    @Test void theCardDoesNotWaitForTheListOfAndroid() throws Exception {
        Projector p = new Projector("full");
        p.run(2_000);
        assertThat(p.calls.indexOf(APPS)).isGreaterThan(p.calls.indexOf(SHOW));
    }

    @Test void nothingIsLookedAtWhileAMenuCoversTheCard() throws Exception {
        Projector p = new Projector("full");
        p.run(10_000);
        p.overlay.setHidden(CoreProtocol.HIDDEN_MENU);
        p.run(2_000);                                                       // the look that finds the menu
        p.calls.clear();
        p.run(60_000);
        assertThat(p.count(LOAD) + p.count(APPS)).isEqualTo(0);
        p.overlay.setHidden("");
        p.run(4_000);
        assertThat(p.count(LOAD)).isGreaterThan(0);
        assertWithMessage("the first look after a long pause has no load, and the card does not lose a line for it").that(p.lines().get(0)).isEqualTo("Processor: 20%, core 20%, 61 \u00b0C");
    }

    // ------------------------------------------------------------------ the user
    @Test void aChoiceOfTheUserIsOnTheScreenAtOnce() throws Exception {
        Projector p = new Projector("small");
        p.chooses(Monitor.PACE, "5");
        p.run(7_000);
        assertThat(p.card()).containsEntry(CoreProtocol.KEY_PLACE, "tr");
        p.pass(1_000);
        p.chooses(Monitor.PLACE, "bl");
        assertThat(p.card()).containsEntry(CoreProtocol.KEY_PLACE, "bl");
        assertThat(p.lines()).hasSize(3);
        p.pass(1_000);
        p.chooses(Monitor.ROW, "full");
        assertThat(p.lines()).contains("Peak in 5 min: 20%, core 20%, 61 \u00b0C");
    }

    @Test void aWordAboutAnotherModuleIsNotForThisOne() throws Exception {
        Projector p = new Projector("small");
        p.run(3_000);
        p.calls.clear();
        p.monitor.event(CoreProtocol.EV_FEATURE, "org.lumen.module.waveform/waveform=on");
        p.monitor.event(CoreProtocol.EV_SOURCE, "hdmi1");
        assertThat(p.calls).isEmpty();
    }

    /** One card at a time, the newest: a user who turns on another one has to read where this one is. */
    @Test void behindTheCardOfAnotherModuleItWaitsAndSaysSo() throws Exception {
        Projector p = new Projector("small");
        p.run(3_000);
        p.other(SHOW, new HashMap<>(Map.of(CoreProtocol.KEY_TITLE, "Waveform")));
        p.run(4_000);
        assertThat(p.store).containsEntry("note.system_monitor", "The card of another add-on is on the screen. This one comes back when that one is closed");
        p.calls.clear();
        p.run(20_000);
        assertThat(p.count(LOAD)).isEqualTo(0);
        p.other("overlay.hide", new HashMap<>());
        p.run(3_000);
        assertThat(p.title()).isEqualTo("Nothing is short");
        assertThat(p.store).doesNotContainKey("note.system_monitor");
    }

    // ------------------------------------------------------------------ Core
    @Test void anOlderLumenCoreIsAskedOnceAndTheRowSaysWhatIsNeeded() throws Exception {
        Projector p = new Projector("full");
        p.caps.remove(CoreProtocol.CAP_SYSTEM);
        p.run(20_000);
        assertThat(p.count(LOAD)).isEqualTo(1);
        assertThat(p.cards).isEmpty();
        assertThat(p.store).containsEntry("note.system_monitor", "Needs a newer Lumen OS. Look for the update of Lumen Core in Lumen Store");
        p.monitor.end();
        assertThat(p.store).doesNotContainKey("note.system_monitor");
    }

    @Test void aCoreThatStartsIsAskedAgain() throws Exception {
        Projector p = new Projector("small");
        p.answers = false;
        p.run(5_000);
        p.answers = true;
        p.run(3_000);
        assertThat(p.title()).isEqualTo("Nothing is short");
    }

    /** On a projector whose kernel gives an app only its memory, the card has that and no empty line. */
    @Test void aProjectorThatSaysLittleGetsAShortCard() throws Exception {
        Projector p = new Projector("full");
        p.caps.put(CoreProtocol.CAP_SYSTEM, new org.lumen.core.SystemCap(new org.lumen.sensors.SystemLoad(path -> {
            if (path.equals("/proc/meminfo")) return "MemTotal: 2048000 kB\nMemAvailable: 1024000 kB\n";
            throw new java.io.IOException("Permission denied");
        }, () -> p.now), path -> "", p, () -> p.now));
        p.run(12_000);
        assertThat(p.lines()).containsExactly("Memory: 1000 MB, free 1000", "Largest: Lumen Play 512 MB, Lampa 310 MB").inOrder();
        p.calls.clear();
        p.run(20_000);
        assertThat(p.count(LOAD)).isEqualTo(10);
    }

    // ------------------------------------------------------------------ the rows
    @Test void itIsOffUntilTheUserWantsItAndAKeyGoesThroughTheLooks() throws Exception {
        Projector p = new Projector("off");
        ModuleRows.Row row = p.declared.row(Monitor.ROW);
        assertThat(row.on(row.value(null))).isFalse();
        assertThat(row.runs()).isTrue();
        assertThat(row.pinnable(ModuleRows.Pin.QUICK)).isTrue();
        assertThat(row.pinnable(ModuleRows.Pin.KEYS)).isTrue();
        assertThat(new String[] {p.rows.step(Projector.PKG, row), p.rows.step(Projector.PKG, row), p.rows.step(Projector.PKG, row)}).asList().containsExactly("small", "full", "off").inOrder();
        for (String id : new String[] {Monitor.ROW, Monitor.PLACE, Monitor.PACE}) assertThat(p.declared.row(id).beside()).containsExactly("settings.advanced");
        assertThat(p.declared.row(Monitor.PLACE).byDefault()).isEqualTo("tr");
        assertThat(p.declared.row(Monitor.PACE).byDefault()).isEqualTo("2");
    }
}
