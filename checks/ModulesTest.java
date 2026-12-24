// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0

import java.io.File;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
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

import org.lumen.control.vcontrol.Json;
import org.lumen.moduleapi.CoreProtocol;
import org.lumen.moduleapi.ModuleRows;

/**
 * Every module of the repository (apps/modules/ID and the template): its rows and places can be read, each text that they
 * name is there in English and Russian, a screen of the menu is guarded by MODULE_HOST so that only the menu opens it, a
 * module that runs has its service, and what it brings for the Store has the form that the Store and the website take.
 */
public final class ModulesTest {
    private static int checks, bad;
    private static File root;

    private static void ok(File m, String what, boolean good) {
        checks++;
        if (good) return;
        bad++;
        System.out.println("FAIL " + m.getName() + ": " + what);
    }

    private static String read(File f) throws Exception { return new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8); }

    public static void main(String[] a) throws Exception {
        root = new File(a[0]);
        List<File> modules = new ArrayList<>(Arrays.asList(new File(root, "apps/modules").listFiles(File::isDirectory)));
        modules.sort(null);
        modules.add(new File(root, "template/module"));
        Set<String> packages = new HashSet<>();
        for (File m : modules) module(m, packages);
        System.out.println((bad == 0 ? "ok   " : "FAIL ") + "ModulesTest: " + modules.size() + " modules, " + checks + " checks, " + bad + " failed");
        System.exit(bad == 0 ? 0 : 1);
    }

    private static void module(File m, Set<String> packages) throws Exception {
        for (String f : new String[] {"app.layers", "AndroidManifest.xml", "assets/" + CoreProtocol.ROWS_ASSET}) {
            boolean there = new File(m, f).isFile();
            ok(m, "it has no " + f, there);
            if (!there) return;
        }
        ok(m, "its folder is lower case words with -", m.getName().matches("[a-z0-9]+(-[a-z0-9]+)*"));
        String manifest = read(new File(m, "AndroidManifest.xml"));
        Matcher p = Pattern.compile("package=\"([^\"]+)\"").matcher(manifest);
        String pkg = p.find() ? p.group(1) : "";
        ok(m, "its package " + pkg + " is org.lumen.module.<name>", pkg.matches("org\\.lumen\\.module\\.[a-z0-9]+"));
        ok(m, "another module has the package " + pkg, packages.add(pkg));
        ok(m, "the manifest has a versionCode and a versionName", manifest.contains("android:versionCode=\"") && manifest.contains("android:versionName=\""));
        ok(m, "the manifest asks for " + CoreProtocol.PERMISSION, manifest.contains("android:name=\"" + CoreProtocol.PERMISSION + "\""));
        rows(m, manifest, pkg);
        store(m);
        for (File f : files(m)) {
            if (f.getName().endsWith(".java")) ok(m, f.getName() + " says its licence in the first lines (SPDX-License-Identifier)",
                    Pattern.compile("\\A(.*\n){0,4}.*SPDX-License-Identifier: \\S+").matcher(read(f)).find());
        }
    }

    // ------------------------------------------------------------------ the menu
    private static void rows(File m, String manifest, String pkg) throws Exception {
        ModuleRows r;
        try {
            File places = new File(m, "assets/lumen_module/places.tsv");
            String rows = read(new File(m, "assets/" + CoreProtocol.ROWS_ASSET));
            r = places.isFile() ? ModuleRows.parse(rows, read(places)) : ModuleRows.parse(rows);
        } catch (ModuleRows.Bad e) {
            ok(m, "rows.tsv or places.tsv: " + e.getMessage(), false);
            return;
        }
        ok(m, "it has no row for the menu", !r.rows().isEmpty());
        // only the projector app may start what runs and open what the menu opens
        if (r.runs()) ok(m, "a row with run needs a service for " + CoreProtocol.ACTION_RUN + " guarded by " + CoreProtocol.HOST_PERMISSION,
                manifest.contains("android:name=\"" + CoreProtocol.ACTION_RUN + "\"") && manifest.contains("android:permission=\"" + CoreProtocol.HOST_PERMISSION + "\""));
        Map<String, String> en = texts(m, "values"), ru = texts(m, "values-ru");
        for (ModuleRows.Row row : r.rows()) {
            List<String> texts = new ArrayList<>(row.options.values());
            texts.add(row.title);
            if (row.summary() != null) texts.add(row.summary());
            for (String t : texts) {
                ok(m, "row " + row.id + ": no English text " + t, en.containsKey(t));
                // a text may stand for a shared one, which has its translations
                ok(m, "row " + row.id + ": no Russian text " + t, ru.containsKey(t) || ru.containsKey(en.getOrDefault(t, "").replaceFirst("^@string/", "")));
            }
            if (row.kind != ModuleRows.Kind.SCREEN) continue;
            String screen = row.activity(pkg);
            Matcher act = Pattern.compile("<activity[^>]*android:name=\"(?:" + Pattern.quote(screen) + "|" + Pattern.quote(screen.substring(Math.min(pkg.length(), screen.length())))
                    + ")\"[^>]*>").matcher(manifest);
            ok(m, "row " + row.id + ": the screen " + screen + " is in the manifest, guarded by " + CoreProtocol.HOST_PERMISSION,
                    act.find() && act.group().contains("android:permission=\"" + CoreProtocol.HOST_PERMISSION + "\""));
        }
    }

    /** The texts that the package gets in one values folder: its own, those of the shared modules and single files of its recipe. */
    private static Map<String, String> texts(File m, String values) throws Exception {
        List<File> from = new ArrayList<>(xml(new File(m, "res/" + values)));
        for (String line : read(new File(m, "app.layers")).split("\n")) {
            String[] f = line.trim().split("\\s+");
            if (f.length > 1 && f[0].equals("module")) from.addAll(xml(new File(root, "apps/core/" + f[1] + "/res/" + values)));
            if (f.length > 2 && f[0].equals("file") && f[2].startsWith("res/" + values + "/")) from.add(new File(root, f[1]));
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
    private static void store(File m) throws Exception {
        File png = new File(m, "store/art.png"), svg = new File(m, "store/art.svg"), about = new File(m, "store/about.json");
        ok(m, "store/art.png and store/art.svg, the drawing that it is made from, come together", png.isFile() == svg.isFile());
        if (png.isFile() && svg.isFile()) {
            byte[] data = Files.readAllBytes(png.toPath());
            ByteBuffer b = ByteBuffer.wrap(data);
            boolean is = data.length > 24 && b.getLong(0) == 0x89504e470d0a1a0aL;
            ok(m, "store/art.png is a PNG of 1152 x 384 and at most 256 KiB", is && b.getInt(16) == 1152 && b.getInt(20) == 384 && data.length <= 256 * 1024);
            String s = read(svg);
            ok(m, "store/art.svg begins with <svg", s.startsWith("<svg"));
            // one picture for every language: a text in it is at most the code of a signal (3D, HDR, 5.1)
            Matcher t = Pattern.compile("<text[^>]*>([^<]*)<").matcher(s);
            while (t.find()) ok(m, "store/art.svg has the word " + t.group(1), t.group(1).matches("[0-9A-Z.]{1,4}"));
        }
        if (about.isFile()) about(m, read(about));
    }

    /** store/about.json: one line and two to six features for the card on the website, in English and Russian at least. */
    private static void about(File m, String text) {
        try {
            Map<?, ?> all = (Map<?, ?>) Json.parse(text), line = (Map<?, ?>) all.get("tagline"), features = (Map<?, ?>) all.get("features");
            ok(m, "about.json has tagline and features and nothing else", all.keySet().equals(Set.of("tagline", "features")));
            ok(m, "about.json has the same languages in both, English and Russian among them", line.keySet().equals(features.keySet())
                    && line.keySet().containsAll(List.of("en", "ru")));
            Set<Integer> count = new HashSet<>();
            for (Object l : line.values()) plain(m, (String) l);
            for (Object f : features.values()) {
                List<?> rows = (List<?>) f;
                count.add(rows.size());
                for (Object x : rows) plain(m, (String) x);
            }
            ok(m, "about.json has two to six features, as many in each language", count.size() == 1 && count.iterator().next() >= 2 && count.iterator().next() <= 6);
        } catch (Json.BadJson | RuntimeException e) {
            ok(m, "about.json: " + e, false);
        }
    }

    private static void plain(File m, String text) {
        ok(m, "about.json is plain text without markup, semicolons, arrows and long dashes: " + text, !text.isBlank() && !Pattern.compile("[;<>*_`\u2013\u2014\u2190-\u21ff]").matcher(text).find());
    }
}
