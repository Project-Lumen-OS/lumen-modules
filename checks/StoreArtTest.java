// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.store;

import java.io.File;
import java.nio.file.Files;
import java.util.Arrays;

/** The picture of each module (store/art.png) by the Store's own rule, the one that decides on a projector whether it is drawn. */
public final class StoreArtTest {
    public static void main(String[] a) throws Exception {
        File[] modules = new File(a[0]).listFiles(File::isDirectory);
        Arrays.sort(modules);
        int bad = 0;
        for (File m : modules) {
            File png = new File(m, "store/art.png");
            if (!png.isFile()) continue;
            byte[] data = Files.readAllBytes(png.toPath());
            String why = data.length > Catalog.ART_MAX_BYTES ? data.length + " bytes" : Catalog.Art.png(data);
            System.out.println((why == null ? "ok   " : "FAIL ") + m.getName() + ": the Store draws its picture" + (why == null ? "" : ", " + why));
            if (why != null) bad++;
        }
        System.exit(bad == 0 ? 0 : 1);
    }
}
