// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.hdr;

import static com.google.common.truth.Truth.assertThat;
import static com.google.common.truth.Truth.assertWithMessage;
import static org.lumen.module.hdr.SupportRowsTest.VENDOR;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.lumen.core.KmodRows;
import org.lumen.modules.testkit.ModuleFiles;

/**
 * The rows by which Lumen Core loads the kernel module (assets/lumen_kmod/kmod.rows of vendors/xgimi/modules/lumen-hdr-mt9681), read by Core's own parser, against the code that asks Core for
 * it: Core sets the parameters after a load in the order of the row, so a curve has all its settings before it is switched on, and refuses one that the row does not name.
 */
class KmodRowsTest {
    private List<KmodRows.Row> rows;

    @BeforeEach void read() throws KmodRows.Bad { rows = KmodRows.parse(ModuleFiles.read(ModuleFiles.tree(VENDOR + "lumen_kmod/kmod.rows"))); }

    @Test void everyLevelSetsTheParametersOfTheRowInItsOrder() {
        List<String> set = List.copyOf(KmodLoader.params("200").keySet());
        assertThat(set.get(set.size() - 1)).isEqualTo("enable");
        for (String level : KmodLoader.LEVELS) assertWithMessage(level).that(KmodLoader.params(level).keySet()).containsExactlyElementsIn(set).inOrder();
        assertThat(rows).isNotEmpty();
        for (KmodRows.Row row : rows) assertWithMessage(row.name()).that(row.params()).containsExactlyElementsIn(set).inOrder();
    }

    @Test void everyRowIsThisModuleOnItsStageOfTheHub() {
        for (KmodRows.Row row : rows) {
            assertThat(row.name()).isEqualTo(KmodLoader.NAME);
            assertThat(row.api()).isEqualTo(1);
            assertThat(row.stages()).containsExactly("pq.tmo_lut:100");
        }
    }

    @Test void aBuiltModuleHasTheHashOfItsRow() throws Exception {
        for (KmodRows.Row row : rows) SupportRowsTest.hasTheHash(VENDOR + row.asset(), row.sha256());
    }
}
