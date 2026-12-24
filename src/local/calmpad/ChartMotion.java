package local.calmpad;

import android.content.Context;
import android.view.View;
import java.lang.ref.WeakReference;
import java.util.ArrayList;

/** Process-wide chart display preference and invalidation of live chart views. */
final class ChartMotion {
    static final int INSTANT = 0;
    static final int SMOOTH = 1;
    static final String PREF_FILE = "chart_display";
    static final String PREF_KEY = "motion_mode";

    private static final Object LOCK = new Object();
    private static final ArrayList<WeakReference<View>> VIEWS = new ArrayList<>();
    private static volatile int cachedMode = -1;
    private static volatile int version;

    private ChartMotion() {}

    static int mode(Context context) {
        int value = cachedMode;
        if (value < 0) {
            value = context.getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE)
                    .getInt(PREF_KEY, SMOOTH);
            if (value != INSTANT && value != SMOOTH) value = SMOOTH;
            cachedMode = value;
        }
        return value;
    }

    static boolean smooth(Context context) { return mode(context) == SMOOTH; }

    static int version() { return version; }

    static void setMode(Context context, int value) {
        if (value != INSTANT && value != SMOOTH) value = SMOOTH;
        context.getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE)
                .edit().putInt(PREF_KEY, value).apply();
        synchronized (LOCK) {
            cachedMode = value;
            version++;
        }
        invalidateRegistered();
    }

    static long delayFor(long intervalMs) { return ChartPlayback.delayFor(intervalMs); }

    /** Custom chart views register once; references never keep an Activity alive. */
    static void register(View view) {
        if (view == null) return;
        synchronized (LOCK) {
            if (VIEWS.size() > 96) pruneLocked();
            VIEWS.add(new WeakReference<>(view));
        }
    }

    private static void invalidateRegistered() {
        ArrayList<View> live = new ArrayList<>();
        synchronized (LOCK) {
            pruneLocked();
            for (WeakReference<View> reference : VIEWS) {
                View view = reference.get();
                if (view != null) live.add(view);
            }
        }
        for (View view : live) {
            if (view.isAttachedToWindow()) view.invalidate();
        }
    }

    private static void pruneLocked() {
        for (int i = VIEWS.size() - 1; i >= 0; i--) {
            if (VIEWS.get(i).get() == null) VIEWS.remove(i);
        }
    }
}
