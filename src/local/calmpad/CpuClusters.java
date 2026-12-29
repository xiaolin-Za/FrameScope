package local.calmpad;

/** Fixed index groups matching the original board layout, not inferred SoC topology. */
final class CpuClusters {
    private CpuClusters(){}
    static float maximum(float[] data,int begin,int end){
        if(data==null || data.length<end)return -1;
        float max=-1;
        for(int i=begin;i<end;i++)if(Float.isFinite(data[i])&&data[i]>0)max=Math.max(max,data[i]);
        return max;
    }
    static float sixMax(float[] values){return maximum(values,0,6);}
    static float twoMax(float[] values){return maximum(values,6,8);}
    static void update(float[] channels){
        float first=maximum(channels,15,21),second=maximum(channels,21,23);
        channels[4]=first>0?first:Float.NaN;
        channels[5]=second>0?second:Float.NaN;
    }
}