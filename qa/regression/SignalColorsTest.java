package local.calmpad;

public final class SignalColorsTest {
 private static void eq(String name,int expected,int actual){
  if(expected!=actual)throw new AssertionError(name+": expected "+Integer.toHexString(expected)+" got "+Integer.toHexString(actual));
 }
 private static void load(String name,float value,int dark,int light){
  eq(name+" dark",dark,SignalColors.loadOnDark(value));
  eq(name+" light",light,SignalColors.loadOnLight(value));
 }
 private static void battery(String name,float value,int dark,int light){
  eq(name+" dark",dark,SignalColors.batteryTemperatureOnDark(value));
  eq(name+" light",light,SignalColors.batteryTemperatureOnLight(value));
 }
 public static void main(String[] args){
  load("load 0",0f,SignalColors.GREEN_DARK,SignalColors.GREEN_LIGHT);
  load("load 49.99",49.99f,SignalColors.GREEN_DARK,SignalColors.GREEN_LIGHT);
  load("load 50",50f,SignalColors.YELLOW_DARK,SignalColors.YELLOW_LIGHT);
  load("load 84.99",84.99f,SignalColors.YELLOW_DARK,SignalColors.YELLOW_LIGHT);
  load("load 85",85f,SignalColors.RED_DARK,SignalColors.RED_LIGHT);
  load("load 100",100f,SignalColors.RED_DARK,SignalColors.RED_LIGHT);
  load("load unknown",Float.NaN,SignalColors.NEUTRAL_DARK,SignalColors.NEUTRAL_LIGHT);
  load("load negative",-1f,SignalColors.NEUTRAL_DARK,SignalColors.NEUTRAL_LIGHT);
  load("load infinite",Float.POSITIVE_INFINITY,SignalColors.NEUTRAL_DARK,SignalColors.NEUTRAL_LIGHT);
  battery("battery 0",0f,SignalColors.GREEN_DARK,SignalColors.GREEN_LIGHT);
  battery("battery 37.99",37.99f,SignalColors.GREEN_DARK,SignalColors.GREEN_LIGHT);
  battery("battery 38",38f,SignalColors.YELLOW_DARK,SignalColors.YELLOW_LIGHT);
  battery("battery 44.99",44.99f,SignalColors.YELLOW_DARK,SignalColors.YELLOW_LIGHT);
  battery("battery 45",45f,SignalColors.RED_DARK,SignalColors.RED_LIGHT);
  battery("battery 100",100f,SignalColors.RED_DARK,SignalColors.RED_LIGHT);
  battery("battery unknown",Float.NaN,SignalColors.NEUTRAL_DARK,SignalColors.NEUTRAL_LIGHT);
  battery("battery negative",-1f,SignalColors.NEUTRAL_DARK,SignalColors.NEUTRAL_LIGHT);
  eq("HUD low load green",SignalColors.GREEN_DARK,SignalColors.loadOnHud(49.99f));
  eq("HUD mid load yellow",SignalColors.YELLOW_DARK,SignalColors.loadOnHud(50f));
  eq("HUD full load crimson",SignalColors.RED_HUD,SignalColors.loadOnHud(85f));
  eq("HUD 100% crimson",SignalColors.RED_HUD,SignalColors.loadOnHud(100f));
  eq("HUD load unknown",SignalColors.NEUTRAL_DARK,SignalColors.loadOnHud(Float.NaN));
  eq("HUD battery hot crimson",SignalColors.RED_HUD,SignalColors.batteryTemperatureOnHud(45f));
  eq("HUD battery warm yellow",SignalColors.YELLOW_DARK,SignalColors.batteryTemperatureOnHud(38f));
  eq("HUD battery normal green",SignalColors.GREEN_DARK,SignalColors.batteryTemperatureOnHud(37.99f));
  eq("HUD battery unknown",SignalColors.NEUTRAL_DARK,SignalColors.batteryTemperatureOnHud(-1f));
  if(SignalColors.RED_HUD==SignalColors.RED_DARK)throw new AssertionError("HUD crimson must differ from card red");
  System.out.println("PASS 43 boundary, HUD crimson and invalid-value assertions");
 }
}
