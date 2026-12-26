// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.menu;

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
import java.util.TreeSet;

/**
 * The rows of the modules in the menus of Lumen OS: each has its section on every model with a picture page, and stands beside the rows that its places.tsv names. places.txt has
 * the place of each row on each model, so a change of a menu or of a module shows there. The rule is the code of the menu itself (Beside, MenuSpec).
 *   PlacesTest MENUS MODULES PLACES [--update]     MENUS has <model>/menu.json, the finished menus that ./gradlew appReports of Lumen OS writes
 */
public final class PlacesTest {
    private static int failed;

    private static void fail(String what) {
        System.out.println("FAIL " + what);
        failed++;
    }

    /** A row of a module: its section, and the rows that it wants to stand beside. */
    private record Row(String name, String section, List<String> anchors) {}

    public static void main(String[] a) throws IOException {
        List<Row> rows = new ArrayList<>();
        for (File m : sorted(new File(a[1]))) rows.addAll(rows(m));
        Map<String, List<String>> places = new TreeMap<>();
        int models = 0;
        for (File model : sorted(new File(a[0]))) {
            MenuProfile menu = MenuProfile.parse(Files.readString(model.toPath().resolve("menu.json")));
            if (!menu.ok()) { fail(model.getName() + ": its menu cannot be read"); continue; }
            MenuSpec spec = MenuSpec.of(menu);
            models++;
            for (Row row : rows) {
                // a projector whose picture nobody has read has no page for it, and no module for the picture either
                if (!spec.hasSection(row.section) && !row.section.equals(MenuSpec.PICTURE)) fail(model.getName() + " has no section " + row.section + " for " + row.name);
                if (row.anchors != null) places.computeIfAbsent(row.name + "\t" + place(spec, row), k -> new ArrayList<>()).add(model.getName());
            }
        }
        if (models == 0 || places.isEmpty()) fail("no model in " + a[0] + " or no row with a place in " + a[1]);
        StringBuilder now = new StringBuilder("# MODULE/ROW<TAB>where it stands<TAB>the models: every row with places, by the rule of the menu (PlacesTest). At run\n"
                + "# time the menu also needs the projector to show the row that it stands beside.\n");
        places.forEach((row, on) -> now.append(row).append('\t').append(String.join(" ", on)).append('\n'));
        compare(Path.of(a[2]), now.toString(), a.length > 3);
        System.out.println("places: " + rows.size() + " rows on " + models + " models, " + failed + " failed");
        System.exit(failed == 0 ? 0 : 1);
    }

    private static File[] sorted(File folder) {
        File[] all = folder.listFiles(File::isDirectory);
        Arrays.sort(all);
        return all;
    }

    private static List<Row> rows(File module) throws IOException {
        Path said = module.toPath().resolve("assets/lumen_module"), places = said.resolve("places.tsv");
        Map<String, List<String>> beside = new LinkedHashMap<>();
        if (Files.isRegularFile(places)) for (String[] f : lines(places)) {
            beside.put(f[1], Arrays.asList(f).subList(2, f.length));
            for (String anchor : beside.get(f[1])) if (FeatureId.known(anchor) == null) fail(module.getName() + ": the menu knows no row " + anchor);
        }
        List<Row> out = new ArrayList<>();
        if (Files.isRegularFile(said.resolve("rows.tsv")))
            for (String[] f : lines(said.resolve("rows.tsv"))) if (f[0].equals("row")) out.add(new Row(module.getName() + "/" + f[2], f[1], beside.remove(f[2])));
        if (!beside.isEmpty()) fail(module.getName() + ": a place for " + beside.keySet() + ", and no such row");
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

    private static void compare(Path recorded, String now, boolean update) throws IOException {
        if (update) { Files.writeString(recorded, now); return; }
        String was = Files.isRegularFile(recorded) ? Files.readString(recorded) : "";
        if (was.equals(now)) return;
        TreeSet<String> old = new TreeSet<>(was.lines().toList()), fresh = new TreeSet<>(now.lines().toList());
        for (String line : old) if (!fresh.contains(line)) System.out.println("- " + line);
        for (String line : fresh) if (!old.contains(line)) System.out.println("+ " + line);
        fail("the places are not those of " + recorded.getFileName() + ". If the new ones are right: ./gradlew checkLumenOs -Pupdate, and commit the file");
    }
}
