// SPDX-License-Identifier: GPL-3.0-only
package org.lumen.module.clipguard;

import static org.robolectric.Shadows.shadowOf;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.pm.ApplicationInfo;
import android.content.pm.ProviderInfo;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;

import java.lang.management.ManagementFactory;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.robolectric.Robolectric;
import org.robolectric.RuntimeEnvironment;

/** Lumen Core as ClipGuard's loop meets it: a new frame for every question while the film runs, the signal, the DBLE strength, and what it was asked. */
public final class PlayedCore extends ContentProvider {
    static volatile int rateCenti;
    static volatile String dble;
    /** A new frame at each question. Without it Core answers the last one again. */
    static volatile boolean film;
    /** It has no frames and no DBLE. */
    static volatile boolean bare;
    static final List<String> ASKED = new CopyOnWriteArrayList<>();
    /** How often the asking thread had waited for anything, at each question for a frame. */
    static final List<Long> WAITED = new CopyOnWriteArrayList<>();
    private static volatile long seq;

    static void install() {
        rateCenti = 6000;
        dble = "high";
        film = bare = false;
        seq = 1;
        ASKED.clear();
        WAITED.clear();
        ProviderInfo i = new ProviderInfo();
        i.name = PlayedCore.class.getName();
        i.packageName = "org.lumen.projector";
        i.authority = CoreLink.AUTHORITY;
        i.applicationInfo = new ApplicationInfo();
        i.applicationInfo.packageName = i.packageName;
        i.applicationInfo.flags = ApplicationInfo.FLAG_SYSTEM | ApplicationInfo.FLAG_INSTALLED;
        shadowOf(RuntimeEnvironment.getApplication().getPackageManager()).addOrUpdateProvider(i);
        Robolectric.setupContentProvider(PlayedCore.class, CoreLink.AUTHORITY);
    }

    static long asked(String op) { return ASKED.stream().filter(op::equals).count(); }

    @Override public Bundle call(String op, String arg, Bundle args) {
        ASKED.add(op);
        Bundle b = new Bundle();
        if (bare && !op.startsWith("session.")) return b;
        b.putBoolean("ok", true);
        switch (op) {
            case "signal.info":
                b.putInt("rate_centi", rateCenti);
                break;
            case "frames.info":
                b.putString("dble_level", dble);
                break;
            case "frames.level":
                b.putInt("level", 10);
                break;
            case "frames.stats":
                WAITED.add(ManagementFactory.getThreadMXBean().getThreadInfo(Thread.currentThread().getId()).getWaitedCount());
                b.putLong("seq", film ? ++seq : seq);
                b.putInt("mean", 18);
                b.putInt("peak", 70);
                b.putInt("area", 230400);
                break;
            default:
        }
        return b;
    }

    @Override public boolean onCreate() { return true; }

    @Override public Cursor query(Uri u, String[] p, String s, String[] a, String o) { return null; }

    @Override public String getType(Uri u) { return null; }

    @Override public Uri insert(Uri u, ContentValues v) { return null; }

    @Override public int delete(Uri u, String s, String[] a) { return 0; }

    @Override public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }
}
