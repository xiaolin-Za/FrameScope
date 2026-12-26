package local.calmpad;

import android.app.Activity;
import android.content.res.Configuration;
import android.graphics.Insets;
import android.graphics.Rect;
import android.util.DisplayMetrics;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.WindowMetrics;

/**
 * One snapshot of the real window available to this Activity.
 * Page-specific thresholds remain in each page; they all read this source.
 */
final class AdaptiveMetrics {
    enum WidthClass { COMPACT, MEDIUM, EXPANDED, LARGE }
    enum HeightClass { COMPACT, MEDIUM, EXPANDED }

    static final int WIDTH_COMPACT_MAX=600;   // exclusive upper bound, dp
    static final int WIDTH_MEDIUM_MAX=840;
    static final int WIDTH_EXPANDED_MAX=1200;
    static final int HEIGHT_COMPACT_MAX=480;
    static final int HEIGHT_MEDIUM_MAX=900;
    static final float MIN_TEXT_SCALE=.85f,MAX_TEXT_SCALE=1.4f;

    final int windowWidthPx,windowHeightPx;
    final Insets safeInsets;
    final int safeWidthPx,safeHeightPx;
    final float density,fontScale,clampedFontScale;
    final int widthDp,heightDp,shortestDp;
    final WidthClass widthClass;
    final HeightClass heightClass;
    final boolean landscape,largeText;

    private AdaptiveMetrics(int widthPx,int heightPx,Insets safe,float density,float fontScale){
        windowWidthPx=Math.max(0,widthPx);
        windowHeightPx=Math.max(0,heightPx);
        safeInsets=safe==null?Insets.NONE:safe;
        safeWidthPx=Math.max(0,windowWidthPx-safeInsets.left-safeInsets.right);
        safeHeightPx=Math.max(0,windowHeightPx-safeInsets.top-safeInsets.bottom);
        float d=Float.isFinite(density)&&density>0?density:1f;
        float f=Float.isFinite(fontScale)&&fontScale>0?fontScale:1f;
        this.density=d;
        this.fontScale=f;
        clampedFontScale=clampTextScale(f);
        widthDp=(int)Math.floor(safeWidthPx/d);
        heightDp=(int)Math.floor(safeHeightPx/d);
        shortestDp=Math.min(widthDp,heightDp);
        widthClass=widthClass(widthDp);
        heightClass=heightClass(heightDp);
        landscape=safeWidthPx>safeHeightPx;
        largeText=f>=1.3f;
    }

    static AdaptiveMetrics of(Activity activity){
        WindowManager wm=activity.getWindowManager();
        WindowMetrics metrics=wm.getCurrentWindowMetrics();
        Rect bounds=metrics.getBounds();
        Insets safe=insetsOf(metrics.getWindowInsets(),false);
        DisplayMetrics dm=activity.getResources().getDisplayMetrics();
        Configuration config=activity.getResources().getConfiguration();
        return new AdaptiveMetrics(bounds.width(),bounds.height(),safe,dm.density,config.fontScale);
    }

    /** Window bounds are in the same pixel coordinate space as the root view. */
    static Insets insetsOf(WindowInsets insets,boolean includeIme){
        int types=WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout();
        if(includeIme)types|=WindowInsets.Type.ime();
        return insets.getInsets(types);
    }

    static WidthClass widthClass(int dp){
        if(dp<WIDTH_COMPACT_MAX)return WidthClass.COMPACT;
        if(dp<WIDTH_MEDIUM_MAX)return WidthClass.MEDIUM;
        if(dp<WIDTH_EXPANDED_MAX)return WidthClass.EXPANDED;
        return WidthClass.LARGE;
    }

    static HeightClass heightClass(int dp){
        if(dp<HEIGHT_COMPACT_MAX)return HeightClass.COMPACT;
        if(dp<HEIGHT_MEDIUM_MAX)return HeightClass.MEDIUM;
        return HeightClass.EXPANDED;
    }

    static float clampTextScale(float scale){
        return Math.max(MIN_TEXT_SCALE,Math.min(MAX_TEXT_SCALE,scale));
    }

    boolean compactWidth(){return widthClass==WidthClass.COMPACT;}
    boolean wide(){return widthClass==WidthClass.EXPANDED||widthClass==WidthClass.LARGE;}
    boolean compactHeight(){return heightClass==HeightClass.COMPACT;}
    int dp(float value){return Math.round(value*density);}
    float scaledDensity(){return density*clampedFontScale;}
}
