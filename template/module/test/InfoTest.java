// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.example;

/** Host test of the example module's rule (sh template/module/test/run.sh). */
public final class InfoTest {
    private static int bad;

    private static void check(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) bad++;
    }

    public static void main(String[] a) {
        String[] l = Info.lines("XGIMI Z9X", "1.0.10", 9);
        check(l.length == 3, "three lines for a Core that answers");
        check(l[0].equals("Model: XGIMI Z9X"), "the model line");
        check(l[1].equals("Lumen OS: 1.0.10"), "the version line");
        check(l[2].equals("Lumen Core API: 9"), "the API line");
        check(Info.lines(null, "", 1)[0].equals("Model: ?"), "an unknown model is a question mark");
        check(Info.lines("m", "v", 0).length == 1, "a Core below MIN_CORE: one line that says so");
        if (bad > 0) {
            System.out.println(bad + " failed");
            System.exit(1);
        }
        System.out.println("example module: all passed");
    }
}
