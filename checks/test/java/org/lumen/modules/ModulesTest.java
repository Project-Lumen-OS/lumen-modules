// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.modules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.Gson;
import java.io.File;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Named;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.lumen.moduleapi.CoreProtocol;
import org.lumen.moduleapi.ModuleRows;
import org.lumen.modules.testkit.ModuleFiles;

/**
 * Every module of the repository (apps/modules/ID and the template): its rows and places can be read, each text that they
 * name is there in English and Russian, a screen of the menu is guarded by MODULE_HOST so that only the menu opens it, a
 * module that runs has its service, and what it brings for the Store has the form that the Store and the website take.
 * A red test names all that the menu or the Store would refuse of its module.
 */
public final class ModulesTest {
    private static final File ROOT = ModuleFiles.tree("").toFile();

    static List<File> modules() {
        List<File> all = new ArrayList<>(Arrays.asList(new File(ROOT, "apps/modules").listFiles(File::isDirectory)));
        all.sort(null);
        all.add(new File(ROOT, "template/module"));
        return all;
    }

    static Stream<Named<File>> named() { return modules().stream().map(m -> Named.of(m.getName(), m)); }

    /** What is wrong with one module. */
    private static final class Faults {
        private final List<String> all = new ArrayList<>();

        void unless(boolean good, String what) { if (!good) all.add(what); }

        void none(File m) { assertEquals("", String.join("\n", all), m.getName()); }
    }

    private static String read(File f) { return ModuleFiles.read(f.toPath()); }

    private static String manifest(File m) { return read(new File(m, "AndroidManifest.xml")); }

    private static String packageOf(File m) {
        Matcher p = Pattern.compile("package=\"([^\"]+)\"").matcher(manifest(m));
        return p.find() ? p.group(1) : "";
    }

    @ParameterizedTest(name = "{0}") @MethodSource("named")
    void hasWhatEveryModuleHas(File m) {
        Faults f = new Faults();
        for (String n : new String[] {"app.layers", "AndroidManifest.xml", "assets/" + CoreProtocol.ROWS_ASSET}) f.unless(new File(m, n).isFile(), "it has no " + n);
        f.unless(m.getName().matches("[a-z0-9]+(-[a-z0-9]+)*"), "its folder is not lower case words with -");
        f.none(m);
    }

    @ParameterizedTest(name = "{0}") @MethodSource("named")
    void theManifestSaysWhoItIs(File m) {
        Faults f = new Faults();
        String manifest = manifest(m), pkg = packageOf(m);
        f.unless(pkg.matches("org\\.lumen\\.module\\.[a-z0-9]+"), "its package " + pkg + " is not org.lumen.module.<name>");
        f.unless(manifest.contains("android:versionCode=\"") && manifest.contains("android:versionName=\""), "the manifest has no versionCode or no versionName");
        f.unless(manifest.contains("android:name=\"" + CoreProtocol.PERMISSION + "\""), "the manifest does not ask for " + CoreProtocol.PERMISSION);
        f.none(m);
    }

    @Test void noTwoModulesHaveOnePackage() {
        Map<String, String> seen = new HashMap<>();
        for (File m : modules()) {
            String other = seen.put(packageOf(m), m.getName());
            assertEquals(null, other, m.getName() + " has the package of " + other);
        }
    }

    @ParameterizedTest(name = "{0}") @MethodSource("named")
    void everySourceSaysItsLicence(File m) {
        Faults f = new Faults();
        for (File j : files(m)) if (j.getName().endsWith(".java")) {
            f.unless(Pattern.compile("\\A(.*\n){0,4}.*SPDX-License-Identifier: \\S+").matcher(read(j)).find(), j.getName() + " does not say its licence in the first lines (SPDX-License-Identifier)");
        }
        f.none(m);
    }

    // ------------------------------------------------------------------ the menu
    @ParameterizedTest(name = "{0}") @MethodSource("named")
    void theMenuCanShowItsRows(File m) throws Exception {
        File places = new File(m, "assets/lumen_module/places.tsv");
        String rows = read(new File(m, "assets/" + CoreProtocol.ROWS_ASSET)), manifest = manifest(m), pkg = packageOf(m);
        ModuleRows r = places.isFile() ? ModuleRows.parse(rows, read(places)) : ModuleRows.parse(rows);
        Faults f = new Faults();
        f.unless(!r.rows().isEmpty(), "it has no row for the menu");
        // only the projector app may start what runs and open what the menu opens
        if (r.runs()) f.unless(manifest.contains("android:name=\"" + CoreProtocol.ACTION_RUN + "\"") && manifest.contains("android:permission=\"" + CoreProtocol.HOST_PERMISSION + "\""),
                "a row with run needs a service for " + CoreProtocol.ACTION_RUN + " guarded by " + CoreProtocol.HOST_PERMISSION);
        Map<String, String> en = texts(m, "values"), ru = texts(m, "values-ru");
        for (ModuleRows.Row row : r.rows()) {
            List<String> texts = new ArrayList<>(row.options.values());
            texts.add(row.title);
            if (row.summary() != null) texts.add(row.summary());
            for (String t : texts) {
                f.unless(en.containsKey(t), "row " + row.id + ": no English text " + t);
                // a text may stand for a shared one, which has its translations
                f.unless(ru.containsKey(t) || ru.containsKey(en.getOrDefault(t, "").replaceFirst("^@string/", "")), "row " + row.id + ": no Russian text " + t);
            }
            if (row.kind != ModuleRows.Kind.SCREEN) continue;
            String screen = row.activity(pkg);
            Matcher act = Pattern.compile("<activity[^>]*android:name=\"(?:" + Pattern.quote(screen) + "|" + Pattern.quote(screen.substring(Math.min(pkg.length(), screen.length())))
                    + ")\"[^>]*>").matcher(manifest);
            f.unless(act.find() && act.group().contains("android:permission=\"" + CoreProtocol.HOST_PERMISSION + "\""),
                    "row " + row.id + ": the screen " + screen + " is not in the manifest, guarded by " + CoreProtocol.HOST_PERMISSION);
        }
        f.none(m);
    }

