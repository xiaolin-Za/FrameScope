package local.calmpad;
import java.util.concurrent.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
public class RecordingSinkTest{
 public static void main(String[] args)throws Exception{
  ExecutorService writer=Executors.newSingleThreadExecutor();
  Path dir=Files.createTempDirectory("frame-check-");
  try{
   File f=dir.resolve("sample.csv").toFile();
   CompletableFuture<Integer> result=new CompletableFuture<>();
   RecordingSink s=new RecordingSink(f,writer,()->result.complete(-1));
   assert RecordingSink.busy(f);
   for(int i=1;i<=16;i++){
    Sample x=new Sample();x.app="test";long ns=i*100000000L;
    x.frameTimes=new long[]{ns-16666666,ns};s.add(x,ns,ns/1000);
   }
   s.finish(result::complete);
   assert result.get(5,TimeUnit.SECONDS)==16;
   assert !RecordingSink.busy(f);
   List<String> rows=Files.readAllLines(f.toPath());assert rows.size()==17;
   assert rows.get(0).equals(Sample.columns);
   for(int i=1;i<=16;i++){
    Sample sample=Sample.read(rows.get(i));assert sample.time==i*100;
    assert sample.intervals.equals((i*100000)+":16667");
   }
   CompletableFuture<Integer> error=new CompletableFuture<>();
   RecordingSink duplicate=new RecordingSink(f,writer,()->{});
   duplicate.finish(error::complete);assert error.get(5,TimeUnit.SECONDS)==-1;
   assert Files.readAllLines(f.toPath()).equals(rows);
   File empty=dir.resolve("empty.csv").toFile();
   CompletableFuture<Integer> done=new CompletableFuture<>();
   RecordingSink noSamples=new RecordingSink(empty,writer,()->{});noSamples.finish(done::complete);
   assert done.get(5,TimeUnit.SECONDS)==0&&!empty.exists();
   Files.delete(f.toPath());Files.delete(dir);
   System.out.println("PASS RecordingSinkTest");
  }finally{writer.shutdownNow();}
 }
}
