// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.hdr;

import static com.google.common.truth.Truth.assertThat;
import static com.google.common.truth.Truth.assertWithMessage;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.lumen.module.hdr.Support.Verdict;
import org.lumen.modules.testkit.ModuleFiles;

/**
 * The table of the MT9681 projectors (assets/lumen_hdr/support.rows of vendors/xgimi/modules/lumen-hdr-mt9681), read by the module's own parser: the readings of the X50 Ultra on which the
 * kernel module ran live fit it, and so do the other models of that package of the stock. Other models, kernels and drivers do not: there the module would write into memory that it does not know.
 */
class SupportRowsTest {
    static final String VENDOR = "vendors/xgimi/modules/lumen-hdr-mt9681/assets/";
    /** What the probe read on an X50 Ultra with the stock v1.3.38 under Lumen OS. */
    private static final String X50 = "model=G0111\nlumen=1.0.10-beta27\nkrel=5.15.192-android14-11-gc245c06d4331-dirty\nmdis=0\n"
            + "drv_kdrv_xc=7c9d72baa62ce2acd1606a8ae458d2575ca8de61a7a947fddd9b395fbbc41ca4\n"
            + "drv_utpa2k=5ce28a2bade2cca16e72c296a8809ccb9b1253d5a5e2cd523f327eafe52f9833\n"
            + "drv_mik=89c8d9238f38e044de37e100bec7861bcbfdd571c037bdc36299c14e7e41eddc\nuid=2000\nloaded=0\n";

    private final Support.Table table = Support.load(ModuleFiles.read(ModuleFiles.tree(VENDOR + "lumen_hdr/" + Support.TABLE)));

    private Verdict verdict(String unit) { return Support.match(table, Support.parse(unit)).verdict; }

    @Test void theModelIsThePropertyOfTheVendor() {
        assertThat(table.modelProp).isEqualTo("ro.boot.xgimi.modelname");
        assertThat(table.probe).contains("getprop ro.boot.xgimi.modelname");
    }

    @Test void theX50UltraGetsTheModuleThatRanLiveOnIt() {
        Support.Match m = Support.match(table, Support.parse(X50));
        assertThat(m.verdict).isEqualTo(Verdict.OK);
        assertThat(m.row.asset).isEqualTo("lumen_hdr_k5.15.192.ko");
        assertThat(m.row.assetSha).isEqualTo("b7d62849d4d635c7257778acc8357b8ba6bf37b7c3dde2a58a3385289eef2a22");
    }

    /** One package of the stock for five models. The TITAN with their v1.3.44 have the same kernel release and the same drivers (kernel/prebuilt/README.md), so the one row fits them too. */
    @ParameterizedTest @ValueSource(strings = {"G0111", "G0100", "H0061", "H0062", "H0063"})
    void theModelsOfThatPackageAreSupported(String model) {
        assertThat(verdict(X50.replace("G0111", model))).isEqualTo(Verdict.OK);
        assertThat(table.rows).hasLength(1);
    }

    @ParameterizedTest @ValueSource(strings = {"G0082", "G0155", "G0170", "G0130", "G0058", "KD11CN"})
    void theOthersAreNot(String model) { assertThat(verdict(X50.replace("G0111", model))).isEqualTo(Verdict.MODEL); }

    @Test void neitherIsAnotherKernelOrAnotherDriver() {
        assertThat(verdict(X50.replace("gc245c06d4331", "g0000000000"))).isEqualTo(Verdict.KERNEL);
        assertThat(verdict(X50.replace("5ce28a2b", "00000000"))).isEqualTo(Verdict.DRIVER);
    }

    @Test void theGuardIsInThePackage() { assertThat(ModuleFiles.read(ModuleFiles.tree(VENDOR + "lumen_hdr/" + LegacyRootLoader.GUARD))).startsWith("#!/system/bin/sh"); }

    /** Nobody finds a built kernel module in the public repository: it is only in the released package. */
    @Test void aBuiltModuleHasTheHashOfItsRow() throws Exception {
        for (Support.Row row : table.rows) hasTheHash(VENDOR + "lumen_hdr/" + row.asset, row.assetSha);
    }

    static void hasTheHash(String path, String sha) throws Exception {
        Path ko = ModuleFiles.tree(path);
        assumeTrue(Files.isRegularFile(ko), path + " is not here: a built kernel module is only in the released package");
        assertWithMessage(path).that(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(ko)))).isEqualTo(sha);
    }
}
