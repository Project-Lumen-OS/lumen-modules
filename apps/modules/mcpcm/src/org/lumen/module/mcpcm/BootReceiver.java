// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.mcpcm;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** After a boot, and after an update of the module, which ends its service, it runs again when 5.1 or 7.1 is chosen. */
public final class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        boolean ours = Intent.ACTION_BOOT_COMPLETED.equals(i.getAction()) || Intent.ACTION_MY_PACKAGE_REPLACED.equals(i.getAction());
        if (ours && PcmService.choice(c) != Pcm.Choice.OFF) PcmService.apply(c);
    }
}
