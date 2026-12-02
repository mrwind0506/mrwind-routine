package com.mstw.misterwind.calendar;

import com.mstw.misterwind.model.Event;
import com.mstw.misterwind.model.TimeSegment;
import java.time.*;
import java.time.temporal.TemporalAdjusters;
import java.util.*;

public final class CalendarDays {
    private CalendarDays() {}
    public static LocalDate monthStart(LocalDate month){return month.withDayOfMonth(1).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));}
    public static int monthRows(LocalDate month){return (month.withDayOfMonth(1).getDayOfWeek().getValue()-1+month.lengthOfMonth()+6)/7;}
    /** Shift Sunday's window one day so the next Monday is visible beside it. */
    public static LocalDate weekStart(LocalDate selected){LocalDate start=selected.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));return selected.getDayOfWeek()==DayOfWeek.SUNDAY?start.plusDays(1):start;}
    public static boolean intersects(long from,long to,long dayStart,long dayEnd){return from>0 && from<dayEnd && Math.max(from+1,to)>dayStart;}
    public static List<Event> onDate(LocalDate day,List<Event> events){
        long start=day.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();
        long end=day.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();
        List<Event> result=new ArrayList<>();
        for(Event e:events){
            if(e.deletedAt>0)continue;
            boolean occurs=false;
            if(!e.isTodo() && !e.segments.isEmpty()){
                for(TimeSegment segment:e.segments)if(intersects(segment.startAt,segment.endAt,start,end)){occurs=true;break;}
            }else occurs=intersects(e.startAt,e.endAt,start,end);
            if(occurs)result.add(e);
        }
        result.sort(Comparator.comparingLong((Event e)->e.allDay?0:e.startAt).thenComparing(e->e.title==null?"":e.title));
        return result;
    }
}
