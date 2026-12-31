// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.hdr;

import android.app.Activity;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

import org.lumen.moduleapi.CoreClient;
import org.lumen.moduleapi.CorePort;
import org.lumen.ui.LumenTheme;
import org.lumen.ui.page.PaneRow;
import org.lumen.ui.page.TwoPane;

/**
 * Lumen HDR (beta), a free Lumen Store module: its row on the Picture page opens this one screen, the Lumen two-pane
 * page (lumen-ui TwoPane). The guide: what it does, the state now (updated every second) or what the last press has come
 * to, the version. The pane: Off and the levels with a mark on the one in force, how it starts; it scrolls, so nothing
 * that has to be seen stands there. Lumen Core loads the kernel module and does it again after every power-on
 * ({@link KmodLoader}). The table of where it may load comes from the APK's assets ({@link Support#ASSET_DIR}).
 */
public final class MainActivity extends Activity {
    static final String TAG = "LumenHDR";
    /** The level the user turned on through Core (the status line's screen peak); Core keeps the parameters. */
    private static final String PREF_LEVEL = "level";
    /** The choice beside the levels. */
    private static final String OFF = "off";

    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final ExecutorService status = Executors.newSingleThreadExecutor();
    private final AtomicBoolean statusBusy = new AtomicBoolean();
    private final Handler ui = new Handler(Looper.getMainLooper());
    private Support.Table table;
    private CorePort core;
    private volatile KmodLoader.State kstate;
    private volatile KmodLoader.Now know;
    private volatile boolean paused, busy;
    private TwoPane page;
    /** The rows to choose from: {@link #OFF}, and each level by its nits. */
    private final Map<String, PaneRow> choices = new LinkedHashMap<>();
    /** The one with the mark. */
    private String marked;
    /** What a press does now, and what the last one has come to: null when the state says it. */
    private volatile String doing, said;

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
        Log.i(TAG, getString(R.string.version_line, version()));
        try {
            table = Support.load(asset(Support.TABLE));
        } catch (IOException | IllegalArgumentException e) {
            Log.w(TAG, "support table", e);
            say(getString(R.string.e_apk));
        }
        worker.execute(this::forget);
        choices.get(AppSide.prefs(this).contains(PREF_LEVEL) ? level() : "200").requestFocus();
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
        choices.put(OFF, action(org.lumen.icons.R.drawable.lumen_ic_power, getString(R.string.btn_off), this::off));
        for (String l : KmodLoader.LEVELS) {
            choices.put(l, action(org.lumen.icons.R.drawable.lumen_ic_brightness, label(l), () -> level(l)));
        }
        mark("");
        action(org.lumen.icons.R.drawable.lumen_ic_check_circle, getString(R.string.btn_check), this::check);
        page.section(getString(R.string.info_kmod_title));
        page.item(icon(org.lumen.icons.R.drawable.lumen_ic_info), getString(R.string.info_kmod_body), false);
        return page;
    }

    /** {@code choice} is in force: its radio button is the full one. */
    private void mark(String choice) {
        if (choice.equals(marked)) return;
        marked = choice;
        choices.forEach((c, row) -> row.withMark(icon(c.equals(choice) ? org.lumen.icons.R.drawable.lumen_ic_radio_on : org.lumen.icons.R.drawable.lumen_ic_radio_off)));
    }

    // ---- state ------------------------------------------------------------------------------------------------------

    /** Core's state of the kernel module and what it does now, read off the main thread. */
    private void pollCore() {
        if (table == null || busy || !statusBusy.compareAndSet(false, true)) return;
        try {
            status.execute(() -> {
                try {
                    KmodLoader k = kmod();
                    KmodLoader.State s = k.state();
                    know = s.loaded() ? AppSide.now() : null;
                    paused = s.loaded() && k.paused();
                    if (s.loaded() && kstate != null && !kstate.loaded()) said = null;      // Core got it in after all
                    kstate = s;
                } finally {
                    statusBusy.set(false);
                }
            });
        } catch (RuntimeException e) {
            statusBusy.set(false);
        }
    }

    /** The state now, in the guide: what is in force (label), and what the last press has come to, why it is off, or what it does with the picture on screen (value). */
    private void refresh() {
        KmodLoader.State s = kstate;
        boolean on = s != null && s.loaded() && s.on;
        String state = getString(busy ? R.string.st_busy : on ? paused ? R.string.st_paused : R.string.st_on : R.string.st_off, Integer.parseInt(level()));
        String last = said;
        page.meta(state, busy ? doing : last != null ? last : now(s, on));
        mark(s == null ? "" : on ? level() : OFF);
    }

    private String now(KmodLoader.State s, boolean on) {
        if (!on) return s == null || s.trouble().isEmpty() ? getString(R.string.now_works_only) : why(s.trouble());
        if (paused) return getString(R.string.now_paused);
        KmodLoader.Now n = know;
        if (n == null) return getString(R.string.now_works_only);
        return getString(!n.hdr10 ? R.string.now_not_hdr10 : n.active ? R.string.now_hdr10_active : R.string.now_hdr10_wait);
    }

    /** The level that the user has turned on last. */
    private String level() { return KmodLoader.level(AppSide.prefs(this).getString(PREF_LEVEL, null)); }

    /** What a press has come to: in the guide until the next press, and in the log. */
    private void say(String line) {
        said = line;
        if (line != null) Log.i(TAG, line);
        ui.post(this::refresh);
    }

    // ---- actions ----------------------------------------------------------------------------------------------------

    private interface Op {
        void run() throws Exception;
    }

    private void op(int step, Op o) {
        if (busy) return;
        if (table == null) {
            say(getString(R.string.e_apk));
            return;
        }
        said = null;
        doing = getString(step);
        busy = true;
        refresh();
        worker.execute(() -> {
            try {
                o.run();
            } catch (KmodLoader.Failure f) {
                say(f.verdict != null ? getString(R.string.unsupported, why(f.verdict)) : why(f.reason));
            } catch (Exception e) {
                Log.w(TAG, "failed", e);
                say(why(String.valueOf(e.getMessage())));
            } finally {
                busy = false;
                ui.post(this::refresh);
            }
        });
    }

    // ---- through Lumen Core --------------------------------------------------------------------------------------------

    private KmodLoader kmod() { return AppSide.loader(this, core, table); }

    /** Why it is not on, for {@code reason}, the word of Core or of the root loader, which stands behind it: with it we know what a user has read to us. */
    private String why(String reason) {
        Support.Verdict v = KmodLoader.verdictOf(reason);
        String text = v != null ? getString(R.string.unsupported, why(v)) : getString(switch (Trouble.of(reason)) {
            case BLOCKED -> R.string.e_blocked;
            case LOCKED -> R.string.t_locked;
            case NO_ANSWER -> R.string.t_no_answer;
            case REFUSED -> R.string.t_refused;
            case KERNEL_ERROR -> R.string.t_kernel_error;
            case SETTING -> R.string.t_setting;
            case OLD_SYSTEM -> R.string.t_old_system;
            case DAMAGED -> R.string.e_apk;
            case NO_CORE -> R.string.t_no_core;
            case OTHER -> R.string.t_other;
        });
        return reason.isEmpty() ? text : text + " (" + reason + ")";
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
        op(R.string.step_start, () -> {
            KmodLoader k = kmod();
            try {
                kstate = k.on(level, HgigPause.due(core));
            } finally {
                if (k.facts != null) Log.i(TAG, k.facts.summary());
            }
            if (kstate.loaded()) AppSide.prefs(this).edit().putString(PREF_LEVEL, level).apply();
            paused = kstate.loaded() && k.paused();
            Log.i(TAG, level + " nits: " + kstate.state + (paused ? ", paused" : ""));
        });
    }

    private void off() { op(R.string.now_works_only, () -> kstate = kmod().off()); }

    private void check() {
        op(R.string.step_check, () -> {
            KmodLoader k = kmod();
            Support.Verdict v = k.check().verdict;
            Log.i(TAG, k.facts.summary());
            say(v == Support.Verdict.OK ? getString(R.string.check_ok) : getString(R.string.unsupported, why(v)));
        });
    }

    /** A text file of the APK's {@link Support#ASSET_DIR}. */
    private String asset(String name) throws IOException {
        try (InputStream in = getAssets().open(Support.ASSET_DIR + name)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
