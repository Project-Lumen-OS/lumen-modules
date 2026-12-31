// SPDX-License-Identifier: GPL-3.0-only
// ClipGuard by FenceMan (AVS Forum; github.com/peterbiancardi-fenceman/ClipGuard-Media-Player). This module is a port of
// the DBLE model of ClipGuard (unplugged-VideoRenderer Source/ClipGuard.h, branch clipguard-media-player) for Lumen OS,
// used with his permission under the GNU General Public License version 3 (LICENSE and NOTICE in this folder).
package org.lumen.module.clipguard;

import android.content.Context;
import android.os.Binder;
import android.os.Bundle;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Lumen Core over its provider (authority org.lumen.core, permission org.lumen.permission.CORE; an operation is the call
 * method, its result a Bundle with "ok", else "error"). Written here on purpose: the module links no Lumen library.
 */
final class CoreLink implements Guard.Core, Status.Core {
    static final String AUTHORITY = "org.lumen.core";
    private final Context c;

    CoreLink(Context c) { this.c = c.getApplicationContext(); }

    /** A Binder of this process: Core watches it and gives DBLE back the moment this process dies (its kill switch). */
    private final Binder token = new Binder();

    /** Opens the session (Core level 2); a level 1 Core has none and still ends the lease by its own timer. */
    void open() {
        Bundle a = new Bundle();
        a.putBinder("token", token);
        call("session.open", a);
    }

    /** Lets go: Core gives back what this module holds. */
    void close() { call("session.close", new Bundle()); }

    private Bundle call(String op) { return call(op, new Bundle()); }

    private Bundle call(String op, Bundle args) {
        try {
            Bundle b = c.getContentResolver().call(AUTHORITY, op, null, args);
            return b != null && b.getBoolean("ok", false) ? b : null;
        } catch (RuntimeException e) {                      // no Core, not trusted, Core restarting
            return null;
        }
    }

    /** True when this projector's Core gives the frame level and DBLE (an MT9681 projector with the capture). */
    boolean available() {
        Bundle b = call("frames.level");
        return b != null;
    }

    @Override public int level() {
        Bundle b = call("frames.level");
        return b == null ? -1 : b.getInt("level", -1);
    }

    @Override public boolean dbleOff() {
        Bundle b = call("dble.off");
        if (b != null && b.containsKey("dble_ms")) dbleMs = b.getInt("dble_ms", -1);
        busy = b != null && b.getBoolean("busy", false);
        return b != null && !busy;
    }

    private volatile boolean busy;

    @Override public boolean busy() { return busy; }

    @Override public void dbleBack() { call("dble.back"); }

    /** Core's last measured vendor DBLE call (dble_ms in the dble answers), -1 unknown. */
    private volatile int dbleMs = -1;

    @Override public int dbleMs() { return dbleMs; }

    /**
     * The first frame Core captured after frame {@code after} (level 2 Core, frames.stats: mean = APL, peak = the
     * brightest 0.05 % by the brightest channel, white = its near-white pixels of area, seq = its number, age_ms; a Core
     * with the one capture thread waits for a newer frame, at most its wait_ms); null when there is none, or on a Core
     * without per-frame numbers.
     */
    @Override public Guard.Frame frame(long after) {
        Bundle a = new Bundle();
        a.putLong("after", after);
        Bundle b = call("frames.stats", a);
        if (b == null || !b.containsKey("seq") || !b.containsKey("peak")) return null;
        // a long, and an int from an old Core: to ask for the wrong one writes a page into the log, and there are twenty frames a second
        long seq = b.get("seq") instanceof Number n ? n.longValue() : 0;
        return new Guard.Frame(b.getInt("mean", 0), b.getInt("peak", 0), b.getInt("white", 0), b.getInt("area", 0), seq, b.getInt("age_ms", 0));
    }

    /**
     * The frames a second of what is on screen, 0 unknown: of the film that an app plays (signal.info video_milli, level 14), else of the
     * HDMI input (rate_centi, which is 0 over the apps).
     */
    float refreshHz() {
        Bundle b = call("signal.info");
        if (b == null) return 0f;
        int film = b.getInt("video_milli", 0);
        return film > 0 ? film / 1000f : b.getInt("rate_centi", 0) / 100f;
    }

    /** The projector's DBLE strength from Core (frames.info dble_level): "low", "high", "" unknown or an older Core. */
    String dbleLevel() {
        Bundle b = call("frames.info");
        String v = b == null ? null : b.getString("dble_level");
        return v == null ? "" : v;
    }

    /** All rows of the menu come with one answer, so it costs the projector the same for both names. */
    @Override public Boolean dble() {
        Bundle b = call("read");
        String[] ids = b == null ? null : b.getStringArray("ids"), values = b == null ? null : b.getStringArray("values");
        if (ids == null || values == null) return null;
        for (String row : Status.DBLE_ROWS) {
            int k = Arrays.asList(ids).indexOf(row);
            if (k >= 0 && k < values.length) return "on".equals(values[k]);
        }
        return null;
    }

    /** The number of the last event. What was before the first question is no news. */
    private long heard = Long.MAX_VALUE;

    @Override public List<String> events() {
        List<String> news = new ArrayList<>();
        Bundle a = new Bundle();
        a.putLong("since", heard);
        Bundle b = call("events.poll", a);
        String[] names = b == null ? null : b.getStringArray("names"), values = b == null ? null : b.getStringArray("values");
        if (names == null || values == null) return news;
        heard = b.getLong("seq", heard);
        for (int k = 0; k < names.length && k < values.length; k++) news.add(names[k] + " " + values[k]);
        return news;
    }

    /** The line that the module says under its row, null when it has none; true when Core has taken it. */
    boolean note(String line) {
        Bundle a = new Bundle();
        a.putString("key", "note.clipguard");
        if (line == null) return call("settings.remove", a) != null;
        a.putString("value", line);
        return call("settings.put", a) != null;
    }

    /** True when Core gives per-frame statistics (the per-frame loop needs them). */
    boolean perFrame() { return frame(-1) != null; }
}
