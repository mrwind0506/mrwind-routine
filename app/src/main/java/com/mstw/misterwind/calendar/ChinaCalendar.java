package com.mstw.misterwind.calendar;

import android.icu.util.Calendar;
import android.icu.util.ChineseCalendar;
import android.icu.util.TimeZone;
import java.time.*;
import java.util.*;

/** Offline Chinese civil dates, based on Android ICU in Asia/Shanghai. */
public final class ChinaCalendar {
    public static final String HOLIDAY_SOURCE="https://www.wuhan.gov.cn/zwgk/tzgg/202511/t20251105_2672471.shtml";
    private static final String[] MONTHS={"正月","二月","三月","四月","五月","六月","七月","八月","九月","十月","冬月","腊月"};
    private static final String[] DAYS={"初一","初二","初三","初四","初五","初六","初七","初八","初九","初十","十一","十二","十三","十四","十五","十六","十七","十八","十九","二十","廿一","廿二","廿三","廿四","廿五","廿六","廿七","廿八","廿九","三十"};
    private static final Map<LocalDate,Info> CACHE=new HashMap<>();
    private static final String[][] BREAKS_2026={
        {"01-01","01-03","元旦"},{"02-15","02-23","春节"},{"04-04","04-06","清明"},
        {"05-01","05-05","劳动节"},{"06-19","06-21","端午"},{"09-25","09-27","中秋"},{"10-01","10-07","国庆"}};
    private static final Set<String> WORK_2026=new HashSet<>(Arrays.asList("01-04","02-14","02-28","05-09","09-20","10-10"));
    public static final class Info {
        public final String lunar,festival,holiday;
        public final boolean rest,work;
        Info(String l,String f,String h,boolean r,boolean w){lunar=l;festival=f;holiday=h;rest=r;work=w;}
        public String smallLabel(){return festival.isEmpty()?lunar:festival;}
        public String description(){return lunar+(festival.isEmpty()?"":" · "+festival)+(rest?" · "+holiday+"假期":work?" · 调休上班":"");}
    }
    public static synchronized Info info(LocalDate date){
        Info hit=CACHE.get(date);if(hit!=null)return hit;
        ChineseCalendar c=new ChineseCalendar(TimeZone.getTimeZone("Asia/Shanghai"),Locale.CHINA);
        c.setTimeInMillis(date.atTime(12,0).atZone(ZoneId.of("Asia/Shanghai")).toInstant().toEpochMilli());
        int month=c.get(Calendar.MONTH),day=c.get(Calendar.DAY_OF_MONTH);boolean leap=c.get(Calendar.IS_LEAP_MONTH)!=0;
        String lunar=(leap?"闰":"")+MONTHS[month]+DAYS[day-1];
        String festival="";
        if(!leap){
            if(month==0&&day==1)festival="春节";
            else if(month==0&&day==15)festival="元宵";
            else if(month==4&&day==5)festival="端午";
            else if(month==6&&day==7)festival="七夕";
            else if(month==7&&day==15)festival="中秋";
            else if(month==8&&day==9)festival="重阳";
            else if(month==11&&day==8)festival="腊八";
            if(month==11){c.add(Calendar.DAY_OF_MONTH,1);if(c.get(Calendar.MONTH)==0&&c.get(Calendar.DAY_OF_MONTH)==1)festival="除夕";}
        }
        String md=String.format(Locale.ROOT,"%02d-%02d",date.getMonthValue(),date.getDayOfMonth());
        if(md.equals("01-01"))festival="元旦";
        else if(md.equals("05-01"))festival="劳动节";
        else if(md.equals("10-01"))festival=festival.isEmpty()?"国庆":"国庆/"+festival;
        // Verified festival days; no inferred annual leave or make-up workdays.
        else if((date.getYear()==2025&&md.equals("04-04"))||(date.getYear()==2026&&md.equals("04-05")))festival="清明";
        String holiday="";boolean rest=false,work=false;
        if(hasOfficialSchedule(date.getYear())){
            for(String[] range:BREAKS_2026)if(md.compareTo(range[0])>=0&&md.compareTo(range[1])<=0){rest=true;holiday=range[2];break;}
            work=WORK_2026.contains(md);
        }
        Info info=new Info(lunar,festival,holiday,rest,work);
        if(CACHE.size()>1000)CACHE.clear();CACHE.put(date,info);return info;
    }
    public static boolean hasOfficialSchedule(int year){return year==2026;}
    private ChinaCalendar(){}
}
