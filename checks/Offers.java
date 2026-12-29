// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.store;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Catalogs that nobody has signed yet, read by the classes of Lumen Store itself: one that it would refuse is red here, and OFFERS gets what the Store shows on each image that
 * is out, for Lumen Core and for somebody who has none of the modules. A row is empty where the Store does not show the module at all. ./gradlew storeDraft runs it (StoreCatalog.kt).
 *   Offers KEY IMAGES OFFERS CATALOG...     IMAGES: model, version, its number, the level and the version code of its Lumen Core, one image a line
 */
public final class Offers {
    private Offers() {}

    public static void main(String[] a) throws IOException {
        List<String> images = Files.readAllLines(Path.of(a[1])), offers = new ArrayList<>();
        offers.add("# catalog\tmodel\timage\tlevel of its Core\tmodule\twhat the Store shows");
        int bad = 0;
        for (int k = 3; k < a.length; k++) {
            Path file = Path.of(a[k]);
            try {
                Catalog c = Catalog.parse(Files.readString(file), a[0]);
                System.out.println("The Store reads " + file.getParent().getFileName() + ": serial " + c.serial + ", " + c.modules.size() + " entries");
                for (String line : images) offers(file.getParent().getFileName().toString(), c, line.split("\t"), a[0], offers);
            } catch (Catalog.Bad e) {
                System.out.println("FAIL the Store refuses " + file + ": " + e.getMessage());
                bad++;
            }
        }
        Files.write(Path.of(a[2]), offers);
        System.exit(bad == 0 ? 0 : 1);
    }

    private static void offers(String catalog, Catalog c, String[] image, String key, List<String> out) {
        Access.Unit unit = new Access.Unit(image[0], Long.parseLong(image[2]), Integer.parseInt(image[3]), Set.of(), true);
        List<Access.Offer> all = new ArrayList<>();
        for (Catalog.Module m : c.modules) {
            // the Core of the image itself has the key of the image
            String signer = m.builds.stream().filter(b -> b.models.contains(image[0])).map(b -> b.signer).findFirst().orElse("");
            all.add(Access.decide(m, unit, m.kind == Catalog.Kind.CORE ? new Access.Installed(true, Long.parseLong(image[4]), Set.of(signer), true) : Access.ABSENT, key));
        }
        for (Access.Offer o : Access.coreFirst(all, unit, null)) {
            if (o.module.kind == Catalog.Kind.APP) continue;
            // two entries are a Lumen Core, and a projector has one of them
            if (o.module.kind == Catalog.Kind.CORE && o.module.builds.stream().noneMatch(b -> b.models.contains(image[0]))) continue;
            out.add(String.join("\t", catalog, image[0], image[1], image[3], o.module.id, o.state == Access.State.HIDDEN ? "" : o.build == null ? "" + o.state : o.state + " " + o.build.versionName));
        }
    }
}
