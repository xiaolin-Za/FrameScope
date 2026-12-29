package local.calmpad;
import java.util.Arrays;

/** Actual presentation intervals within a SurfaceFlinger snapshot.
 * Never fabricate intervals between unrelated snapshots or across gaps. */
final class FrameWindow {
    private static final long WINDOW=1_100_000_000L, STALE=500_000_000L;
    static long[] timestamps(String output,long now){
        long[] buf=new long[160];int n=0;
        for(int i=0;i<output.length();){
            int end=output.indexOf('\n',i);if(end<0)end=output.length();
            int j=i;i=end+1;
            while(j<end&&output.charAt(j)<=' ')j++;
            int a=j;while(j<end&&output.charAt(j)>' ')j++;
            if(a==j||j==end)continue;
            while(j<end&&output.charAt(j)<=' ')j++;
            int b=j;while(j<end&&output.charAt(j)>' ')j++;
            int e=j;while(j<end&&output.charAt(j)<=' ')j++;
            if(j==end||b==e)continue;
            try{
                long t=Long.parseLong(output.substring(b,e));
                if(t<=0||t>now||now-t>WINDOW)continue;
                if(n==buf.length)buf=Arrays.copyOf(buf,n*2);
                buf[n++]=t;
            }catch(NumberFormatException ignored){}
        }
        Arrays.sort(buf,0,n);
        int used=0;
        for(int i=0;i<n;i++)if(used==0||buf[i]!=buf[used-1])buf[used++]=buf[i];
        if(used<2||now-buf[used-1]>STALE)return new long[0];
        return Arrays.copyOf(buf,used);
    }
    static String encode(long[] times){
        StringBuilder b=new StringBuilder();
        for(long t:times){if(b.length()>0)b.append(';');b.append(t);}
        return b.toString();
    }
    static long[] decode(String input){
        if(input.isEmpty())return new long[0];
        String[] fields=input.split(";",-1);long[] t=new long[fields.length];
        for(int i=0;i<t.length;i++){
            try{t[i]=Long.parseLong(fields[i]);}catch(NumberFormatException e){return new long[0];}
            if(t[i]<=0||i>0&&t[i]<=t[i-1])return new long[0];
        }
        return t;
    }
    // Encode only fresh adjacent intervals, with end offsets relative to the session.
    static final class Cursor {
        long last;
        String extract(long[] ts,long nowNs,long elapsedUs){
            StringBuilder b=new StringBuilder();
            for(int j=1;j<ts.length;j++){
                long end=ts[j],begin=ts[j-1];
                if(end<=last||begin<last||end>nowNs||begin>=end)continue;
                long us=(end-begin+500)/1000,at=elapsedUs-(nowNs-end)/1000;
                if(at<us||us<1)continue;
                if(b.length()>0)b.append(';');
                b.append(at).append(':').append(us);
            }
            if(ts.length!=0)last=Math.max(last,ts[ts.length-1]);
            return b.toString();
        }
    }
    static final class Summary {
        // Retain the biggest spike in each time bucket so long recordings have bounded redraw cost.
        final long[] peakAt=new long[1024];
        final int[] peakUs=new int[1024];
        final long durationUs;
        Summary(){this(1_000_000L);}
        Summary(long duration){durationUs=Math.max(1,duration);}
        int bucket(long us){return (int)Math.min(1023,Math.max(0,us*1024.0/durationUs));}
        int closest(long us){
            int pos=bucket(us),best=-1;
            for(int i=0;i<peakAt.length;i++){
                int l=pos-i,r=pos+i;
                if(l>=0&&peakUs[l]>0)best=l;
                if(r<peakAt.length&&peakUs[r]>0&&(best<0||Math.abs(peakAt[r]-us)<Math.abs(peakAt[best]-us)))best=r;
                if(best>=0)return best;
            }
            return -1;
        }
        int count,longCount;long slowUs,slowAtUs,coveredUs;
        private int[] intervals=new int[256];
        final long[] worst=new long[5],at=new long[5];
        void accept(String encoded){
            if(encoded==null||encoded.isEmpty())return;
            for(String pair:encoded.split(";"))try{
                int cut=pair.indexOf(':');if(cut<=0)continue;
                long end=Long.parseLong(pair.substring(0,cut));int us=Integer.parseInt(pair.substring(cut+1));
                if(us<1||us>WINDOW/1000||end<us)continue;
                if(count==intervals.length)intervals=Arrays.copyOf(intervals,count*2);
                intervals[count++]=us;coveredUs+=us;
                int k=bucket(end);if(us>peakUs[k]){peakUs[k]=us;peakAt[k]=end;}
                if(us>50000)longCount++;
                if(us>slowUs){slowUs=us;slowAtUs=end;}
                for(int i=0;i<5;i++)if(us>worst[i]){
                    System.arraycopy(worst,i,worst,i+1,4-i);System.arraycopy(at,i,at,i+1,4-i);
                    worst[i]=us;at[i]=end;break;
                }
            }catch(NumberFormatException ignored){}
        }
        void sort(){Arrays.sort(intervals,0,count);}
        double percentile(double fraction){return count==0?Double.NaN:intervals[Math.max(0,(int)Math.ceil(count*fraction)-1)]/1000.;}
        double low1(){
            if(count<100)return Double.NaN;
            int k=(count+99)/100;long total=0;for(int j=count-k;j<count;j++)total+=intervals[j];
            return 1e6*k/total;
        }
    }
}

