package local.calmpad;

public final class AdaptiveMetricsTest {
    static void same(Object a,Object b,String what){if(a!=b)throw new AssertionError(what+": "+a+" != "+b);}
    static void sameFloat(float a,float b,String what){if(Float.floatToIntBits(a)!=Float.floatToIntBits(b))throw new AssertionError(what+": "+a+" != "+b);}
    public static void main(String[] args){
        same(AdaptiveMetrics.widthClass(0),AdaptiveMetrics.WidthClass.COMPACT,"width 0");
        same(AdaptiveMetrics.widthClass(599),AdaptiveMetrics.WidthClass.COMPACT,"width 599");
        same(AdaptiveMetrics.widthClass(600),AdaptiveMetrics.WidthClass.MEDIUM,"width 600");
        same(AdaptiveMetrics.widthClass(839),AdaptiveMetrics.WidthClass.MEDIUM,"width 839");
        same(AdaptiveMetrics.widthClass(840),AdaptiveMetrics.WidthClass.EXPANDED,"width 840");
        same(AdaptiveMetrics.widthClass(1199),AdaptiveMetrics.WidthClass.EXPANDED,"width 1199");
        same(AdaptiveMetrics.widthClass(1200),AdaptiveMetrics.WidthClass.LARGE,"width 1200");
        same(AdaptiveMetrics.widthClass(1600),AdaptiveMetrics.WidthClass.LARGE,"width 1600");
        same(AdaptiveMetrics.heightClass(479),AdaptiveMetrics.HeightClass.COMPACT,"height 479");
        same(AdaptiveMetrics.heightClass(480),AdaptiveMetrics.HeightClass.MEDIUM,"height 480");
        same(AdaptiveMetrics.heightClass(899),AdaptiveMetrics.HeightClass.MEDIUM,"height 899");
        same(AdaptiveMetrics.heightClass(900),AdaptiveMetrics.HeightClass.EXPANDED,"height 900");
        sameFloat(AdaptiveMetrics.clampTextScale(.5f),.85f,"small font clamp");
        sameFloat(AdaptiveMetrics.clampTextScale(1f),1f,"normal font");
        sameFloat(AdaptiveMetrics.clampTextScale(1.3f),1.3f,"large font");
        sameFloat(AdaptiveMetrics.clampTextScale(2f),1.4f,"huge font clamp");
        System.out.println("PASS AdaptiveMetricsTest (16 assertions: width/height classes and text-scale clamp)");
    }
}