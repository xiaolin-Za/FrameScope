package local.calmpad;
import java.util.*;
final class Stability {
 private int n;
 private double mean,m2;
 void add(double rate){
  if(!Double.isFinite(rate)||rate<0)return;
  n++;double d=rate-mean;mean+=d/n;m2+=d*(rate-mean);
 }
 double variation(){return n>=5&&mean>0?100*Math.sqrt(Math.max(0,m2/n))/mean:Double.NaN;}
 String describe(){
  double v=variation();
  return Double.isFinite(v)?String.format(Locale.US,"波动系数 %.2f%%（%d 点）",v,n):"波动系数样本不足";
 }
}