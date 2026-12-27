// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.hdr;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import org.lumen.moduleapi.CoreClient;
import org.lumen.moduleapi.CorePort;
import org.lumen.ui.LumenTheme;
import org.lumen.ui.page.PaneProgress;
import org.lumen.ui.page.PaneRow;
import org.lumen.ui.page.TwoPane;

/**
 * Lumen HDR (beta), a free Lumen Store module: its row on the Picture page opens this one screen, the Lumen two-pane
 * page (lumen-ui TwoPane). The guide: what it does, the state now (updated every second), the version. The pane: the
 * switches, the progress of the last step with its message, how it starts. Lumen Core loads the kernel module and does it
 * again after every power-on ({@link KmodLoader}). The table of where it may load comes from the APK's assets
 * ({@link Support#ASSET_DIR}).
 */
public final class MainActivity extends Activity {
    static final String TAG = "LumenHDR";
    /** The level the user turned on through Core (the status line's screen peak); Core keeps the parameters. */
    private static final String PREFS = "lumen_hdr", PREF_LEVEL = "level", PREF_HANDED = "handed";

    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final ExecutorService status = Executors.newSingleThreadExecutor();
    private final AtomicBoolean statusBusy = new AtomicBoolean();
    private final Handler ui = new Handler(Looper.getMainLooper());
    private Support.Table table;
    private CorePort core;
    private volatile KmodLoader.State kstate;
    private volatile KmodLoader.Now know;
    private TwoPane page;
    private PaneProgress progress;
    /** The row of each level, by its nits. */
    private final Map<String, PaneRow> levels = new LinkedHashMap<>();
    private CharSequence stepNow = "";
    private float stepDone;
    private volatile boolean busy;

