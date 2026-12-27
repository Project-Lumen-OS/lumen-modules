// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.dvinput;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;
import org.lumen.core.CoreCalls;
import org.lumen.core.CoreEvents;
import org.lumen.core.EdidCap;
import org.lumen.core.EdidDolby;
import org.lumen.core.HdmiAudioCap;
import org.lumen.core.ModuleRowValues;
import org.lumen.core.ModuleSettings;
import org.lumen.moduleapi.CoreProtocol;
import org.lumen.moduleapi.ModuleLink;
import org.lumen.moduleapi.ModuleRows;
import org.lumen.modules.testkit.ModuleFiles;

/**
 * Dolby Vision on this input on Lumen Core: its real rows and places (assets/lumen_module) through Core's rows,
 * settings, events and hdmi_dv (lumen-core ModuleRowValues, ModuleSettings, CoreEvents, HdmiAudioCap) over a fake unit
 * with three HDMI inputs whose files carry the Dolby block and a fourth without it. The user's pick reaches Core for the
 * input on screen and is kept per input, the row follows the input on screen, the module's own row writes are no
 * picks, a pick without an HDMI input with Dolby Vision on screen or a refusal shows a notice and puts the row back,
 * a restart sends the kept list in one bind, Core that lost the list gets it again (not at every poll), and Core's kill
 * switch gives the stock EDID back when the module dies.
 */
public final class DvInputsTest {
    private static final String PKG = "org.lumen.module.dvinput";
    private static final ModuleRows ROWS = rows();

    /** The module's rows and places as the menu reads them. */
    private static ModuleRows rows() {
        try {
            return ModuleRows.parse(ModuleFiles.text("assets/lumen_module/rows.tsv"), ModuleFiles.text("assets/lumen_module/places.tsv"));
        } catch (ModuleRows.Bad e) {
            throw new AssertionError(e);
        }
    }

    /** An input EDID like the stock ones: LPCM 2ch, FL/FR, and (dv) the Dolby VSVDB. */
    static byte[] edid(boolean dv) {
        byte[] e = new byte[256];
        int[] head = {0x00, 0xFF, 0xFF, 0xFF, 0xFF, 0xFF, 0xFF, 0x00};
        for (int k = 0; k < head.length; k++) e[k] = (byte) head[k];
        e[126] = 1;
        sum(e, 0);
        int[] cta = {0x02, 0x03, 0x00, 0x00, 0x23, 0x09, 0x7F, 0x07, 0x83, 0x01, 0x00, 0x00};
        int[] vsvdb = {0xEB, 0x01, 0x46, 0xD0, 0x00, 0x48, 0x03, 0x76, 0x82, 0x5E, 0x6D, 0x95};
        int n = 0;
        for (int b : cta) e[128 + n++] = (byte) b;
        if (dv) for (int b : vsvdb) e[128 + n++] = (byte) b;
        e[130] = (byte) n;
        sum(e, 128);
        return e;
    }

    static void sum(byte[] e, int block) {
        int s = 0;
        for (int k = 0; k < 127; k++) s += e[block + k] & 0xFF;
        e[block + 127] = (byte) ((256 - (s & 0xFF)) & 0xFF);
    }

    static final class Unit implements HdmiAudioCap.Unit {
        final Map<String, byte[]> stock = new LinkedHashMap<>();
        final List<String> trace = new ArrayList<>();
        Map<String, byte[]> bound;
        int shown;
        boolean bindOk = true;

        Unit() {
            for (int p = 1; p <= 3; p++) {
                stock.put("edid14_" + p + ".bin", edid(true));
                stock.put("edid20_non_hrr_" + p + ".bin", edid(true));
            }
            stock.put("edid21_4.bin", edid(false));
        }

        @Override public boolean earcLinked() { return true; }

        @Override public Map<String, byte[]> stock() { return stock; }

        @Override public boolean bind(Map<String, byte[]> files) {
            trace.add("bind " + new TreeSet<>(files.keySet()));
            if (bindOk) bound = files;
            return bindOk;
        }

        @Override public boolean unbind() {
            trace.add("unbind");
            bound = null;
            return true;
        }

        @Override public int shownPort() { return shown; }

        @Override public boolean reload(int port, String why) {
            trace.add("reload " + port);
            return true;
        }

        @Override public String route() { return "dsp"; }

