
 static String deviceSnapshot()throws Exception{
  StringBuilder out=new StringBuilder();
  try(BufferedReader in=new BufferedReader(new FileReader("/proc/stat"))){
   for(int j=0;j<=8;j++){String s=in.readLine();if(s==null||!s.startsWith("cpu"))break;out.append(s).append('\n');}
  }
  for(int k=0;k<8;k++){
   String dir="/sys/devices/system/cpu/cpu"+k+"/cpufreq/";
   out.append("freq ").append(k).append(" ").append(line(dir+"scaling_cur_freq")).append(" ").append(line(dir+"scaling_min_freq")).append(" ").append(line(dir+"scaling_max_freq")).append('\n');
  }
  out.append("gpu ").append(line("/sys/class/kgsl/kgsl-3d0/gpubusy")).append('\n');
  try(BufferedReader r=new BufferedReader(new FileReader("/proc/meminfo"))){
   String s;while((s=r.readLine())!=null)if(s.startsWith("Swap")||s.startsWith("Mem"))out.append(s).append('\n');
  }
  String t=exec("dumpsys","thermalservice");
  int start=t.indexOf("Current temperatures from HAL:");
  if(start>=0){
   Matcher m=Pattern.compile("mValue=([0-9.]+), mType=([01]), mName=(CPU|GPU)").matcher(t.substring(start));
   while(m.find())out.append("thermal ").append(m.group(2)).append(" ").append(m.group(1)).append('\n');
  }
  return out.append("===\n").append(exec("ps","-A","-o","PID,TIME+,NAME")).toString();
 }
