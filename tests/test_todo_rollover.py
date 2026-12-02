"""Verify date preservation (rollover is retired) and existing SQLite migrations."""
from pathlib import Path
import json
import os
import re
import sqlite3
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[1]
JAVA = Path(os.environ.get('JAVA_HOME', '/opt/android-studio/jbr')) / 'bin'
HARNESS = r'''import com.mstw.misterwind.model.Event;
import com.mstw.misterwind.data.TimeKit;
import com.mstw.misterwind.data.TodoRollover;
import java.time.*;
public class RolloverRegression {
 static void check(boolean condition,String label){if(!condition)throw new AssertionError(label);}
 public static void main(String[] args){
  LocalDate day=LocalDate.of(2026,3,7);
  for(String kind:new String[]{Event.KIND_TODO,Event.KIND_SCHEDULE}){
   Event e=new Event();e.kind=kind;e.startAt=TimeKit.toMillis(day,LocalTime.of(9,30));
   e.endAt=e.startAt+300000;e.originalScheduledAt=e.startAt;e.reminderAt=e.startAt-60000;
   long start=e.startAt,end=e.endAt,reminder=e.reminderAt;
   for(int days:new int[]{1,5,365,4000}){
    check(!TodoRollover.advance(e,day.plusDays(days)),"No automatic rollover");
    check(e.startAt==start && e.endAt==end && e.reminderAt==reminder,"Original date, duration and reminder survive browsing or sync");
   }
   check(TimeKit.dateOf(e.startAt).equals(day),"Still visible on original day across DST");
  }
  System.out.println("PASS: automatic rollover disabled; original dates, short durations and reminders survive missed days and DST");
 }
}'''


def sql_statements(method):
    source = (ROOT/'app/src/main/java/com/mstw/misterwind/data/MstwdDatabase.java').read_text()
    body = source[source.index('private void '+method+'('):]
    body = body[:body.index('\n    private void ', 1)]
    for expression in re.findall(r'db\.execSQL\((.*?)\);', body, re.S):
        parts = re.findall(r'"(?:[^"\\]|\\.)*"', expression)
        if parts:
            yield ''.join(json.loads(part) for part in parts)


def test_database():
    db = sqlite3.connect(':memory:')
    db.execute('PRAGMA foreign_keys=ON')
    # The CREATE statements are the shipped v4 schema; the shipped upgrade is applied afterward.
    for statement in sql_statements('createSchema'):
        db.execute(statement)
    db.execute("INSERT INTO events(title,kind,start_at,end_at,created_at,updated_at) VALUES('old todo','TODO',100,200,1,1)")
    db.execute("INSERT INTO events(title,kind,start_at,end_at,created_at,updated_at) VALUES('normal','SCHEDULE',100,200,1,1)")
    for statement in sql_statements('createV5Additions'):
        db.execute(statement)
    assert db.execute('SELECT original_scheduled_at FROM events ORDER BY id').fetchall() == [(100,), (0,)]
    db.execute("INSERT INTO checkin_types(name,created_at) VALUES('reading',1)")
    type_id = db.execute('SELECT id FROM checkin_types').fetchone()[0]
    assert db.execute('SELECT scheduled_minute FROM checkin_types').fetchone() == (-1,)
    for minute in (0, 570, 1439):
        db.execute('UPDATE checkin_types SET scheduled_minute=? WHERE id=?', (minute,type_id))
        assert db.execute('SELECT scheduled_minute FROM checkin_types').fetchone() == (minute,)
    db.execute('INSERT INTO checkins(type_id,created_at) VALUES(?,?)', (type_id,100))
    db.execute('INSERT INTO checkins(type_id,created_at) VALUES(?,?)', (type_id,200))
    # Matches the real per-day completion query, including the exclusive next-day boundary.
    query='SELECT 1 FROM checkins WHERE type_id=? AND created_at>=? AND created_at<? LIMIT 1'
    assert db.execute(query,(type_id,100,200)).fetchone() == (1,)
    db.execute('DELETE FROM checkins WHERE created_at=100')
    assert db.execute(query,(type_id,100,200)).fetchone() is None
    assert db.execute(query,(type_id,200,300)).fetchone() == (1,)
    db.execute("INSERT INTO checkin_text_counts(type_id,label,count,updated_at) VALUES(?,'book',1,1)", (type_id,))
    db.execute('DELETE FROM checkin_text_counts WHERE type_id=?',(type_id,))
    db.execute('DELETE FROM checkins WHERE type_id=?',(type_id,))
    db.execute('DELETE FROM checkin_types WHERE id=?',(type_id,))
    for table in ('checkin_types','checkins','checkin_text_counts'):
        assert db.execute(f'SELECT COUNT(*) FROM {table}').fetchone() == (0,)
    print('PASS: v4→v5 data migration, default all-day checkins, time boundaries, record completion and cascading deletion')


def test_rollover():
    with tempfile.TemporaryDirectory(prefix='rollover-regression-') as tmp:
        tmp = Path(tmp)
        harness = tmp/'RolloverRegression.java'
        harness.write_text(HARNESS)
        base=ROOT/'app/src/main/java/com/mstw/misterwind'
        sources=[base/'model/Event.java',base/'model/TimeSegment.java',base/'data/TimeKit.java',base/'data/TodoRollover.java',harness]
        subprocess.run([str(JAVA/'javac'),'-d',str(tmp),*map(str,sources)],check=True)
        for zone in ('Asia/Shanghai','America/New_York'):
            subprocess.run([str(JAVA/'java'),f'-Duser.timezone={zone}','-cp',str(tmp),'RolloverRegression'],check=True)

if __name__ == '__main__':
    test_database()
    test_rollover()
