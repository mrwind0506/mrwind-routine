"""Test production date grouping and Chinese-calendar labels using the matching ICU Java API."""
from pathlib import Path
import os,subprocess,tempfile
ROOT=Path(__file__).resolve().parents[1]
JAVA=Path(os.environ.get('JAVA_HOME','/opt/android-studio/jbr'))/'bin'
ICU=Path('/opt/android-studio/lib/intellij.libraries.icu4j.jar')
HARNESS=r'''
import java.time.*;import java.util.*;
import com.mstw.misterwind.calendar.*;import com.mstw.misterwind.model.*;
public class CalendarRegression {
 static void check(boolean yes,String label){if(!yes)throw new AssertionError(label);}
 static LocalDate d(String text){return LocalDate.parse(text);}
 static long millis(LocalDate day){return day.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();}
 static Event event(String name,String kind,LocalDate day){Event e=new Event();e.title=name;e.kind=kind;e.startAt=millis(day)+3600000;e.endAt=e.startAt+3600000;return e;}
 public static void main(String[] args){
  check(CalendarDays.monthRows(d("2021-02-01"))==4,"Four-row February");
  check(CalendarDays.monthRows(d("2026-02-01"))==5,"February beginning Sunday");
  check(CalendarDays.monthRows(d("2026-03-01"))==6,"Six-row month");
  check(CalendarDays.monthStart(d("2026-11-01")).equals(d("2026-10-26")),"Month starts on previous Monday");
  LocalDate sunday=d("2026-11-01"),week=CalendarDays.weekStart(sunday);
  check(!week.isAfter(sunday)&&!week.plusDays(6).isBefore(sunday.plusDays(1)),"Today Sunday and tomorrow Monday both visible");
  LocalDate day=d("2026-10-30");Event todo=event("真实的 Todo 标题",Event.KIND_TODO,day);
  Event done=event("已完成日程",Event.KIND_SCHEDULE,day);done.completed=true;
  Event inbox=event("收集箱",Event.KIND_TODO,day);inbox.startAt=inbox.endAt=0;
  Event deleted=event("已删除",Event.KIND_TODO,day);deleted.deletedAt=1;
  Event segmented=event("分段日程",Event.KIND_SCHEDULE,day);segmented.startAt=millis(day.minusDays(2));segmented.endAt=millis(day.plusDays(3));
  segmented.segments.add(new TimeSegment(millis(day.minusDays(2)),millis(day.minusDays(1))));segmented.segments.add(new TimeSegment(millis(day.plusDays(2)),millis(day.plusDays(3))));
  Event midnight=event("午夜结束",Event.KIND_SCHEDULE,day);midnight.startAt=millis(day.minusDays(1))+23*3600000;midnight.endAt=millis(day);
  List<Event> events=Arrays.asList(todo,done,inbox,deleted,segmented,midnight);
  List<Event> actual=CalendarDays.onDate(day,events);
  check(actual.size()==2 && actual.contains(todo)&&actual.contains(done),"Month contains real scheduled Todo and completed schedule, excludes inbox, deleted, segment gaps and midnight end");
  check(CalendarDays.onDate(day.minusDays(2),events).contains(segmented),"Multi-segment occurrence appears on its actual day");
  check(CalendarDays.intersects(millis(day),millis(day),millis(day),millis(day.plusDays(1))),"Point event at midnight");
  check(ChinaCalendar.info(d("2026-02-17")).festival.equals("春节"),"Lunar New Year");
  check(ChinaCalendar.info(d("2026-02-15")).lunar.equals("腊月廿八"),"Lunar date verified in State Council notice");
  check(ChinaCalendar.info(d("2026-02-16")).festival.equals("除夕"),"Lunar eve");
  check(ChinaCalendar.info(d("2026-06-19")).festival.equals("端午"),"Dragon Boat Festival");
  check(ChinaCalendar.info(d("2026-09-25")).festival.equals("中秋"),"Mid-Autumn");
  check(ChinaCalendar.info(d("2026-01-04")).work && !ChinaCalendar.info(d("2026-01-04")).rest,"Make-up working Sunday");
  check(ChinaCalendar.info(d("2026-10-07")).rest && ChinaCalendar.info(d("2026-10-10")).work,"Official National Day leave and make-up work");
  check(!ChinaCalendar.info(d("2027-01-01")).rest && ChinaCalendar.info(d("2027-01-01")).festival.equals("元旦"),"Festival names do not fabricate unpublished leave");
  for(LocalDate cursor=d("2026-01-01");cursor.isBefore(d("2027-01-01"));cursor=cursor.plusDays(1))check(!ChinaCalendar.info(cursor).lunar.isEmpty(),"Full-year lunar conversion");
  System.out.println("PASS: month/week boundaries, Sunday+Monday viewport, Todo/completed/segment grouping, exact midnight, ICU lunar/festivals and official 2026 rest/work dates");
 }
}
'''
with tempfile.TemporaryDirectory(prefix='calendar-regression-') as folder:
    folder=Path(folder)
    lunar=folder/'ChinaCalendar.java'
    # Android ICU and ICU4J expose the same ChineseCalendar API. No mocked lunar dates.
    lunar.write_text((ROOT/'app/src/main/java/com/mstw/misterwind/calendar/ChinaCalendar.java').read_text().replace('android.icu.','com.ibm.icu.'))
    harness=folder/'CalendarRegression.java';harness.write_text(HARNESS)
    base=ROOT/'app/src/main/java/com/mstw/misterwind'
    sources=[lunar,harness,base/'calendar/CalendarDays.java',base/'model/Event.java',base/'model/TimeSegment.java',base/'data/TimeKit.java']
    subprocess.run([str(JAVA/'javac'),'-cp',str(ICU),'-d',str(folder),*map(str,sources)],check=True)
    for zone in ('Asia/Shanghai','America/New_York'):
        subprocess.run([str(JAVA/'java'),'-Duser.timezone='+zone,'-cp',str(folder)+os.pathsep+str(ICU),'CalendarRegression'],check=True)
