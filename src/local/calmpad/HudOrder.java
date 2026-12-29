package local.calmpad;
import java.util.*;
final class HudOrder {
 static ArrayList<Integer> resolve(long bits,int primary,String saved,int count){
  ArrayList<Integer> result=new ArrayList<>();
  if(primary>=0&&primary<count&&(bits&(1L<<primary))!=0)result.add(primary);
  for(String token:saved.split(":"))try{
   int n=Integer.parseInt(token);if(n>=0&&n<count&&(bits&(1L<<n))!=0&&!result.contains(n))result.add(n);
  }catch(NumberFormatException ignored){}
  for(int i=0;i<count;i++)if((bits&(1L<<i))!=0&&!result.contains(i))result.add(i);
  if(result.isEmpty())result.add(0);return result;
 }
 static long mask(List<Integer> ids){long bits=0;for(int id:ids)bits|=1L<<id;return bits;}
 static String save(List<Integer> ids){StringBuilder b=new StringBuilder();for(int id:ids){if(b.length()>0)b.append(':');b.append(id);}return b.toString();}
 static void move(List<Integer> ids,int from,int to){if(from>=0&&from<ids.size()&&to>=0&&to<ids.size()&&from!=to)ids.add(to,ids.remove(from));}
}