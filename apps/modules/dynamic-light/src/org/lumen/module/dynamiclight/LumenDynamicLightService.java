// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.dynamiclight;

import android.util.Log;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.locks.LockSupport;

import org.lumen.aipq.BlackFrameRun;
import org.lumen.aipq.DynamicLight;
import org.lumen.aipq.DynamicLightRun;
import org.lumen.moduleapi.CoreProtocol;
import org.lumen.moduleapi.ModuleService;

/**
 * Dynamic laser (org.lumen.module.dynamiclight): Lumen Core binds this service while a preset is chosen on the module's
 * own row (assets/lumen_module/rows.tsv, installed = the balanced preset) and Android is awake. It runs the rule
 * (org.lumen.aipq.DynamicLight with this module's dynamic_light.tsv) on Core's frame stats, dims through Core
 * (CoreDynamicLight) and holds the vendor's dynamic black off while the rule acts (CoreDynamicLight.DbleHold: Core's
 * dble lease as its owner, given back while the rule is paused for HDR, 3D, game or Full frame to black). Another preset:
 * the rule retunes; a source change: Core already gave the light back, the rule starts over from the user's light. While
 * the rule cannot move the light, the line under the row says why ({@link Status}). Unbound or dead: Core gives the light
 * and the dynamic black back.
 */
public final class LumenDynamicLightService extends ModuleService {
    private static final String TAG = "LumenDynamicLight";
    /** The module's own row (its rows asset). */
    static final String ROW = "dynamic_light";
    /** How often the rule's state is looked at: for the dynamic black (a pause gives DBLE back within this) and the page. */
    private static final long LOOK_MS = 250L;
    private DynamicLightRun run;
    private DynamicLight.Tuning tuning;
    private java.util.Timer looks;
    /** Null once the module stops: then nothing is held or said any more. */
    private CoreDynamicLight.DbleHold hold;
    private volatile CoreDynamicLight.Light light;
    private volatile Status status;
    /** What the line under the row says now, null: not said yet. */
    private Status.Why told;

    @Override protected String tag() { return TAG; }

    @Override protected void begin() {
        List<String> bad = new ArrayList<>();
        tuning = DynamicLight.Tuning.parse(rows("lumen_aipq/dynamic_light.tsv"), bad);
        for (String b : bad) Log.w(TAG, b);
        DynamicLight rule = new DynamicLight(tuning, null);
        DynamicLight.Preset p = CoreDynamicLight.preset(link, tuning, ROW);
        if (p != null) rule.preset(p);
        BlackFrameRun.Clock clock = new BlackFrameRun.Clock() {
            @Override public long now() { return android.os.SystemClock.uptimeMillis(); }

            @Override public void sleep(long ms) { LockSupport.parkNanos(ms * 1_000_000L); }
        };
        status = new Status(link);
        light = new CoreDynamicLight.Light(link, status, clock);
        run = new DynamicLightRun(rule, new CoreDynamicLight.Frames(link, tuning, status), light,
                new CoreDynamicLight.Journal(), clock, line -> Log.i(TAG, line));
        if (p != null) run.start();
        hold = new CoreDynamicLight.DbleHold(link);
        looks = new java.util.Timer(TAG + "-looks", true);
        looks.schedule(new java.util.TimerTask() {
            @Override public void run() {
                try {
                    look();
                } catch (RuntimeException e) {                 // the next look tries again, the lease of the DBLE runs on
                    Log.w(TAG, "look: " + e);
                }
            }
        }, 0L, LOOK_MS);
    }

    /**
     * The vendor's dynamic black off while the rule acts (the lease renewed), given back on a pause or the stop; and the
     * line under the row while the rule cannot move the light.
     */
    private synchronized void look() {
        DynamicLightRun r = run;
        if (hold == null || r == null) return;
        long now = android.os.SystemClock.uptimeMillis();
        hold.tick(r.active(), now);
        Status.Why why = status.look(now);
        if (why == told) return;
        told = why;
        CoreDynamicLight.note(link, ROW, why.note == null ? null
                : getString(getResources().getIdentifier(why.note, "string", getPackageName())));
    }

    @Override protected void onEvent(String name, String value) {
        DynamicLightRun r = run;
        if (r == null) return;
        String mine = org.lumen.moduleapi.ModuleRows.Row.key(getPackageName(), ROW) + "=";
        if (CoreProtocol.EV_FEATURE.equals(name) && value.startsWith(mine)) {
            DynamicLight.Preset p = CoreDynamicLight.byName(tuning, value.substring(mine.length()));
            if (p == null) {
                r.stop(true);
            } else {
                r.rule().preset(p);
                r.start();
            }
        } else if (CoreProtocol.EV_SOURCE.equals(name) && r.running()) {
            r.stop(true);                                      // the rule anew from the user's light
            r.start();
        }
    }

    /** The picture HUD's field: the dim the rule holds (DL 420/1000), DL USER, or why it holds none (DL PAUSE HDR). */
    @Override protected String[] hudFields() {
        DynamicLightRun r = run;
        CoreDynamicLight.Light l = light;
        if (r == null || l == null || !r.running()) return null;
        String why = status.now().hud;
        return new String[] {"dl=" + (why != null ? "DL " + why : r.active() ? l.hud() : "DL PAUSE")};
    }

    @Override protected void end() {
        java.util.Timer t = looks;
        if (t != null) t.cancel();
        DynamicLightRun r = run;
        if (r != null) r.stop(true);
        synchronized (this) {
            if (hold == null) return;
            hold.release();
            hold = null;
            CoreDynamicLight.note(link, ROW, null);
        }
    }

    private List<String> rows(String asset) {
        List<String> rows = new ArrayList<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(getAssets().open(asset), StandardCharsets.UTF_8))) {
            for (String l; (l = r.readLine()) != null; ) rows.add(l);
        } catch (IOException e) {
            Log.w(TAG, asset + ": " + e + ", the defaults");
        }
        return rows;
    }
}
