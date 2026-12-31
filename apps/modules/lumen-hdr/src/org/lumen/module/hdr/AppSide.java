// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.hdr;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.concurrent.TimeUnit;

import org.lumen.moduleapi.CorePort;

/** What {@link KmodLoader} has of this app: its shell, the small files of the loaded kernel module and the memory of what Core has got. One for the screen and the service. */
final class AppSide {
    private static final String PREFS = "lumen_hdr", PREF_HANDED = "handed";

    private AppSide() {}

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE); }

    /** @param table where it may load; null for who loads nothing */
    static KmodLoader loader(Context c, CorePort core, Support.Table table) {
        SharedPreferences prefs = prefs(c);
        return new KmodLoader(core, table, AppSide::shell, key -> text(KmodLoader.LIVE + key), new KmodLoader.Handed() {
            @Override public String get() { return prefs.getString(PREF_HANDED, ""); }

            @Override public void put(String params) { prefs.edit().putString(PREF_HANDED, params).commit(); }
        });
    }

    /** What the loaded kernel module does now, null when none is loaded or it cannot be read. */
    static KmodLoader.Now now() { return KmodLoader.now(text(KmodLoader.STATS)); }

    /** A small file of the kernel, null when it cannot be read. */
    private static String text(String file) {
        try {
            return new String(Files.readAllBytes(Paths.get(file)), StandardCharsets.UTF_8);
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    /** This app's own shell, no root: the Support probe. */
    private static String shell(String cmd) throws IOException {
        Process p = new ProcessBuilder("/system/bin/sh", "-c", cmd).redirectErrorStream(true).start();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (InputStream in = p.getInputStream()) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0 && out.size() < 65536) out.write(buf, 0, n);
        }
        try {
            if (!p.waitFor(20, TimeUnit.SECONDS)) p.destroyForcibly();
        } catch (InterruptedException e) {
            p.destroyForcibly();
            Thread.currentThread().interrupt();
            throw new IOException("interrupted");
        }
        return out.toString(StandardCharsets.UTF_8);
    }
}
