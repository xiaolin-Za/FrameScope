package local.calmpad;
import android.content.Context;
import android.content.res.Configuration;
final class AppTheme {
 static final String KEY="appearance_v5";
 static final String[] names={"跟随系统","浅色","深色"};
 static boolean dark;
 static int mode(Context c){return Math.max(0,Math.min(2,c.getSharedPreferences("rules",0).getInt(KEY,0)));}
 static boolean night(Context c){
  int choice=mode(c);return choice==2||choice==0&&(c.getResources().getConfiguration().uiMode&Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES;
 }
 static int load(float value){return dark?SignalColors.loadOnDark(value):SignalColors.loadOnLight(value);}
 static int battery(float value){return dark?SignalColors.batteryTemperatureOnDark(value):SignalColors.batteryTemperatureOnLight(value);}
 static int tone(int day,int night){return dark?night:day;}
 static void install(RefreshActivity c){
  dark=night(c);c.setTheme(dark?android.R.style.Theme_Material_NoActionBar:android.R.style.Theme_Material_Light_NoActionBar);
  Main.refreshPalette();GpuLabActivity.refreshPalette();BenchmarkArchiveActivity.refreshPalette();
 }
}