        /** The inputs whose bound files lack the Dolby block. */
        Set<Integer> dvOff() {
            Set<Integer> s = new TreeSet<>();
            if (bound != null) for (Map.Entry<String, byte[]> f : bound.entrySet()) {
                if (!EdidDolby.hasDv(f.getValue())) s.add(EdidCap.port(f.getKey()));
            }
            return s;
        }
    }

    // ------------------------------------------------------------------ the module on Core
    private final Map<String, String> store = new HashMap<>();
    private final CoreEvents events = new CoreEvents();
    private final Unit unit = new Unit();
    private final HdmiAudioCap cap = new HdmiAudioCap(unit);
    private final CoreCalls.Caller me = new CoreCalls.Caller(true, false, "dvinput", 10060, PKG);
    private final List<String> notices = new ArrayList<>();
    private final ModuleRows.Row row = ROWS.row(DvInputs.ROW);
    private final ModuleRowValues values;
    private final CoreCalls core;
    private ModuleLink link;
    private DvInputs rule;

    public DvInputsTest() {
        ModuleSettings.Store st = new ModuleSettings.Store() {
            @Override public Map<String, String> all(String pkg) { return new HashMap<>(store); }

            @Override public boolean put(String pkg, String k, String v) { store.put(k, v); return true; }

            @Override public boolean remove(String pkg, String k) { store.remove(k); return true; }
        };
        values = new ModuleRowValues(st, p -> PKG.equals(p) ? ROWS : null, (k, v) -> events.post(CoreProtocol.EV_FEATURE, k + "=" + v));
        Map<String, CoreCalls.Capability> caps = new HashMap<>();
        caps.put(CoreProtocol.CAP_ROWS, values);
        caps.put(CoreProtocol.CAP_SETTINGS, new ModuleSettings(st));
        caps.put(CoreProtocol.CAP_EVENTS, events);
        caps.put(CoreProtocol.CAP_HDMI_AUDIO, cap);
        caps.put(CoreProtocol.CAP_HDMI_DV, cap.dolby());
        core = new CoreCalls(() -> null, () -> "", () -> 0L, caps);
        core.eventSeq(events::seq);
        cap.learn();                                                    // Core's read at its start
    }

    /** The module's process starts with input {@code port} on screen: its own line to Core. */
    private void start(int port) {
        unit.trace.clear();
        unit.shown = port;
        link = new ModuleLink((op, x) -> core.call(me, op, x));
        rule = new DvInputs(link, notices::add, PKG);
        link.call("info");
        rule.begin();
        drain();
    }

    /** Input {@code port} comes on screen, and what is asked from now on is written down anew. */
    private void shows(int port) {
        unit.trace.clear();
        unit.shown = port;
        drain();
    }

    /** The user's pick on the row. */
    private void pick(String token) {
        values.set(PKG, row, token);
        drain();
    }

    private String row() { return values.get(PKG, row); }

    /** As the service does: a poll every POLL_MS, Core's events as they come. */
    private void drain() {
        rule.poll();
        for (String[] e : link.events()) rule.event(e[0], e[1]);
    }

    @Test void itsRowIsAChoiceThatIsNeverOff() {
        assertTrue(row != null && row.kind == ModuleRows.Kind.CHOICE && row.tokens().equals(Arrays.asList("dv", "hdr10"))
                        && "dv".equals(row.value(null)) && row.runs() && row.on("dv") && row.on("hdr10")
                        && row.pinnable(ModuleRows.Pin.QUICK) && row.pinnable(ModuleRows.Pin.KEYS)
                        && "picture".equals(row.section) && "dvin_name".equals(row.title) && "dvin_note".equals(row.summary()), "row: a choice dv / hdr10 (never off: the module runs while installed), dv by default, quick menu and keys");
        assertTrue(ROWS.placesError() == null
                && row.beside().equals(Arrays.asList("hdmi.edid", "hdmi.range")), "places: beside the HDMI EDID version row, else the HDMI range");
    }

    @Test void withoutAKeptChoiceNothingIsBound() {
        start(2);
        assertTrue(unit.trace.isEmpty() && "dv".equals(row()), "start without a kept choice: nothing bound, the row On");
    }

