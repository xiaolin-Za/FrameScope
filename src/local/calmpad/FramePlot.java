package local.calmpad;
import android.graphics.*;
import android.view.*;
import java.util.ArrayList;

/** Time-bucket peaks, preserving true timestamps. Blank space is unsampled. */
final class FramePlot extends View {
    private final FrameWindow.Summary data;
    private final ArrayList<Sample> samples;
    private final ArrayList<Plot> group;
    private final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float scale;
    private final Path regular=new Path(),spikes=new Path();
    private final int maximum;
    private long at;
    private int us;
    private String cursorLabel="";
    FramePlot(Main owner,FrameWindow.Summary data,ArrayList<Sample> samples,ArrayList<Plot> group){
        super(owner);this.data=data;this.samples=samples;this.group=group;
        scale=getResources().getDisplayMetrics().density;
        maximum=Math.max(60,(int)Math.ceil(data.slowUs/20000.)*20);
        setContentDescription("逐帧峰值，左右拖动定位采样");
        focus(data.slowAtUs,(int)data.slowUs,false);
    }
    float x(long stamp){return 46+(getWidth()/scale-58)*(float)stamp/data.durationUs;}
    float y(float ms){return getHeight()/scale-27-(getHeight()/scale-67)*ms/maximum;}
    protected void onSizeChanged(int w,int h,int oldW,int oldH){
        regular.rewind();spikes.rewind();
        for(int i=0;i<data.peakUs.length;i++){
            int v=data.peakUs[i];if(v==0)continue;
            Path path=v>50000?spikes:regular;float x=x(data.peakAt[i]);
            path.moveTo(x,y(0));path.lineTo(x,y(v/1000f));
        }
    }
    protected void onDraw(Canvas c){
        c.save();c.scale(scale,scale);float w=getWidth()/scale;
        ink.setStyle(Paint.Style.FILL);ink.setTextSize(12);ink.setColor(Main.INK);
        c.drawText(cursorLabel,6,22,ink);
        for(int i=0;i<=4;i++){
            int tick=maximum*i/4;float y=y(tick);
            ink.setColor(0xffd9e6e1);ink.setStrokeWidth(1);c.drawLine(46,y,w-12,y,ink);
            ink.setColor(Main.SOFT);c.drawText(Integer.toString(tick),3,y+3,ink);
        }
        c.drawText("0 s",46,getHeight()/scale-6,ink);
        c.drawText(Lab.duration(data.durationUs/1000),w-72,getHeight()/scale-6,ink);
        ink.setStrokeWidth(Math.max(1,(w-58)/1024));ink.setStyle(Paint.Style.STROKE);
        ink.setColor(0xff0b947b);c.drawPath(regular,ink);ink.setColor(0xffd66031);c.drawPath(spikes,ink);
        ink.setColor(Main.INK);ink.setStrokeWidth(1);c.drawLine(x(at),37,x(at),y(0),ink);
        ink.setStyle(Paint.Style.FILL);c.drawCircle(x(at),y(us/1000f),4,ink);c.restore();
    }
    void focus(long time,int duration,boolean sync){
        at=time;us=duration;
        int i=closestSample(samples,at);
        Sample s=samples.get(i);
        cursorLabel=Sample.fmt(at/1e6,3)+" 秒    "+Sample.fmt(us/1000.,2)+" ms    采样偏移 "+Sample.fmt((s.time*1000-at)/1000.,0)+" ms";
        if(sync)for(Plot plot:group){plot.cursor=i;plot.invalidate();}
        invalidate();
    }
    static int closestSample(ArrayList<Sample> samples,long at){
        int lo=0,hi=samples.size()-1;
        while(lo<hi){int mid=(hi+lo)/2;if(samples.get(mid).time*1000<at)lo=mid+1;else hi=mid;}
        if(lo>0&&at-samples.get(lo-1).time*1000<samples.get(lo).time*1000-at)lo--;
        return lo;
    }
    float sx,sy;
    public boolean onTouchEvent(MotionEvent e){
        if(e.getActionMasked()==MotionEvent.ACTION_CANCEL)return true;
        if(e.getActionMasked()==MotionEvent.ACTION_DOWN){sx=e.getX();sy=e.getY();}
        if(e.getActionMasked()==MotionEvent.ACTION_MOVE&&Math.abs(sx-e.getX())>Math.abs(sy-e.getY()))getParent().requestDisallowInterceptTouchEvent(true);
        long when=(long)(data.durationUs*(e.getX()/scale-46)/Math.max(1,getWidth()/scale-58));
        int i=data.closest(when);if(i>=0)focus(data.peakAt[i],data.peakUs[i],true);
        return true;
    }
}
