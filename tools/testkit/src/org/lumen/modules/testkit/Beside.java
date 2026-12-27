// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.modules.testkit;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

import org.lumen.testkit.AppProcess;

/** For a Robolectric test of a screen or a service that asks Lumen Core on a thread of its own, beside the main thread: it waits for what comes, and only a hang reaches its limit. */
public final class Beside {
    private static final long LIMIT_S = 60;

    private Beside() { }

    /** Waits until {@code done}. {@code now} says what is there instead, if it never is. */
    public static void until(BooleanSupplier done, Supplier<?> now) throws InterruptedException {
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(LIMIT_S);
        for (;;) {
            AppProcess.settle();          // the main thread, and the threads with a looper that the test holds: a module service begins and ends on one
            if (done.getAsBoolean()) return;
            if (System.nanoTime() > end) throw new AssertionError("nothing comes any more, only this is there: " + now.get());
            Thread.sleep(5);
        }
    }

    /** All texts on the screen from the top to the bottom, as soon as {@code line} is among them. */
    public static List<String> texts(Activity screen, String line) throws InterruptedException {
        until(() -> texts(screen).contains(line), () -> texts(screen));
        return texts(screen);
    }

    /** The texts that are on the screen now. */
    public static List<String> texts(Activity screen) {
        List<String> out = new ArrayList<>();
        add(screen.findViewById(android.R.id.content), out);
        return out;
    }

    private static void add(View v, List<String> out) {
        if (v instanceof TextView) out.add(((TextView) v).getText().toString());
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) add(((ViewGroup) v).getChildAt(i), out);
    }
}
