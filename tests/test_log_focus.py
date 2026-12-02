"""Exercise production Java database methods on host SQLite through a small Android API shim.
The shim transports SQL; application start/finish logic is compiled unchanged.
"""
from pathlib import Path
import os, subprocess, tempfile
ROOT=Path(__file__).resolve().parents[1]
# Apply the actual shipped v5-to-v6 statements to a database with existing events.
import sqlite3
from test_todo_rollover import sql_statements
migration=sqlite3.connect(':memory:')
for statement in sql_statements('createSchema'): migration.execute(statement)
for statement in sql_statements('createV5Additions'): migration.execute(statement)
migration.execute("INSERT INTO events(title,kind,start_at,end_at,created_at,updated_at) VALUES('保留的日程','SCHEDULE',100,200,1,1)")
for statement in sql_statements('createV6Additions'): migration.execute(statement)
assert migration.execute('SELECT title,focus_start_at,focus_end_at,focus_duration_ms FROM events').fetchone()==('保留的日程',0,0,0)
assert migration.execute('SELECT count(*) FROM log_session').fetchone()==(0,)
migration.execute("INSERT INTO log_session(id,token,title,started_at,started_elapsed,boot_count) VALUES(1,'running','保留计时',10,20,1)")
for statement in sql_statements('createV7Additions'): migration.execute(statement)
assert migration.execute('SELECT token,checkin_type_id FROM log_session').fetchone()==('running',0)
print('PASS: v5 → v6 → v7 migrations preserve events and an active stopwatch')
JAVA=Path(os.environ.get('JAVA_HOME','/opt/android-studio/jbr'))/'bin'
SDK=Path.home()/'Android/Sdk/platforms/android-35/android.jar'
BRIDGE=r'''
import base64,sqlite3,sys
connection=sqlite3.connect(':memory:',isolation_level=None)
def encode(v):return '~' if v is None else base64.b64encode(str(v).encode()).decode()
for line in sys.stdin:
    try:
        parts=line.rstrip('\n').split('\t');sql=base64.b64decode(parts[0]).decode()
        args=[None if p=='~' else base64.b64decode(p).decode() for p in parts[1:]]
        cursor=connection.execute(sql,args)
        names=[d[0] for d in cursor.description] if cursor.description else []
        rows=cursor.fetchall() if names else []
        print('OK\t'+str(cursor.lastrowid or 0)+'\t'+str(cursor.rowcount)+'\t'+str(len(names))+'\t'+str(len(rows)))
        if names: print('\t'.join(map(encode,names)))
        for row in rows: print('\t'.join(map(encode,row)))
    except Exception as error:print('ERR\t'+encode(str(error)))
    sys.stdout.flush()
'''
STUBS={
'android/content/Context.java':'package android.content; public class Context {}',
'android/content/ContentValues.java':r'''package android.content;
public class ContentValues extends java.util.LinkedHashMap<String,Object> {
 public void putNull(String key){put(key,null);} public Long getAsLong(String key){return Long.valueOf(get(key).toString());}
}''',
'android/database/Cursor.java':r'''package android.database;
public class Cursor implements AutoCloseable {
 private String[] names;private String[][] rows;private int position=-1;
 public Cursor(String[] n,String[][] r){names=n;rows=r;} public boolean moveToFirst(){position=0;return rows.length>0;}
 public boolean moveToNext(){return ++position<rows.length;} public int getColumnIndex(String key){return java.util.Arrays.asList(names).indexOf(key);}
 public int getColumnIndexOrThrow(String key){int i=getColumnIndex(key);if(i<0)throw new RuntimeException(key);return i;}
 public String getString(int i){return rows[position][i];} public boolean isNull(int i){return getString(i)==null;}
 public long getLong(int i){return isNull(i)?0:Long.parseLong(getString(i));}public int getInt(int i){return (int)getLong(i);}
 public double getDouble(int i){return Double.parseDouble(getString(i));}public void close(){}
}''',
'android/database/sqlite/SQLiteDatabase.java':r'''package android.database.sqlite;
import java.io.*;import java.util.*;import android.content.ContentValues;import android.database.Cursor;
public class SQLiteDatabase {
 public static final int CONFLICT_IGNORE=4,CONFLICT_REPLACE=5;
 private BufferedReader input;private PrintWriter output;private int depth;private boolean failed;private boolean[] successful=new boolean[64];
 public SQLiteDatabase(){try{Process p=new ProcessBuilder("python3",System.getProperty("bridge")).start();input=new BufferedReader(new InputStreamReader(p.getInputStream()));output=new PrintWriter(p.getOutputStream(),true);}catch(Exception e){throw new RuntimeException(e);}}
 private static String encode(Object v){return v==null?"~":Base64.getEncoder().encodeToString(v.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));}
 private static String decode(String s){return s.equals("~")?null:new String(Base64.getDecoder().decode(s),java.nio.charset.StandardCharsets.UTF_8);}
 private long lastId;private int changes;
 public synchronized Cursor run(String sql,Object[] args){try{
  StringBuilder line=new StringBuilder(encode(sql));if(args!=null)for(Object arg:args)line.append('\t').append(encode(arg));output.println(line);
  String response=input.readLine();if(response==null)throw new RuntimeException("bridge closed");String[] meta=response.split("\t");if(meta[0].equals("ERR"))throw new RuntimeException(decode(meta[1])+" SQL="+sql);
  lastId=Long.parseLong(meta[1]);changes=Integer.parseInt(meta[2]);int cols=Integer.parseInt(meta[3]),count=Integer.parseInt(meta[4]);String[] names=new String[cols];
  if(cols>0){String[] raw=input.readLine().split("\t",-1);for(int i=0;i<cols;i++)names[i]=decode(raw[i]);}
  String[][] rows=new String[count][cols];for(int r=0;r<count;r++){String[] raw=input.readLine().split("\t",-1);for(int i=0;i<cols;i++)rows[r][i]=decode(raw[i]);}
  return new Cursor(names,rows);
 }catch(IOException e){throw new RuntimeException(e);}}
 public void execSQL(String sql){run(sql,null);}public void execSQL(String sql,Object[] args){run(sql,args);}
 public Cursor rawQuery(String sql,String[] args){return run(sql,args);}
 public Cursor query(String table,String[] columns,String where,String[] args,String group,String having,String order){return query(table,columns,where,args,group,having,order,null);}
 public Cursor query(String table,String[] columns,String where,String[] args,String group,String having,String order,String limit){return rawQuery("SELECT "+(columns==null?"*":String.join(",",columns))+" FROM "+table+(where==null?"":" WHERE "+where)+(group==null?"":" GROUP BY "+group)+(having==null?"":" HAVING "+having)+(order==null?"":" ORDER BY "+order)+(limit==null?"":" LIMIT "+limit),args);}
 public long insertOrThrow(String table,String hack,ContentValues values){return insert(table,values,"");}
 public long insertWithOnConflict(String table,String hack,ContentValues values,int conflict){return insert(table,values,conflict==CONFLICT_IGNORE?" OR IGNORE":" OR REPLACE");}
 private long insert(String table,ContentValues values,String conflict){List<String> keys=new ArrayList<>(values.keySet());run("INSERT"+conflict+" INTO "+table+"("+String.join(",",keys)+") VALUES("+String.join(",",Collections.nCopies(keys.size(),"?"))+")",keys.stream().map(values::get).toArray());return lastId;}
 public int update(String table,ContentValues values,String where,String[] args){List<Object> parameters=new ArrayList<>();List<String> assignments=new ArrayList<>();for(String key:values.keySet()){assignments.add(key+"=?");parameters.add(values.get(key));}if(args!=null)Collections.addAll(parameters,args);run("UPDATE "+table+" SET "+String.join(",",assignments)+(where==null?"":" WHERE "+where),parameters.toArray());return changes;}
 public int delete(String table,String where,String[] args){run("DELETE FROM "+table+(where==null?"":" WHERE "+where),args);return changes;}
 public void beginTransaction(){if(depth==0){execSQL("BEGIN");failed=false;}successful[depth++]=false;}
 public void setTransactionSuccessful(){successful[depth-1]=true;}
 public void endTransaction(){if(!successful[--depth])failed=true;if(depth==0)execSQL(failed?"ROLLBACK":"COMMIT");}
 public void setForeignKeyConstraintsEnabled(boolean on){execSQL("PRAGMA foreign_keys="+(on?"ON":"OFF"));}
}''',
'android/database/sqlite/SQLiteOpenHelper.java':r'''package android.database.sqlite;
import android.content.Context;
public abstract class SQLiteOpenHelper implements AutoCloseable {
 private SQLiteDatabase db;
 public SQLiteOpenHelper(Context c,String name,Object factory,int version){}
 public void onConfigure(SQLiteDatabase d){}public abstract void onCreate(SQLiteDatabase d);public abstract void onUpgrade(SQLiteDatabase d,int old,int version);
 public SQLiteDatabase getWritableDatabase(){if(db==null){db=new SQLiteDatabase();onConfigure(db);onCreate(db);}return db;}
 public SQLiteDatabase getReadableDatabase(){return getWritableDatabase();}public void close(){}
}''',
'com/mstw/misterwind/data/MstwdPaths.java':r'''package com.mstw.misterwind.data;public class MstwdPaths{public static java.io.File databaseFile(android.content.Context c){return new java.io.File("host.db");}}''',
'org/json/JSONObject.java':r'''package org.json;
public class JSONObject {
 private java.util.Map<String,Object> values=new java.util.LinkedHashMap<>();public JSONObject(){}public JSONObject(String json){throw new UnsupportedOperationException();}
 public JSONObject put(String k,Object v){values.put(k,v);return this;}public boolean has(String k){return values.containsKey(k);}
 public String optString(String k,String fallback){Object v=values.get(k);return v==null?fallback:v.toString();}
 public long optLong(String k,long f){Object v=values.get(k);return v==null?f:((Number)v).longValue();}public long optLong(String k){return optLong(k,0);}
 public boolean optBoolean(String k,boolean f){Object v=values.get(k);return v==null?f:(Boolean)v;}public JSONArray optJSONArray(String k){return (JSONArray)values.get(k);}
 static String value(Object v){if(v==null)return "null";if(v instanceof String)return "\""+v.toString().replace("\\","\\\\").replace("\"","\\\"").replace("\n","\\n")+"\"";return v.toString();}
 public String toString(){java.util.List<String> fields=new java.util.ArrayList<>();values.forEach((k,v)->fields.add(value(k)+":"+value(v)));return "{"+String.join(",",fields)+"}";}
}''',
'org/json/JSONArray.java':r'''package org.json;public class JSONArray{
 private java.util.List<Object> items=new java.util.ArrayList<>();public JSONArray put(Object v){items.add(v);return this;}public int length(){return items.size();}public JSONObject optJSONObject(int i){return (JSONObject)items.get(i);}public String toString(){return "["+String.join(",",items.stream().map(JSONObject::value).toArray(String[]::new))+"]";}
}'''
}
HARNESS=r'''
import com.mstw.misterwind.data.*;import com.mstw.misterwind.model.*;import java.util.*;
public class LogFocusRegression {
 static void check(boolean condition,String message){if(!condition)throw new AssertionError(message);}
 static long count(MstwdDatabase db){try(android.database.Cursor c=db.getReadableDatabase().rawQuery("SELECT count(*) AS n FROM events",null)){c.moveToFirst();return c.getLong(0);}}
 public static void main(String[] args){
  MstwdDatabase db=new MstwdDatabase(new android.content.Context());long start=System.currentTimeMillis();long tag=db.getDefaultTagId();
  LogSession custom=db.startLogSession("写作",0,tag,start,1000,1);
  check(db.getLogSession().token.equals(custom.token),"Session persists outside the activity");
  check(custom.elapsed(start+500000,61000,1)==60000,"Monotonic clock ignores a changed wall clock");
  check(custom.elapsed(start+7200000,20,2)==7200000,"Reboot recovery uses wall clock");
  try{db.startLogSession("second",0,tag,start,1,1);throw new AssertionError("duplicate start accepted");}catch(IllegalStateException expected){}
  check(db.finishLogSession("stale-token",start+1000,2000,1)==0,"Stale Stop is ignored");
  long id=db.finishLogSession(custom.token,start+60000,61000,1);Event event=db.getEvent(id);
  check(event.completed && Event.KIND_SCHEDULE.equals(event.kind) && event.tagId==tag,"Custom focus creates completed tagged schedule");
  check(event.startAt==start && event.endAt==start+60000 && event.focusDurationMs==60000,"Exact actual range and duration");
  Event shown=db.getTimelineEventsBetween(start-1,start+60001,500).stream().filter(e->e.id==id).findFirst().get();
  check(shown.endAt==start+60000,"Short focus keeps exact timeline end instead of stretching to 30 minutes");
  check(db.getLogSession()==null && db.finishLogSession(custom.token,start+70000,71000,1)==0 && count(db)==1,"Double Stop makes no duplicate");
  check(db.getPendingSyncMutations(10).get(0).payload.contains("\"focusStartAt\":"+start),"Actual focus range enters sync queue");
  List<TimeSegment> planned=Arrays.asList(new TimeSegment(start+3600000,start+7200000));
  long source=db.createSchedule("阅读","保留备注","TIMELINE","",planned,-1,false,tag);long before=count(db);
  LogSession linked=db.startLogSession("ignored",source,0,start,5000,1);
  check(db.finishLogSession(custom.token,start+1,6000,1)==0,"Old session Stop does not stop a new one");
  check(db.finishLogSession(linked.token,start+30000,35000,1)==source,"Linked session updates original ID");
  Event original=db.getEvent(source);check(count(db)==before && original.completed,"No duplicate linked schedule");
  check(original.startAt==start+3600000 && original.endAt==start+7200000 && original.notes.equals("保留备注"),"Keep planned range and notes");
  check(original.focusStartAt==start && original.focusEndAt==start+30000 && original.focusDurationMs==30000,"Attach actual range");
  long todo=db.createTodo("一个任务","",tag);LogSession running=db.startLogSession("",todo,tag,start,10,1);
  db.getWritableDatabase().execSQL("CREATE TRIGGER fail_focus BEFORE UPDATE OF focus_start_at ON events BEGIN SELECT RAISE(ABORT,'disk failure'); END");
  try{db.finishLogSession(running.token,start+5,15,1);throw new AssertionError("failure expected");}catch(RuntimeException expected){}
  check(db.getLogSession()!=null && !db.getEvent(todo).completed,"Failed finish retains active timer and incomplete source");
  db.getWritableDatabase().execSQL("DROP TRIGGER fail_focus");db.finishLogSession(running.token,start+100,110,1);
  check(db.getLogSession()==null && db.getEvent(todo).completed,"Retry can finish after failure");
  LogSession deleted=db.startLogSession("",todo,tag,start,1,1);
 }
}
'''
# The last source was completed: starting it again must fail, rather than clear an existing log.
HARNESS=HARNESS.replace('  LogSession deleted=db.startLogSession("",todo,tag,start,1,1);', '''  try{db.startLogSession("",todo,tag,start,1,1);throw new AssertionError("completed source accepted");}catch(IllegalStateException expected){}
  long crossStart=TimeKit.startOfDay(java.time.LocalDate.of(2026,10,20))+23*3600000L+59*60000L;
  LogSession cross=db.startLogSession("跨午夜",0,tag,crossStart,100,1);
  long crossId=db.finishLogSession(cross.token,crossStart+120000,120100,1);
  check(db.getEvent(crossId).focusDurationMs==120000 && db.getEvent(crossId).focusTimeRange().contains("10-21"),"Cross-midnight range is labelled with both dates");
  long removed=db.createTodo("已删除的来源","",tag);LogSession rescue=db.startLogSession("",removed,tag,start,1,1);
  db.deleteEvent(removed);long rescued=db.finishLogSession(rescue.token,start+1000,1001,1);
  check(rescued!=removed && db.getEvent(rescued).completed && db.getLogSession()==null,"Deleting source during focus preserves the timed work as a new completed schedule");
  Event copy=event.copyAt(event.startAt,event.endAt);check(copy.focusStartAt==event.focusStartAt,"Timeline occurrence keeps actual range");
  check(LogSession.formatDuration(3661000).equals("01:01:01"),"Count-up duration formatting");
  long habit=db.createCheckinType("阅读打卡","","每日",tag,true,true,"页",true,false);
  long eventCount=count(db);LogSession habitSession=db.startCheckinLogSession(habit,start,100,1);
  check(habitSession.checkinTypeId==habit && habitSession.tagId==tag,"Checkin source and tag persist");
  long checkinResult=db.finishLogSession(habitSession.token,start+60000,60100,1);
  check(checkinResult<0 && count(db)==eventCount,"Checkin focus creates a checkin, not an ordinary schedule");
  CheckinRecord habitRecord=db.getCheckinsForType(habit,20).get(0);
  check(habitRecord.focusStartAt==start && habitRecord.focusEndAt==start+60000 && habitRecord.focusDurationMs==60000,"Checkin actual range and duration persist");
  Event allDay=db.getTimelineCheckins(TimeKit.dateOf(start),true).stream().filter(e->e.checkinTypeId==habit).findFirst().get();
  check(allDay.completed && allDay.focusStartAt==start,"All-day checkin shows completion and actual range on timeline");
  check(db.finishLogSession(habitSession.token,start+70000,70100,1)==0 && db.getCheckinsForType(habit,20).size()==1,"Double Stop creates one checkin");
  db.setCheckinTime(habit,570);long late=TimeKit.startOfDay(TimeKit.dateOf(start))+23*3600000L+59*60000L;
  LogSession midnightHabit=db.startCheckinLogSession(habit,late,200,1);
  db.getWritableDatabase().execSQL("CREATE TRIGGER fail_checkin BEFORE INSERT ON checkins BEGIN SELECT RAISE(ABORT,'write failure'); END");
  try{db.finishLogSession(midnightHabit.token,late+120000,120200,1);throw new AssertionError("checkin failure expected");}catch(RuntimeException expected){}
  check(db.getLogSession()!=null && db.getCheckinsForType(habit,20).size()==1,"Failed checkin save retains active focus");
  db.getWritableDatabase().execSQL("DROP TRIGGER fail_checkin");
  db.finishLogSession(midnightHabit.token,late+120000,120200,1);
  Event timed=db.getTimelineCheckins(TimeKit.dateOf(late),false).stream().filter(e->e.checkinTypeId==habit).findFirst().get();
  check(timed.completed && timed.focusStartAt==late && timed.focusEndAt==late+120000,"Timed checkin shows cross-midnight range on starting day");
  Event tomorrow=db.getTimelineCheckins(TimeKit.dateOf(late).plusDays(1),false).stream().filter(e->e.checkinTypeId==habit).findFirst().get();
  check(!tomorrow.completed,"Cross-midnight focus does not complete next day's checkin");
  LogSession orphan=db.startCheckinLogSession(habit,start,100,1);db.deleteCheckinType(habit);
  long rescuedHabit=db.finishLogSession(orphan.token,start+10000,10100,1);
  check(rescuedHabit>0 && db.getEvent(rescuedHabit).completed && db.getEvent(rescuedHabit).focusDurationMs==10000,"Deleted checkin source falls back to a completed schedule without losing focus");
  long monthTodo=db.createTodo("月历上的待办","",tag);db.scheduleTodo(monthTodo,start,start+3600000);
  List<Event> monthEvents=db.getCalendarEventsBetween(start-1,start+3600001,1000);
  check(monthEvents.stream().anyMatch(e->e.id==monthTodo),"Month query includes scheduled Todo");
  check(monthEvents.stream().anyMatch(e->e.id==id && e.completed),"Month query includes completed schedules");
  long yesterday=TimeKit.startOfDay(java.time.LocalDate.now().minusDays(1))+9*3600000L;
  long overdue=db.createTodo("停留在昨天的未完成任务","",tag);db.scheduleTodo(overdue,yesterday,yesterday+3600000);
  Event beforeBrowse=db.getEvent(overdue);
  db.getOpenTodos(100);db.getCalendarEventsBetween(yesterday-1,yesterday+86400000,100);db.prepareSync();
  check(db.rolloverUnfinishedTodos(java.time.LocalDate.now()).isEmpty(),"Legacy rollover entry point does not mutate anything");
  Event afterBrowse=db.getEvent(overdue);
  check(afterBrowse.startAt==yesterday && afterBrowse.endAt==yesterday+3600000 && afterBrowse.syncVersion==beforeBrowse.syncVersion,"Queries and sync never move yesterday's task or create a new mutation");
  check(db.getTimelineEventsBetween(TimeKit.startOfDay(TimeKit.dateOf(yesterday)),TimeKit.startOfDay(TimeKit.dateOf(yesterday).plusDays(1)),1000).stream().anyMatch(e->e.id==overdue),"Unfinished task is still browsable on original date");
  long shortStart=yesterday+600000;
  long shortId=db.createSchedule("五分钟日程","","SINGLE_TIME","",Arrays.asList(new TimeSegment(shortStart,shortStart+300000)),-1,false,tag);
  check(db.getTimelineEventsBetween(yesterday,yesterday+3600000,1000).stream().filter(e->e.id==shortId).findFirst().get().endAt==shortStart+300000,"Ordinary five-minute schedule keeps its true duration");
  long midnight=TimeKit.startOfDay(java.time.LocalDate.now().minusDays(2));
  long point=db.createSchedule("零点事件","","SINGLE_TIME","",Arrays.asList(new TimeSegment(midnight,midnight)),-1,false,tag);
  check(db.getTimelineEventsBetween(midnight,midnight+86400000,1000).stream().anyMatch(e->e.id==point),"Point event at midnight remains visible");
  long allDayId=db.createSchedule("全天出行","","ALL_DAY","全天日程",Arrays.asList(new TimeSegment(midnight,TimeKit.startOfDay(TimeKit.dateOf(midnight).plusDays(1)))),-1,false,tag);
  Event allDaySchedule=db.getEvent(allDayId);
  check(allDaySchedule.allDay && allDaySchedule.copyAt(midnight,midnight+1000).allDay,"All-day mode is persistent and survives timeline copies");
  check(db.getCalendarEventsBetween(midnight,midnight+86400000,1000).stream().anyMatch(e->e.id==allDayId && e.allDay),"All-day schedules are available to the separate top section");
  System.out.println("PASS: calendar queries preserve Todo dates and sync versions; exact short/point durations and persistent all-day schedules");
  System.out.println("PASS: checkin focus, tags, all-day and timed timeline, repeat Stop, rollback, midnight day attribution and deleted source recovery");
  System.out.println("PASS: production log start/finish, monotonic/background recovery, tags, original schedule completion, duplicate/stale stops, transactional rollback, sync payload and timeline metadata");''')
with tempfile.TemporaryDirectory(prefix='log-focus-') as folder:
    folder=Path(folder);(folder/'bridge.py').write_text(BRIDGE)
    sources=[]
    for name,source in STUBS.items():
        file=folder/name;file.parent.mkdir(parents=True,exist_ok=True);file.write_text(source);sources.append(file)
    harness=folder/'LogFocusRegression.java';harness.write_text(HARNESS);sources.append(harness)
    base=ROOT/'app/src/main/java/com/mstw/misterwind'
    sources += list((base/'model').glob('*.java'))+[base/'data/MstwdDatabase.java',base/'data/TimeKit.java',base/'data/TodoRollover.java']
    subprocess.run([str(JAVA/'javac'),'-cp',str(SDK),'-d',str(folder),*map(str,sources)],check=True)
    subprocess.run([str(JAVA/'java'),f'-Dbridge={folder}/bridge.py','-cp',str(folder)+os.pathsep+str(SDK),'LogFocusRegression'],check=True)
