// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.modules.testkit;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The files of the module under test, of this repository and of Lumen OS, for the tests (docs/TESTING.md). A file that is broken on purpose (test/faults.txt) is given instead of the real one, so
 * that a test must see it: a test opens a file only with this class.
 */
public final class ModuleFiles {
    private static final Path ROOT = Path.of(System.getProperty("lumen.root"));
    private static final Path LUMEN_OS = Path.of(System.getProperty("lumen.os"));
    private static final String MODULE = System.getProperty("lumen.module");
    /** The planted fault, if there is one: the file in this repository and its broken copy. */
    private static final String[] BROKEN = System.getProperty("lumen.broken", "none=").split("=", 2);

    private ModuleFiles() { }

    /** A file of the module under test, such as {@code assets/lumen_module/rows.tsv}. */
    public static Path of(String name) { return tree(MODULE + "/" + name); }

    /** A file or a folder of this repository, else of Lumen OS. */
    public static Path tree(String name) {
        if (name.equals(BROKEN[0])) return Path.of(BROKEN[1]);
        Path own = ROOT.resolve(name);
        return Files.exists(own) ? own : LUMEN_OS.resolve(name);
    }

    /** A file of the finished package, where the recipe of the module puts it: {@code assets/web/js/lumen-pair.js} comes from a shared module. */
    public static Path inPackage(String name) { return (MODULE + "/" + name).equals(BROKEN[0]) ? Path.of(BROKEN[1]) : Path.of(System.getProperty("lumen.tree"), name); }

    /** The text of a file of the module under test. */
    public static String text(String name) { return read(of(name)); }

    public static String read(Path file) {
        try {
            return Files.readString(file);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** The texts of one file of strings of the module, such as {@code res/values-ru/strings.xml}, by their names, as they are written in it. */
    public static Map<String, String> strings(String name) {
        Map<String, String> out = new LinkedHashMap<>();
        Matcher m = Pattern.compile("<string name=\"([^\"]+)\"[^>]*>(.*?)</string>", Pattern.DOTALL).matcher(text(name));
        while (m.find()) out.put(m.group(1), m.group(2));
        return out;
    }
}
