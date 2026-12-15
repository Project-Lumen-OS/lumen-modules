// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.mcpcm;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;

/** The module's screen (opened by its Sound row): Off / 5.1 PCM / 7.1 PCM, what Core says now, and the note. */
public final class SettingsActivity extends Activity {
    private final Handler main = new Handler(Looper.getMainLooper());

    /** The platform's dialog padding in pixels (the module keeps the device theme's own spacing). */
    static final class TypedValueCompat {
        static int px(android.util.TypedValue tv, android.content.res.Resources r) {
            return tv.type == android.util.TypedValue.TYPE_DIMENSION
                    ? android.util.TypedValue.complexToDimensionPixelSize(tv.data, r.getDisplayMetrics()) : 0;
        }
    }
    private TextView status;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        android.util.TypedValue tv = new android.util.TypedValue();
        getTheme().resolveAttribute(android.R.attr.dialogPreferredPadding, tv, true);
        int pad = TypedValueCompat.px(tv, getResources());
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad, pad, pad);
        TextView title = new TextView(this);
        title.setText(R.string.mcpcm_name);
        title.setTextAppearance(android.R.style.TextAppearance_DeviceDefault_Large);
        root.addView(title);
        RadioGroup g = new RadioGroup(this);
        Pcm.Choice now = PcmService.choice(this);
        int[] labels = {R.string.mcpcm_off, R.string.mcpcm_51, R.string.mcpcm_71};
        Pcm.Choice[] choices = Pcm.Choice.values();
        for (int k = 0; k < choices.length; k++) {
            RadioButton r = new RadioButton(this);
            r.setId(k + 1);
            r.setText(labels[k]);
            r.setChecked(choices[k] == now);
            final Pcm.Choice c = choices[k];
            r.setOnClickListener(v -> choose(c));
            g.addView(r);
        }
        root.addView(g);
        status = new TextView(this);
        status.setTextAppearance(android.R.style.TextAppearance_DeviceDefault_Medium);
        status.setPadding(0, pad / 2, 0, pad / 2);
        root.addView(status);
        TextView note = new TextView(this);
        note.setText(R.string.mcpcm_note);
        root.addView(note);
        root.setGravity(Gravity.TOP);
        setContentView(root, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private void choose(Pcm.Choice c) {
        getSharedPreferences(PcmService.PREFS, MODE_PRIVATE).edit().putString(PcmService.CHOICE, c.token).apply();
        PcmService.apply(this);
    }

    private final Runnable refresh = new Runnable() {
        @Override public void run() {
            Pcm.Choice c = PcmService.choice(SettingsActivity.this);
            Pcm.State s = PcmService.last;
            switch (Pcm.status(c, s)) {
                case OFF: status.setText(R.string.mcpcm_status_off); break;
                case ON: status.setText(getString(R.string.mcpcm_status_on, s.channels == 8 ? "7.1" : "5.1")); break;
                case BUSY: status.setText(R.string.mcpcm_status_busy); break;
                case REFUSED: status.setText(getString(R.string.mcpcm_status_refused, s.reason)); break;
                case NO_CORE: status.setText(R.string.mcpcm_status_no_core); break;
                default: status.setText(R.string.mcpcm_status_no_earc);
            }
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
