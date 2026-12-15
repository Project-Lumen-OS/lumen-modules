// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.mcpcm;

import android.content.Context;
import android.os.Binder;
import android.os.Bundle;

/**
 * Lumen Core over its provider (authority org.lumen.core, permission org.lumen.permission.CORE; an operation is the call
 * method, its result a Bundle with "ok", else "error"). Written here on purpose: the module links no Lumen library.
 */
final class CoreLink {
    static final String AUTHORITY = "org.lumen.core";
    private final Context c;
    /** A Binder of this process: Core watches it and gives the stock EDID back the moment this process dies. */
    private final Binder token = new Binder();

    CoreLink(Context c) { this.c = c.getApplicationContext(); }

    void open() {
        Bundle a = new Bundle();
        a.putBinder("token", token);
        call("session.open", a);
    }

    void close() { call("session.close", new Bundle()); }

    /** hdmi_audio.info into {@code s}; s.core false when this Core has no hdmi_audio. */
    void info(Pcm.State s) { read(call("hdmi_audio.info", new Bundle()), s); }

    /** hdmi_audio.pcm channels=N into {@code s}. */
    void pcm(int channels, Pcm.State s) {
        Bundle a = new Bundle();
        a.putInt("channels", channels);
        read(call("hdmi_audio.pcm", a), s);
    }

    void back(Pcm.State s) { read(call("hdmi_audio.back", new Bundle()), s); }

    private static void read(Bundle b, Pcm.State s) {
        s.core = b != null;
        if (b == null) return;
        s.refused = b.getBoolean("refused", false);
        s.reason = b.getString("reason", "");
        if (s.refused) return;                            // a refusal carries no state: the next info reads it
        s.earc = b.getBoolean("earc", false);
        s.held = b.getBoolean("held", false);
        s.busy = b.getBoolean("busy", false);
        s.channels = b.getInt("channels", 2);
    }

    private Bundle call(String op, Bundle args) {
        try {
            Bundle b = c.getContentResolver().call(AUTHORITY, op, null, args);
            return b != null && b.getBoolean("ok", false) ? b : null;
        } catch (RuntimeException e) {                      // no Core, not trusted, Core restarting
            return null;
        }
    }
}
