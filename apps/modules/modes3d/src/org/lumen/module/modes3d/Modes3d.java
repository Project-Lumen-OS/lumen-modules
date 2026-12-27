// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.modes3d;

import java.util.Map;
import java.util.function.Consumer;

import org.lumen.moduleapi.CorePort;
import org.lumen.moduleapi.CoreProtocol;
import org.lumen.moduleapi.ModuleRows;

/**
 * The 3D row's rule (plain Java over Lumen Core, host tested): the row's mode goes to Core's capability stereo when the
 * module starts and whenever the user picks another mode; a refusal shows its reason and puts the row back to off
 * (as the stock 3D row reads back off after a refusal); when 3D ends without the user (the video ended, the vendor), the
 * row goes back to off too, so the menu never shows a mode that is not on screen. Stopping gives the mode back.
 */
public final class Modes3d {
    /** The row this module declares (assets/lumen_module/rows.tsv). */
    public static final String ROW = "mode_3d";

    private final CorePort core;
    /** What the user sees: the reason of a refusal, as a string resource name of this module. */
    private final Consumer<String> notice;
    private final String pkg;
    /** Core has said which mode the row has, or the user has picked one since */
    private boolean begun;
    /** the mode this module asked for and Core took, null when none */
    private String shown;
    /** the mode of the row that Core has not answered for yet, null when none */
    private String owed;

    public Modes3d(CorePort core, Consumer<String> notice, String pkg) {
        this.core = core;
        this.notice = notice;
        this.pkg = pkg;
    }

    /** The service started: the row's mode now. False while Core does not say which one: asked again. */
    public synchronized boolean begin() {
        String v = core.row(ROW);
        begun = v != null;
        if (begun) apply(v);
        return begun;
    }

    /** A Core event (the module service's watcher thread). */
    public synchronized void event(String name, String value) {
        String chosen = ModuleRows.Row.chosen(pkg, ROW, name, value);
        if (chosen != null) {
            begun = true;
            apply(chosen);
        } else if (CoreProtocol.EV_STEREO.equals(name) && shown != null && !shown.equals(value)) {
            shown = null;                                       // 3D ended or changed without this row: the row follows
            core.row(ROW, CoreProtocol.STEREO_OFF);
        }
    }

    /** The service stops: the mode this module set goes off (Core does it too when the module dies). */
    public synchronized void end() {
        if (shown != null) core.call(CoreProtocol.CAP_STEREO + "." + CoreProtocol.STEREO_BACK);
        shown = owed = null;
    }

    /**
     * Every {@link #POLL_MS} from the service: Core's mode now (Core reads the unit at most once per its own limit).
     * 3D that ended without this row puts the row back to off; the answer also carries Core's newest event number, so
     * the service's watcher sees the row's changes.
     */
    public synchronized void poll() {
        if (!begun) {
            begin();
            return;
        }
        if (owed != null) apply(owed);
        Map<String, Object> r = core.call(CoreProtocol.CAP_STEREO + "." + CoreProtocol.STEREO_INFO);
        String now = CorePort.s(r, CoreProtocol.KEY_VALUE);
        if (shown != null && CorePort.ok(r) && now != null && !shown.equals(now)) {
            shown = null;
            core.row(ROW, CoreProtocol.STEREO_OFF);
        }
    }

    public static final long POLL_MS = 2_000;

    private void apply(String mode) {
        if (CoreProtocol.STEREO_OFF.equals(mode)) {
            end();
            return;
        }
        owed = null;
        if (mode.equals(shown)) return;
        Map<String, Object> r = core.call(CoreProtocol.CAP_STEREO + "." + CoreProtocol.STEREO_SET, CoreProtocol.KEY_VALUE, mode);
        if (!CorePort.ok(r)) {                                  // no answer is no refusal: the choice of the user stays
            owed = mode;
            return;
        }
        if (!CorePort.b(r, CoreProtocol.KEY_REFUSED)) {
            shown = mode;
            return;
        }
        shown = null;
        String why = CorePort.s(r, CoreProtocol.KEY_REASON);
        notice.accept(text(why != null ? why : CoreProtocol.STEREO_VENDOR));
        core.row(ROW, CoreProtocol.STEREO_OFF);
    }

    /** The menu's stock 3D texts (lumen_strings_3d.xml) for Core's reasons; a menu refusal names its own text. */
    static String text(String reason) {
        return switch (reason) {
            case CoreProtocol.STEREO_HDR -> "lumen_m_3d_hdr";
            case CoreProtocol.STEREO_UHD -> "lumen_m_3d_4k";
            default -> reason.startsWith("lumen_m_3d_") ? reason : "lumen_m_3d_no_video";
        };
    }
}
