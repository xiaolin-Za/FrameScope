package local.calmpad;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.IntConsumer;

/** One ordered stream per recording. All disk work, including close, runs off the UI thread. */
final class RecordingSink {
 private static final Set<File> writing=ConcurrentHashMap.newKeySet();
 static boolean busy(File file){return writing.contains(file);}
 private final File file;
 private final Executor io;
 private final Runnable failure;
 private final AtomicInteger backlog=new AtomicInteger();
 private final FrameWindow.Cursor cursor=new FrameWindow.Cursor();
 private BufferedWriter out;
 private boolean created;
 private volatile boolean failed;
 private int count;
 private boolean sealed;
 RecordingSink(File file,Executor serial,Runnable failure){
  if(!writing.add(file))throw new IllegalStateException("Recording already active");
  this.file=file;io=serial;this.failure=failure;
  io.execute(()->{
   try{
    if(!file.createNewFile())throw new IOException("Would overwrite existing recording");
    created=true;
    out=new BufferedWriter(new OutputStreamWriter(new FileOutputStream(file),StandardCharsets.UTF_8));
    out.write(Sample.columns);out.newLine();out.flush();
   }catch(IOException e){fail();}
  });
 }
 private void fail(){if(!failed){failed=true;failure.run();}}
 void add(Sample sample,long captureNs,long elapsedUs){
  if(sealed||failed)return;
  if(backlog.incrementAndGet()>32){backlog.decrementAndGet();fail();return;}
  io.execute(()->{
   try{
    if(failed)return;
    sample.time=elapsedUs/1000;
    if(sample.frameTimes.length>0)sample.intervals=cursor.extract(sample.frameTimes,captureNs,elapsedUs);
    out.write(sample.csv());out.newLine();out.flush();count++;
   }catch(IOException e){fail();}finally{backlog.decrementAndGet();}
  });
 }
 void finish(IntConsumer result){
  if(sealed)return;
  sealed=true;
  io.execute(()->{
   try{if(out!=null)out.close();}catch(IOException e){failed=true;}
   if(created&&count==0&&!file.delete())failed=true;
   writing.remove(file);
   result.accept(failed?-1:count);
  });
 }
}
