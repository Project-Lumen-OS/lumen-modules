// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.hdr;

import static com.google.common.truth.Truth.assertThat;
import static com.google.common.truth.Truth.assertWithMessage;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.lumen.module.hdr.Support.Verdict;

/** The table that says where the kernel module may load: its grammar, strict to the last word, and what it answers a unit. */
class SupportTest {
    private static final String ROW = "row r M1 5.15.0 " + Units.XC + " " + Units.UTPA + " " + Units.MIK + " x.ko " + "d".repeat(64);
    private static final String PROP = "model_prop ro.x\n";

    private final Support.Table table = Units.table();

    private static Support.Match match(Support.Table t, String unit) { return Support.match(t, Support.parse(unit)); }

    private Verdict verdict(String unit) { return match(table, unit).verdict; }

    @Test void aTableIsAPropertyAndItsRows() {
        assertThat(table.modelProp).isEqualTo("ro.test.model");
        assertThat(table.probe).startsWith("echo model=$(getprop ro.test.model);");
        assertThat(table.rows).hasLength(1);
        Support.Row row = table.rows[0];
        assertThat(row.id).isEqualTo("test-v1");
        assertThat(row.codes).asList().containsExactly("M0001", "M0002").inOrder();
        assertThat(row.kernel).isEqualTo("5.15.0-test-g0123abcd");
        assertThat(row.drivers()).isEqualTo(Units.XC + "," + Units.UTPA + "," + Units.MIK);
        assertThat(row.asset).isEqualTo("lumen_hdr_test.ko");
        assertThat(row.assetSha).isEqualTo("d".repeat(64));
    }

    @Test void commentsAndEmptyLinesAreNothing() { assertThat(Support.load("# c\n\n" + PROP + "  \n" + ROW + "\n").rows).hasLength(1); }

    private static void refused(String what, String table) {
        assertThrows(IllegalArgumentException.class, () -> Support.load(table), what);
    }

    @Test void aTableThatIsNotWholeIsRefused() {
        refused("no property", ROW + "\n");
        refused("no row", PROP);
        refused("two properties", PROP + "model_prop ro.y\n" + ROW);
        refused("a line that nobody knows", PROP + ROW + "\nload everything\n");
        refused("a field is missing", PROP + ROW.replace(" x.ko", ""));
        refused("a field too many", PROP + ROW + " extra");
    }

    @Test void aFieldInAnotherFormIsRefused() {
        refused("a short driver hash", PROP + ROW.replace(Units.UTPA, "bbbb"));
        refused("a module hash in capitals", PROP + ROW.replace("d".repeat(64), "D".repeat(64)));
        refused("a module that is no .ko", PROP + ROW.replace("x.ko", "x.sh"));
        refused("no model", PROP + ROW.replace(" M1 ", " , "));
    }

    /** The words of the table go into a command of the shell. */
    @Test void aWordWithSignsOfTheShellIsRefused() {
        refused("the kernel release", PROP + ROW.replace(" 5.15.0 ", " 5.15.0;id "));
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> Support.load("model_prop ro.x;reboot\n" + ROW));
        assertWithMessage("the line is named").that(e).hasMessageThat().startsWith("line 1: model_prop");
        assertThrows(IllegalArgumentException.class, () -> Support.probe("ro.x$(id)"));
    }

    @ParameterizedTest @ValueSource(strings = {"M0001", "M0002"})
    void everyModelOfTheRowIsSupported(String model) {
        Support.Match m = match(table, Units.SHELL.replace("M0001", model));
        assertThat(m.verdict).isEqualTo(Verdict.OK);
        assertThat(m.row.asset).isEqualTo("lumen_hdr_test.ko");
    }

    @ParameterizedTest @CsvSource({"M0001,M0009,MODEL", "g0123abcd,g0000000,KERNEL", "drv_kdrv_xc=a,drv_kdrv_xc=0,DRIVER", "drv_utpa2k=b,drv_utpa2k=0,DRIVER",
            "drv_mik=c,drv_mik=0,DRIVER", "mdis=0,mdis=1,MODULES_DISABLED"})
    void aUnitThatDiffersIsNotAndTheReasonIsTold(String is, String would, Verdict why) { assertThat(verdict(Units.SHELL.replace(is, would))).isEqualTo(why); }

    /** Without root the drivers of some units cannot be read: then the row is a promise that root has to check. */
    @Test void driversThatOnlyRootReadsAreAskedForAgainAsRoot() {
        Support.Match m = match(table, Units.withoutDrivers(Units.SHELL));
        assertThat(m.verdict).isEqualTo(Verdict.NEED_ROOT);
        assertThat(m.row).isNotNull();
        assertWithMessage("root cannot read them either").that(verdict(Units.withoutDrivers(Units.SHELL).replace("uid=2000", "uid=0"))).isEqualTo(Verdict.DRIVER);
    }

    @Test void aUnitThatSaysNothingIsAnotherModel() { assertThat(verdict("")).isEqualTo(Verdict.MODEL); }

    @Test void ofSeveralRowsTheOneThatFitsCounts() {
        Support.Table two = Support.load(PROP + ROW.replace(" M1 ", " M0009 ") + "\n"
                + ROW.replace("row r ", "row r2 ").replace(" M1 ", " M0001 ").replace("5.15.0", "5.15.0-test-g0123abcd"));
        Support.Match second = match(two, Units.SHELL);
        assertThat(second.verdict).isEqualTo(Verdict.OK);
        assertThat(second.row.id).isEqualTo("r2");
        Support.Match none = match(two, Units.SHELL.replace("g0123abcd", "g0000000"));
        assertWithMessage("the reason of the row that came furthest").that(none.verdict).isEqualTo(Verdict.KERNEL);
        assertThat(none.row).isNull();
    }

    @Test void aReportNamesModelVersionKernelAndDrivers() {
        assertThat(Support.parse(Units.SHELL).summary()).isEqualTo("model M0001, Lumen OS 1.0.10-beta30, kernel 5.15.0-test-g0123abcd, drivers aaaaaaaa/bbbbbbbb/cccccccc");
    }
}
