// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.soundinfo;

import android.content.pm.PackageManager;
import android.os.Bundle;
import android.widget.TextView;

import org.lumen.moduleapi.ModuleScreen;

/**
 * The module's screen (its "File access" row on the Sound page): asks Android for the permission to read the films on
 * this device and on USB (the film Kodi plays), says whether it is given, and how to let Kodi tell SoundInfo what it
 * plays. A settings screen, never shown over playback (the card over the film is Core's overlay).
 */
public final class SettingsActivity extends ModuleScreen {
    static final String[] MEDIA = {"android.permission.READ_MEDIA_VIDEO", "android.permission.READ_MEDIA_AUDIO"};
    private static final int ASK = 1;
    private TextView state;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        title(getText(R.string.soundinfo_access));
        state = status("");
        text(getText(R.string.soundinfo_kodi_hint));
        text(getText(R.string.soundinfo_what));
        if (!granted()) requestPermissions(MEDIA, ASK);
        show();
    }

    private boolean granted() {
        for (String p : MEDIA) if (checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) return false;
        return true;
    }

    private void show() {
        state.setText(granted() ? R.string.soundinfo_access_on : R.string.soundinfo_access_off);
    }

    @Override public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        super.onRequestPermissionsResult(code, perms, results);
        show();
    }
}