    @Test void offReachesTheInputOnScreenAndIsKept() {
        start(2);
        pick("hdr10");
        assertTrue(unit.dvOff().equals(Set.of(2))
                && unit.trace.equals(List.of("bind [edid14_2.bin, edid20_non_hrr_2.bin]", "reload 2")), "off on input 2: its Dolby files bound without the block, input 2 reloaded");
        assertTrue("2".equals(store.get(DvInputs.KEY)) && rule.off().equals(Set.of(2)), "off on input 2: kept");
    }

    @Test void eachInputHasItsOwnChoiceAndTheRowShowsTheOneOnScreen() {
        start(2);
        pick("hdr10");
        shows(1);
        drain();                                                        // the module's own write of the row is no pick
        assertTrue("dv".equals(row())
                && unit.dvOff().equals(Set.of(2)) && unit.trace.isEmpty() && rule.off().equals(Set.of(2)), "input 1 on screen: the row On, input 2 still off, nothing bound again");
        pick("hdr10");                                                  // and off on input 1 too
        assertTrue(unit.dvOff().equals(Set.of(1, 2)) && "1,2".equals(store.get(DvInputs.KEY)), "off on input 1 too: one bind of both");
        shows(2);
        assertEquals("hdr10", row(), "back on input 2: the row Off");
        unit.trace.clear();
        pick("dv");
        assertTrue(unit.dvOff().equals(Set.of(1))
                && unit.trace.equals(List.of("bind [edid14_1.bin, edid20_non_hrr_1.bin]", "reload 2"))
                && "1".equals(store.get(DvInputs.KEY)), "on again on input 2: only input 1 stays off, input 2 reloaded");
    }

    @Test void aPickWithoutADolbyInputOnScreenIsTakenBackWithANotice() {
        start(1);
        pick("hdr10");
        shows(0);
        pick("hdr10");
        assertTrue(notices.equals(List.of(DvInputs.NOTICE_NONE))
                && "dv".equals(row()) && unit.trace.isEmpty() && rule.off().equals(Set.of(1)), "no input on screen: notice, the row back to On, nothing bound");
        shows(4);
        pick("hdr10");
        assertTrue(notices.size() == 2 && "dv".equals(row())
                && unit.trace.isEmpty(), "input 4 without Dolby Vision: notice, the row back");
    }

    @Test void aRefusalLeavesTheKeptChoicesAndCoreGetsTheLostListAgain() {
        start(1);
        pick("hdr10");
        shows(3);
        unit.bindOk = false;                                            // the bridge fails
        pick("hdr10");
        assertTrue(notices.get(notices.size() - 1).equals(DvInputs.NOTICE_FAILED)
                && "dv".equals(row()) && "1".equals(store.get(DvInputs.KEY)) && rule.off().equals(Set.of(1)), "bridge failed: notice, the row back to On, input 3 not kept");
        unit.bindOk = true;
        unit.trace.clear();                                             // the failure dropped the list in Core: sent again, not at every poll
        for (int k = 0; k < DvInputs.RETRY_POLLS - 1; k++) rule.poll();
        int before = unit.trace.size();
        rule.poll();
        assertTrue(before == 0 && unit.dvOff().equals(Set.of(1)), "lost list sent again once after the pause");
    }

    @Test void theDeathOfTheModuleGivesTheStockEdidBack() {
        start(1);
        pick("hdr10");
        shows(3);
        rule.end();
        assertTrue(unit.trace.isEmpty(), "stop: no call of the module's own");
        core.clientGone(me);
        assertTrue(unit.bound == null && unit.trace.equals(List.of("unbind")), "module died: every input stock again");
    }

    @Test void aRestartSendsTheKeptListInOneBind() {
        store.put(DvInputs.KEY, "3,2,9,x,4");                           // 9 and x are no inputs, 4 has no Dolby block
        start(3);
        assertTrue(unit.dvOff().equals(Set.of(2, 3))
                && unit.trace.get(0).equals("bind [edid14_2.bin, edid14_3.bin, edid20_non_hrr_2.bin, edid20_non_hrr_3.bin]")
                && "hdr10".equals(row()) && "2,3".equals(store.get(DvInputs.KEY)), "restart: the kept list in one bind, the row of input 3 Off, the list cleaned");
    }

    @Test void onlyTheFourInputsAreReadFromTheKeptText() {
        assertTrue(DvInputs.parse("1, 3,5,0,a,,2").equals(Set.of(1, 2, 3)) && DvInputs.parse("").isEmpty(), "parse");
    }
}
