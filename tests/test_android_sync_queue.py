"""Run the shipped SQLite sync queue predicates against the shipped schema."""
import json
import re
import sqlite3
from test_todo_rollover import ROOT, sql_statements
source=(ROOT/'app/src/main/java/com/mstw/misterwind/data/MstwdDatabase.java').read_text()
def literals(expression):
    return ''.join(json.loads(part) for part in re.findall(r'"(?:[^"\\]|\\.)*"',expression))
db=sqlite3.connect(':memory:')
for statement in sql_statements('createSchema'):
    db.execute(statement)
queue_expression=re.search(r'safeExec\(db, ("CREATE TABLE IF NOT EXISTS sync_queue .*?)\);',source,re.S).group(1)
db.execute(literals(queue_expression))
for label in ('legacy','modern','missing'):
    db.execute("INSERT INTO events(title,kind,start_at,end_at,created_at,updated_at,sync_state) VALUES(?,'TODO',0,0,1,1,'PENDING')",(label,))
ids=dict(db.execute('SELECT title,id FROM events'))
for label,payload in [('legacy','{"title":"old"}'),('modern','{"segments":[]}')]:
    db.execute("INSERT INTO sync_queue(event_id,operation,payload,state,created_at) VALUES(?,'UPSERT',?,'PENDING',1)",(ids[label],payload))
prepare=source[source.index('public void prepareSync()'):source.index('public boolean acceptSyncResponse')]
select_expression=re.search(r'db.rawQuery\((.*?), null\)',prepare,re.S).group(1)
assert {row[0] for row in db.execute(literals(select_expression))}=={ids['legacy'],ids['missing']}
ack=source[source.index('public void markSyncDelivered'):source.index('public void markSyncAttemptFailed')]
ack_predicate=literals(re.search(r'db.update\("events", values, (.*?),\s*new String',ack,re.S).group(1))
event_id=ids['modern']
sent_id=db.execute('SELECT id FROM sync_queue WHERE event_id=?',(event_id,)).fetchone()[0]
db.execute("INSERT INTO sync_queue(event_id,operation,payload,state,created_at) VALUES(?,'UPSERT',?,'PENDING',2)",(event_id,'{"segments":[]}'))
db.execute('DELETE FROM sync_queue WHERE id=?',(sent_id,))
db.execute("UPDATE events SET sync_state='SYNCED' WHERE "+ack_predicate,(event_id,))
assert db.execute('SELECT sync_state FROM events WHERE id=?',(event_id,)).fetchone()[0]=='PENDING'
db.execute('DELETE FROM sync_queue WHERE event_id=?',(event_id,))
db.execute("UPDATE events SET sync_state='SYNCED' WHERE "+ack_predicate,(event_id,))
assert db.execute('SELECT sync_state FROM events WHERE id=?',(event_id,)).fetchone()[0]=='SYNCED'
print('PASS: old Android pending payload upgrade and acknowledgement preserve newer offline edits')
