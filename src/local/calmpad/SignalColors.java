package local.calmpad;

/**
 * Shared semantic colours for load bars and battery temperature.
 *
 * Load: green below 50%, yellow from 50% to below 85%, red at 85% or above.
 * Battery temperature: yellow from 38°C, red from 45°C; below that is green.
 * Dark variants are used on dark cards/HUD, light variants on white or peach cards.
 * Unknown, negative and non-finite readings stay neutral instead of turning red.
 */
final class SignalColors {
 static final float LOAD_YELLOW=50f,LOAD_RED=85f;
 static final float BATTERY_TEMP_YELLOW=38f,BATTERY_TEMP_RED=45f;

 static final int GREEN_DARK=0xff05d98d,YELLOW_DARK=0xffffd166,RED_DARK=0xffff786f;
 static final int GREEN_LIGHT=0xff067f67,YELLOW_LIGHT=0xff9f6500,RED_LIGHT=0xffc43a30;
 // HUD full load: a saturated crimson, not the pale coral used on dark cards
 // and not a dim/brown red. It remains readable over the translucent charcoal.
 static final int RED_HUD=0xffff3f55;
 static final int NEUTRAL_DARK=0xffffffff,NEUTRAL_LIGHT=0xff1d3534;

 private SignalColors(){}

 static int loadOnDark(float percent){
  if(!Float.isFinite(percent)||percent<0f)return NEUTRAL_DARK;
  return percent>=LOAD_RED?RED_DARK:percent>=LOAD_YELLOW?YELLOW_DARK:GREEN_DARK;
 }

 static int loadOnLight(float percent){
  if(!Float.isFinite(percent)||percent<0f)return NEUTRAL_LIGHT;
  return percent>=LOAD_RED?RED_LIGHT:percent>=LOAD_YELLOW?YELLOW_LIGHT:GREEN_LIGHT;
 }

 static int batteryTemperatureOnDark(float celsius){
  if(!Float.isFinite(celsius)||celsius<0f)return NEUTRAL_DARK;
  return celsius>=BATTERY_TEMP_RED?RED_DARK:celsius>=BATTERY_TEMP_YELLOW?YELLOW_DARK:GREEN_DARK;
 }

 /** HUD uses the same thresholds and green/yellow, but full-load red is crimson. */
 static int loadOnHud(float percent){
  if(!Float.isFinite(percent)||percent<0f)return NEUTRAL_DARK;
  return percent>=LOAD_RED?RED_HUD:percent>=LOAD_YELLOW?YELLOW_DARK:GREEN_DARK;
 }

 static int batteryTemperatureOnHud(float celsius){
  if(!Float.isFinite(celsius)||celsius<0f)return NEUTRAL_DARK;
  return celsius>=BATTERY_TEMP_RED?RED_HUD:celsius>=BATTERY_TEMP_YELLOW?YELLOW_DARK:GREEN_DARK;
 }

 static int batteryTemperatureOnLight(float celsius){
  if(!Float.isFinite(celsius)||celsius<0f)return NEUTRAL_LIGHT;
  return celsius>=BATTERY_TEMP_RED?RED_LIGHT:celsius>=BATTERY_TEMP_YELLOW?YELLOW_LIGHT:GREEN_LIGHT;
 }
}
