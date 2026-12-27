// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.store;

import static com.google.common.truth.Truth.assertThat;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.stream.Stream;

import org.junit.jupiter.api.Named;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.lumen.modules.testkit.ModuleFiles;

/** The picture of each module (store/art.png) by the Store's own rule, the one that decides on a projector whether it is drawn. */
class StoreArtTest {
    static Stream<Named<File>> pictures() {
        return Arrays.stream(ModuleFiles.tree("apps/modules").toFile().listFiles(File::isDirectory)).sorted()
                .map(module -> Named.of(module.getName(), new File(module, "store/art.png"))).filter(art -> art.getPayload().isFile());
    }

    @ParameterizedTest @MethodSource("pictures")
    void theStoreDrawsIt(File art) throws IOException {
        byte[] data = Files.readAllBytes(art.toPath());
        assertThat(data.length).isAtMost(Catalog.ART_MAX_BYTES);
        assertThat(Catalog.Art.png(data)).isNull();
    }
}
