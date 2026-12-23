 static String frames(){
  try{
   Matcher focus=Pattern.compile("mCurrentFocus=Window\\{[^\\n]*? u0 ([\\w.]+)/").matcher(exec("dumpsys","window","displays"));
   if(!focus.find())return "-";
   String pkg=focus.group(1);
   String best="";int rank=0;
   for(String row:exec("dumpsys","SurfaceFlinger","--list").split("\n")){
    if(!row.contains(pkg+"/"))continue;
    Matcher m=Pattern.compile("(?:RequestedLayerState\\{)?(.+?#\\d+)(?:\\s|\\}|$)").matcher(row.trim());
    if(!m.find())continue;
    String name=m.group(1);
    int score=name.contains("SurfaceView")?(name.contains("BLAST")?4:3):name.startsWith("VRI-")?2:0;
    if(score>rank&&name.length()<300){rank=score;best=name;}
   }
   if(rank==0)return "-";
   String rows=exec("dumpsys","SurfaceFlinger","--latency",best);
   long now=System.nanoTime(),first=Long.MAX_VALUE,last=0;int n=0;
   for(String row:rows.split("\n")){
    String[] token=row.trim().split("\\s+");if(token.length!=3)continue;
    long t=Long.parseLong(token[1]);
    if(t<=0||t>now||now-t>1100000000L)continue;
    first=Math.min(first,t);last=Math.max(last,t);n++;
   }
   if(n<2||last-first<150000000||now-last>500000000)return "-";
   double fps=(n-1)*1e9/(last-first);
   return fps<=300?String.valueOf(Math.round(fps)):"-";
  }catch(Exception ignored){return "-";}
 }
