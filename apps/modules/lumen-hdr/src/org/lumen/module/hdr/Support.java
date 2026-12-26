// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.hdr;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Where the kernel module may load, as data: the table {@link #TABLE} under {@link #ASSET_DIR} (the vendor module of
 * the recipe gives it with the built kernel module, apps/modules/lumen-hdr/app.layers). One row per
 * kernel + vendor display driver set the kernel module was proven on live: the hub reads and writes the stock
 * PQ memory at fixed places of these driver builds, so another build is a new live proof first, then one row there.
 * <pre>
 * model_prop PROPERTY                 the property that holds the unit's model code (read by the probe)
 * row ID CODES KERNEL KDRV_XC UTPA2K MIK
 *     CODES   model codes, comma separated
 *     KERNEL  uname -r of the proven kernel
 *     KDRV_XC UTPA2K MIK  sha256 of the three vendor display driver modules
 * </pre>
 * Strict: an unknown line or a malformed field refuses the whole table (nothing loads from a half-read one).
 */
final class Support {
    static final String ASSET_DIR = "lumen_hdr/", TABLE = "support.rows";

    static final class Row {
        final String id;
        final String[] codes;
        final String kernel, kdrvXc, utpa2k, mik;

        Row(String id, String[] codes, String kernel, String kdrvXc, String utpa2k, String mik) {
            this.id = id;
            this.codes = codes;
            this.kernel = kernel;
            this.kdrvXc = kdrvXc;
            this.utpa2k = utpa2k;
            this.mik = mik;
        }
    }

    /** The table: the model property, the probe made from it, the rows. */
    static final class Table {
        final String modelProp, probe;
        final Row[] rows;

        Table(String modelProp, Row[] rows) {
            this.modelProp = modelProp;
            this.rows = rows;
            this.probe = probe(modelProp);
        }
    }

    private static final String SHA = "[0-9a-f]{64}";

    /** Parses the table text; IllegalArgumentException names the first bad line. */
    static Table load(String text) {
        String prop = null;
        List<Row> rows = new ArrayList<>();
        int n = 0;
        for (String raw : text.split("\n")) {
            n++;
            String l = raw.trim();
            if (l.isEmpty() || l.startsWith("#")) continue;
            String[] f = l.split("\\s+");
            if (f[0].equals("model_prop") && f.length == 2 && prop == null && f[1].matches("[a-z][a-z0-9_.]*")) {
                prop = f[1];
            } else if (f[0].equals("row") && f.length == 7 && f[1].matches("[A-Za-z0-9._-]+")
                    && f[2].matches("[A-Za-z0-9]+(,[A-Za-z0-9]+)*") && f[3].matches("[A-Za-z0-9._-]+")
                    && f[4].matches(SHA) && f[5].matches(SHA) && f[6].matches(SHA)) {
                rows.add(new Row(f[1], f[2].split(","), f[3], f[4], f[5], f[6]));
            } else {
                throw new IllegalArgumentException("line " + n + ": " + l);
            }
        }
        if (prop == null) throw new IllegalArgumentException("no model_prop");
        if (rows.isEmpty()) throw new IllegalArgumentException("no row");
        return new Table(prop, rows.toArray(new Row[0]));
    }

    /**
     * Why a unit is not supported (the first difference), or OK, in the order of the checks: a later verdict got further
     * through a row. Drivers that this app cannot read are drivers it cannot prove.
     */
    enum Verdict { MODEL, KERNEL, DRIVER, MODULES_DISABLED, OK }

    static final class Match {
        final Verdict verdict;
        final Row row;

        Match(Verdict verdict, Row row) {
            this.verdict = verdict;
            this.row = row;
        }
    }

    /** What the probe read on the unit (key=value lines of {@link #probe}). */
    static final class Facts {
        final Map<String, String> v = new LinkedHashMap<>();

        String get(String k) {
            String s = v.get(k);
            return s == null ? "" : s;
        }

        /** One line for the screen and for reports. */
        String summary() {
            return "model " + or(get("model")) + ", Lumen OS " + or(get("lumen")) + ", kernel " + or(get("krel"))
                    + ", drivers " + shortSha(get("drv_kdrv_xc")) + "/" + shortSha(get("drv_utpa2k")) + "/"
                    + shortSha(get("drv_mik"));
        }

        private static String or(String s) { return s.isEmpty() ? "?" : s; }

        private static String shortSha(String s) { return s.length() >= 8 ? s.substring(0, 8) : "?"; }
    }

    /** One shell command: everything the decision needs, key=value per line. */
    static String probe(String modelProp) {
        if (!modelProp.matches("[a-z][a-z0-9_.]*")) throw new IllegalArgumentException(modelProp);
        return "echo model=$(getprop " + modelProp + "); echo lumen=$(getprop ro.lumen.version);"
                + " echo krel=$(uname -r); echo mdis=$(cat /proc/sys/kernel/modules_disabled 2>/dev/null);"
                + " for f in kdrv_xc utpa2k mik; do echo drv_$f=$(sha256sum /vendor/lib/modules/$f.ko 2>/dev/null"
                + " | cut -d' ' -f1); done";
    }

    static Facts parse(String out) {
        Facts f = new Facts();
        for (String line : out.split("\n")) {
            String l = line.trim();
            int eq = l.indexOf('=');
            if (eq > 0 && l.substring(0, eq).matches("[a-z][a-z_0-9]*")) f.v.put(l.substring(0, eq), l.substring(eq + 1).trim());
        }
        return f;
    }

    /** The row the unit matches, else the verdict of the row it got furthest through, without a row. */
    static Match match(Table t, Facts f) {
        Verdict best = null;
        for (Row r : t.rows) {
            Verdict v = check(r, f);
            if (v == Verdict.OK) return new Match(v, r);
            if (best == null || v.ordinal() > best.ordinal()) best = v;
        }
        return new Match(best, null);                        // a table has a row
    }

    private static Verdict check(Row r, Facts f) {
        if (!Arrays.asList(r.codes).contains(f.get("model"))) return Verdict.MODEL;
        if (!r.kernel.equals(f.get("krel"))) return Verdict.KERNEL;
        if (!r.kdrvXc.equals(f.get("drv_kdrv_xc")) || !r.utpa2k.equals(f.get("drv_utpa2k")) || !r.mik.equals(f.get("drv_mik"))) return Verdict.DRIVER;
        if ("1".equals(f.get("mdis"))) return Verdict.MODULES_DISABLED;
        return Verdict.OK;
    }

    private Support() { }
}
