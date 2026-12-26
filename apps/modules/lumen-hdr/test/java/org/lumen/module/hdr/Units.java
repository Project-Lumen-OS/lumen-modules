// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.hdr;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.lumen.modules.testkit.ModuleFiles;

/** What the tests of Lumen HDR share: the made-up table of test/fixtures and a unit of its one package, as the probe reads it. */
final class Units {
    static final String XC = "a".repeat(64), UTPA = "b".repeat(64), MIK = "c".repeat(64);
    /** A unit of the table's package; {@code uid} is the user that reads. */
    static final String SHELL = "model=M0001\nlumen=1.0.10-beta30\nkrel=5.15.0-test-g0123abcd\nmdis=0\ndrv_kdrv_xc=" + XC + "\ndrv_utpa2k=" + UTPA + "\ndrv_mik=" + MIK
            + "\nuid=2000\nloaded=0\n";

    private Units() {}

    static String fixture(String name) { return ModuleFiles.text("test/fixtures/" + name); }

    /** The made-up table (the real one is that of the vendor module, SupportRowsTest). */
    static Support.Table table() { return Support.load(fixture("support.rows")); }

    /** The same unit without what only root may read. */
    static String withoutDrivers(String unit) { return unit.replaceAll("drv_([a-z_0-9]+)=[0-9a-f]+", "drv_$1="); }
}
