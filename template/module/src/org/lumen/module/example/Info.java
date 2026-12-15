// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.example;

/**
 * The module's rule, plain Java (no Android class), so the host test runs it without a projector: the lines the screen
 * shows for Core's "info" answer. Keep the logic of a real module in classes like this one and the Android side thin.
 */
final class Info {
    /** The oldest Core API level this module works with (its catalog row says min_core with the same number). */
    static final int MIN_CORE = 1;

    private Info() {}

    /** The lines for model MODEL, Lumen version LUMEN and Core API level API; null values mean Core did not say. */
    static String[] lines(String model, String lumen, int api) {
        if (api < MIN_CORE) return new String[] {"Lumen Core API " + api + ": this module needs " + MIN_CORE + " or newer"};
        return new String[] {
            "Model: " + (model == null || model.isEmpty() ? "?" : model),
            "Lumen OS: " + (lumen == null || lumen.isEmpty() ? "?" : lumen),
            "Lumen Core API: " + api,
        };
    }
}
