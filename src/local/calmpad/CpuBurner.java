package local.calmpad;

import android.os.Process;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Configurable CPU floating-point stress runner.
 * One daemon worker per selected CPU thread executes four independent lanes of
 * MADD, MUL, ADD or MIX (+=) in FP32 or FP64. Completed work is counted in FLOPs
 * (MADD = 2, MUL/ADD = 1, MIX = 3 per lane) and sampled once per 0.5 seconds.
 */
final class CpuBurner {
 static final String[] OPS={"MADD","MUL","ADD","MIX"};
 private static final int BATCH=64;

 static final class Mode {
  final String op;
  final boolean doublePrecision;
  final int requestedThreads;

  Mode(String op,boolean doublePrecision,int requestedThreads){
   boolean known=false;for(String candidate:OPS)if(candidate.equals(op))known=true;
   if(!known)throw new IllegalArgumentException("unknown CPU operation: "+op);
   if(requestedThreads<0)throw new IllegalArgumentException("unknown CPU thread count");
   this.op=op;this.doublePrecision=doublePrecision;this.requestedThreads=requestedThreads;
  }

  int effectiveThreads(){
   int all=Math.max(1,Runtime.getRuntime().availableProcessors());
   return requestedThreads==0?all:Math.min(requestedThreads,all);
  }
  String precisionLabel(){return doublePrecision?"FP64":"FP32";}
  String opLabel(){
   if("MADD".equals(op))return "乘加 MADD";
   if("MUL".equals(op))return "乘法 MUL";
   if("ADD".equals(op))return "加法 ADD";
   return "乘加+加 MIX";
  }
  String label(){return effectiveThreads()+" 线程 · "+precisionLabel()+" · "+opLabel();}
  long opsPerBatch(){
   int perLane="MADD".equals(op)?2:"MIX".equals(op)?3:1;
   return (long)BATCH*4L*perLane;
  }
 }

 interface Listener{void onSample(long elapsedMs,double gflops);}

 private CpuBurner(){}

 static GpuEngine.StressResult run(Mode mode,long durationMs,Listener listener,AtomicBoolean cancel)
         throws Exception{
  final int threads=mode.effectiveThreads();
  final AtomicBoolean running=new AtomicBoolean(true);
  final AtomicLong completed=new AtomicLong();
  final AtomicLong sink=new AtomicLong();
  Thread[] workers=new Thread[threads];
  for(int k=0;k<threads;k++){
   final int index=k;
   Thread t=new Thread(()->work(mode,index,running,completed,sink),"calmpad-cpu-burn-"+k);
   t.setDaemon(true);
   workers[k]=t;
  }
  GpuEngine.StressResult result=new GpuEngine.StressResult();
  result.modeLabel=mode.label();
  try{
   for(Thread t:workers)t.start();
   // Warm up JIT and caches before opening the measured window.
   long warm=System.nanoTime();
   while(System.nanoTime()-warm<300_000_000L){
    if(cancel!=null&&cancel.get()){result.cancelled=true;return result;}
    Thread.sleep(25);
   }
   completed.set(0);
   final long opsPerBatch=mode.opsPerBatch();
   long start=System.nanoTime(),last=start,lastDone=0;
   long durationNs=durationMs<=0L?Long.MAX_VALUE:Math.max(500L,durationMs)*1_000_000L;
   while(true){
    if(cancel!=null&&cancel.get()){result.cancelled=true;break;}
    long now=System.nanoTime();
    if(now-start>=durationNs)break;
    Thread.sleep(20);
    now=System.nanoTime();
    long done=completed.get();
    if(now-last>=500_000_000L){
     double gflops=(done-lastDone)*opsPerBatch/(double)(now-last);
     long elapsed=(now-start)/1_000_000L;
     result.samples.add(new GpuEngine.StressSample(elapsed,gflops));
     if(listener!=null)listener.onSample(elapsed,gflops);
     last=now;lastDone=done;
    }
   }
   long end=System.nanoTime(),done=completed.get();
   if(!result.cancelled&&end-last>=150_000_000L&&done>lastDone){
    double gflops=(done-lastDone)*opsPerBatch/(double)(end-last);
    long elapsed=(end-start)/1_000_000L;
    result.samples.add(new GpuEngine.StressSample(elapsed,gflops));
    if(listener!=null)listener.onSample(elapsed,gflops);
   }
   result.durationMs=(end-start)/1_000_000L;
   result.cancelled=result.cancelled||(cancel!=null&&cancel.get());
   result.verified=true;
   GpuEngine.finishStressStats(result);
   return result;
  }finally{
   running.set(false);
   for(Thread t:workers){
    try{t.join(1000);}
    catch(InterruptedException e){Thread.currentThread().interrupt();}
   }
  }
 }

 private static void work(Mode mode,int index,AtomicBoolean running,AtomicLong completed,AtomicLong sink){
  // Benchmark workers must not be deliberately below ordinary foreground priority.
  Process.setThreadPriority(Process.THREAD_PRIORITY_FOREGROUND);
  long total=0;
  if(mode.doublePrecision){
   double a0=0.125+index*0.001,a1=a0+0.11,a2=a0+0.23,a3=a0+0.37;
   final double m=1.0000000001,c=0.0000000001,d=0.00000000003;
   while(running.get()){
    if("MADD".equals(mode.op))for(int i=0;i<BATCH;i++){a0=a0*m+c;a1=a1*m+c;a2=a2*m+c;a3=a3*m+c;}
    else if("MUL".equals(mode.op))for(int i=0;i<BATCH;i++){a0*=m;a1*=m;a2*=m;a3*=m;}
    else if("ADD".equals(mode.op))for(int i=0;i<BATCH;i++){a0+=c;a1+=c;a2+=c;a3+=c;}
    else for(int i=0;i<BATCH;i++){a0=a0*m+c;a1=a1*m+c;a2=a2*m+c;a3=a3*m+c;a0+=d;a1+=d;a2+=d;a3+=d;}
    long bits=Double.doubleToRawLongBits(a0+a1+a2+a3);
    total+=bits;sink.addAndGet(bits);completed.incrementAndGet();
   }
  }else{
   float a0=0.125f+index*0.001f,a1=a0+0.11f,a2=a0+0.23f,a3=a0+0.37f;
   final float m=1.001953125f,c=0.0009765625f,d=0.000244140625f;
   while(running.get()){
    if("MADD".equals(mode.op))for(int i=0;i<BATCH;i++){a0=a0*m+c;a1=a1*m+c;a2=a2*m+c;a3=a3*m+c;}
    else if("MUL".equals(mode.op))for(int i=0;i<BATCH;i++){a0*=m;a1*=m;a2*=m;a3*=m;}
    else if("ADD".equals(mode.op))for(int i=0;i<BATCH;i++){a0+=c;a1+=c;a2+=c;a3+=c;}
    else for(int i=0;i<BATCH;i++){a0=a0*m+c;a1=a1*m+c;a2=a2*m+c;a3=a3*m+c;a0+=d;a1+=d;a2+=d;a3+=d;}
    long bits=Float.floatToRawIntBits(a0+a1+a2+a3);
    total+=bits;sink.addAndGet(bits);completed.incrementAndGet();
   }
  }
  if(total==Long.MIN_VALUE)sink.incrementAndGet();
 }
}
