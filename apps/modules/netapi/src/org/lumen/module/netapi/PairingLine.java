// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.netapi;

import java.util.function.BinaryOperator;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * The line under the row of the network control: the pairing code and the projector's address, always both as they are now. The code
 * comes from the pairing alone ({@link #code}), and the address is looked up by whoever writes, so nobody hands over a value that he read
 * some time ago. One write at a time, and each of them with what counts at that moment: when both change at once, the last line has both.
 * Plain Java, any thread.
 */
final class PairingLine {
    private final Supplier<String> address;
    private final BinaryOperator<String> words;
    private final Predicate<String> row;
    /** Null before the pairing has said it, and after the end. */
    private String code;
    /** What stands under the row, null when Core has not taken it. */
    private String said;
    private boolean ended;

    /**
     * @param address the projector's address now, "" without a network
     * @param words   the line of a code and an address
     * @param row     writes the line under the row (null takes it away); false when Core did not take it
     */
    PairingLine(Supplier<String> address, BinaryOperator<String> words, Predicate<String> row) {
        this.address = address;
        this.words = words;
        this.row = row;
    }

    /** The pairing has this code from now on: the only way that the code changes. */
    synchronized void code(String now) {
        if (ended) return;
        code = now;
        say();
    }

    /** The network may have changed, or Core has missed the last line. */
    synchronized void look() {
        if (code != null) say();
    }

    /** The network control ends: the row has its own text again, and nothing is written after that. */
    synchronized void end() {
        ended = true;
        code = null;
        row.test(null);
    }

    private void say() {
        String ip = address.get(), line = words.apply(code, ip.isEmpty() ? "-" : ip);
        if (!line.equals(said)) said = row.test(line) ? line : null;
    }
}
