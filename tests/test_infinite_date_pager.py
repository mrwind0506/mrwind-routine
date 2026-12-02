"""Run the real pager's gesture/recycling control flow with deterministic JVM view/scroller doubles.

This tests ownership, coordinates, cleanup and rebasing; it does not measure Android frame rate.
"""
from pathlib import Path
import os, subprocess, tempfile

ROOT=Path(__file__).resolve().parents[1]
JAVA=Path(os.environ.get('JAVA_HOME','/opt/android-studio/jbr'))/'bin'
STUBS={
'android/content/Context.java': 'package android.content; public class Context {}',
'android/view/ViewParent.java': 'package android.view;public interface ViewParent{void requestDisallowInterceptTouchEvent(boolean value);}',
'android/view/View.java': r'''package android.view;import android.content.Context;
public class View {
 public static final int OVER_SCROLL_NEVER=2,IMPORTANT_FOR_ACCESSIBILITY_AUTO=0,IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS=4;
 private final Context context;public ViewParent parent;private int width,height,left,mw,mh;private float tx;
 public View(Context c){context=c;}public Context getContext(){return context;}public ViewParent getParent(){return parent;}
 public void measure(int w,int h){onMeasure(w,h);}protected void onMeasure(int w,int h){setMeasuredDimension(MeasureSpec.getSize(w),MeasureSpec.getSize(h));}
 protected void setMeasuredDimension(int w,int h){mw=w;mh=h;}public int getMeasuredWidth(){return mw;}public int getMeasuredHeight(){return mh;}
 public int getWidth(){return width;}public int getHeight(){return height;}public int getLeft(){return left;}
 public void layout(int l,int t,int r,int b){int ow=width,oh=height;left=l;width=r-l;height=b-t;if(ow!=width||oh!=height)onSizeChanged(width,height,ow,oh);onLayout(true,l,t,r,b);}
 protected void onLayout(boolean c,int l,int t,int r,int b){}protected void onSizeChanged(int w,int h,int ow,int oh){}
 public void setTranslationX(float v){tx=v;}public float getTranslationX(){return tx;}
 public void setImportantForAccessibility(int v){}public void requestLayout(){}public void postInvalidateOnAnimation(){}
 public void setContentDescription(String s){}public void setOverScrollMode(int mode){}
 protected void onDetachedFromWindow(){}public boolean onTouchEvent(MotionEvent e){return false;}public void computeScroll(){}
 public static class MeasureSpec {public static final int EXACTLY=1073741824;public static int makeMeasureSpec(int n,int mode){return n|mode;}public static int getSize(int n){return n&0x3fffffff;}}
}''',
'android/view/ViewGroup.java':r'''package android.view;import android.content.Context;import java.util.*;
public class ViewGroup extends View implements ViewParent {
 private final List<View> children=new ArrayList<>();public boolean disallowed;
 public ViewGroup(Context c){super(c);}public void setClipChildren(boolean b){}
 public void addView(View v){children.add(v);v.parent=this;}public void addView(View v,LayoutParams p){addView(v);}
 public void removeView(View v){children.remove(v);v.parent=null;}public int getChildCount(){return children.size();}public View getChildAt(int i){return children.get(i);}
 public boolean onInterceptTouchEvent(MotionEvent e){return false;}
 public void requestDisallowInterceptTouchEvent(boolean b){disallowed=b;if(parent!=null)parent.requestDisallowInterceptTouchEvent(b);}
 public static class LayoutParams {public static final int MATCH_PARENT=-1,WRAP_CONTENT=-2;public int width,height;public LayoutParams(int w,int h){width=w;height=h;}}
}''',
'android/view/Gravity.java': 'package android.view;public class Gravity{public static final int TOP=48,CENTER=17;}',
'android/view/ViewConfiguration.java': '''package android.view;import android.content.Context;public class ViewConfiguration{
 public static ViewConfiguration get(Context c){return new ViewConfiguration();}public int getScaledTouchSlop(){return 8;}public int getScaledMinimumFlingVelocity(){return 50;}public int getScaledMaximumFlingVelocity(){return 8000;}}''',
'android/view/MotionEvent.java': '''package android.view;public class MotionEvent{
 public static final int ACTION_DOWN=0,ACTION_UP=1,ACTION_MOVE=2,ACTION_CANCEL=3,ACTION_POINTER_UP=6;
 public final int action;public final float x,y;public final long time;
 public MotionEvent(int a,float x,float y,long time){action=a;this.x=x;this.y=y;this.time=time;}
 public int getActionMasked(){return action;}public float getX(){return x;}public float getX(int i){return x;}public float getY(){return y;}
 public int getPointerId(int i){return i;}public int findPointerIndex(int id){return 0;}public int getActionIndex(){return 0;}}''',
'android/view/VelocityTracker.java': '''package android.view;public class VelocityTracker{
 private MotionEvent first,last;private float speed;public static VelocityTracker obtain(){return new VelocityTracker();}
 public void addMovement(MotionEvent e){if(first==null)first=e;last=e;}public void recycle(){}
 public void computeCurrentVelocity(int unit,int max){speed=Math.max(-max,Math.min(max,(last.x-first.x)*unit/Math.max(1,last.time-first.time)));}public float getXVelocity(int id){return speed;}}''',
'android/widget/LinearLayout.java': '''package android.widget;import android.content.Context;import android.view.*;public class LinearLayout extends ViewGroup{
 public static final int VERTICAL=1;public LinearLayout(Context c){super(c);}public void setOrientation(int o){}public void setGravity(int o){}
 public static class LayoutParams extends ViewGroup.LayoutParams{public LayoutParams(int w,int h){super(w,h);}public LayoutParams(int w,int h,float weight){super(w,h);}}}''',
'android/widget/ScrollView.java': 'package android.widget;import android.content.Context;public class ScrollView extends android.view.ViewGroup{public ScrollView(Context c){super(c);}public void setFillViewport(boolean b){}}',
'android/widget/TextView.java': 'package android.widget;import android.content.Context;public class TextView extends android.view.View{public TextView(Context c){super(c);}public void setGravity(int value){}}',
'android/widget/OverScroller.java': '''package android.widget;import android.content.Context;public class OverScroller{
 private boolean finished=true;private int target,current,step;
 public OverScroller(Context c){}public boolean isFinished(){return finished;}public void abortAnimation(){finished=true;}
 public void fling(int x,int y,int vx,int vy,int minX,int maxX,int minY,int maxY){startScroll(0,0,vx/2,0,300);}
 public void startScroll(int x,int y,int dx,int dy,int ms){current=0;target=dx;step=0;finished=false;}
 public boolean computeScrollOffset(){if(finished)return false;current=(int)Math.round(target*(++step)/8.0);if(step==8)finished=true;return true;}
 public int getCurrX(){return current;}}''',
'com/mstw/misterwind/ui/UiKit.java': '''package com.mstw.misterwind.ui;import android.content.Context;import android.widget.*;public class UiKit{
 public static final int SEPIA=0;public static int dp(Context c,float v){return Math.round(v);}public static LinearLayout horizontal(Context c){return new LinearLayout(c);}public static TextView text(Context c,String s,float z,int color,int style){return new TextView(c);}}'''
}
HARNESS=r'''
import android.view.*;import android.content.Context;import java.time.*;import java.util.*;import java.lang.reflect.*;
import com.mstw.misterwind.ui.InfiniteDatePager;import com.mstw.misterwind.calendar.CalendarViewport;
public class PagerGestureRegression {
 static void check(boolean yes,String s){if(!yes)throw new AssertionError(s);}
 static Object field(Object o,String key)throws Exception{Field f=o.getClass().getDeclaredField(key);f.setAccessible(true);return f.get(o);}
 static ViewGroup track(InfiniteDatePager p,String key)throws Exception{return (ViewGroup)field(p,key);}
 static void size(InfiniteDatePager p,int width)throws Exception{
  for(String key:new String[]{"bodies","headings"}){ViewGroup v=track(p,key);int h=key.equals("bodies")?1776:132;
   v.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));v.layout(0,0,width,h);}
 }
 static void aligned(InfiniteDatePager p)throws Exception{
  check(p.loadedPages().size()==5,"Memory is bounded at five recycled pages");
  for(InfiniteDatePager.Page page:p.loadedPages())if(page.header!=null){
   check(page.body.getLeft()==page.header.getLeft(),"Day labels and events share date boundaries");
   check(page.body.getTranslationX()==page.header.getTranslationX(),"Headers and cards follow the same fractional drag");
  }
 }
 static MotionEvent e(int action,float x,float y,long t){return new MotionEvent(action,x,y,t);}
 public static void main(String[] args)throws Exception{
  Context c=new Context();ViewGroup parent=new ViewGroup(c);final int[] created={0};final LocalDate[] reported={null};
  LocalDate start=LocalDate.of(2026,12,31);
  InfiniteDatePager pager=new InfiniteDatePager(c,start,CalendarViewport.Mode.THREE_DAYS,132,1776,new View(c),new InfiniteDatePager.Factory(){
   public InfiniteDatePager.Page create(LocalDate date){created[0]++;return new InfiniteDatePager.Page(new View(c),new View(c));}
   public void onPosition(LocalDate date,double fraction,LocalDate near){reported[0]=near;}
  });parent.addView(pager);size(pager,348);aligned(pager);
  check(!pager.onInterceptTouchEvent(e(0,300,100,0)),"Down reaches the card");
  check(pager.onInterceptTouchEvent(e(2,100,102,30)),"Horizontal intent is intercepted even over a card");
  pager.onTouchEvent(e(2,100,102,30));
  check(Math.abs(track(pager,"bodies").getChildAt(0).getTranslationX()+200)<.01,"No jump when interception starts; exactly 200px");aligned(pager);
  pager.onTouchEvent(e(1,0,103,50));for(int i=0;i<40;i++)pager.computeScroll();
  check(!pager.isMoving(),"Fling and snap finish");
  check(pager.currentDate().isAfter(start.plusDays(6)),"Fast fling traverses multiple three-day pages");aligned(pager);
  CalendarViewport.Position position=(CalendarViewport.Position)field(pager,"position");
  check(Math.abs(position.offset)<.01,"Natural fling ends on an exact date boundary");
  pager.onInterceptTouchEvent(e(0,300,100,600));pager.onInterceptTouchEvent(e(2,100,101,620));pager.onTouchEvent(e(2,100,101,620));
  pager.onTouchEvent(e(1,0,101,640));pager.computeScroll();pager.computeScroll();
  LocalDate dropDate=pager.currentDate();pager.stopAtBoundary();
  check(!pager.isMoving() && position.offset==0 && pager.currentDate().equals(dropDate),"Starting a task drag freezes the visible date instead of letting fling move its drop targets");
  LocalDate before=pager.currentDate();
  pager.onInterceptTouchEvent(e(0,100,100,1000));
  check(!pager.onInterceptTouchEvent(e(2,103,180,1050)),"Vertical intent stays with the timeline ScrollView");
  pager.onInterceptTouchEvent(e(1,103,180,1100));check(pager.currentDate().equals(before),"Vertical browsing does not flip dates");
  pager.onInterceptTouchEvent(e(0,250,100,1200));pager.onInterceptTouchEvent(e(2,150,100,1250));pager.onTouchEvent(e(2,150,100,1250));
  pager.onTouchEvent(e(3,150,100,1260));for(int i=0;i<30;i++)pager.computeScroll();
  check(!parent.disallowed && Math.abs(position.offset)<.01,"Cancel releases parent and aligns without changing tasks");
  Method move=InfiniteDatePager.class.getDeclaredMethod("move",double.class);move.setAccessible(true);
  before=pager.currentDate();
  for(int i=0;i<400;i++){move.invoke(pager,348.0);aligned(pager);}
  check(pager.currentDate().equals(before.plusDays(1200)),"Recycling never returns to an initial date");
  for(int i=0;i<800;i++){move.invoke(pager,-348.0);aligned(pager);}
  check(pager.currentDate().equals(before.minusDays(1200)),"Recycling continues before the original date");
  check(track(pager,"bodies").getChildCount()==5 && track(pager,"headings").getChildCount()==5,"Detached views do not accumulate");
  check(created[0]>1200 && reported[0].equals(pager.currentDate()),"New pages load incrementally and the toolbar receives the real date");
  System.out.println("PASS: production pager horizontal/vertical arbitration, 1:1 interception, multi-page fling + snap, cancel, synchronized header coordinates and 1,200 recycled page transitions with five resident pages");
 }
}
'''
with tempfile.TemporaryDirectory(prefix='infinite-pager-') as folder:
    folder=Path(folder)
    for name,source in STUBS.items():
        path=folder/name;path.parent.mkdir(parents=True,exist_ok=True);path.write_text(source)
    harness=folder/'PagerGestureRegression.java';harness.write_text(HARNESS)
    base=ROOT/'app/src/main/java/com/mstw/misterwind'
    sources=[*[folder/name for name in STUBS],harness,base/'calendar/CalendarViewport.java',base/'ui/InfiniteDatePager.java']
    subprocess.run([str(JAVA/'javac'),'-d',str(folder),*map(str,sources)],check=True)
    subprocess.run([str(JAVA/'java'),'-cp',str(folder),'PagerGestureRegression'],check=True)
