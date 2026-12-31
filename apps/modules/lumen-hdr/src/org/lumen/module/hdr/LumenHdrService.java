// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.hdr;

import org.lumen.moduleapi.ModuleService;
import org.lumen.moduleapi.RowNote;

/**
 * The service of the row Pause with HGiG: Lumen Core binds it while the row is on and Android is awake (ModuleService). The rule is
 * {@link HgigPause}, on a thread of its own, because a change waits for the root loader. The curve itself needs no service: it is in the kernel.
 */
public final class LumenHdrService extends ModuleService {
    @Override protected String tag() { return MainActivity.TAG; }

    @Override protected void begin() {
        RowNote note = new RowNote(link, HgigPause.ROW);
        HgigPause rule = new HgigPause(link, AppSide.loader(this, link, null), AppSide::now, line -> note.say(line == null ? null : text(line)));
        work(rule::step);
        onEnd(rule::end);
        onEnd(note::end);
    }
}