    private final Runnable poll = new Runnable() {
        @Override public void run() {
            pollCore();
            refresh();
            ui.postDelayed(this, 1000);
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        core = CoreClient.port(this);
        setContentView(layout());
        note(getString(R.string.version_line, version()));
        try {
            table = Support.load(asset(Support.TABLE));
        } catch (IOException | IllegalArgumentException e) {
            Log.w(TAG, "support table", e);
            note(getString(R.string.e_apk));
        }
        worker.execute(this::forget);
        levels.get(prefs().contains(PREF_LEVEL) ? String.valueOf(levelNits()) : "200").requestFocus();
    }

    @Override
    protected void onResume() {
        super.onResume();
        ui.post(poll);
    }

    @Override
    protected void onPause() {
        ui.removeCallbacks(poll);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        worker.shutdownNow();
        status.shutdownNow();
        super.onDestroy();
    }

    /** Versions 1.0 to 1.2 kept a key for the debugging of the projector here, and copies of files for it. This one has no files. */
    private void forget() {
        File[] left = getFilesDir().listFiles(File::isFile);
        if (left != null) for (File f : left) if (!f.delete()) Log.w(TAG, "left " + f);
    }

    private String version() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "?";
        }
    }

    // ---- layout -----------------------------------------------------------------------------------------------------

    private Drawable icon(int id) { return getDrawable(id); }

    private String label(String level) {
        switch (level) {
            case "200": return getString(R.string.btn_200);
            case "340": return getString(R.string.btn_340);
            default: return getString(R.string.btn_level, Integer.parseInt(level));
        }
    }

    private PaneRow action(int icon, String label, Runnable r) {
        PaneRow row = page.row(icon(icon), label, null);
        row.setOnClickListener(v -> r.run());
        return row;
    }

    private TwoPane layout() {
        page = new TwoPane(this, LumenTheme.palette(this));
        page.guide(getString(R.string.hdr_path), getString(R.string.app_name), getString(R.string.info_body));
        page.footer(icon(org.lumen.icons.R.drawable.lumen_ic_info), getString(R.string.version_line, version()));
        page.clear(false);
        action(org.lumen.icons.R.drawable.lumen_ic_power, getString(R.string.btn_off), this::off);
        for (String l : KmodLoader.LEVELS) {
            levels.put(l, action(org.lumen.icons.R.drawable.lumen_ic_brightness, label(l), () -> level(l)));
        }
        action(org.lumen.icons.R.drawable.lumen_ic_check_circle, getString(R.string.btn_check), this::check);
        progress = page.progress();
        page.section(getString(R.string.info_kmod_title));
        page.item(icon(org.lumen.icons.R.drawable.lumen_ic_info), getString(R.string.info_kmod_body), false);
        return page;
    }

    // ---- state ------------------------------------------------------------------------------------------------------

    /** Core's state of the kernel module and what it does now, read off the main thread. */
    private void pollCore() {
        if (table == null || busy || !statusBusy.compareAndSet(false, true)) return;
        try {
            status.execute(() -> {
                try {
                    KmodLoader.State s = kmod().state();
                    kstate = s;
                    know = s.loaded() ? KmodLoader.now(text(KmodLoader.STATS)) : null;
                } finally {
                    statusBusy.set(false);
                }
            });
        } catch (RuntimeException e) {
            statusBusy.set(false);
        }
    }

    /** A small file of the kernel, null when it cannot be read. */
    private static String text(String file) {
        try {
            return new String(Files.readAllBytes(Paths.get(file)), StandardCharsets.UTF_8);
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    /** The state now, in the guide: what is in force (label) and what it does with the picture on screen (value). */
    private void refresh() {
        KmodLoader.State s = kstate;
        KmodLoader.Now n = know;
        boolean on = s != null && s.loaded() && s.on;
        String st;
        if (busy) st = getString(R.string.st_busy);
        else if (on) st = getString(R.string.st_on, levelNits());
        else st = getString(R.string.st_off);
        String now;
        if (s != null && s.blocked()) {
            now = getString(R.string.e_blocked);
        } else if (on && n != null) {
            now = getString(!n.hdr10 ? R.string.now_not_hdr10 : n.active ? R.string.now_hdr10_active
                    : R.string.now_hdr10_wait);
        } else {
            now = getString(R.string.now_works_only);
        }
        page.meta(st, now);
    }

    private SharedPreferences prefs() { return getSharedPreferences(PREFS, MODE_PRIVATE); }

    private int levelNits() { return Integer.parseInt(KmodLoader.level(prefs().getString(PREF_LEVEL, null))); }

    /** The last message (for the log and the progress line of the pane). */
    private void note(String line) {
        Log.i(TAG, line);
        ui.post(() -> progress.set(stepNow, line, stepDone));
    }

    // ---- actions ----------------------------------------------------------------------------------------------------

    private interface Op {
        void run() throws Exception;
    }

    private void op(Op o) {
        if (busy) return;
        if (table == null) {
            note(getString(R.string.e_apk));
            return;
        }
        busy = true;
        refresh();
        worker.execute(() -> {
            try {
                o.run();
            } catch (KmodLoader.Failure f) {
                note(failure(f));
            } catch (Exception e) {
                Log.w(TAG, "failed", e);
                note(getString(R.string.e_start, String.valueOf(e.getMessage())));
            } finally {
                busy = false;
                ui.post(this::refresh);
            }
        });
    }

    // ---- through Lumen Core --------------------------------------------------------------------------------------------

    private KmodLoader kmod() {
        return new KmodLoader(core, table, MainActivity::shell, key -> text(KmodLoader.LIVE + key), new KmodLoader.Handed() {
            @Override public String get() { return prefs().getString(PREF_HANDED, ""); }

            @Override public void put(String params) { prefs().edit().putString(PREF_HANDED, params).commit(); }
        });
    }

    /** This app's own shell, no root: the Support probe. */
    static String shell(String cmd) throws IOException {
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
        return out.toString(StandardCharsets.UTF_8.name());
    }

    private String failure(KmodLoader.Failure f) {
        if (f.verdict != null) return getString(R.string.unsupported, why(f.verdict));
        if (KmodLoader.BLOCKED.equals(f.reason)) return getString(R.string.e_blocked);
        Support.Verdict v = KmodLoader.verdictOf(f.reason);
        if (v != null) return getString(R.string.unsupported, why(v));
        return getString(R.string.e_start, f.reason.isEmpty() ? "?" : f.reason);
    }

    private void show(KmodLoader.State s) {
        kstate = s;
        if (s.loaded() && s.on) note(getString(R.string.st_on, levelNits()));
        else if (s.blocked()) note(getString(R.string.e_blocked));
        else note(getString(R.string.st_off));
    }

    private String why(Support.Verdict v) {
        switch (v) {
            case MODEL: return getString(R.string.why_model);
            case KERNEL: return getString(R.string.why_kernel);
            case DRIVER: return getString(R.string.why_driver);
            default: return getString(R.string.why_modules);
        }
    }

    // ---- the switches -------------------------------------------------------------------------------------------------

    private void level(String level) {
        op(() -> {
            stepNow = getString(R.string.step_check);
            stepDone = 0.5f;
            note(stepNow.toString());
            KmodLoader k = kmod();
            KmodLoader.State s;
            try {
                s = k.on(level);
            } finally {
                if (k.facts != null) Log.i(TAG, k.facts.summary());
            }
            if (s.loaded()) prefs().edit().putString(PREF_LEVEL, level).apply();
            stepDone = 1f;
            show(s);
        });
    }

    private void off() { op(() -> show(kmod().off())); }

    private void check() {
        op(() -> {
            KmodLoader k = kmod();
            Support.Verdict v = k.check().verdict;
            note(k.facts.summary());
            note(v == Support.Verdict.OK ? getString(R.string.check_ok) : getString(R.string.unsupported, why(v)));
        });
    }

    /** A text file of the APK's {@link Support#ASSET_DIR}. */
    private String asset(String name) throws IOException {
        try (InputStream in = getAssets().open(Support.ASSET_DIR + name)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
