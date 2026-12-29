package local.calmpad;

/** Serial merge of frame windows between sensor updates. Owned by one recording. */
final class FrameFeed {
 private final FrameWindow.Cursor cursor=new FrameWindow.Cursor();
 private final StringBuilder pending=new StringBuilder();
 private String app="",latest="";
 private long lastUs;
 boolean accept(String reply,long ns,long elapsedUs){
  String[] fields=reply.split("\n",-1);
  if(fields.length<2||fields[1].isEmpty())return true;
  if(!app.isEmpty()&&!app.equals(fields[1]))return false;
  app=fields[1];latest=reply;lastUs=elapsedUs;
  if(fields.length>7){
   String part=cursor.extract(FrameWindow.decode(fields[7]),ns,elapsedUs);
   if(!part.isEmpty()){
    if(pending.length()>0)pending.append(';');
    pending.append(part);
   }
  }
  return true;
 }
 boolean full(){return pending.length()>98304;}
 String app(){return app;}
 long stamp(){return lastUs;}
 Sample drain(Sample s,long elapsedUs){
  if(app.isEmpty())return null;
  if(s==null&&pending.length()==0)return null;
  if(s==null)s=new Sample();
  s.app=app;
  if(elapsedUs-lastUs<=1100000L)Sample.Reader.copyFrames(s,latest);
  s.frameTimes=new long[0];s.intervals=pending.toString();pending.setLength(0);
  return s;
 }
}