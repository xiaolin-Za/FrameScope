package local.calmpad;

/** Pure gesture/navigation rules for switching the main tabs without changing nested controls. */
final class PageSwipe {
 // Visible tab order (功能, 概览, 应用, 进程, 方案, 监测). 设置 is a dialog, 记录 opens inside 监测.
 private static final int[] ORDER={6,0,1,2,3,5};
 private PageSwipe(){}

 /**
  * Returns the adjacent main page, or -1 at an edge.
  * direction=+1 is a finger moving left (advance in tab order); -1 moves right (go back).
  * 后台保活 (7) belongs to 功能: swiping right returns to 功能, left continues to 概览.
  */
 static int destination(int current,int direction){
  if(direction!=1&&direction!=-1)return -1;
  if(current==7)return direction>0?0:6;
  int at=-1;for(int i=0;i<ORDER.length;i++)if(ORDER[i]==current){at=i;break;}
  if(at<0)return -1;
  int next=at+direction;return next>=0&&next<ORDER.length?ORDER[next]:-1;
 }

 /** 应用页 has five status filters; 进程页 has four process-scope filters. */
 static int innerCount(int currentPage){return currentPage==1?5:(currentPage==2||currentPage==5)?4:0;}
 static int innerDestination(int currentPage,int inner,int direction){
  if(direction!=1&&direction!=-1)return -1;
  int count=innerCount(currentPage);if(count==0)return -1;
  int next=inner+direction;return next>=0&&next<count?next:-1;
 }

 /**
  * A deliberate horizontal drag (64dp) or a short quick horizontal flick (24dp and 0.25dp/ms).
  * Vertical scrolling and mostly diagonal gestures never switch pages.
  */
 static boolean shouldSwitch(float dx,float dy,long durationMs,float density,int touchSlop){
  float x=Math.abs(dx),y=Math.abs(dy);
  if(x<=touchSlop||x<y*1.35f)return false;
  if(durationMs>0&&durationMs<1000&&x/durationMs>=0.25f*density)return x>=24f*density;
  return x>=64f*density;
 }

 // Velocity is measured over the tail of the gesture, in dp/s. A deliberate
 // reversal overrides an earlier long drag. Otherwise use distance or momentum.
 static boolean commit(float distance,float velocity,float width){
  if(width<=0||distance<=0)return false;
  if(velocity < -470f)return false;
  return distance>=Math.min(144f,width*.32f)||(distance>=24&&velocity>430f);
 }
 static float position(float t,float slope){
  float u=1-t;
  return 1-u*u*(1+(2-slope)*t);
 }
 static int duration(float fraction,float speed){
  return Math.round(Math.max(100,Math.min(315,105+210*(float)Math.sqrt(fraction)-Math.min(117,Math.abs(speed)*25))));
 }
 static float edge(float dx,float width){
  float range=Math.max(1,width*.072f);
  return range*dx/(range+Math.abs(dx));
 }
}
