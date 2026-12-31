// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.hdr;

import org.lumen.moduleapi.CoreProtocol;

/**
 * Why Lumen HDR did not start, by what the user can do about it. Lumen Core and the root loader of the image (lumen_kmod.sh) have a word for each fault of theirs;
 * the screen says one of these texts and puts that word behind it, for us. What means another firmware is a {@link Support.Verdict} ({@link KmodLoader#verdictOf}).
 */
enum Trouble {
    /** The build was blocked after a crash. */
    BLOCKED,
    /** Two starts of the projector crashed: no kernel module is loaded until Core is a newer one. */
    LOCKED,
    /** The loader did not answer in Core's time. */
    NO_ANSWER,
    /** The kernel did not take it, or something else of it is still in. */
    REFUSED,
    /** It was in, the kernel logged an error, and the loader took it out again. */
    KERNEL_ERROR,
    /** Files and kernel module were good, but one of its parameters is not there or did not take its value. A new download changes nothing. */
    SETTING,
    /** The image has no loader. */
    OLD_SYSTEM,
    /** A file of the add-on is not the one that it names. */
    DAMAGED,
    /** Lumen Core itself does not answer, it may be starting. */
    NO_CORE,
    OTHER;

    static Trouble of(String reason) {
        return switch (reason) {
            case CoreProtocol.KMOD_BLOCKED -> BLOCKED;
            case CoreProtocol.KMOD_DISABLED -> LOCKED;
            case CoreProtocol.KMOD_LOADER -> NO_ANSWER;
            case "insmod", "busy", "taken" -> REFUSED;
            case "oops", "bug", "cfi", "unknown_symbol", "disagrees" -> KERNEL_ERROR;
            case CoreProtocol.KMOD_PARAM_KEY -> SETTING;
            case CoreProtocol.KMOD_NO_LOADER -> OLD_SYSTEM;
            case CoreProtocol.KMOD_SHA, CoreProtocol.KMOD_ELF, CoreProtocol.KMOD_MISSING, CoreProtocol.KMOD_NAME, CoreProtocol.KMOD_LICENSE, CoreProtocol.KMOD_VENDOR_IMPORT,
                    CoreProtocol.KMOD_NAMESPACE, CoreProtocol.KMOD_CALLER -> DAMAGED;
            case CoreProtocol.ERR_NOT_READY, CoreProtocol.ERR_FAILED, CoreProtocol.ERR_TIMEOUT -> NO_CORE;
            default -> OTHER;
        };
    }
}
