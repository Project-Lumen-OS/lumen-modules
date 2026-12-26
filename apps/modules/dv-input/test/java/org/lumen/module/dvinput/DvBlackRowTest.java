// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.dvinput;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;
import org.lumen.core.CoreCalls;
import org.lumen.core.CoreEvents;
import org.lumen.core.DvBlackCap;
import org.lumen.core.DvTarget;
import org.lumen.core.ModuleRowValues;
import org.lumen.core.ModuleSettings;
import org.lumen.moduleapi.CoreProtocol;
import org.lumen.moduleapi.ModuleLink;
import org.lumen.moduleapi.ModuleRows;
import org.lumen.modules.testkit.ModuleFiles;

/**
 * The Dolby Vision black level row on Lumen Core: its real row and place (assets/lumen_module) through Core's rows,
 * settings, events and dv_black (lumen-core ModuleRowValues, CoreEvents, DvBlackCap) over a fake unit whose vendor
 * writes its DV user files and reads them back. Stock by default and asks nothing; the user's pick reaches Core; a
 * refusal (no user files, a Core without dv_black) shows a notice and puts the row back to what is in effect, and the
 * module's own write is no pick; a restart sends the kept pick; Core that lost it gets it again, not at every poll;
 * the module's death gives the stock floor back.
 */
public final class DvBlackRowTest {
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

    static byte[] user(String tmin) {
        StringBuilder s = new StringBuilder();
        for (String h : new String[] {"[Global]", "[PictureMode = 0]", "[PictureMode = 1]", "[PictureMode = 2]"}) {
            s.append(h).append("\nTmax = 307.5000\nTmin = ").append(tmin).append("\nTgamma = 2.200\n\n");
        }
        return s.toString().getBytes(StandardCharsets.US_ASCII);
    }

    /** The vendor writes its table into the user files on a rebuild, then its DM reads them; the bridge's layer. */
    static final class Unit implements DvBlackCap.Unit {
        final Map<String, byte[]> real = new TreeMap<>();
        Map<String, byte[]> layer;
        boolean ro;
        double dm = 0.1;
        int calls;

        Unit(boolean files) {
            if (files) real.put("dolby_user_01.txt", user("0.1000"));
        }

        @Override public Map<String, byte[]> stock() { calls++; return new TreeMap<>(real); }

        @Override public int open() {
            calls++;
            if (layer == null) layer = new TreeMap<>(real);
            ro = false;
            return layer.size();
        }

        @Override public boolean rebuild() {
            calls++;
            Map<String, byte[]> v = layer != null ? layer : real;
            if (layer == null || !ro) for (String n : v.keySet()) v.put(n, user("0.1000"));
            for (byte[] f : v.values()) dm = DvTarget.tmins(f)[0];
            return true;
        }

        @Override public Map<String, byte[]> top() { calls++; return layer == null ? new TreeMap<>() : new TreeMap<>(layer); }

        @Override public boolean seal(Map<String, byte[]> files) {
            calls++;
            layer.putAll(files);
            ro = true;
            return true;
        }

        @Override public int layered() { return layer == null ? 0 : layer.size(); }

        @Override public String floor(int code) { return null; }

        @Override public boolean stale() { return false; }

        @Override public void stale(boolean on) {}
    }

    static final class Core {
        final Map<String, String> store = new HashMap<>();
        final CoreEvents events = new CoreEvents();
        final ModuleRowValues values;
        final DvBlackCap cap;
        final ModuleLink link;
        final CoreCalls.Caller me = new CoreCalls.Caller(true, false, "dvinput", 10060, PKG);

        Core(Unit unit, boolean withCap) {
            ModuleSettings.Store st = new ModuleSettings.Store() {
                @Override public Map<String, String> all(String pkg) { return new HashMap<>(store); }

                @Override public boolean put(String pkg, String k, String v) { store.put(k, v); return true; }

                @Override public boolean remove(String pkg, String k) { store.remove(k); return true; }
            };
            values = new ModuleRowValues(st, p -> PKG.equals(p) ? ROWS : null,
                    (k, v) -> events.post(CoreProtocol.EV_FEATURE, k + "=" + v));
            cap = new DvBlackCap(unit);
            Map<String, CoreCalls.Capability> caps = new HashMap<>();
            caps.put(CoreProtocol.CAP_ROWS, values);
            caps.put(CoreProtocol.CAP_SETTINGS, new ModuleSettings(st));
            caps.put(CoreProtocol.CAP_EVENTS, events);
            if (withCap) caps.put(CoreProtocol.CAP_DV_BLACK, cap);
            CoreCalls core = new CoreCalls(() -> null, () -> "", () -> 0L, caps);
            core.eventSeq(events::seq);
            link = new ModuleLink((op, x) -> core.call(me, op, x));
            link.call("info");
        }
    }

    private static final ModuleRows.Row ROW = ROWS.row(DvBlackRow.ROW);
    private final List<String> notices = new ArrayList<>();

    @Test void itsRowIsAChoiceThatIsStockAtFirst() {
        assertTrue(ROW != null && ROW.kind == ModuleRows.Kind.CHOICE && ROW.tokens().equals(Arrays.asList("stock", "corrected"))
                        && "stock".equals(ROW.value(null)) && "picture".equals(ROW.section) && "dvb_name".equals(ROW.title)
                        && "dvb_note".equals(ROW.summary()), "row: a choice stock / corrected, stock by default (beta until the live test), on the Picture page");
        assertTrue(ROWS.placesError() == null
                && ROW.beside().equals(Arrays.asList("picture.dv_screen", "hdmi.edid", "hdmi.range")), "places: beside the stock DV screen page, else the HDMI EDID version");
        assertNotNull(ROWS.row(DvInputs.ROW), "the dv_input row is still there");
    }

