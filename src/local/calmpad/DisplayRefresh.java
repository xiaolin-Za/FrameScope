package local.calmpad;

import android.content.Context;
import android.content.SharedPreferences;
import android.view.Display;

/**
 * Optional, foreground-only display-mode request. The preference lives with
 * the app's other settings; nothing here writes a system-wide setting.
 */
final class DisplayRefresh {
    static final String PREFS = "rules";
    static final String KEY_ENABLED = "request_max_refresh";

    private DisplayRefresh() {}

    static boolean isEnabled(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getBoolean(KEY_ENABLED, false);
    }

    static boolean setEnabled(Context context, boolean enabled) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        return prefs.edit().putBoolean(KEY_ENABLED, enabled).commit();
    }

    /**
     * Choose the fastest mode that keeps the current panel resolution. This
     * avoids changing the desktop/layout size just to raise the refresh rate.
     */
    static Display.Mode highestSameResolutionMode(Display display) {
        if (display == null) return null;
        Display.Mode current = display.getMode();
        Display.Mode[] modes = display.getSupportedModes();
        if (modes == null || modes.length == 0) return null;
        Display.Mode best = null;
        for (Display.Mode mode : modes) {
            if (mode == null) continue;
            if (current != null && !sameResolution(current, mode)) continue;
            if (best == null
                    || mode.getRefreshRate() > best.getRefreshRate()
                    || (current != null && mode.getRefreshRate() == best.getRefreshRate()
                        && mode.getModeId() == current.getModeId())) {
                best = mode;
            }
        }
        return best;
    }

    static boolean sameResolution(Display.Mode a, Display.Mode b) {
        if (a == null || b == null) return false;
        int aw = a.getPhysicalWidth(), ah = a.getPhysicalHeight();
        int bw = b.getPhysicalWidth(), bh = b.getPhysicalHeight();
        return (aw == bw && ah == bh) || (aw == bh && ah == bw);
    }
}
