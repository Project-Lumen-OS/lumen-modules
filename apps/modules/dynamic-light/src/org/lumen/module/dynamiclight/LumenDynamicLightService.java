// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.dynamiclight;

import android.util.Log;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.locks.LockSupport;

import org.lumen.aipq.BlackFrameRun;
import org.lumen.aipq.DynamicLight;
import org.lumen.aipq.DynamicLightRun;
import org.lumen.moduleapi.CoreProtocol;
import org.lumen.moduleapi.ModuleRows;
import org.lumen.moduleapi.ModuleService;
import org.lumen.moduleapi.RowNote;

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
    /** Null once the module stops: then nothing is held any more. */
    private CoreDynamicLight.DbleHold hold;
    private CoreDynamicLight.Light light;
    private Status status;
    private RowNote note;

    @Override protected String tag() { return TAG; }

    @Override protected void begin() {
        List<String> bad = new ArrayList<>();
        tuning = DynamicLight.Tuning.parse(table("lumen_aipq/dynamic_light.tsv"), bad);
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
        hold = new CoreDynamicLight.DbleHold(link);
        note = new RowNote(link, ROW);
        onEvent(this::hear);
        hud(this::fields);
        onEnd(this::end);
        if (p != null) run.start();
        work(() -> {
            look();                                            // one that fails: the next tries again, the lease of the DBLE runs on
            return LOOK_MS;
        });
    }

    /**
     * The vendor's dynamic black off while the rule acts (the lease renewed), given back on a pause or the stop; and the
     * line under the row while the rule cannot move the light.
     */
    private synchronized void look() {
        if (hold == null) return;
        long now = android.os.SystemClock.uptimeMillis();
        hold.tick(run.active(), now);
        Status.Why why = status.look(now);
        note.say(why.note == null ? null : text(why.note));
    }

    private void hear(String name, String value) {
        String chosen = ModuleRows.Row.chosen(getPackageName(), ROW, name, value);
        if (chosen != null) {
            DynamicLight.Preset p = CoreDynamicLight.byName(tuning, chosen);
            if (p == null) {
                run.stop(true);
            } else {
                run.rule().preset(p);
                run.start();
            }
        } else if (CoreProtocol.EV_SOURCE.equals(name) && run.running()) {
            run.stop(true);                                    // the rule anew from the user's light
            run.start();
        }
    }

    /** The picture HUD's field: the dim the rule holds (DL 420/1000), DL USER, or why it holds none (DL PAUSE HDR). */
    private String[] fields() {
        if (!run.running()) return null;
        String why = status.now().hud;
        return new String[] {"dl=" + (why != null ? "DL " + why : run.active() ? light.hud() : "DL PAUSE")};
    }

    private void end() {
        run.stop(true);
        synchronized (this) {
            hold.release();
            hold = null;
        }
        note.end();
    }
}
