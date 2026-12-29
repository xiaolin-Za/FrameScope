package local.calmpad;

public final class PageSwipeTest {
 private static void check(boolean ok,String what){if(!ok)throw new AssertionError(what);}
 private static void forward(int from,int to){check(PageSwipe.destination(from,1)==to,"left swipe "+from+" -> "+to);}
 private static void backward(int from,int to){check(PageSwipe.destination(from,-1)==to,"right swipe "+from+" -> "+to);}
 public static void main(String[] args){
  forward(6,0);forward(0,1);forward(1,2);forward(2,3);forward(3,5);forward(5,-1);
  backward(5,3);backward(3,2);backward(2,1);backward(1,0);backward(0,6);backward(6,-1);
  forward(7,0);backward(7,6);
  check(PageSwipe.innerCount(1)==5,"app filter count");
  for(int i=0;i<5;i++)for(int dir:new int[]{-1,1}){int want=i+dir;check(PageSwipe.innerDestination(1,i,dir)==(want>=0&&want<5?want:-1),"app inner "+i+" d="+dir);}
  for(int i=0;i<4;i++)for(int dir:new int[]{-1,1}){int want=i+dir;check(PageSwipe.innerDestination(2,i,dir)==(want>=0&&want<4?want:-1),"proc inner "+i+" d="+dir);}
  check(PageSwipe.innerCount(0)==0&&PageSwipe.innerCount(3)==0,"no inner tabs");
  check(PageSwipe.innerDestination(6,0,1)==-1&&PageSwipe.innerDestination(1,0,0)==-1,"inner unknown / zero direction");
  check(PageSwipe.destination(4,1)==-1,"unused page forward");check(PageSwipe.destination(4,-1)==-1,"unused page back");
  check(PageSwipe.destination(6,0)==-1,"zero direction");
  float d=3f;int slop=24;
  check(PageSwipe.shouldSwitch(-220,25,480,d,slop),"left drag accepted");
  check(PageSwipe.shouldSwitch(220,-25,480,d,slop),"right drag accepted");
  check(!PageSwipe.shouldSwitch(24,0,100,d,slop),"distance equal to touch slop rejected");
  check(!PageSwipe.shouldSwitch(100,0,500,d,slop),"short slow drag rejected");
  check(PageSwipe.shouldSwitch(80,5,100,d,slop),"short quick flick accepted");
  check(!PageSwipe.shouldSwitch(70,5,500,d,slop),"short slow flick rejected");
  check(!PageSwipe.shouldSwitch(-60,-400,100,d,slop),"vertical scroll rejected");
  check(!PageSwipe.shouldSwitch(200,170,380,d,slop),"mostly diagonal gesture rejected");
  check(PageSwipe.shouldSwitch(192,0,1500,d,slop),"deliberate horizontal drag accepted regardless of hold");
  check(!PageSwipe.shouldSwitch(0,220,200,d,slop),"vertical drag rejected");
  System.out.println("PASS PageSwipeTest");
 }
}
