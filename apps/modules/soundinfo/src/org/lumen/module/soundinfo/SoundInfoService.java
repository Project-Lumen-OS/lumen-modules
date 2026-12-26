// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.soundinfo;

import android.util.Log;

import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.lumen.moduleapi.CorePort;
import org.lumen.moduleapi.CoreProtocol;
import org.lumen.moduleapi.ModuleService;

/**
 * SoundInfo's run service: Lumen Core binds it while the module's row is on and Android is awake (ModuleService: the
 * session and the events), and the rule ({@link SoundInfo}) ticks every SoundInfo.TICK_MS on one thread, reading files
 * on another. Without Core API level 9 (no overlay host) it does nothing and says so in the log.
 */
public final class SoundInfoService extends ModuleService {
    private static final String TAG = "LumenSoundInfo";
    private SoundInfo rule;
    private KodiSocket kodi;
    private ExecutorService files;

    /** The first Core API level with the overlay host (CoreProtocol level 9; level 8 is cec and edid). */
    static final int OVERLAY_API = 9;
    /** Core that does not answer yet is asked again after this long. */
    private static final long ASK_AGAIN_MS = 1_000;

    @Override protected String tag() { return TAG; }

    @Override protected void begin() {
        kodi = new KodiSocket();
        files = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "lumen-soundinfo-read");
            t.setDaemon(true);
            t.setPriority(Thread.MIN_PRIORITY);
            return t;
        });
        rule = new SoundInfo(link::call, new Kodi(kodi), FileSource::new, this::text, files, System::currentTimeMillis);
        boolean[] known = {false};
        work(() -> {
            if (!known[0]) {
                Map<String, Object> info = link.call(CoreProtocol.OP_INFO);
                if (!CorePort.ok(info)) return ASK_AGAIN_MS;
                int api = CorePort.i(info, CoreProtocol.KEY_API, 0);
                if (api < OVERLAY_API) {
                    Log.w(TAG, "Lumen Core API " + api + " has no overlay host (needs " + OVERLAY_API + "): nothing shown");
                    return DONE;
                }
                known[0] = true;
            }
            rule.tick();
            return SoundInfo.TICK_MS;
        });
    }

    @Override protected void end() {
        if (rule != null) rule.end();
        if (kodi != null) kodi.close();
        if (files != null) files.shutdownNow();
    }
}
