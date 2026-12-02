"""Run the production TimelineDayView gesture code with small JVM framework doubles.

Covers callback/detach ordering and cancellation, not Android rendering or device input.
Requires ANDROID_HOME (or ~/Android/Sdk) and JAVA_HOME (or Android Studio's JBR).
"""
import os
from pathlib import Path
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[1]
SDK = Path(os.environ.get('ANDROID_HOME', Path.home() / 'Android/Sdk'))
JAVA = Path(os.environ.get('JAVA_HOME', '/opt/android-studio/jbr')) / 'bin'
ANDROID = SDK / 'platforms/android-35/android.jar'
DOUBLES = {
    'android/view/View.java': '''package android.view;
import android.content.Context;
import java.util.ArrayList;
public class View {
    public ViewParent parent;
    public int screenX,screenY;
    public void getLocationOnScreen(int[] p){p[0]=screenX;p[1]=screenY;}
    public boolean getLocalVisibleRect(android.graphics.Rect r){r.left=0;r.top=0;r.right=300;r.bottom=2000;return true;}
    public static final ArrayList<Runnable> queued = new ArrayList<>();
    public static final ArrayList<Runnable> delayed = new ArrayList<>();
    public View(Context c) {}
    public ViewParent getParent() { return parent; }
    public Context getContext() { return null; }
    public void invalidate() {}
    public boolean performHapticFeedback(int type) { return true; }
    public boolean performClick() { return true; }
    public boolean post(Runnable action) { queued.add(action); return true; }
    public boolean postDelayed(Runnable action,long delay) { delayed.add(action); return true; }
    public boolean removeCallbacks(Runnable action) { delayed.remove(action); return true; }
}
''',
    'android/view/ViewConfiguration.java': '''package android.view; public class ViewConfiguration { public static int getLongPressTimeout() { return 500; } }
''',
    'android/view/MotionEvent.java': '''package android.view;
public class MotionEvent {
    private final int action; private final float x,y;
    public MotionEvent(int a,float x,float y) { action=a; this.x=x; this.y=y; }
    public int getActionMasked() { return action; }
    public float getX() { return x; } public float getY() { return y; }
}
''',
    'android/view/DragEvent.java': """package android.view;
public class DragEvent {
    private final int action;private float x,y;private Object state;
    public DragEvent(int a){action=a;}
    public DragEvent(int a,float x,float y,Object s){action=a;this.x=x;this.y=y;state=s;}
    public int getAction(){return action;}public float getX(){return x;}public float getY(){return y;}
    public Object getLocalState(){return state;}
    public android.content.ClipDescription getClipDescription(){return new android.content.ClipDescription();}
    public android.content.ClipData getClipData(){return null;}
}
""",
    'android/content/ClipDescription.java': 'package android.content; public class ClipDescription {public boolean hasMimeType(String value){return true;}}',
    'android/graphics/Rect.java': 'package android.graphics; public class Rect {public int left,top,right,bottom;public boolean contains(int x,int y){return x>=left&&x<right&&y>=top&&y<bottom;}}',
    'android/graphics/RectF.java': '''package android.graphics;
public class RectF {
    public float left,top,right,bottom;
    public RectF(float l,float t,float r,float b) { left=l; top=t; right=r; bottom=b; }
    public boolean contains(float x,float y) { return x>=left && x<right && y>=top && y<bottom; }
}
''',
    'com/mstw/misterwind/ui/UiKit.java': '''package com.mstw.misterwind.ui;
public class UiKit {
    public static int dp(android.content.Context c,float value) { return Math.round(value); }
}
''',
}
HARNESS = '''import android.view.*;
import android.graphics.RectF;
import com.mstw.misterwind.ui.TimelineDayView;
import com.mstw.misterwind.model.Event;
import com.mstw.misterwind.data.TimeKit;
import java.lang.reflect.*;
import java.time.LocalDate;
import java.util.ArrayList;
import sun.misc.Unsafe;

public class TimelineGestureRegression {
    static final Unsafe unsafe;
    static { try { Field f=Unsafe.class.getDeclaredField("theUnsafe"); f.setAccessible(true);
        unsafe=(Unsafe)f.get(null); } catch(Exception e) { throw new RuntimeException(e); } }
    static void set(Object o,String name,Object value) throws Exception {
        Field f=TimelineDayView.class.getDeclaredField(name); f.setAccessible(true); f.set(o,value);
    }
    static Object get(Object o,String name) throws Exception {
        Field f=TimelineDayView.class.getDeclaredField(name); f.setAccessible(true); return f.get(o);
    }
    static void check(boolean value,String message) { if(!value) throw new AssertionError(message); }
    static final class Fixture implements TimelineDayView.Listener {
        final TimelineDayView view;
        int saved,completed,selected,dropped,deleted;
        long droppedAt;
        boolean released;
        Fixture() throws Exception {
            view=(TimelineDayView)unsafe.allocateInstance(TimelineDayView.class);
            ViewParent parent=(ViewParent)Proxy.newProxyInstance(ViewParent.class.getClassLoader(),
                new Class<?>[]{ViewParent.class},(proxy,method,args)-> {
                    if(method.getName().equals("requestDisallowInterceptTouchEvent")) {
                        released=!(Boolean)args[0]; return null;
                    }
                    return null;
                });
            ((View)view).parent=parent;
            Event event=new Event(); event.id=1;
            event.startAt=TimeKit.startOfDay(LocalDate.now())+9*3600000L;
            event.endAt=event.startAt+3600000L;
            ArrayList<Event> events=new ArrayList<>(); events.add(event);
            set(view,"events",events); set(view,"date",LocalDate.now());
            set(view,"hourHeight",72f); set(view,"gridTop",52f);
            Class<?> hitClass=Class.forName("com.mstw.misterwind.ui.TimelineDayView$BlockHit");
            Constructor<?> c=hitClass.getDeclaredConstructor(Event.class,RectF.class); c.setAccessible(true);
            ArrayList<Object> hits=new ArrayList<>();
            hits.add(c.newInstance(event,new RectF(70,700,400,772))); set(view,"hits",hits);
            set(view,"longPress", (Runnable)()-> {
                try { Method held=TimelineDayView.class.getDeclaredMethod("openHeldEvent"); held.setAccessible(true); held.invoke(view); }
                catch(Exception e) { throw new RuntimeException(e); }
            });
            view.setListener(this);
        }
        public void onEventDeleteRequested(Event event) { deleted++; detach(); }
        void input(int action,float x,float y) { view.onTouchEvent(new MotionEvent(action,x,y)); }
        void detach() { ((View)view).parent=null; }
        public void onTodoRangeChanged(Event event,long start,long end,boolean overlap) {
            saved++; check(end>start,"Valid range"); detach();
        }
        public void onEventCompletionChanged(Event event,boolean done) { completed++; detach(); }
        public void onEventSelected(Event event) { selected++; detach(); }
        public void onTodoDropped(long id,long start,long end,boolean overlap) { droppedAt=start;
            dropped++; check(id==1,"Preserve dropped task ID"); ((View)view).parent=null;
        }
    }
    public static void main(String[] args) throws Exception {
        Fixture move=new Fixture(); move.input(0,200,735); move.input(2,200,807); move.input(1,200,807);
        check(move.saved==1 && move.released,"Move saves once and releases parent");
        Fixture resize=new Fixture(); resize.input(0,200,770); resize.input(2,200,842); resize.input(1,200,842);
        check(resize.saved==1,"Resize saves once");
        Fixture cancel=new Fixture(); cancel.input(0,200,735); cancel.input(2,200,807); cancel.input(3,200,807);
        check(cancel.saved==0 && cancel.released,"Cancel must not save");
        Fixture complete=new Fixture(); complete.input(0,85,718); complete.input(1,85,718);
        check(complete.completed==1,"Completion callback can detach");
        Fixture select=new Fixture(); select.input(0,200,735); select.input(1,200,735);
        check(select.selected==1,"Selection callback can detach");
        Fixture detached=new Fixture(); detached.input(0,200,735); ((View)detached.view).parent=null;
        detached.input(3,200,735);
        Fixture drop=new Fixture(); set(drop.view,"dragTodoId",1L);
        Method drag=TimelineDayView.class.getDeclaredMethod("handleDragAt",DragEvent.class,float.class,float.class,boolean.class);
        drag.setAccessible(true); drag.invoke(drop.view,new DragEvent(3),200f,735f,true);
        check(drop.dropped==0,"Drop callback must wait until dispatch finishes");
        check((Long)get(drop.view,"dragTodoId")==-1L,"Clear drag before callback");
        for(Runnable r:new ArrayList<>(View.queued)) r.run(); View.queued.clear();
        check(drop.dropped==1,"Queued drop saves once");
        Fixture swipe=new Fixture(); swipe.input(0,200,735); swipe.input(2,100,735); swipe.input(1,100,735);
        check(swipe.deleted==1 && swipe.saved==0,"Left swipe requests deletion, not a time change");
        Fixture swipeCancel=new Fixture(); swipeCancel.input(0,200,735); swipeCancel.input(2,100,735); swipeCancel.input(3,100,735);
        check(swipeCancel.deleted==0,"Cancelled swipe must not delete");
        View.delayed.clear();
        Fixture hold=new Fixture(); hold.input(0,200,735);
        for(Runnable r:new ArrayList<>(View.delayed)) r.run(); View.delayed.clear();
        hold.input(1,200,735); check(hold.selected==1 && hold.saved==0,"Long press opens details once");
        Fixture checkin=new Fixture();
        Event checkinEvent=((ArrayList<Event>)get(checkin.view,"events")).get(0); checkinEvent.checkinTypeId=1;
        checkin.input(0,200,735); checkin.input(2,200,807); checkin.input(3,200,807);
        check(checkin.saved==0,"Checkin cannot be saved as a regular schedule");
        Fixture first=new Fixture(),second=new Fixture();
        ((View)first.view).screenX=0;((View)second.view).screenX=300;
        set(second.view,"date",LocalDate.now().plusDays(1));
        Event inbox=new Event();inbox.id=1;
        View coordinateSpace=new View(null);
        DragEvent began=new DragEvent(1,350,700,inbox),location=new DragEvent(2,350,700,inbox),columnDrop=new DragEvent(3,350,700,inbox);
        first.view.handleExternalDrag(began,coordinateSpace);second.view.handleExternalDrag(began,coordinateSpace);
        first.view.handleExternalDrag(location,coordinateSpace);second.view.handleExternalDrag(location,coordinateSpace);
        check(((Long)get(first.view,"dragPreviewStart"))==0 && ((Long)get(second.view,"dragPreviewStart"))>0,"Only the hovered day column shows its preview");
        first.view.handleExternalDrag(columnDrop,coordinateSpace);second.view.handleExternalDrag(columnDrop,coordinateSpace);
        for(Runnable runnable:new ArrayList<>(View.queued))runnable.run();View.queued.clear();
        check(first.dropped==0 && second.dropped==1,"A Todo is dropped into only one of two columns");
        check(TimeKit.dateOf(second.droppedAt).equals(LocalDate.now().plusDays(1)),"The second column persists tomorrow's date");
        Fixture browse=new Fixture();browse.view.setNavigationGestures(true);
        browse.input(0,200,735);check(browse.released,"Cards initially allow pager interception");
        browse.input(2,100,735);browse.input(1,100,735);
        check(browse.deleted==0 && browse.selected==0 && browse.saved==0,"Horizontal browsing on a card must never delete or edit it");
        Fixture verticalBrowse=new Fixture();verticalBrowse.view.setNavigationGestures(true);
        verticalBrowse.input(0,200,735);verticalBrowse.input(2,200,805);verticalBrowse.input(1,200,805);
        check(verticalBrowse.saved==0 && verticalBrowse.selected==0,"Vertical browsing does not move or open a card");
        Fixture heldMove=new Fixture();heldMove.view.setNavigationGestures(true);View.delayed.clear();
        heldMove.input(0,200,735);for(Runnable r:new ArrayList<>(View.delayed))r.run();View.delayed.clear();
        check(!heldMove.released,"Holding claims the gesture for editing");
        heldMove.input(2,200,807);heldMove.input(1,200,807);
        check(heldMove.saved==1 && heldMove.released,"Hold and drag edits exactly once and safely releases the pager");
        Fixture navTap=new Fixture();navTap.view.setNavigationGestures(true);
        navTap.input(0,85,718);navTap.input(1,85,718);
        check(navTap.selected==1 && navTap.completed==0,"Narrow calendar cards open details instead of accidentally completing");
        System.out.println("PASS: 17 gesture cases including browsing over cards, hold-to-edit, safe details taps, cancellation and per-column drag routing");
    }
}
'''

