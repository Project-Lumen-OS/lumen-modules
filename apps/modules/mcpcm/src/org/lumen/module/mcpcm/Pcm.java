// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.mcpcm;

/**
 * The module's rule, without Android: from the user's choice and what Lumen Core says now (hdmi_audio.info), the one
 * thing to do this step. Core owns the safety (eARC only, its gate on every EDID copy, the kill switch); the module
 * only keeps asking for the user's choice while eARC is up and lets go when the user switches it off.
 */
final class Pcm {
    /** The user's choice (stored token) and the PCM channels it asks for. */
    enum Choice {
        OFF("off", 0), CH_51("5.1", 6), CH_71("7.1", 8);

        final String token;
        final int channels;

        Choice(String token, int channels) {
            this.token = token;
            this.channels = channels;
        }

        static Choice of(String token) {
            for (Choice c : values()) if (c.token.equals(token)) return c;
            return OFF;
        }
    }

    /** What Core answered last (hdmi_audio.info or .pcm); {@code core} false = no answer (no Core API 3). */
    static final class State {
        boolean core, earc, held, busy, refused;
        int channels = 2;
        String reason = "";
    }

    enum Action { NONE, ASK, BACK, STOP }

    private Pcm() {}

    /** One step. ASK = hdmi_audio.pcm with the choice's channels, BACK = hdmi_audio.back, STOP = the service may end. */
    static Action step(Choice c, State s) {
        if (c == Choice.OFF) return s.held ? Action.BACK : Action.STOP;
        if (!s.core || !s.earc || s.busy) return Action.NONE;   // Core takes it back without eARC; asked again when it comes
        if (s.held && s.channels == c.channels) return Action.NONE;
        return Action.ASK;
    }

    /** Which status the screen shows. */
    enum Status { OFF, ON, NO_EARC, BUSY, REFUSED, NO_CORE }

    static Status status(Choice c, State s) {
        if (c == Choice.OFF) return Status.OFF;
        if (!s.core) return Status.NO_CORE;
        if (s.held) return Status.ON;
        if (s.busy) return Status.BUSY;
        if (!s.earc) return Status.NO_EARC;
        return s.refused ? Status.REFUSED : Status.NO_EARC;
    }
}
