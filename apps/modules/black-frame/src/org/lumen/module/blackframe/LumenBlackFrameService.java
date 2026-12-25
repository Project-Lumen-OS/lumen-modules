// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.blackframe;

import android.util.Log;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import org.lumen.aipq.BlackFrame;
import org.lumen.aipq.BlackFrameRun;
import org.lumen.moduleapi.CoreProtocol;
import org.lumen.moduleapi.ModuleService;

/**
 * Turn off light on black frames (org.lumen.module.blackframe): Lumen Core binds this service while the user's choice
 * is on and Android is awake. It runs the rule (org.lumen.aipq.BlackFrame with this module's black_frame.tsv and what the
 * user chose on its rows, {@link Choice}) on the lit pixels Core counts in each frame and switches the light through Core
 * (CoreBlackFrame). Another choice works at once: the light comes back and the rule starts anew. A source change: Core
 * already gave the light back, the rule waits for a picture again. Unbound or dead: Core gives the light back.
 */
public final class LumenBlackFrameService extends ModuleService {
    private static final String TAG = "LumenBlackFrame";
    private volatile BlackFrameRun run;
    private volatile BlackFrame rule;
    private boolean ended;

    @Override protected String tag() { return TAG; }

    @Override protected void begin() { start(); }

    /** The rule as the rows say now. One that runs ends first and gives its light back; the new one waits for a picture. */
    private synchronized void start() {
        if (ended) return;
        BlackFrameRun before = run;
        if (before != null) before.stop(true);
        List<String> bad = new ArrayList<>();
        BlackFrame rule = new BlackFrame(Choice.tuning(rows("lumen_aipq/black_frame.tsv"),
                CoreBlackFrame.row(link, Choice.LEVEL), CoreBlackFrame.row(link, Choice.SPEED), bad));
        this.rule = rule;
        for (String b : bad) Log.w(TAG, b);
        CoreBlackFrame.Frames frames = new CoreBlackFrame.Frames(link, rule.tuning());
        BlackFrameRun run = new BlackFrameRun(rule, frames, new CoreBlackFrame.Light(link, frames), new CoreBlackFrame.Owed(),
                new BlackFrameRun.Clock() {
                    @Override public long now() { return android.os.SystemClock.uptimeMillis(); }

                    @Override public void sleep(long ms) throws InterruptedException { Thread.sleep(ms); }
                }, line -> Log.i(TAG, line));
        this.run = run;
        run.start();
    }

    @Override protected void onEvent(String name, String value) {
        BlackFrameRun r = run;
        if (Choice.made(getPackageName(), name, value)) {
            start();
        } else if (r != null && (CoreProtocol.EV_SOURCE.equals(name) || CoreProtocol.EV_LIGHT_BACK.equals(name))) {
            r.release("source change");
        }
    }

    /** The picture HUD's field: FFTB IDLE (no picture yet), ARM (black frames turn the light off), DARK (it is off). */
    @Override protected String[] hudFields() {
        BlackFrame r = rule;
        BlackFrameRun run = this.run;
        return r == null || run == null || !run.running() ? null : new String[] {"fftb=FFTB " + r.hudState()};
    }

    @Override protected synchronized void end() {
        ended = true;
        BlackFrameRun r = run;
        if (r != null) r.stop(true);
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