def run():
    with tempfile.TemporaryDirectory(prefix='timeline-regression-') as tmp:
        tmp = Path(tmp)
        production = tmp / 'production'
        doubles = tmp / 'doubles'
        production.mkdir()
        doubles.mkdir()
        # Compile against real SDK signatures; framework doubles only replace runtime behavior.
        # Generate current resource IDs; an old Gradle R.jar misses newly added layouts/styles.
        import xml.etree.ElementTree as ET
        manifest=ET.parse(ROOT/'app/src/main/AndroidManifest.xml')
        manifest.getroot().set('package','com.mstw.misterwind')
        manifest.write(tmp/'AndroidManifest.xml',encoding='utf-8',xml_declaration=True)
        aapt=ANDROID.parents[2]/'build-tools/36.1.0/aapt2'
        subprocess.run([str(aapt),'compile','--dir',str(ROOT/'app/src/main/res'),'-o',str(tmp/'resources.zip')],check=True)
        subprocess.run([str(aapt),'link','-I',str(ANDROID),'--manifest',str(tmp/'AndroidManifest.xml'),'--java',str(tmp/'generated'),'-o',str(tmp/'resources.apk'),str(tmp/'resources.zip')],check=True)
        sources = list((ROOT / 'app/src/main/java').rglob('*.java'))+list((tmp/'generated').rglob('*.java'))
        subprocess.run([str(JAVA/'javac'), '-source', '11', '-target', '11', '-cp', str(ANDROID),
                        '-d', str(production), *map(str, sources)], check=True)
        for name, source in DOUBLES.items():
            path = tmp / name
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(source)
        harness = tmp / 'TimelineGestureRegression.java'
        harness.write_text(HARNESS)
        subprocess.run([str(JAVA/'javac'), '-cp', f'{production}:{ANDROID}', '-d', str(doubles),
                        *[str(tmp/name) for name in DOUBLES], str(harness)], check=True)
        # Optional old classes let us prove this test detects the pre-fix failure.
        classes = os.environ.get('TIMELINE_REGRESSION_CLASSES', str(production))
        subprocess.run([str(JAVA/'java'), '-cp', f'{doubles}:{classes}:{ANDROID}',
                        'TimelineGestureRegression'], check=True)

if __name__ == '__main__':
    run()
