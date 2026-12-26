// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.hdr;

import static com.google.common.truth.Truth.assertThat;
import static com.google.common.truth.Truth.assertWithMessage;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.net.ConnectException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.lumen.module.hdr.LegacyRootLoader.Reason;
import org.lumen.module.hdr.LegacyRootLoader.Step;

/**
 * The way into the kernel of an image without Lumen Core's loader: over the adbd of the unit itself, as root for a moment. A unit that the test plays has everything that it is asked and told in its
 * order: nothing happens as root on a unit that is not proven, and adbd is no root afterwards if it was none before.
 */
class LegacyRootLoaderTest {
    private static final String APP = "/data/user/0/org.lumen.module.hdr", FILES = APP + "/files", GUARD_SHA = "f".repeat(64);
    private static final Support.Table TABLE = Units.table();

    /** A unit seen through adbd. */
    private static final class Unit implements LegacyRootLoader.Adb {
        final List<String> log = new ArrayList<>();
        boolean root, givesRoot = true, driversNeedRoot, loaded;
        String facts = Units.SHELL, answerToRoot = "restarting adbd as root\n";

        @Override public LegacyRootLoader.Conn open() {
            log.add("open " + (root ? "root" : "shell"));
            return new LegacyRootLoader.Conn() {
                @Override public String shell(String cmd) {
                    if (cmd.equals(TABLE.probe)) {
                        log.add("probe");
                        String now = facts.replace("uid=2000", root ? "uid=0" : "uid=2000").replace("loaded=0", loaded ? "loaded=1" : "loaded=0");
                        return driversNeedRoot && !root ? Units.withoutDrivers(now) : now;
                    }
                    if (cmd.equals("id -u")) return root ? "0\n" : "2000\n";
                    if (cmd.contains("LHDR_STAGED")) {
                        log.add("stage");
                        return root ? "LHDR_STAGED\n" : "cp: Permission denied\n";
                    }
                    if (cmd.contains("LHDR_GUARD_OK")) {
                        log.add("guard");
                        return root ? "LHDR_GUARD_OK 4242\n" : "LHDR_GUARD_FAILED\n";
                    }
                    if (cmd.equals(LegacyRootLoader.OFF_COMMAND)) {
                        log.add("off");
                        if (root) loaded = false;
                        return loaded ? "LHDR_STILL\n" : "LHDR_OFF\n";
                    }
                    throw new AssertionError("nobody knows " + cmd);
                }

                @Override public String service(String name) {
                    log.add(name);
                    if (name.equals("root:") && !givesRoot) return answerToRoot;
                    root = name.equals("root:");
                    return root ? answerToRoot : "restarting adbd as non root\n";
                }

                @Override public void close() { }
            };
        }
    }

    private final Unit unit = new Unit();
    private final LegacyRootLoader loader = loader(unit);

    private static LegacyRootLoader loader(LegacyRootLoader.Adb adb) { return new LegacyRootLoader(TABLE, adb, ms -> { }, FILES, APP); }

    private LegacyRootLoader.Failure fails(LegacyRootLoader l) {
        return assertThrows(LegacyRootLoader.Failure.class, () -> l.start(GUARD_SHA, s -> { }));
    }

    @Test void aProvenUnitGetsTheGuardAndAdbdIsNoRootAfterwards() throws Exception {
        List<Step> steps = new ArrayList<>();
        loader.start(GUARD_SHA, steps::add);
        assertThat(steps).containsExactly(Step.CONNECT, Step.CHECK, Step.ROOT, Step.STAGE, Step.GUARD, Step.UNROOT, Step.DONE).inOrder();
        assertThat(unit.log).containsExactly("open shell", "probe", "root:", "open root", "stage", "guard", "unroot:").inOrder();
        assertThat(unit.root).isFalse();
    }

    @Test void anotherModelIsLeftBeforeAnythingRunsAsRoot() {
        unit.facts = Units.SHELL.replace("M0001", "M0009");
        assertThat(fails(loader).reason).isEqualTo(Reason.UNSUPPORTED);
        assertThat(unit.log).containsExactly("open shell", "probe").inOrder();
    }

    @Test void driversThatOnlyRootReadsAreCheckedAgainAsRoot() throws Exception {
        unit.driversNeedRoot = true;
        loader.start(GUARD_SHA, s -> { });
        assertThat(unit.log).containsExactly("open shell", "probe", "root:", "open root", "probe", "stage", "guard", "unroot:").inOrder();
    }