    @Test void theUsersPickReachesTheVendorAndGoesBack() {
        // installed, nothing kept: Core is asked nothing, the vendor's own files
        Unit unit = new Unit(true);
        Core c = new Core(unit, true);
        DvBlackRow black = new DvBlackRow(c.link, notices::add, PKG);
        black.begin();
        drain(c, black);
        assertTrue(unit.calls == 0 && unit.layer == null && "stock".equals(c.values.get(PKG, ROW)), "start, stock: nothing asked");

        // the user picks Corrected
        c.values.set(PKG, ROW, "corrected");
        drain(c, black);
        assertTrue(unit.dm == DvTarget.CORRECTED
                && unit.ro && Arrays.equals(unit.real.get("dolby_user_01.txt"), user("0.1000")) && notices.isEmpty()
                && "corrected".equals(black.want()) && "corrected".equals(c.values.get(PKG, ROW)), "corrected: the DM aims at 0.005 nit from the sealed layer, the real file untouched");
        int n = unit.calls;
        for (int k = 0; k < 3 * DvBlackRow.RETRY_POLLS; k++) drain(c, black);
        assertEquals(n, unit.calls, "Core holds it: the polls ask nothing again");

        // back to Stock
        c.values.set(PKG, ROW, "stock");
        drain(c, black);
        assertTrue(unit.dm == 0.1 && unit.layer != null && notices.isEmpty(), "stock: the DM aims at 0.1 nit again, in the layer");

        // Corrected again, then the module dies: Core's kill switch
        c.values.set(PKG, ROW, "corrected");
        drain(c, black);
        c.cap.clientGone(c.me);
        assertTrue(unit.dm == 0.1 && c.cap.applied().equals(DvBlackCap.STOCK), "the module's death: the stock floor back");
    }

    @Test void theKeptPickIsSentAtTheStartAndWhenCoreHasLostIt() {
        Unit unit = new Unit(true);
        // a restart with Corrected kept: sent at the start; Core's app restarts and loses it: sent again once
        Core c2 = new Core(unit, true);
        c2.values.set(PKG, ROW, "corrected");
        c2.link.events();
        Core[] cur = {c2};
        DvBlackRow again = new DvBlackRow((op, x) -> cur[0].link.call(op, x), notices::add, PKG);
        again.begin();
        assertTrue(unit.dm == DvTarget.CORRECTED && "corrected".equals(again.want()), "restart: the kept Corrected reaches Core at the start");
        cur[0] = new Core(unit, true);                          // Core's app restarted: no holder, the layer stays
        cur[0].values.set(PKG, ROW, "corrected");
        cur[0].link.events();
        unit.dm = 0.1;                                               // as if the vendor had read stock meanwhile
        int before = unit.calls;
        for (int k = 0; k < DvBlackRow.RETRY_POLLS - 1; k++) again.poll();
        assertTrue(unit.calls == before && unit.dm == 0.1, "Core lost the pick: nothing before the retry polls");
        again.poll();
        assertTrue(unit.dm == DvTarget.CORRECTED, "Core lost the pick: it gets it again");
        before = unit.calls;
        for (int k = 0; k < 3 * DvBlackRow.RETRY_POLLS; k++) again.poll();
        assertEquals(before, unit.calls, "Core holds it again: the polls ask nothing");
    }

    @Test void aUnitWithoutUserFilesGetsANoticeAndTheRowBack() {
        // a unit without user files: a notice, the row back to Stock, the module's own write is no pick
        Unit none = new Unit(false);
        Core c = new Core(none, true);
        DvBlackRow black = new DvBlackRow(c.link, notices::add, PKG);
        black.begin();
        c.values.set(PKG, ROW, "corrected");
        drain(c, black);
        drain(c, black);
        assertTrue(notices.equals(List.of(DvBlackRow.NOTICE_NONE))
                && "stock".equals(c.values.get(PKG, ROW)) && "stock".equals(black.want()) && none.calls == 1, "no user files: notice dvb_none, the row back to Stock, asked once");
    }

    @Test void aCoreWithoutTheCapabilityGetsANoticeAndTheRowBack() {
        // a Core without dv_black (API 10): a notice, the row back
        Core c = new Core(new Unit(true), false);
        DvBlackRow black = new DvBlackRow(c.link, notices::add, PKG);
        black.begin();
        c.values.set(PKG, ROW, "corrected");
        drain(c, black);
        drain(c, black);
        assertTrue(notices.equals(List.of(DvBlackRow.NOTICE_NONE))
                && "stock".equals(c.values.get(PKG, ROW)), "a Core without dv_black: notice dvb_none, the row back to Stock");
    }

    /** As the service does: a poll every POLL_MS (DvInputs' poll asks Core each time, so new events are seen), then
     *  Core's events as they come. */
    static void drain(Core c, DvBlackRow rule) {
        c.link.call("info");
        rule.poll();
        for (String[] e : c.link.events()) rule.event(e[0], e[1]);
    }
}
