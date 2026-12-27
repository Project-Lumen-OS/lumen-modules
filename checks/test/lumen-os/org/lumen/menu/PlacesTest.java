// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.menu;

import static com.google.common.truth.Truth.assertThat;
import static com.google.common.truth.Truth.assertWithMessage;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;
import org.lumen.modules.testkit.ModuleFiles;

/**
 * The rows of the modules in the menus of Lumen OS: each has its section on every model with a picture page, and stands beside the rows that its places.tsv names. places.txt has
 * the place of each row on each model, so a change of a menu or of a module shows there. The rule is the code of the menu itself (Beside, MenuSpec), and the menus are the finished ones of
 * every model, which the build of Lumen OS writes. With -Pupdate places.txt is written anew.
 */
class PlacesTest {
    private static final Path PLACES = ModuleFiles.tree("checks/places.txt");

    /** A row of a module: its section, and the rows that it wants to stand beside. */
    private record Row(String name, String section, List<String> anchors) {}

    private final List<Row> rows = new ArrayList<>();
    private final Map<String, MenuSpec> menus = new TreeMap<>();

    PlacesTest() throws IOException {
        for (File module : folders(ModuleFiles.tree("apps/modules").toFile())) rows.addAll(rows(module));
        for (File model : folders(new File(System.getProperty("lumen.menus")))) {
            MenuProfile menu = MenuProfile.parse(Files.readString(model.toPath().resolve("menu.json")));
            assertWithMessage(model.getName() + ": its menu can be read").that(menu.ok()).isTrue();
            menus.put(model.getName(), MenuSpec.of(menu));
        }
        assertThat(menus).isNotEmpty();
        assertThat(rows).isNotEmpty();
    }

    @Test void everyRowHasItsSectionOnEveryModel() {
        List<String> missing = new ArrayList<>();
        menus.forEach((model, menu) -> {
            // a projector whose picture nobody has read has no page for it, and no module for the picture either
            for (Row row : rows) if (!menu.hasSection(row.section) && !row.section.equals(MenuSpec.PICTURE)) missing.add(model + " has no section " + row.section + " for " + row.name);
        });
        assertThat(missing).isEmpty();
    }

    @Test void theMenuKnowsEveryRowThatAPlaceNames() {
        for (Row row : rows) if (row.anchors != null) for (String anchor : row.anchors) assertWithMessage(row.name + " beside " + anchor).that(FeatureId.known(anchor)).isNotNull();
    }

    @Test void everyRowStandsWherePlacesSays() throws IOException {
        Map<String, List<String>> places = new TreeMap<>();
        menus.forEach((model, menu) -> {
            for (Row row : rows) if (row.anchors != null) places.computeIfAbsent(row.name + "\t" + place(menu, row), k -> new ArrayList<>()).add(model);
        });
        StringBuilder now = new StringBuilder("# MODULE/ROW<TAB>where it stands<TAB>the models: every row with places, by the rule of the menu (PlacesTest). At run\n"
                + "# time the menu also needs the projector to show the row that it stands beside.\n");
        places.forEach((row, on) -> now.append(row).append('\t').append(String.join(" ", on)).append('\n'));
        if (Boolean.getBoolean("lumen.update")) Files.writeString(PLACES, now);
        assertWithMessage("the places are not those of places.txt. If the new ones are right: ./gradlew checkLumenOs -Pupdate, and commit the file")
                .that(now.toString().lines().toList()).containsExactlyElementsIn(Files.readAllLines(PLACES)).inOrder();
    }

    private static File[] folders(File folder) {
        File[] all = folder.listFiles(File::isDirectory);
        Arrays.sort(all);
        return all;
    }

    private static List<Row> rows(File module) throws IOException {
        Path said = module.toPath().resolve("assets/lumen_module"), places = said.resolve("places.tsv");
        Map<String, List<String>> beside = new LinkedHashMap<>();
        if (Files.isRegularFile(places)) for (String[] f : lines(places)) beside.put(f[1], Arrays.asList(f).subList(2, f.length));
        List<Row> out = new ArrayList<>();
        if (Files.isRegularFile(said.resolve("rows.tsv")))
            for (String[] f : lines(said.resolve("rows.tsv"))) if (f[0].equals("row")) out.add(new Row(module.getName() + "/" + f[2], f[1], beside.remove(f[2])));
        assertWithMessage(module.getName() + ": places without a row").that(beside).isEmpty();
        return out;
    }

    private static List<String[]> lines(Path file) throws IOException {
        List<String[]> out = new ArrayList<>();
        for (String line : Files.readAllLines(file)) {
            String said = line.replaceFirst("#.*", "").trim();
            if (!said.isEmpty()) out.add(said.split("[ \t]+"));
        }
        return out;
    }

    /** The first row it names that this model has, as the menu looks for it. */
    private static String place(MenuSpec spec, Row row) {
        for (String anchor : row.anchors) for (FeatureId f : FeatureId.ofKey(anchor)) {
            if (!spec.profile.has(f)) continue;
            for (FeatureId page : spec.pages.keySet()) if (spec.pageRowsOf(page).contains(f)) return "beside " + f.id + " (page " + page.id + ")";
            for (String section : spec.sections.keySet()) if (spec.rowsOf(section).contains(f)) return "beside " + f.id + " (section " + section + ")";
        }
        return "the end of " + row.section;
    }
}