    /** The texts that the package gets in one values folder: its own, those of the shared modules and single files of its recipe. */
    private static Map<String, String> texts(File m, String values) {
        List<File> from = new ArrayList<>(xml(new File(m, "res/" + values)));
        for (String line : read(new File(m, "app.layers")).split("\n")) {
            String[] f = line.trim().split("\\s+");
            if (f.length > 1 && f[0].equals("module")) from.addAll(xml(ModuleFiles.tree("apps/core/" + f[1] + "/res/" + values).toFile()));
            if (f[0].equals("take")) for (int i = 2; i < f.length; i++)
                if (f[i].startsWith("res/values*/")) from.add(ModuleFiles.tree("apps/core/" + f[1] + "/" + f[i].replace("values*", values)).toFile());
        }
        Map<String, String> out = new HashMap<>();
        for (File x : from) {
            Matcher t = Pattern.compile("<string name=\"([a-z0-9_]+)\"[^>]*>([^<]*)").matcher(read(x));
            while (t.find()) out.put(t.group(1), t.group(2));
        }
        return out;
    }

    private static List<File> xml(File dir) {
        File[] x = dir.listFiles((d, n) -> n.endsWith(".xml"));
        return x == null ? List.of() : Arrays.asList(x);
    }

    private static List<File> files(File dir) {
        List<File> out = new ArrayList<>();
        for (File f : dir.listFiles()) if (f.isDirectory()) out.addAll(files(f)); else out.add(f);
        return out;
    }

    // ------------------------------------------------------------------ the Store
    @ParameterizedTest(name = "{0}") @MethodSource("named")
    void theStoreCanDrawItsPicture(File m) throws Exception {
        File png = new File(m, "store/art.png"), svg = new File(m, "store/art.svg");
        Faults f = new Faults();
        f.unless(png.isFile() == svg.isFile(), "store/art.png and store/art.svg, the drawing that it is made from, do not come together");
        if (png.isFile() && svg.isFile()) {
            byte[] data = Files.readAllBytes(png.toPath());
            ByteBuffer b = ByteBuffer.wrap(data);
            boolean is = data.length > 24 && b.getLong(0) == 0x89504e470d0a1a0aL;
            f.unless(is && b.getInt(16) == 1152 && b.getInt(20) == 384 && data.length <= 256 * 1024, "store/art.png is no PNG of 1152 x 384 and at most 256 KiB");
            String s = read(svg);
            f.unless(s.startsWith("<svg"), "store/art.svg does not begin with <svg");
            // one picture for every language: a text in it is at most the code of a signal (3D, HDR, 5.1)
            Matcher t = Pattern.compile("<text[^>]*>([^<]*)<").matcher(s);
            while (t.find()) f.unless(t.group(1).matches("[0-9A-Z.]{1,4}"), "store/art.svg has the word " + t.group(1));
        }
        f.none(m);
    }

    /** store/about.json: one line and two to six features for the card on the website, in English and Russian at least. */
    @ParameterizedTest(name = "{0}") @MethodSource("named")
    void theWebsiteCanShowItsCard(File m) throws Exception {
        File about = new File(m, "store/about.json");
        if (!about.isFile()) return;
        Faults f = new Faults();
        Map<?, ?> all = new Gson().fromJson(read(about), Map.class);
        f.unless(all.keySet().equals(Set.of("tagline", "features")), "about.json has not tagline and features and nothing else");
        f.none(m);
        Map<?, ?> line = (Map<?, ?>) all.get("tagline"), features = (Map<?, ?>) all.get("features");
        f.unless(line.keySet().equals(features.keySet()) && line.keySet().containsAll(List.of("en", "ru")), "about.json has not the same languages in both, English and Russian among them");
        Set<Integer> count = new HashSet<>();
        for (Object l : line.values()) plain(f, (String) l);
        for (Object rows : features.values()) {
            count.add(((List<?>) rows).size());
            for (Object x : (List<?>) rows) plain(f, (String) x);
        }
        f.unless(count.size() == 1 && count.iterator().next() >= 2 && count.iterator().next() <= 6, "about.json has not two to six features, as many in each language");
        f.none(m);
    }

    private static void plain(Faults f, String text) {
        f.unless(!text.isBlank() && !Pattern.compile("[;<>*_`\u2013\u2014\u2190-\u21ff]").matcher(text).find(), "about.json has markup, a semicolon, an arrow or a long dash: " + text);
    }

    @Test void thereAreModules() { assertTrue(modules().size() > 10); }
}
