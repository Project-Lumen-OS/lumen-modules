// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.autocolorspace;

import java.util.Arrays;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * What Auto colour space keeps between runs (plain Java; the module's settings store in Lumen Core, a map in the
 * tests): per slot (HDMI input, picture mode, HDR type: the vendor stores a colour space per exactly these) the value
 * the user had before Auto first wrote and the value Auto wrote; the picture modes Auto has been turned off
 * for (the user changed the colour space there by hand); the choice per HDMI input. Three small values, never more
 * keys than Core's per-module limit.
 */
public final class Memory {
    /** Where the values live (Core settings.get / put / remove of the module). */
    public interface Store {
        String get(String key);

        boolean put(String key, String value);
    }

    static final String KEY_SLOTS = "slots", KEY_OFF = "off", KEY_INPUTS = "inputs", KEY_SWITCH = "switch";
    /** The most slots kept: 3 inputs x every picture mode x every HDR type is far below it; the oldest are dropped. */
    static final int MAX_SLOTS = 120;

    private final Store store;
    /** slot -> {manual value before Auto, value Auto wrote}; either may be "". Several values of Auto's stand with a point between them ({@link #wrote}). */
    private final Map<String, String[]> slots = new java.util.LinkedHashMap<>();
    private final Set<String> off = new TreeSet<>();
    private final Map<Integer, String> inputs = new TreeMap<>();

    Memory(Store store) {
        this.store = store;
        load();
    }

    /** The slot key of an input, a picture mode token and an HDR type. */
    static String slot(int port, String mode, int hdr) { return port + "." + safe(mode) + "." + hdr; }

    /** A picture mode token as the store keeps it (letters, digits and underscores). */
    static String safe(String mode) { return mode.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9_]", "_"); }

    /** The user's value before Auto first wrote into this slot, null when Auto never did. */
    String manual(String slot) {
        String[] e = slots.get(slot);
        return e == null || e[0].isEmpty() ? null : e[0];
    }

    /** Auto has written into this slot, and it is not the user's again. */
    boolean has(String slot) {
        String[] e = slots.get(slot);
        return e != null && !e[1].isEmpty();
    }

    /** {@code value} is one that Auto wrote into this slot. */
    boolean owns(String slot, String value) { return has(slot) && Arrays.asList(split(slots.get(slot)[1], '.')).contains(value); }

    /**
     * Auto wrote {@code written} into the slot over {@code before} (kept as the manual value the first time). When nobody has
     * {@code seen} it there, the slot may as well hold what Auto wrote before: each of them is Auto's until a write is seen.
     */
    void wrote(String slot, String before, String written, boolean seen) {
        String[] e = slots.get(slot);
        if (!seen && has(slot)) written = owns(slot, written) ? e[1] : e[1] + "." + written;
        String manual = e != null && !e[0].isEmpty() ? e[0] : before == null ? "" : before;
        slots.remove(slot);
        slots.put(slot, new String[] {manual, written});
        while (slots.size() > MAX_SLOTS) slots.remove(slots.keySet().iterator().next());
        save();
    }

    /** The slot is the user's again (restored, or changed by hand): nothing remembered. */
    void forget(String slot) {
        if (slots.remove(slot) != null) save();
    }

    boolean isOff(String mode) { return mode != null && off.contains(safe(mode)); }

    /** Auto is off for this picture mode from now on. */
    void turnOff(String mode) {
        if (off.add(safe(mode))) save();
    }

    /** Auto is on for this picture mode again. */
    void turnOn(String mode) {
        if (off.remove(safe(mode))) save();
    }

    /** Auto is on for every picture mode (the switch was turned on). */
    void turnOnAll() {
        if (!off.isEmpty()) {
            off.clear();
            save();
        }
    }

    /** The choice of an HDMI input: a token of {@link AutoColorSpace#CHOICES}, auto when none was made. */
    String choice(int port) {
        String c = inputs.get(port);
        return c == null ? AutoColorSpace.AUTO : c;
    }

    void choose(int port, String choice) {
        if (choice.equals(inputs.get(port))) return;
        if (AutoColorSpace.AUTO.equals(choice)) inputs.remove(port);
        else inputs.put(port, choice);
        save();
    }

    Set<String> offModes() { return new TreeSet<>(off); }

    /** The switch was turned off since the module last ran (the next start gives Auto back every picture mode). */
    boolean switchedOff() {
        boolean was = "1".equals(store.get(KEY_SWITCH));
        if (was) store.put(KEY_SWITCH, "");
        return was;
    }

    void markSwitchedOff() { store.put(KEY_SWITCH, "1"); }

    int slotCount() { return slots.size(); }

    /** No value of the user's to give back and no choice of an input. */
    boolean empty() { return slots.isEmpty() && inputs.isEmpty(); }

    // ---- storage: "1.movie.2=bt709:bt2020;..." , "movie,standard", "1=native_ext,3=bt709"
    private void load() {
        try {
            for (String t : split(store.get(KEY_SLOTS), ';')) {
                int eq = t.indexOf('=');
                int c = t.indexOf(':', eq + 1);
                if (eq <= 0 || c < 0) continue;
                slots.put(t.substring(0, eq), new String[] {clean(t.substring(eq + 1, c)), clean(t.substring(c + 1))});
            }
            for (String t : split(store.get(KEY_OFF), ',')) off.add(clean(t));
            for (String t : split(store.get(KEY_INPUTS), ',')) {
                int eq = t.indexOf('=');
                if (eq != 1 || t.charAt(0) < '1' || t.charAt(0) > '4') continue;
                String c = clean(t.substring(2));
                if (AutoColorSpace.isChoice(c)) inputs.put(t.charAt(0) - '0', c);
            }
        } catch (RuntimeException e) {
            slots.clear();                                       // anything unreadable: nothing remembered
            off.clear();
            inputs.clear();
        }
    }

    private void save() {
        StringBuilder s = new StringBuilder();
        for (Map.Entry<String, String[]> e : slots.entrySet()) {
            s.append(s.length() == 0 ? "" : ";").append(e.getKey()).append('=').append(e.getValue()[0]).append(':')
                    .append(e.getValue()[1]);
        }
        store.put(KEY_SLOTS, s.toString());
        store.put(KEY_OFF, String.join(",", off));
        StringBuilder i = new StringBuilder();
        for (Map.Entry<Integer, String> e : inputs.entrySet()) {
            i.append(i.length() == 0 ? "" : ",").append(e.getKey()).append('=').append(e.getValue());
        }
        store.put(KEY_INPUTS, i.toString());
    }

    private static String[] split(String s, char sep) {
        if (s == null || s.isEmpty()) return new String[0];
        return s.split(java.util.regex.Pattern.quote(String.valueOf(sep)));
    }

    /** Tokens only: a stored text with anything else in it is not ours. */
    private static String clean(String t) {
        if (!t.matches("[a-z0-9_.]*")) throw new IllegalArgumentException(t);
        return t;
    }
}