    @Test void otherDriversThatOnlyRootSeesStopItThere() {
        unit.driversNeedRoot = true;
        unit.facts = Units.SHELL.replace(Units.XC, "0".repeat(64));
        assertThat(fails(loader).reason).isEqualTo(Reason.UNSUPPORTED);
        assertThat(unit.log).containsNoneOf("stage", "guard");
    }

    @Test void aRefusalOfRootHasTheWordsOfAdbd() {
        unit.givesRoot = false;
        unit.answerToRoot = "root access is disabled by system setting - enable in settings -> development options\n";
        LegacyRootLoader.Failure f = fails(loader);
        assertThat(f.reason).isEqualTo(Reason.ROOT_REFUSED);
        assertThat(f.detail).contains("development options");
        assertThat(unit.log).doesNotContain("stage");
    }

    @Test void anAdbdThatComesBackWithoutRootIsARefusalToo() {
        unit.givesRoot = false;
        unit.answerToRoot = "";
        assertThat(fails(loader).reason).isEqualTo(Reason.ROOT_REFUSED);
        assertThat(unit.log).doesNotContain("stage");
    }

    @Test void anAdbdThatIsRootAlreadyStaysSo() throws Exception {
        unit.root = true;
        loader.start(GUARD_SHA, s -> { });
        assertThat(unit.log).contains("guard");
        assertThat(unit.log).containsNoneOf("root:", "unroot:");
        assertThat(unit.root).isTrue();
    }

    @Test void offWithoutAGuardUnloadsTheModule() throws Exception {
        unit.loaded = true;
        loader.offDirect(s -> { });
        assertThat(unit.log).containsExactly("open shell", "probe", "root:", "open root", "off", "unroot:").inOrder();
        assertThat(unit.loaded).isFalse();
        assertThat(unit.root).isFalse();
    }

    @Test void offWithNothingLoadedNeedsNoRoot() throws Exception {
        loader.offDirect(s -> { });
        assertThat(unit.log).containsExactly("open shell", "probe").inOrder();
    }

    @Test void theUserIsToldWhatIsMissing() {
        assertThat(fails(loader(() -> { throw new ConnectException("refused"); })).reason).isEqualTo(Reason.NO_ADB);
        assertThat(fails(loader(() -> { throw new AdbClient.AuthRefused("x"); })).reason).isEqualTo(Reason.AUTH);
    }

    /** What the shell of root is given for the guard: the files of the app, the hashes that both must have, and the drivers that the guard asks for again. */
    @Test void theGuardIsCopiedCheckedAndStartedByItself() {
        Support.Row row = TABLE.rows[0];
        String stage = loader.stageCommand(row, GUARD_SHA), guard = loader.guardCommand(row);
        assertThat(stage).contains("cp '" + FILES + "/lumen_hdr_test.ko' $D/lumen_hdr.ko");
        assertThat(stage).contains(row.assetSha + " ]");
        assertThat(stage).contains(GUARD_SHA + " ]");
        assertWithMessage("only a guard of this app is ended").that(stage).contains("grep -q lumen_hdr_guard.sh; then kill $p");
        assertThat(guard).contains("exec setsid sh $D/lumen_hdr_guard.sh '" + FILES + "' '" + APP + "' " + row.assetSha + " '" + row.kernel + "' " + row.drivers());
        assertWithMessage("it lives on when adbd starts again").that(guard).contains("</dev/null >/dev/null 2>&1 &");
    }

    /** Paths and hashes go into a command of root. */
    @ParameterizedTest @ValueSource(strings = {"/data/user/0/x'; reboot", "/data/$(id)", "relative"})
    void aPathWithSignsOfTheShellIsRefused(String path) {
        assertThrows(IllegalArgumentException.class, () -> new LegacyRootLoader(TABLE, unit, ms -> { }, path, APP));
        assertThrows(IllegalArgumentException.class, () -> new LegacyRootLoader(TABLE, unit, ms -> { }, FILES, path));
    }

    @Test void aHashInAnotherFormIsRefused() { assertThrows(IllegalArgumentException.class, () -> loader.stageCommand(TABLE.rows[0], "abc")); }
}
