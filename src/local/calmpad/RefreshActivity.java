package local.calmpad;

import android.app.Activity;
import android.view.Display;
import android.view.Window;
import android.view.WindowManager;

/**
 * Applies the optional maximum-refresh request only to this Activity's window
 * while it is resumed. The original window preferences are restored on pause
 * (and immediately when the user switches the option off).
 */
public abstract class RefreshActivity extends Activity {
    private boolean night;
    @Override protected void onCreate(android.os.Bundle state){
        AppTheme.install(this);night=AppTheme.dark;
        super.onCreate(state);
        getWindow().getDecorView().setForceDarkAllowed(false);
        getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Main.BG));
    }
    private boolean baselineSaved;
    private int originalModeId;
    private float originalRefreshRate;
    private boolean applied;
    private int appliedHz;

    @Override protected void onResume() {
        super.onResume();
        if(night!=AppTheme.night(this)){recreate();return;}
        if (DisplayRefresh.isEnabled(this)) applyMaxRefreshRequest();
    }

    @Override protected void onPause() {
        restoreRefreshRequest();
        super.onPause();
    }

    /** Returns the requested integer Hz, or -1 when no matching mode was found. */
    protected int applyMaxRefreshRequest() {
        if (!DisplayRefresh.isEnabled(this)) {
            restoreRefreshRequest();
            return -1;
        }
        Window window = getWindow();
        WindowManager.LayoutParams attrs = window.getAttributes();
        if (!baselineSaved) {
            originalModeId = attrs.preferredDisplayModeId;
            originalRefreshRate = attrs.preferredRefreshRate;
            baselineSaved = true;
        }
        Display.Mode mode = DisplayRefresh.highestSameResolutionMode(
                window.getWindowManager().getDefaultDisplay());
        if (mode == null) {
            restoreRefreshRequest();
            return -1;
        }
        attrs.preferredDisplayModeId = mode.getModeId();
        attrs.preferredRefreshRate = mode.getRefreshRate();
        window.setAttributes(attrs);
        applied = true;
        appliedHz = Math.round(mode.getRefreshRate());
        return appliedHz;
    }

    protected void restoreRefreshRequest() {
        if (!baselineSaved || !applied) return;
        Window window = getWindow();
        WindowManager.LayoutParams attrs = window.getAttributes();
        attrs.preferredDisplayModeId = originalModeId;
        attrs.preferredRefreshRate = originalRefreshRate;
        window.setAttributes(attrs);
        applied = false;
        appliedHz = 0;
    }

    /** Save the option and apply or restore it on the current foreground window. */
    protected int setMaxRefreshOption(boolean enabled) {
        if (!DisplayRefresh.setEnabled(this, enabled)) return -1;
        if (enabled) return applyMaxRefreshRequest();
        restoreRefreshRequest();
        return 0;
    }

    protected boolean refreshRequestApplied() { return applied; }
    protected int requestedRefreshHz() { return appliedHz; }
}
