// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.mcpcm;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;

import org.lumen.moduleapi.ModuleScreen;

/** The module's screen (opened by its Sound row): Off / 5.1 PCM / 7.1 PCM, what Core says now, and the note. */
public final class SettingsActivity extends ModuleScreen {
    private final Handler main = new Handler(Looper.getMainLooper());
    private TextView status;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        title(getText(R.string.mcpcm_name));
        RadioGroup g = add(new RadioGroup(this));
        Pcm.Choice now = PcmService.choice(this);
        int[] labels = {R.string.mcpcm_off, R.string.mcpcm_51, R.string.mcpcm_71};
        for (Pcm.Choice c : Pcm.Choice.values()) {
            RadioButton r = new RadioButton(this);
            r.setId(c.ordinal() + 1);
            r.setText(labels[c.ordinal()]);
            r.setChecked(c == now);
            r.setOnClickListener(v -> choose(c));
            g.addView(r);
        }
        status = status("");
        text(getText(R.string.mcpcm_note));
    }

    private void choose(Pcm.Choice c) {
        getSharedPreferences(PcmService.PREFS, MODE_PRIVATE).edit().putString(PcmService.CHOICE, c.token).apply();
        PcmService.apply(this);
    }

    private final Runnable refresh = new Runnable() {
        @Override public void run() {
            Pcm.Choice c = PcmService.choice(SettingsActivity.this);
            Pcm.State s = PcmService.last;
            status.setText(switch (Pcm.status(c, s)) {
                case OFF -> getString(R.string.mcpcm_status_off);
                case ON -> getString(R.string.mcpcm_status_on, s.channels == 8 ? "7.1" : "5.1");
                case BUSY -> getString(R.string.mcpcm_status_busy);
                case REFUSED -> getString(R.string.mcpcm_status_refused, s.reason);
                case NO_CORE -> getString(R.string.mcpcm_status_no_core);
                case NO_EARC -> getString(R.string.mcpcm_status_no_earc);
            });
            main.postDelayed(this, 1_000L);
        }
    };

    @Override protected void onResume() {
        super.onResume();
        main.post(refresh);
    }

    @Override protected void onPause() {
        main.removeCallbacks(refresh);
        super.onPause();
    }
}
