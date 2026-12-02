"""Exercise the shipped paging model and interval partitioner without an Android runtime."""
from pathlib import Path
import os, subprocess, tempfile

ROOT = Path(__file__).resolve().parents[1]
JAVA = Path(os.environ.get('JAVA_HOME', '/opt/android-studio/jbr')) / 'bin'
HARNESS = r'''
import java.time.*;import java.util.*;
import com.mstw.misterwind.calendar.*;import com.mstw.misterwind.model.Event;
public class PagingRegression {
 static void check(boolean yes,String label){if(!yes)throw new AssertionError(label);}
 static Event event(long start,long end){Event e=new Event();e.startAt=start;e.endAt=end;return e;}
 static void checkLanes(List<Event> events){
  Map<Event,int[]> lanes=EventLanes.arrange(events);
  for(Event a:events)for(Event b:events)if(a!=b && a.startAt<Math.max(b.startAt+1,b.endAt) && b.startAt<Math.max(a.startAt+1,a.endAt)){
   check(lanes.get(a)[1]==lanes.get(b)[1],"Connected overlap cluster has a stable width");
   check(lanes.get(a)[0]!=lanes.get(b)[0],"Simultaneous events never share a lane");
  }
 }
 public static void main(String[] args){
  check(CalendarViewport.Mode.values().length==4,"Only Agenda, Three Days, Day, Month");
  LocalDate date=LocalDate.of(2026,12,31);
  CalendarViewport context=new CalendarViewport(date,CalendarViewport.Mode.THREE_DAYS);
  check(CalendarViewport.first(context.date,context.mode).equals(date.minusDays(1)),"Three-day context is the center column");
  context.mode=CalendarViewport.Mode.DAY;check(context.date.equals(date),"Changing presentation preserves date context");
  CalendarViewport.Position day=new CalendarViewport.Position(date,CalendarViewport.Mode.DAY);
  day.move(117,390);check(day.anchor.equals(date) && day.offset==117,"1:1 finger tracking without early snapping");
  day.move(390*8+30,390);check(day.anchor.equals(date.plusDays(8)) && day.offset==147,"Fast drag can traverse many pages without a bound");
  day.move(day.snapDistance(390),390);check(day.offset==0 && day.anchor.equals(date.plusDays(8)),"Release settles exactly at a date boundary");
  day.move(-195,390);day.move(-1,390);check(day.nearest(390).equals(date.plusDays(7)),"Reverse halfway boundary");
  day.move(day.snapDistance(390),390);check(day.offset==0,"Reverse snap has no residual offset");
  CalendarViewport.Position longRun=new CalendarViewport.Position(date,CalendarViewport.Mode.THREE_DAYS);
  for(int i=0;i<20000;i++)longRun.move(390,390);
  check(longRun.anchor.equals(date.plusDays(60000)) && longRun.offset==0,"No fixed adapter count or origin reset");
  for(int i=0;i<40000;i++)longRun.move(-390,390);
  check(longRun.anchor.equals(date.minusDays(60000)),"Browsing past the initial page in reverse is unbounded");
  CalendarViewport.Position month=new CalendarViewport.Position(LocalDate.of(2024,2,1),CalendarViewport.Mode.MONTH);
  month.move(-390,390);check(month.anchor.equals(LocalDate.of(2024,1,1)),"Month paging uses calendar months");
  month.move(390*13,390);check(month.anchor.equals(LocalDate.of(2025,2,1)),"Month paging crosses leap years correctly");
  List<Event> dense=new ArrayList<>();for(int i=0;i<9;i++)dense.add(event(10,20));
  checkLanes(dense);check(EventLanes.arrange(dense).get(dense.get(0))[1]==9,"Nine overlaps are not capped at three");
  checkLanes(Arrays.asList(event(0,10),event(5,20),event(15,25),event(25,26),event(25,25)));
  Random random=new Random(43);
  for(int sample=0;sample<250;sample++){
   List<Event> events=new ArrayList<>();for(int i=0;i<50;i++){long start=random.nextInt(1440);events.add(event(start,start+random.nextInt(180)));}
   Collections.shuffle(events,random);checkLanes(events);
  }
  System.out.println("PASS: 1:1 paging, multi-page flings, exact snapping, 60,000 bidirectional pages, centered date context, leap/month/year boundaries, nine overlaps and 250 randomized overlap sets");
 }
}
'''
with tempfile.TemporaryDirectory(prefix='calendar-paging-') as folder:
    folder=Path(folder); harness=folder/'PagingRegression.java'; harness.write_text(HARNESS)
    base=ROOT/'app/src/main/java/com/mstw/misterwind'
    sources=[harness,base/'calendar/CalendarViewport.java',base/'calendar/EventLanes.java',base/'model/Event.java',base/'model/TimeSegment.java',base/'data/TimeKit.java']
    subprocess.run([str(JAVA/'javac'),'-d',str(folder),*map(str,sources)],check=True)
    subprocess.run([str(JAVA/'java'),'-cp',str(folder),'PagingRegression'],check=True)
