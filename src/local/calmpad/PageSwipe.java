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
 static int innerCount(int currentPage){return currentPage==1?5:currentPage==2?4:0;}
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
}
