package com.mstw.misterwind.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import com.mstw.misterwind.model.Bookmark;
import com.mstw.misterwind.model.CheckinRecord;
import com.mstw.misterwind.model.CheckinTextCount;
import com.mstw.misterwind.model.CheckinType;
import com.mstw.misterwind.model.Countdown;
import com.mstw.misterwind.model.Event;
import com.mstw.misterwind.model.FocusTimerState;
import com.mstw.misterwind.model.LogSession;
import com.mstw.misterwind.model.QuickNote;
import com.mstw.misterwind.model.Tag;
import com.mstw.misterwind.model.TimeSegment;
import com.mstw.misterwind.model.SyncMutation;

import java.util.ArrayList;
import java.util.List;
import java.util.TimeZone;
import java.util.UUID;

import org.json.JSONObject;
import org.json.JSONArray;

public class MstwdDatabase extends SQLiteOpenHelper {
    private static final int VERSION = 7;
    private static final String[] MORANDI = {
            "#A7B8A8", "#B9A7A0", "#A9B3C7", "#C8B68A",
            "#B7A8C6", "#8FA8A6", "#C4A6A0", "#A8B0A3"
    };

    public MstwdDatabase(Context context) {
        super(context, MstwdPaths.databaseFile(context).getAbsolutePath(), null, VERSION);
    }

    @Override
    public void onConfigure(SQLiteDatabase db) {
        super.onConfigure(db);
        db.setForeignKeyConstraintsEnabled(true);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        createSchema(db);
        seedTags(db);
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 2) {
            createV2Additions(db);
            seedTags(db);
        }
        if (oldVersion < 3) {
            createV3Additions(db);
        }
        if (oldVersion < 4) {
            createV4Additions(db);
        }
        if (oldVersion < 5) createV5Additions(db);
        if (oldVersion < 6) createV6Additions(db);
        if (oldVersion < 7) createV7Additions(db);
    }

    private void createSchema(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE tags (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "name TEXT NOT NULL UNIQUE," +
                "color TEXT NOT NULL," +
                "created_at INTEGER NOT NULL" +
                ")");
        db.execSQL("CREATE TABLE events (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "title TEXT NOT NULL," +
                "notes TEXT," +
                "kind TEXT NOT NULL," +
                "mode TEXT," +
                "start_at INTEGER DEFAULT 0," +
                "end_at INTEGER DEFAULT 0," +
                "recurrence_label TEXT," +
                "reminder_offset INTEGER DEFAULT -1," +
                "reminder_at INTEGER DEFAULT 0," +
                "completed INTEGER DEFAULT 0," +
                "important INTEGER DEFAULT 0," +
                "tag_id INTEGER DEFAULT 0," +
                "sort_index INTEGER DEFAULT 0," +
                "sync_id TEXT DEFAULT ''," +
                "timezone TEXT DEFAULT ''," +
                "sync_version INTEGER DEFAULT 1," +
                "sync_state TEXT DEFAULT 'PENDING'," +
                "deleted_at INTEGER DEFAULT 0," +
                "created_at INTEGER NOT NULL," +
                "updated_at INTEGER NOT NULL" +
                ")");
        db.execSQL("CREATE TABLE time_segments (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "event_id INTEGER NOT NULL," +
                "start_at INTEGER NOT NULL," +
                "end_at INTEGER NOT NULL," +
                "FOREIGN KEY(event_id) REFERENCES events(id) ON DELETE CASCADE" +
                ")");
        db.execSQL("CREATE TABLE countdowns (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "title TEXT NOT NULL," +
                "target_date INTEGER NOT NULL," +
                "completed INTEGER DEFAULT 0," +
                "tag_id INTEGER DEFAULT 0," +
                "created_at INTEGER NOT NULL" +
                ")");
        db.execSQL("CREATE TABLE checkin_types (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "name TEXT NOT NULL," +
                "description TEXT," +
                "frequency TEXT," +
                "tag_id INTEGER DEFAULT 0," +
                "needs_photo INTEGER DEFAULT 0," +
                "needs_number INTEGER DEFAULT 0," +
                "number_unit TEXT," +
                "needs_mood INTEGER DEFAULT 0," +
                "needs_text_counter INTEGER DEFAULT 0," +
                "created_at INTEGER NOT NULL" +
                ")");
        db.execSQL("CREATE TABLE checkins (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "type_id INTEGER NOT NULL," +
                "text TEXT," +
                "image_path TEXT," +
                "number_value REAL," +
                "number_unit TEXT," +
                "mood_index INTEGER," +
                "created_at INTEGER NOT NULL," +
                "FOREIGN KEY(type_id) REFERENCES checkin_types(id) ON DELETE CASCADE" +
                ")");
        db.execSQL("CREATE TABLE checkin_text_counts (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "type_id INTEGER NOT NULL," +
                "label TEXT NOT NULL," +
                "count INTEGER DEFAULT 0," +
                "updated_at INTEGER NOT NULL," +
                "UNIQUE(type_id, label)" +
                ")");
        db.execSQL("CREATE TABLE bookmarks (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "title TEXT NOT NULL," +
                "url TEXT NOT NULL," +
                "username TEXT," +
                "password_cipher TEXT," +
                "notes TEXT," +
                "created_at INTEGER NOT NULL," +
                "updated_at INTEGER NOT NULL" +
                ")");
        db.execSQL("CREATE TABLE quick_notes (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "text TEXT," +
                "image_path TEXT," +
                "created_at INTEGER NOT NULL" +
                ")");
        db.execSQL("CREATE TABLE focus_timer_state (" +
                "id INTEGER PRIMARY KEY," +
                "running INTEGER DEFAULT 0," +
                "end_at INTEGER DEFAULT 0," +
                "remaining INTEGER DEFAULT 1500000," +
                "duration_minutes INTEGER DEFAULT 25," +
                "tag_id INTEGER DEFAULT 0," +
                "todo_id INTEGER DEFAULT 0" +
                ")");
        db.execSQL("INSERT INTO focus_timer_state(id) VALUES(1)");
        createSyncSchema(db);
        createIndexes(db);
        createV5Additions(db);
        createV6Additions(db);
        createV7Additions(db);
    }

    private void createV7Additions(SQLiteDatabase db) {
        db.execSQL("ALTER TABLE log_session ADD COLUMN checkin_type_id INTEGER DEFAULT 0");
        db.execSQL("ALTER TABLE checkins ADD COLUMN focus_start_at INTEGER DEFAULT 0");
        db.execSQL("ALTER TABLE checkins ADD COLUMN focus_end_at INTEGER DEFAULT 0");
        db.execSQL("ALTER TABLE checkins ADD COLUMN focus_duration_ms INTEGER DEFAULT 0");
    }

    private void createV6Additions(SQLiteDatabase db) {
        db.execSQL("ALTER TABLE events ADD COLUMN focus_start_at INTEGER DEFAULT 0");
        db.execSQL("ALTER TABLE events ADD COLUMN focus_end_at INTEGER DEFAULT 0");
        db.execSQL("ALTER TABLE events ADD COLUMN focus_duration_ms INTEGER DEFAULT 0");
        db.execSQL("CREATE TABLE log_session (id INTEGER PRIMARY KEY CHECK(id=1), token TEXT NOT NULL, title TEXT NOT NULL, event_id INTEGER DEFAULT 0, tag_id INTEGER DEFAULT 0, started_at INTEGER NOT NULL, started_elapsed INTEGER NOT NULL, boot_count INTEGER NOT NULL)");
    }

    public LogSession getLogSession() {
        Cursor c = getReadableDatabase().rawQuery("SELECT * FROM log_session WHERE id=1", null);
        try {
            if (!c.moveToFirst()) return null;
            LogSession session = new LogSession();
            session.token = getString(c,"token",""); session.title = getString(c,"title","");
            session.checkinTypeId = getLong(c,"checkin_type_id",0);
            session.eventId = getLong(c,"event_id",0); session.tagId = getLong(c,"tag_id",0);
            session.startedAt = getLong(c,"started_at",0); session.startedElapsed = getLong(c,"started_elapsed",0);
            session.bootCount = getInt(c,"boot_count",0); return session;
        } finally { c.close(); }
    }

    public LogSession startLogSession(String title, long eventId, long tagId, long wall, long elapsed, int boot) {
        SQLiteDatabase db = getWritableDatabase(); db.beginTransaction();
        try {
            if (getLogSession()!=null) throw new IllegalStateException("已有专注正在进行，请先结束当前计时");
            if (eventId>0) {
                Event event=getEvent(eventId);
                if(event==null || event.deletedAt>0 || event.completed) throw new IllegalStateException("该日程已完成或已删除");
                title=event.title; tagId=event.tagId;
            }
            if(title==null || title.trim().isEmpty()) throw new IllegalArgumentException("请填写专注事件名称");
            ContentValues values=new ContentValues();
            values.put("id",1); values.put("token",UUID.randomUUID().toString()); values.put("title",title.trim());
            values.put("event_id",eventId); values.put("tag_id",tagId); values.put("started_at",wall);
            values.put("started_elapsed",elapsed); values.put("boot_count",boot);
            db.insertOrThrow("log_session",null,values); db.setTransactionSuccessful();
            return getLogSession();
        } finally { db.endTransaction(); }
    }

    public LogSession startCheckinLogSession(long typeId,long wall,long elapsed,int boot) {
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
        try {
            CheckinType type=getCheckinType(typeId);
            if(type==null)throw new IllegalStateException("该打卡类型已删除");
            startLogSession(type.name,0,type.tagId,wall,elapsed,boot);
            ContentValues values=new ContentValues();values.put("checkin_type_id",typeId);
            db.update("log_session",values,"id=1",null);
            db.setTransactionSuccessful();return getLogSession();
        } finally {db.endTransaction();}
    }

    /** Commit completion and clear the session together. A stale Stop cannot stop a new timer. */
    public long finishLogSession(String token, long wall, long elapsed, int boot) {
        SQLiteDatabase db=getWritableDatabase(); db.beginTransaction();
        try {
            LogSession session=getLogSession();
            if(session==null || !session.token.equals(token)) return 0;
            long end=Math.max(session.startedAt+1,wall);
            if(session.checkinTypeId>0 && getCheckinType(session.checkinTypeId)!=null) {
                ContentValues record=new ContentValues();record.put("type_id",session.checkinTypeId);
                record.put("text","Log 专注 · "+LogSession.formatDuration(session.elapsed(wall,elapsed,boot)));
                record.put("created_at",session.startedAt);record.put("focus_start_at",session.startedAt);
                record.put("focus_end_at",end);record.put("focus_duration_ms",session.elapsed(wall,elapsed,boot));
                long recordId=db.insertOrThrow("checkins",null,record);
                db.delete("log_session","token=?",new String[]{token});
                db.setTransactionSuccessful();return -recordId;
            }
            long eventId=session.eventId;
            Event original=eventId>0?getEvent(eventId):null;
            if(original==null || original.deletedAt>0) {
                List<TimeSegment> segments=new ArrayList<>();
                segments.add(new TimeSegment(session.startedAt,end));
                eventId=insertEvent(db,0,session.title,"",Event.KIND_SCHEDULE,"LOG","",segments,-1,false,session.tagId,wall);
            }
            ContentValues values=new ContentValues(); values.put("completed",1); values.put("updated_at",wall);
            values.put("focus_start_at",session.startedAt); values.put("focus_end_at",end);
            values.put("focus_duration_ms",session.elapsed(wall,elapsed,boot));
            db.update("events",values,"id=?",new String[]{String.valueOf(eventId)});
            markEventDirty(db,eventId,"UPSERT");
            db.delete("log_session","token=?",new String[]{token});
            db.setTransactionSuccessful(); return eventId;
        } finally { db.endTransaction(); }
    }

    private void createV5Additions(SQLiteDatabase db) {
        db.execSQL("ALTER TABLE events ADD COLUMN original_scheduled_at INTEGER NOT NULL DEFAULT 0");
        db.execSQL("ALTER TABLE checkin_types ADD COLUMN scheduled_minute INTEGER NOT NULL DEFAULT -1");
        db.execSQL("UPDATE events SET original_scheduled_at=start_at WHERE kind='TODO' AND start_at>0 AND end_at>start_at");
    }

    private void createV2Additions(SQLiteDatabase db) {
        safeExec(db, "CREATE TABLE IF NOT EXISTS tags (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL UNIQUE, color TEXT NOT NULL, created_at INTEGER NOT NULL)");
        safeExec(db, "ALTER TABLE events ADD COLUMN tag_id INTEGER DEFAULT 0");
        safeExec(db, "ALTER TABLE countdowns ADD COLUMN tag_id INTEGER DEFAULT 0");
        safeExec(db, "ALTER TABLE checkin_types ADD COLUMN tag_id INTEGER DEFAULT 0");
        safeExec(db, "ALTER TABLE checkin_types ADD COLUMN needs_photo INTEGER DEFAULT 0");
        safeExec(db, "ALTER TABLE checkin_types ADD COLUMN needs_number INTEGER DEFAULT 0");
        safeExec(db, "ALTER TABLE checkin_types ADD COLUMN number_unit TEXT");
        safeExec(db, "ALTER TABLE checkin_types ADD COLUMN needs_mood INTEGER DEFAULT 0");
        safeExec(db, "ALTER TABLE checkin_types ADD COLUMN needs_text_counter INTEGER DEFAULT 0");
        safeExec(db, "ALTER TABLE checkins ADD COLUMN number_value REAL");
        safeExec(db, "ALTER TABLE checkins ADD COLUMN number_unit TEXT");
        safeExec(db, "ALTER TABLE checkins ADD COLUMN mood_index INTEGER");
        safeExec(db, "CREATE TABLE IF NOT EXISTS checkin_text_counts (id INTEGER PRIMARY KEY AUTOINCREMENT, type_id INTEGER NOT NULL, label TEXT NOT NULL, count INTEGER DEFAULT 0, updated_at INTEGER NOT NULL, UNIQUE(type_id, label))");
        createIndexes(db);
    }

    private void createV3Additions(SQLiteDatabase db) {
        safeExec(db, "CREATE TABLE IF NOT EXISTS quick_notes (id INTEGER PRIMARY KEY AUTOINCREMENT, text TEXT, image_path TEXT, created_at INTEGER NOT NULL)");
        safeExec(db, "CREATE TABLE IF NOT EXISTS focus_timer_state (id INTEGER PRIMARY KEY, running INTEGER DEFAULT 0, end_at INTEGER DEFAULT 0, remaining INTEGER DEFAULT 1500000, duration_minutes INTEGER DEFAULT 25, tag_id INTEGER DEFAULT 0, todo_id INTEGER DEFAULT 0)");
        safeExec(db, "INSERT OR IGNORE INTO focus_timer_state(id) VALUES(1)");
        createIndexes(db);
    }

    private void createV4Additions(SQLiteDatabase db) {
        safeExec(db, "ALTER TABLE events ADD COLUMN sync_id TEXT DEFAULT ''");
        safeExec(db, "ALTER TABLE events ADD COLUMN timezone TEXT DEFAULT ''");
        safeExec(db, "ALTER TABLE events ADD COLUMN sync_version INTEGER DEFAULT 1");
        safeExec(db, "ALTER TABLE events ADD COLUMN sync_state TEXT DEFAULT 'PENDING'");
        safeExec(db, "ALTER TABLE events ADD COLUMN deleted_at INTEGER DEFAULT 0");
        createSyncSchema(db);
        createIndexes(db);
    }

    private void createSyncSchema(SQLiteDatabase db) {
        safeExec(db, "CREATE TABLE IF NOT EXISTS sync_queue (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "event_id INTEGER NOT NULL," +
                "operation TEXT NOT NULL," +
                "payload TEXT NOT NULL," +
                "state TEXT NOT NULL DEFAULT 'PENDING'," +
                "attempts INTEGER NOT NULL DEFAULT 0," +
                "created_at INTEGER NOT NULL)");
    }

    private void createIndexes(SQLiteDatabase db) {
        safeExec(db, "CREATE INDEX IF NOT EXISTS idx_events_kind_start ON events(kind, start_at)");
        safeExec(db, "CREATE INDEX IF NOT EXISTS idx_events_todo ON events(kind, completed, sort_index)");
        safeExec(db, "CREATE INDEX IF NOT EXISTS idx_segments_time ON time_segments(start_at, end_at)");
        safeExec(db, "CREATE INDEX IF NOT EXISTS idx_countdowns_target ON countdowns(target_date)");
        safeExec(db, "CREATE INDEX IF NOT EXISTS idx_checkins_type_time ON checkins(type_id, created_at)");
        safeExec(db, "CREATE INDEX IF NOT EXISTS idx_quick_notes_time ON quick_notes(created_at)");
        safeExec(db, "CREATE INDEX IF NOT EXISTS idx_events_timeline ON events(kind, start_at, end_at, deleted_at)");
        safeExec(db, "CREATE INDEX IF NOT EXISTS idx_sync_queue_state ON sync_queue(state, created_at)");
    }

    private void safeExec(SQLiteDatabase db, String sql) {
        try {
            db.execSQL(sql);
        } catch (Exception ignored) {
        }
    }

    private void seedTags(SQLiteDatabase db) {
        if (tagCount(db) > 0) {
            return;
        }
        insertTag(db, "默认", MORANDI[0]);
        insertTag(db, "工作", MORANDI[1]);
        insertTag(db, "生活", MORANDI[2]);
        insertTag(db, "学习", MORANDI[3]);
    }

    private long tagCount(SQLiteDatabase db) {
        Cursor cursor = db.rawQuery("SELECT COUNT(*) FROM tags", null);
        try {
            return cursor.moveToFirst() ? cursor.getLong(0) : 0;
        } finally {
            cursor.close();
        }
    }

    private long insertTag(SQLiteDatabase db, String name, String color) {
        ContentValues values = new ContentValues();
        values.put("name", name);
        values.put("color", color);
        values.put("created_at", TimeKit.now());
        return db.insertWithOnConflict("tags", null, values, SQLiteDatabase.CONFLICT_IGNORE);
    }

    public long getDefaultTagId() {
        List<Tag> tags = getTags();
        if (!tags.isEmpty()) {
            return tags.get(0).id;
        }
        return createTag("默认");
    }

    public long createTag(String name) {
        SQLiteDatabase db = getWritableDatabase();
        String cleanName = name == null || name.trim().isEmpty() ? "默认" : name.trim();
        String color = MORANDI[(int) (tagCount(db) % MORANDI.length)];
        long id = insertTag(db, cleanName, color);
        if (id <= 0) {
            Tag existing = getTagByName(cleanName);
            return existing == null ? getDefaultTagId() : existing.id;
        }
        return id;
    }

    public List<Tag> getTags() {
        SQLiteDatabase db = getReadableDatabase();
        Cursor cursor = db.query("tags", null, null, null, null, null, "created_at ASC");
        try {
            List<Tag> results = new ArrayList<>();
            while (cursor.moveToNext()) {
                results.add(tagFromCursor(cursor));
            }
            return results;
        } finally {
            cursor.close();
        }
    }

    public Tag getTagByName(String name) {
        Cursor cursor = getReadableDatabase().query("tags", null, "name=?", new String[]{name}, null, null, null);
        try {
            return cursor.moveToFirst() ? tagFromCursor(cursor) : null;
        } finally {
            cursor.close();
        }
    }

    private Tag tagFromCursor(Cursor cursor) {
        return new Tag(
                cursor.getLong(cursor.getColumnIndexOrThrow("id")),
                cursor.getString(cursor.getColumnIndexOrThrow("name")),
                cursor.getString(cursor.getColumnIndexOrThrow("color")),
                cursor.getLong(cursor.getColumnIndexOrThrow("created_at"))
        );
    }

    public long createSchedule(String title, String notes, String mode, String recurrenceLabel,
                               List<TimeSegment> segments, int reminderOffsetMinutes, boolean important) {
        return createSchedule(title, notes, mode, recurrenceLabel, segments, reminderOffsetMinutes, important, getDefaultTagId());
    }

    public long createSchedule(String title, String notes, String mode, String recurrenceLabel,
                               List<TimeSegment> segments, int reminderOffsetMinutes, boolean important, long tagId) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            long eventId = insertEvent(db, 0, title, notes, Event.KIND_SCHEDULE, mode, recurrenceLabel, segments,
                    reminderOffsetMinutes, important, tagId, TimeKit.now());
            markEventDirty(db, eventId, "UPSERT");
            db.setTransactionSuccessful();
            return eventId;
        } finally {
            db.endTransaction();
        }
    }

    public void updateSchedule(long eventId, String title, String notes, String mode, String recurrenceLabel,
                               List<TimeSegment> segments, int reminderOffsetMinutes, boolean important, long tagId) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            insertEvent(db, eventId, title, notes, Event.KIND_SCHEDULE, mode, recurrenceLabel, segments,
                    reminderOffsetMinutes, important, tagId, TimeKit.now());
            db.delete("time_segments", "event_id=?", new String[]{String.valueOf(eventId)});
            insertSegments(db, eventId, segments);
            markEventDirty(db, eventId, "UPSERT");
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    public long createTodo(String title, String notes) {
        return createTodo(title, notes, getDefaultTagId());
    }

    public long createTodo(String title, String notes, long tagId) {
        SQLiteDatabase db = getWritableDatabase();
        long now = TimeKit.now();
        ContentValues values = baseEventValues(title, notes, Event.KIND_TODO, "TODO_BOX", now);
        values.put("tag_id", tagId);
        values.put("sort_index", now);
        long id = db.insertOrThrow("events", null, values);
        markEventDirty(db, id, "UPSERT");
        return id;
    }

    public void updateTodo(long id, String title, String notes, long tagId) {
        ContentValues values = new ContentValues();
        values.put("title", title);
        values.put("notes", notes);
        values.put("tag_id", tagId);
        values.put("updated_at", TimeKit.now());
        SQLiteDatabase db = getWritableDatabase();
        db.update("events", values, "id=?", new String[]{String.valueOf(id)});
        markEventDirty(db, id, "UPSERT");
    }

    private long insertEvent(SQLiteDatabase db, long eventId, String title, String notes, String kind, String mode,
                             String recurrenceLabel, List<TimeSegment> segments, int reminderOffsetMinutes,
                             boolean important, long tagId, long now) {
        long startAt = 0;
        long endAt = 0;
        if (segments != null && !segments.isEmpty()) {
            startAt = segments.get(0).startAt;
            endAt = segments.get(0).endAt;
            for (TimeSegment segment : segments) {
                startAt = Math.min(startAt, segment.startAt);
                endAt = Math.max(endAt, segment.endAt);
            }
        }
        ContentValues values = baseEventValues(title, notes, kind, mode, now);
        values.put("start_at", startAt);
        values.put("end_at", endAt);
        values.put("recurrence_label", recurrenceLabel);
        values.put("reminder_offset", reminderOffsetMinutes);
        values.put("reminder_at", reminderOffsetMinutes >= 0 && startAt > 0
                ? startAt - reminderOffsetMinutes * 60_000L
                : 0);
        values.put("important", important ? 1 : 0);
        values.put("tag_id", tagId <= 0 ? getDefaultTagId() : tagId);
        if (eventId > 0) {
            db.update("events", values, "id=?", new String[]{String.valueOf(eventId)});
            return eventId;
        }
        long id = db.insertOrThrow("events", null, values);
        insertSegments(db, id, segments);
        return id;
    }

    private void insertSegments(SQLiteDatabase db, long eventId, List<TimeSegment> segments) {
        if (segments == null) {
            return;
        }
        for (TimeSegment segment : segments) {
            ContentValues segmentValues = new ContentValues();
            segmentValues.put("event_id", eventId);
            segmentValues.put("start_at", segment.startAt);
            segmentValues.put("end_at", segment.endAt);
            db.insertOrThrow("time_segments", null, segmentValues);
        }
    }

    private ContentValues baseEventValues(String title, String notes, String kind, String mode, long now) {
        ContentValues values = new ContentValues();
        values.put("title", title);
        values.put("notes", notes);
        values.put("kind", kind);
        values.put("mode", mode);
        values.put("updated_at", now);
        if (kind != null) {
            values.put("kind", kind);
        }
        if (mode != null) {
            values.put("mode", mode);
        }
        values.put("created_at", now);
        values.put("completed", 0);
        values.put("sort_index", now);
        return values;
    }

    public Event getEvent(long id) {
        Cursor cursor = rawEventQuery("e.id=?", new String[]{String.valueOf(id)}, null);
        try {
            if (!cursor.moveToFirst()) {
                return null;
            }
            Event event = eventFromCursor(cursor);
            event.segments.addAll(getSegments(event.id));
            return event;
        } finally {
            cursor.close();
        }
    }

    public List<Event> getCalendarEventsBetween(long startAt,long endAt,int limit) {
        Cursor cursor=rawEventQuery("(e.kind=? OR e.kind=?) AND e.start_at<? AND e.end_at>=?",
                new String[]{Event.KIND_TODO,Event.KIND_SCHEDULE,String.valueOf(endAt),String.valueOf(startAt)},
                "e.start_at ASC LIMIT "+limit);
        try {return eventsFromCursor(cursor,true);}finally{cursor.close();}
    }

    public List<Event> getEventsBetween(long startAt, long endAt, int limit) {
        return getScheduleEventsBetween(startAt, endAt, limit, false);
    }

    public List<Event> getScheduleEventsBetween(long startAt, long endAt, int limit, boolean includeCompleted) {
        String where = "e.kind=? " + (includeCompleted ? "" : "AND e.completed=0 ") +
                "AND ((e.start_at<=? AND e.end_at>=?) OR (s.start_at<=? AND s.end_at>=?))";
        Cursor cursor = rawEventQuery(where, new String[]{
                Event.KIND_SCHEDULE,
                String.valueOf(endAt),
                String.valueOf(startAt),
                String.valueOf(endAt),
                String.valueOf(startAt)
        }, "e.completed ASC, e.start_at ASC LIMIT " + limit);
        try {
            return eventsFromCursor(cursor, true);
        } finally {
            cursor.close();
        }
    }

    public List<Event> getUpcomingSchedules(int limit) {
        long now = TimeKit.now();
        Cursor cursor = rawEventQuery("e.kind=? AND e.completed=0 AND e.end_at>=?",
                new String[]{Event.KIND_SCHEDULE, String.valueOf(now - 86_400_000L)},
                "e.start_at ASC LIMIT " + limit);
        try {
            return eventsFromCursor(cursor, true);
        } finally {
            cursor.close();
        }
    }

    public List<Event> getOpenTodos(int limit) {
        Cursor cursor = rawEventQuery("e.kind=? AND e.completed=0",
                new String[]{Event.KIND_TODO},
                "e.sort_index ASC, e.created_at ASC LIMIT " + limit);
        try {
            return eventsFromCursor(cursor, false);
        } finally {
            cursor.close();
        }
    }

    public List<Event> getInboxTodos(int limit) {
        Cursor cursor = rawEventQuery("e.kind=? AND e.completed=0 AND (e.start_at<=0 OR e.end_at<=e.start_at)",
                new String[]{Event.KIND_TODO},
                "e.sort_index ASC, e.created_at ASC LIMIT " + limit);
        try {
            return eventsFromCursor(cursor, false);
        } finally {
            cursor.close();
        }
    }

    public List<Event> getTimelineEventsBetween(long startAt, long endAt, int limit) {
        Cursor cursor = rawEventQuery("e.start_at>0 AND e.start_at<? AND MAX(e.start_at+1,e.end_at)>CAST(? AS INTEGER) " +
                        "AND (e.kind=? OR e.kind=?)",
                new String[]{String.valueOf(endAt), String.valueOf(startAt), Event.KIND_TODO, Event.KIND_SCHEDULE},
                "e.start_at ASC, e.end_at ASC LIMIT " + limit);
        try {
            List<Event> stored = eventsFromCursor(cursor, true);
            List<Event> visible = new ArrayList<>();
            for (Event event : stored) {
                if (!event.isTodo() && !event.segments.isEmpty()) {
                    for (TimeSegment segment : event.segments) {
                        long visualEnd = Math.max(segment.startAt + 1, segment.endAt);
                        if (segment.startAt < endAt && visualEnd > startAt) {
                            visible.add(event.copyAt(segment.startAt, visualEnd));
                        }
                    }
                } else {
                    long visualEnd = Math.max(event.startAt + 1, event.endAt);
                    if (event.startAt < endAt && visualEnd > startAt) {
                        visible.add(event.copyAt(event.startAt, visualEnd));
                    }
                }
            }
            visible.addAll(getTimelineCheckins(TimeKit.dateOf(startAt), false));
            visible.sort((left, right) -> Long.compare(left.startAt, right.startAt));
            return visible;
        } finally {
            cursor.close();
        }
    }

    public Event scheduleTodo(long id, long startAt, long endAt) {
        return updateTimelineRange(id, startAt, endAt, "TIMELINE");
    }

    public Event updateTimelineRange(long id, long startAt, long endAt, String mode) {
        Event previous = getEvent(id);
        long safeEnd = Math.max(startAt + 60_000L, endAt);
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            ContentValues values = new ContentValues();
            values.put("start_at", startAt);
            if (previous != null && previous.isTodo() && previous.originalScheduledAt == 0) {
                values.put("original_scheduled_at", startAt);
            }
            values.put("end_at", safeEnd);
            values.put("mode", mode == null ? "TIMELINE" : mode);
            values.put("timezone", TimeZone.getDefault().getID());
            values.put("updated_at", TimeKit.now());
            db.update("events", values, "id=?", new String[]{String.valueOf(id)});
            markEventDirty(db, id, "UPSERT");
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        return getEvent(id);
    }

    public Event updateTimelineOccurrenceRange(long id, long previousStart, long previousEnd,
                                               long startAt, long endAt, String mode) {
        Event event = getEvent(id);
        if (event == null || event.isTodo() || event.segments.isEmpty()) {
            return updateTimelineRange(id, startAt, endAt, mode);
        }
        long safeEnd = Math.max(startAt + 60_000L, endAt);
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            ContentValues segmentValues = new ContentValues();
            segmentValues.put("start_at", startAt);
            segmentValues.put("end_at", safeEnd);
            int changed = db.update("time_segments", segmentValues,
                    "event_id=? AND start_at=? AND (end_at=? OR end_at=?)",
                    new String[]{String.valueOf(id), String.valueOf(previousStart),
                            String.valueOf(previousEnd), String.valueOf(previousStart)});
            if (changed == 0) {
                changed = db.update("time_segments", segmentValues,
                        "event_id=? AND start_at=?",
                        new String[]{String.valueOf(id), String.valueOf(previousStart)});
            }
            if (changed == 0) {
                ContentValues eventValues = new ContentValues();
                eventValues.put("start_at", startAt);
                eventValues.put("end_at", safeEnd);
                eventValues.put("mode", mode == null ? "TIMELINE" : mode);
                eventValues.put("timezone", TimeZone.getDefault().getID());
                eventValues.put("updated_at", TimeKit.now());
                db.update("events", eventValues, "id=?", new String[]{String.valueOf(id)});
            } else {
                Cursor bounds = db.rawQuery("SELECT MIN(start_at), MAX(end_at) FROM time_segments WHERE event_id=?",
                        new String[]{String.valueOf(id)});
                long firstStart = startAt;
                long lastEnd = safeEnd;
                try {
                    if (bounds.moveToFirst()) {
                        firstStart = bounds.getLong(0);
                        lastEnd = bounds.getLong(1);
                    }
                } finally {
                    bounds.close();
                }
                ContentValues eventValues = new ContentValues();
                eventValues.put("start_at", firstStart);
                eventValues.put("end_at", lastEnd);
                eventValues.put("mode", mode == null ? "TIMELINE" : mode);
                eventValues.put("timezone", TimeZone.getDefault().getID());
                eventValues.put("updated_at", TimeKit.now());
                if (event.reminderOffsetMinutes >= 0) {
                    eventValues.put("reminder_at", firstStart - event.reminderOffsetMinutes * 60_000L);
                }
                db.update("events", eventValues, "id=?", new String[]{String.valueOf(id)});
            }
            markEventDirty(db, id, "UPSERT");
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        return getEvent(id);
    }

    public Event unscheduleTodo(long id) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            ContentValues values = new ContentValues();
            values.put("start_at", 0);
            values.put("original_scheduled_at", 0);
            values.put("end_at", 0);
            values.put("mode", "TODO_BOX");
            values.put("updated_at", TimeKit.now());
            db.update("events", values, "id=? AND kind=?",
                    new String[]{String.valueOf(id), Event.KIND_TODO});
            markEventDirty(db, id, "UPSERT");
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        return getEvent(id);
    }

    public void prepareSync() {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            Cursor cursor = db.rawQuery("SELECT id FROM events WHERE sync_state='PENDING' AND (NOT EXISTS " +
                    "(SELECT 1 FROM sync_queue q WHERE q.event_id=events.id AND q.state='PENDING') OR EXISTS " +
                    "(SELECT 1 FROM sync_queue q WHERE q.event_id=events.id AND q.state='PENDING' AND q.payload NOT LIKE '%\"segments\"%'))", null);
            List<Long> ids = new ArrayList<>();
            try { while (cursor.moveToNext()) ids.add(cursor.getLong(0)); } finally { cursor.close(); }
            for (long id : ids) markEventDirty(db,id,"UPSERT");
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }

    public boolean acceptSyncResponse(List<SyncMutation> sent, JSONArray tasks) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            markSyncDelivered(sent);
            boolean changed = applyRemoteTasks(tasks);
            db.setTransactionSuccessful();
            return changed;
        } finally { db.endTransaction(); }
    }

    public int getPendingSyncCount() {
        Cursor cursor = getReadableDatabase().rawQuery(
                "SELECT COUNT(*) FROM sync_queue WHERE state='PENDING'", null);
        try {
            return cursor.moveToFirst() ? cursor.getInt(0) : 0;
        } finally {
            cursor.close();
        }
    }

    public List<SyncMutation> getPendingSyncMutations(int limit) {
        Cursor cursor = getReadableDatabase().query("sync_queue", null, "state='PENDING'",
                null, null, null, "created_at ASC", String.valueOf(limit));
        try {
            List<SyncMutation> results = new ArrayList<>();
            while (cursor.moveToNext()) {
                SyncMutation item = new SyncMutation();
                item.queueId = cursor.getLong(cursor.getColumnIndexOrThrow("id"));
                item.eventId = cursor.getLong(cursor.getColumnIndexOrThrow("event_id"));
                item.operation = cursor.getString(cursor.getColumnIndexOrThrow("operation"));
                item.payload = cursor.getString(cursor.getColumnIndexOrThrow("payload"));
                item.attempts = cursor.getInt(cursor.getColumnIndexOrThrow("attempts"));
                results.add(item);
            }
            return results;
        } finally {
            cursor.close();
        }
    }

    public void markSyncDelivered(List<SyncMutation> mutations) {
        if (mutations == null || mutations.isEmpty()) return;
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            for (SyncMutation mutation : mutations) {
                db.delete("sync_queue", "id=?", new String[]{String.valueOf(mutation.queueId)});
                ContentValues values = new ContentValues();
                values.put("sync_state", "SYNCED");
                db.update("events", values, "id=? AND NOT EXISTS (SELECT 1 FROM sync_queue q WHERE q.event_id=events.id AND q.state='PENDING')",
                        new String[]{String.valueOf(mutation.eventId)});
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    public void markSyncAttemptFailed(List<SyncMutation> mutations) {
        if (mutations == null) return;
        SQLiteDatabase db = getWritableDatabase();
        for (SyncMutation mutation : mutations) {
            db.execSQL("UPDATE sync_queue SET attempts=attempts+1 WHERE id=?", new Object[]{mutation.queueId});
        }
    }

    public boolean applyRemoteTasks(JSONArray tasks) {
        if (tasks == null) return false;
        boolean changed = false;
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            for (int i = 0; i < tasks.length(); i++) {
                JSONObject task = tasks.optJSONObject(i);
                if (task == null) continue;
                String syncId = task.optString("taskId", "");
                if (syncId.isEmpty()) continue;
                long remoteVersion = task.optLong("version", 1);
                long remoteUpdatedAt = task.optLong("updatedAt", 0);
                Cursor cursor = db.query("events", new String[]{"id", "sync_version", "updated_at", "sync_state"},
                        "sync_id=?", new String[]{syncId}, null, null, null);
                long localId = 0;
                long localVersion = 0;
                long localUpdatedAt = 0;
                String localState = "";
                try {
                    if (cursor.moveToFirst()) {
                        localId = cursor.getLong(0);
                        localVersion = cursor.getLong(1);
                        localUpdatedAt = cursor.getLong(2);
                        localState = cursor.getString(3);
                    }
                } finally {
                    cursor.close();
                }
                if (localId > 0 && ("PENDING".equals(localState) || localVersion > remoteVersion
                        || (localVersion == remoteVersion && localUpdatedAt >= remoteUpdatedAt))) {
                    continue;
                }
                changed = true;
                ContentValues values = new ContentValues();
                values.put("sync_id", syncId);
                values.put("title", task.optString("title", "未命名任务"));
                values.put("notes", task.optString("notes", ""));
                values.put("kind", task.optString("kind", Event.KIND_TODO));
                values.put("mode", task.optString("mode", "TODO_BOX"));
                values.put("start_at", task.optLong("startAt", 0));
                if (task.has("originalScheduledAt")) values.put("original_scheduled_at", task.optLong("originalScheduledAt", 0));
                else if (localId == 0) values.put("original_scheduled_at", task.optLong("startAt", 0));
                values.put("end_at", task.optLong("endAt", 0));
                values.put("timezone", task.optString("timezone", TimeZone.getDefault().getID()));
                values.put("sync_version", remoteVersion);
                values.put("sync_state", "SYNCED");
                values.put("deleted_at", task.optLong("deletedAt", 0));
                values.put("updated_at", remoteUpdatedAt > 0 ? remoteUpdatedAt : TimeKit.now());
                values.put("completed", task.optBoolean("completed", false) ? 1 : 0);
                if(task.has("focusStartAt")) values.put("focus_start_at",task.optLong("focusStartAt",0));
                if(task.has("focusEndAt")) values.put("focus_end_at",task.optLong("focusEndAt",0));
                if(task.has("focusDurationMs")) values.put("focus_duration_ms",task.optLong("focusDurationMs",0));
                values.put("tag_id", ensureRemoteTag(db, task.optString("tagName", "默认")));
                if (localId > 0) {
                    db.update("events", values, "id=?", new String[]{String.valueOf(localId)});
                } else {
                    values.put("created_at", values.getAsLong("updated_at"));
                    values.put("sort_index", values.getAsLong("updated_at"));
                    localId = db.insertOrThrow("events", null, values);
                }
                if (task.has("segments")) {
                    db.delete("time_segments", "event_id=?", new String[]{String.valueOf(localId)});
                    JSONArray segments = task.optJSONArray("segments");
                    if (segments != null) for (int j=0; j<segments.length(); j++) {
                        JSONObject segment = segments.optJSONObject(j);
                        if (segment == null || segment.optLong("startAt",0)<=0) continue;
                        ContentValues segmentValues = new ContentValues();
                        segmentValues.put("event_id", localId);
                        segmentValues.put("start_at", segment.optLong("startAt"));
                        segmentValues.put("end_at", Math.max(segment.optLong("startAt"),segment.optLong("endAt")));
                        db.insertOrThrow("time_segments",null,segmentValues);
                    }
                }
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        return changed;
    }

    public List<Event> getCompletedTodos(int limit) {
        Cursor cursor = rawEventQuery("e.kind=? AND e.completed=1",
                new String[]{Event.KIND_TODO},
                "e.updated_at DESC LIMIT " + limit);
        try {
            return eventsFromCursor(cursor, false);
        } finally {
            cursor.close();
        }
    }

    public List<Event> getEventsWithFutureReminders() {
        Cursor cursor = rawEventQuery("e.kind=? AND e.completed=0 AND e.reminder_offset>=0 AND e.end_at>?",
                new String[]{Event.KIND_SCHEDULE, String.valueOf(TimeKit.now())},
                "e.start_at ASC");
        try {
            return eventsFromCursor(cursor, true);
        } finally {
            cursor.close();
        }
    }

    private Cursor rawEventQuery(String where, String[] args, String orderLimit) {
        String sql = "SELECT DISTINCT e.*, t.name AS tag_name, t.color AS tag_color FROM events e " +
                "LEFT JOIN time_segments s ON s.event_id=e.id " +
                "LEFT JOIN tags t ON t.id=e.tag_id " +
                "WHERE (" + where + ") AND COALESCE(e.deleted_at, 0)=0" +
                (orderLimit == null ? "" : " ORDER BY " + orderLimit);
        return getReadableDatabase().rawQuery(sql, args);
    }

    public void setEventCompleted(long id, boolean completed) {
        ContentValues values = new ContentValues();
        values.put("completed", completed ? 1 : 0);
        values.put("updated_at", TimeKit.now());
        SQLiteDatabase db = getWritableDatabase();
        db.update("events", values, "id=?", new String[]{String.valueOf(id)});
        markEventDirty(db, id, "UPSERT");
    }

    public Event postponeEvent(long id, long minutes) {
        long delta = minutes * 60_000L;
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            db.execSQL("UPDATE events SET start_at=start_at+?, end_at=end_at+?, " +
                            "reminder_at=CASE WHEN reminder_at>0 THEN reminder_at+? ELSE reminder_at END, updated_at=? WHERE id=?",
                    new Object[]{delta, delta, delta, TimeKit.now(), id});
            db.execSQL("UPDATE time_segments SET start_at=start_at+?, end_at=end_at+? WHERE event_id=?",
                    new Object[]{delta, delta, id});
            markEventDirty(db, id, "UPSERT");
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        return getEvent(id);
    }

    public Event moveEventTo(long id, long newStartAt) {
        Event event = getEvent(id);
        if (event == null || event.startAt <= 0) {
            return event;
        }
        long delta = newStartAt - event.startAt;
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            db.execSQL("UPDATE events SET start_at=start_at+?, end_at=end_at+?, " +
                            "reminder_at=CASE WHEN reminder_at>0 THEN reminder_at+? ELSE reminder_at END, updated_at=? WHERE id=?",
                    new Object[]{delta, delta, delta, TimeKit.now(), id});
            db.execSQL("UPDATE time_segments SET start_at=start_at+?, end_at=end_at+? WHERE event_id=?",
                    new Object[]{delta, delta, id});
            markEventDirty(db, id, "UPSERT");
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        return getEvent(id);
    }

    public void moveTodo(long id, boolean upward) {
        Event current = getEvent(id);
        if (current == null) {
            return;
        }
        String order = upward ? "e.sort_index DESC" : "e.sort_index ASC";
        String compare = upward ? "e.sort_index<?" : "e.sort_index>?";
        Cursor cursor = rawEventQuery("e.kind=? AND e.completed=0 AND " + compare,
                new String[]{Event.KIND_TODO, String.valueOf(current.sortIndex)},
                order + " LIMIT 1");
        try {
            if (!cursor.moveToFirst()) {
                return;
            }
            Event target = eventFromCursor(cursor);
            SQLiteDatabase db = getWritableDatabase();
            db.beginTransaction();
            try {
                ContentValues a = new ContentValues();
                a.put("sort_index", target.sortIndex);
                a.put("updated_at", TimeKit.now());
                db.update("events", a, "id=?", new String[]{String.valueOf(current.id)});

                ContentValues b = new ContentValues();
                b.put("sort_index", current.sortIndex);
                b.put("updated_at", TimeKit.now());
                db.update("events", b, "id=?", new String[]{String.valueOf(target.id)});
                markEventDirty(db, current.id, "UPSERT");
                markEventDirty(db, target.id, "UPSERT");
                db.setTransactionSuccessful();
            } finally {
                db.endTransaction();
            }
        } finally {
            cursor.close();
        }
    }

    public void deleteEvent(long id) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            ContentValues values = new ContentValues();
            values.put("deleted_at", TimeKit.now());
            values.put("updated_at", TimeKit.now());
            db.update("events", values, "id=?", new String[]{String.valueOf(id)});
            markEventDirty(db, id, "DELETE");
            db.execSQL("UPDATE focus_timer_state SET todo_id=0 WHERE todo_id=?", new Object[]{id});
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    public long createCountdown(String title, long targetDate) {
        return createCountdown(title, targetDate, getDefaultTagId());
    }

    public long createCountdown(String title, long targetDate, long tagId) {
        ContentValues values = new ContentValues();
        values.put("title", title);
        values.put("target_date", targetDate);
        values.put("completed", 0);
        values.put("tag_id", tagId);
        values.put("created_at", TimeKit.now());
        return getWritableDatabase().insertOrThrow("countdowns", null, values);
    }

    public void updateCountdown(long id, String title, long targetDate, long tagId) {
        ContentValues values = new ContentValues();
        values.put("title", title);
        values.put("target_date", targetDate);
        values.put("tag_id", tagId);
        getWritableDatabase().update("countdowns", values, "id=?", new String[]{String.valueOf(id)});
    }

    public List<Countdown> getCountdowns() {
        String sql = "SELECT c.*, t.name AS tag_name, t.color AS tag_color FROM countdowns c " +
                "LEFT JOIN tags t ON t.id=c.tag_id WHERE c.completed=0 ORDER BY c.target_date ASC";
        Cursor cursor = getReadableDatabase().rawQuery(sql, null);
        try {
            List<Countdown> results = new ArrayList<>();
            while (cursor.moveToNext()) {
                Countdown countdown = new Countdown();
                countdown.id = cursor.getLong(cursor.getColumnIndexOrThrow("id"));
                countdown.title = cursor.getString(cursor.getColumnIndexOrThrow("title"));
                countdown.targetDate = cursor.getLong(cursor.getColumnIndexOrThrow("target_date"));
                countdown.completed = cursor.getInt(cursor.getColumnIndexOrThrow("completed")) == 1;
                countdown.tagId = getLong(cursor, "tag_id", 0);
                countdown.tagName = getString(cursor, "tag_name", "默认");
                countdown.tagColor = getString(cursor, "tag_color", MORANDI[0]);
                countdown.createdAt = cursor.getLong(cursor.getColumnIndexOrThrow("created_at"));
                results.add(countdown);
            }
            return results;
        } finally {
            cursor.close();
        }
    }

    public void deleteCountdown(long id) {
        getWritableDatabase().delete("countdowns", "id=?", new String[]{String.valueOf(id)});
    }

    public long createCheckinType(String name, String description, String frequency) {
        return createCheckinType(name, description, frequency, getDefaultTagId(), false, false, "", false, false);
    }

    public long createCheckinType(String name, String description, String frequency, long tagId,
                                  boolean needsPhoto, boolean needsNumber, String numberUnit,
                                  boolean needsMood, boolean needsTextCounter) {
        ContentValues values = checkinTypeValues(name, description, frequency, tagId, needsPhoto, needsNumber, numberUnit, needsMood, needsTextCounter);
        values.put("created_at", TimeKit.now());
        return getWritableDatabase().insertOrThrow("checkin_types", null, values);
    }

    public void updateCheckinType(long id, String name, String description, String frequency, long tagId,
                                  boolean needsPhoto, boolean needsNumber, String numberUnit,
                                  boolean needsMood, boolean needsTextCounter) {
        ContentValues values = checkinTypeValues(name, description, frequency, tagId, needsPhoto, needsNumber, numberUnit, needsMood, needsTextCounter);
        getWritableDatabase().update("checkin_types", values, "id=?", new String[]{String.valueOf(id)});
    }

    private ContentValues checkinTypeValues(String name, String description, String frequency, long tagId,
                                            boolean needsPhoto, boolean needsNumber, String numberUnit,
                                            boolean needsMood, boolean needsTextCounter) {
        ContentValues values = new ContentValues();
        values.put("name", name);
        values.put("description", description);
        values.put("frequency", frequency);
        values.put("tag_id", tagId);
        values.put("needs_photo", needsPhoto ? 1 : 0);
        values.put("needs_number", needsNumber ? 1 : 0);
        values.put("number_unit", numberUnit);
        values.put("needs_mood", needsMood ? 1 : 0);
        values.put("needs_text_counter", needsTextCounter ? 1 : 0);
        return values;
    }

    public List<CheckinType> getCheckinTypes() {
        String sql = "SELECT c.*, t.name AS tag_name, t.color AS tag_color FROM checkin_types c " +
                "LEFT JOIN tags t ON t.id=c.tag_id ORDER BY c.created_at DESC";
        Cursor cursor = getReadableDatabase().rawQuery(sql, null);
        try {
            List<CheckinType> results = new ArrayList<>();
            while (cursor.moveToNext()) {
                results.add(checkinTypeFromCursor(cursor));
            }
            return results;
        } finally {
            cursor.close();
        }
    }

    public CheckinType getCheckinType(long id) {
        String sql = "SELECT c.*, t.name AS tag_name, t.color AS tag_color FROM checkin_types c " +
                "LEFT JOIN tags t ON t.id=c.tag_id WHERE c.id=?";
        Cursor cursor = getReadableDatabase().rawQuery(sql, new String[]{String.valueOf(id)});
        try {
            return cursor.moveToFirst() ? checkinTypeFromCursor(cursor) : null;
        } finally {
            cursor.close();
        }
    }

    private CheckinType checkinTypeFromCursor(Cursor cursor) {
        CheckinType type = new CheckinType();
        type.id = cursor.getLong(cursor.getColumnIndexOrThrow("id"));
        type.name = cursor.getString(cursor.getColumnIndexOrThrow("name"));
        type.description = cursor.getString(cursor.getColumnIndexOrThrow("description"));
        type.frequency = cursor.getString(cursor.getColumnIndexOrThrow("frequency"));
        type.tagId = getLong(cursor, "tag_id", 0);
        type.tagName = getString(cursor, "tag_name", "默认");
        type.tagColor = getString(cursor, "tag_color", MORANDI[0]);
        type.needsPhoto = getInt(cursor, "needs_photo", 0) == 1;
        type.needsNumber = getInt(cursor, "needs_number", 0) == 1;
        type.numberUnit = getString(cursor, "number_unit", "");
        type.needsMood = getInt(cursor, "needs_mood", 0) == 1;
        type.needsTextCounter = getInt(cursor, "needs_text_counter", 0) == 1;
        type.createdAt = cursor.getLong(cursor.getColumnIndexOrThrow("created_at"));
        type.scheduledMinute = getInt(cursor, "scheduled_minute", -1);
        return type;
    }

    public long createCheckin(long typeId, String text, String imagePath) {
        return createCheckin(typeId, text, imagePath, null, "", null);
    }

    public long createCheckin(long typeId, String text, String imagePath, Double numberValue, String numberUnit, Integer moodIndex) {
        ContentValues values = new ContentValues();
        values.put("type_id", typeId);
        values.put("text", text);
        values.put("image_path", imagePath);
        if (numberValue != null) {
            values.put("number_value", numberValue);
        }
        values.put("number_unit", numberUnit);
        if (moodIndex != null) {
            values.put("mood_index", moodIndex);
        }
        values.put("created_at", TimeKit.now());
        return getWritableDatabase().insertOrThrow("checkins", null, values);
    }

    public List<CheckinRecord> getRecentCheckins(int limit) {
        return getCheckinsForType(0, limit);
    }

    public List<CheckinRecord> getCheckinsForType(long typeId, int limit) {
        String where = typeId > 0 ? "WHERE c.type_id=? " : "";
        String sql = "SELECT c.*, t.name AS type_name, t.number_unit AS type_unit FROM checkins c " +
                "LEFT JOIN checkin_types t ON c.type_id=t.id " + where +
                "ORDER BY c.created_at DESC LIMIT ?";
        String[] args = typeId > 0
                ? new String[]{String.valueOf(typeId), String.valueOf(limit)}
                : new String[]{String.valueOf(limit)};
        Cursor cursor = getReadableDatabase().rawQuery(sql, args);
        try {
            List<CheckinRecord> results = new ArrayList<>();
            while (cursor.moveToNext()) {
                CheckinRecord record = new CheckinRecord();
                record.id = cursor.getLong(cursor.getColumnIndexOrThrow("id"));
                record.typeId = cursor.getLong(cursor.getColumnIndexOrThrow("type_id"));
                record.typeName = cursor.getString(cursor.getColumnIndexOrThrow("type_name"));
                record.text = cursor.getString(cursor.getColumnIndexOrThrow("text"));
                record.imagePath = cursor.getString(cursor.getColumnIndexOrThrow("image_path"));
                if (!cursor.isNull(cursor.getColumnIndexOrThrow("number_value"))) {
                    record.numberValue = cursor.getDouble(cursor.getColumnIndexOrThrow("number_value"));
                }
                record.numberUnit = getString(cursor, "number_unit", getString(cursor, "type_unit", ""));
                if (!cursor.isNull(cursor.getColumnIndexOrThrow("mood_index"))) {
                    record.moodIndex = cursor.getInt(cursor.getColumnIndexOrThrow("mood_index"));
                }
                record.createdAt = cursor.getLong(cursor.getColumnIndexOrThrow("created_at"));
                record.focusStartAt=getLong(cursor,"focus_start_at",0);
                record.focusEndAt=getLong(cursor,"focus_end_at",0);
                record.focusDurationMs=getLong(cursor,"focus_duration_ms",0);
                results.add(record);
            }
            return results;
        } finally {
            cursor.close();
        }
    }

    public List<CheckinTextCount> getTextCountsForType(long typeId) {
        Cursor cursor = getReadableDatabase().query("checkin_text_counts", null, "type_id=?",
                new String[]{String.valueOf(typeId)}, null, null, "updated_at DESC");
        try {
            List<CheckinTextCount> results = new ArrayList<>();
            while (cursor.moveToNext()) {
                CheckinTextCount item = new CheckinTextCount();
                item.id = cursor.getLong(cursor.getColumnIndexOrThrow("id"));
                item.typeId = cursor.getLong(cursor.getColumnIndexOrThrow("type_id"));
                item.label = cursor.getString(cursor.getColumnIndexOrThrow("label"));
                item.count = cursor.getInt(cursor.getColumnIndexOrThrow("count"));
                item.updatedAt = cursor.getLong(cursor.getColumnIndexOrThrow("updated_at"));
                results.add(item);
            }
            return results;
        } finally {
            cursor.close();
        }
    }

    public void addTextCount(long typeId, String label, int delta) {
        String clean = label == null ? "" : label.trim();
        if (clean.isEmpty()) {
            return;
        }
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            Cursor cursor = db.query("checkin_text_counts", null, "type_id=? AND label=?",
                    new String[]{String.valueOf(typeId), clean}, null, null, null);
            try {
                long now = TimeKit.now();
                if (cursor.moveToFirst()) {
                    int next = Math.max(0, cursor.getInt(cursor.getColumnIndexOrThrow("count")) + delta);
                    ContentValues values = new ContentValues();
                    values.put("count", next);
                    values.put("updated_at", now);
                    db.update("checkin_text_counts", values, "type_id=? AND label=?",
                            new String[]{String.valueOf(typeId), clean});
                } else if (delta > 0) {
                    ContentValues values = new ContentValues();
                    values.put("type_id", typeId);
                    values.put("label", clean);
                    values.put("count", delta);
                    values.put("updated_at", now);
                    db.insertOrThrow("checkin_text_counts", null, values);
                }
            } finally {
                cursor.close();
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    public long createBookmark(String title, String url, String username, String passwordCipher, String notes) {
        long now = TimeKit.now();
        ContentValues values = new ContentValues();
        values.put("title", title);
        values.put("url", url);
        values.put("username", username);
        values.put("password_cipher", passwordCipher);
        values.put("notes", notes);
        values.put("created_at", now);
        values.put("updated_at", now);
        return getWritableDatabase().insertOrThrow("bookmarks", null, values);
    }

    public List<Bookmark> getBookmarks() {
        Cursor cursor = getReadableDatabase().query("bookmarks", null, null, null, null, null, "updated_at DESC");
        try {
            List<Bookmark> results = new ArrayList<>();
            while (cursor.moveToNext()) {
                Bookmark bookmark = new Bookmark();
                bookmark.id = cursor.getLong(cursor.getColumnIndexOrThrow("id"));
                bookmark.title = cursor.getString(cursor.getColumnIndexOrThrow("title"));
                bookmark.url = cursor.getString(cursor.getColumnIndexOrThrow("url"));
                bookmark.username = cursor.getString(cursor.getColumnIndexOrThrow("username"));
                bookmark.passwordCipher = cursor.getString(cursor.getColumnIndexOrThrow("password_cipher"));
                bookmark.notes = cursor.getString(cursor.getColumnIndexOrThrow("notes"));
                bookmark.createdAt = cursor.getLong(cursor.getColumnIndexOrThrow("created_at"));
                bookmark.updatedAt = cursor.getLong(cursor.getColumnIndexOrThrow("updated_at"));
                results.add(bookmark);
            }
            return results;
        } finally {
            cursor.close();
        }
    }

    public void deleteBookmark(long id) {
        getWritableDatabase().delete("bookmarks", "id=?", new String[]{String.valueOf(id)});
    }

    public long createQuickNote(String text, String imagePath) {
        String cleanText = text == null ? "" : text.trim();
        String cleanImage = imagePath == null ? "" : imagePath.trim();
        if (cleanText.isEmpty() && cleanImage.isEmpty()) {
            throw new IllegalArgumentException("文字和图片不能同时为空");
        }
        ContentValues values = new ContentValues();
        values.put("text", cleanText);
        values.put("image_path", cleanImage);
        values.put("created_at", TimeKit.now());
        return getWritableDatabase().insertOrThrow("quick_notes", null, values);
    }

    public List<QuickNote> getQuickNotes(int limit) {
        Cursor cursor = getReadableDatabase().query("quick_notes", null, null, null,
                null, null, "created_at DESC", String.valueOf(limit));
        try {
            List<QuickNote> notes = new ArrayList<>();
            while (cursor.moveToNext()) {
                QuickNote note = new QuickNote();
                note.id = cursor.getLong(cursor.getColumnIndexOrThrow("id"));
                note.text = getString(cursor, "text", "");
                note.imagePath = getString(cursor, "image_path", "");
                note.createdAt = cursor.getLong(cursor.getColumnIndexOrThrow("created_at"));
                notes.add(0, note);
            }
            return notes;
        } finally {
            cursor.close();
        }
    }

    public void deleteQuickNote(long id) {
        getWritableDatabase().delete("quick_notes", "id=?", new String[]{String.valueOf(id)});
    }

    public FocusTimerState getFocusTimerState() {
        Cursor cursor = getReadableDatabase().query("focus_timer_state", null, "id=1",
                null, null, null, null);
        try {
            FocusTimerState state = new FocusTimerState();
            if (cursor.moveToFirst()) {
                state.running = getInt(cursor, "running", 0) == 1;
                state.endAt = getLong(cursor, "end_at", 0);
                state.remaining = getLong(cursor, "remaining", 25 * 60_000L);
                state.durationMinutes = getInt(cursor, "duration_minutes", 25);
                state.tagId = getLong(cursor, "tag_id", 0);
                state.todoId = getLong(cursor, "todo_id", 0);
            }
            return state;
        } finally {
            cursor.close();
        }
    }

    public void saveFocusTimerState(FocusTimerState state) {
        ContentValues values = new ContentValues();
        values.put("running", state.running ? 1 : 0);
        values.put("end_at", state.endAt);
        values.put("remaining", state.remaining);
        values.put("duration_minutes", state.durationMinutes);
        values.put("tag_id", state.tagId);
        values.put("todo_id", state.todoId);
        int updated = getWritableDatabase().update("focus_timer_state", values, "id=1", null);
        if (updated == 0) {
            values.put("id", 1);
            getWritableDatabase().insertOrThrow("focus_timer_state", null, values);
        }
    }

    private void markEventDirty(SQLiteDatabase db, long eventId, String operation) {
        if (eventId <= 0) {
            return;
        }
        Cursor identity = db.query("events", new String[]{"sync_id"}, "id=?",
                new String[]{String.valueOf(eventId)}, null, null, null);
        String syncId = "";
        try {
            if (identity.moveToFirst()) {
                syncId = getString(identity, "sync_id", "");
            }
        } finally {
            identity.close();
        }
        if (syncId.isEmpty()) {
            syncId = UUID.randomUUID().toString();
        }
        db.execSQL("UPDATE events SET sync_id=?, timezone=CASE WHEN timezone IS NULL OR timezone='' THEN ? ELSE timezone END, " +
                        "sync_version=COALESCE(sync_version,0)+1, sync_state='PENDING' WHERE id=?",
                new Object[]{syncId, TimeZone.getDefault().getID(), eventId});

        Cursor cursor = db.rawQuery("SELECT e.*, t.name AS tag_name, t.color AS tag_color FROM events e " +
                        "LEFT JOIN tags t ON t.id=e.tag_id WHERE e.id=?",
                new String[]{String.valueOf(eventId)});
        try {
            if (!cursor.moveToFirst()) {
                return;
            }
            JSONObject payload = new JSONObject();
            payload.put("taskId", getString(cursor, "sync_id", syncId));
            payload.put("localId", eventId);
            payload.put("title", getString(cursor, "title", ""));
            payload.put("notes", getString(cursor, "notes", ""));
            payload.put("kind", getString(cursor, "kind", Event.KIND_TODO));
            payload.put("mode", getString(cursor, "mode", "TODO_BOX"));
            payload.put("startAt", getLong(cursor, "start_at", 0));
            payload.put("originalScheduledAt", getLong(cursor, "original_scheduled_at", 0));
            payload.put("focusStartAt",getLong(cursor,"focus_start_at",0));
            payload.put("focusEndAt",getLong(cursor,"focus_end_at",0));
            payload.put("focusDurationMs",getLong(cursor,"focus_duration_ms",0));
            payload.put("endAt", getLong(cursor, "end_at", 0));
            payload.put("timezone", getString(cursor, "timezone", TimeZone.getDefault().getID()));
            payload.put("version", getLong(cursor, "sync_version", 1));
            payload.put("updatedAt", getLong(cursor, "updated_at", TimeKit.now()));
            payload.put("deletedAt", getLong(cursor, "deleted_at", 0));
            payload.put("completed", getInt(cursor, "completed", 0) == 1);
            payload.put("tagId", getLong(cursor, "tag_id", 0));
            payload.put("tagName", getString(cursor, "tag_name", "默认"));
            payload.put("tagColor", getString(cursor, "tag_color", MORANDI[0]));
            JSONArray segments = new JSONArray();
            for (TimeSegment segment : getSegments(eventId)) {
                segments.put(new JSONObject().put("startAt", segment.startAt).put("endAt", segment.endAt));
            }
            payload.put("segments", segments);

            ContentValues queued = new ContentValues();
            queued.put("event_id", eventId);
            queued.put("operation", operation == null ? "UPSERT" : operation);
            queued.put("payload", payload.toString());
            queued.put("state", "PENDING");
            queued.put("attempts", 0);
            queued.put("created_at", TimeKit.now());
            db.delete("sync_queue", "event_id=? AND state='PENDING'", new String[]{String.valueOf(eventId)});
            db.insertOrThrow("sync_queue", null, queued);
        } catch (Exception exception) {
            throw new IllegalStateException("无法生成同步任务", exception);
        } finally {
            cursor.close();
        }
    }

    private long ensureRemoteTag(SQLiteDatabase db, String name) {
        String clean = name == null || name.trim().isEmpty() ? "默认" : name.trim();
        Cursor cursor = db.query("tags", new String[]{"id"}, "name=?", new String[]{clean},
                null, null, null);
        try {
            if (cursor.moveToFirst()) return cursor.getLong(0);
        } finally {
            cursor.close();
        }
        ContentValues values = new ContentValues();
        values.put("name", clean);
        values.put("color", MORANDI[(int) (tagCount(db) % MORANDI.length)]);
        values.put("created_at", TimeKit.now());
        return db.insertOrThrow("tags", null, values);
    }

    private List<Event> eventsFromCursor(Cursor cursor, boolean withSegments) {
        List<Event> results = new ArrayList<>();
        while (cursor.moveToNext()) {
            Event event = eventFromCursor(cursor);
            if (withSegments) {
                event.segments.addAll(getSegments(event.id));
            }
            results.add(event);
        }
        return results;
    }

    private Event eventFromCursor(Cursor cursor) {
        Event event = new Event();
        event.id = cursor.getLong(cursor.getColumnIndexOrThrow("id"));
        event.title = cursor.getString(cursor.getColumnIndexOrThrow("title"));
        event.notes = cursor.getString(cursor.getColumnIndexOrThrow("notes"));
        event.kind = cursor.getString(cursor.getColumnIndexOrThrow("kind"));
        event.mode = cursor.getString(cursor.getColumnIndexOrThrow("mode"));
        event.allDay = "ALL_DAY".equals(event.mode);
        event.startAt = cursor.getLong(cursor.getColumnIndexOrThrow("start_at"));
        event.endAt = cursor.getLong(cursor.getColumnIndexOrThrow("end_at"));
        event.recurrenceLabel = cursor.getString(cursor.getColumnIndexOrThrow("recurrence_label"));
        event.reminderOffsetMinutes = cursor.getInt(cursor.getColumnIndexOrThrow("reminder_offset"));
        event.reminderAt = cursor.getLong(cursor.getColumnIndexOrThrow("reminder_at"));
        event.completed = cursor.getInt(cursor.getColumnIndexOrThrow("completed")) == 1;
        event.important = cursor.getInt(cursor.getColumnIndexOrThrow("important")) == 1;
        event.tagId = getLong(cursor, "tag_id", 0);
        event.tagName = getString(cursor, "tag_name", "默认");
        event.tagColor = getString(cursor, "tag_color", MORANDI[0]);
        event.sortIndex = cursor.getLong(cursor.getColumnIndexOrThrow("sort_index"));
        event.createdAt = cursor.getLong(cursor.getColumnIndexOrThrow("created_at"));
        event.updatedAt = cursor.getLong(cursor.getColumnIndexOrThrow("updated_at"));
        event.syncId = getString(cursor, "sync_id", "");
        event.timezone = getString(cursor, "timezone", TimeZone.getDefault().getID());
        event.syncVersion = getLong(cursor, "sync_version", 1);
        event.syncState = getString(cursor, "sync_state", "PENDING");
        event.deletedAt = getLong(cursor, "deleted_at", 0);
        event.originalScheduledAt = getLong(cursor, "original_scheduled_at", 0);
        event.focusStartAt = getLong(cursor,"focus_start_at",0);
        event.focusEndAt = getLong(cursor,"focus_end_at",0);
        event.focusDurationMs = getLong(cursor,"focus_duration_ms",0);
        return event;
    }

    /** Kept for older callers. Dates are now preserved; browsing never moves a task. */
    public List<Event> rolloverUnfinishedTodos(java.time.LocalDate today) {
        return new ArrayList<>();
    }

    public void setCheckinTime(long typeId, int minute) {
        if (minute < -1 || minute >= 1440) throw new IllegalArgumentException("打卡时间无效");
        ContentValues values = new ContentValues();
        values.put("scheduled_minute", minute);
        getWritableDatabase().update("checkin_types", values, "id=?", new String[]{String.valueOf(typeId)});
    }

    public List<Event> getTimelineCheckins(java.time.LocalDate day, boolean allDay) {
        List<Event> results = new ArrayList<>();
        long start = TimeKit.startOfDay(day), end = TimeKit.startOfDay(day.plusDays(1));
        for (CheckinType type : getCheckinTypes()) {
            if ((type.scheduledMinute < 0) != allDay || TimeKit.dateOf(type.createdAt).isAfter(day)) continue;
            Event event = new Event();
            event.id = -type.id;
            event.checkinTypeId = type.id;
            event.kind = "CHECKIN";
            event.title = type.name;
            event.notes = type.description;
            event.tagId = type.tagId;
            event.tagName = type.tagName;
            event.tagColor = type.tagColor;
            event.allDay = allDay;
            event.startAt = allDay ? start : TimeKit.toMillis(day, java.time.LocalTime.of(type.scheduledMinute / 60, type.scheduledMinute % 60));
            event.endAt = allDay ? end : Math.min(end, event.startAt + 30 * 60_000L);
            Cursor records = getReadableDatabase().rawQuery("SELECT focus_start_at,focus_end_at,focus_duration_ms FROM checkins WHERE type_id=? AND created_at>=? AND created_at<? ORDER BY focus_start_at DESC,created_at DESC LIMIT 1",
                    new String[]{String.valueOf(type.id), String.valueOf(start), String.valueOf(end)});
            try {
                event.completed = records.moveToFirst();
                if(event.completed){event.focusStartAt=getLong(records,"focus_start_at",0);event.focusEndAt=getLong(records,"focus_end_at",0);event.focusDurationMs=getLong(records,"focus_duration_ms",0);}
            } finally { records.close(); }
            results.add(event);
        }
        return results;
    }

    public void deleteCheckinType(long id) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            db.delete("checkin_text_counts", "type_id=?", new String[]{String.valueOf(id)});
            db.delete("checkins", "type_id=?", new String[]{String.valueOf(id)});
            db.delete("checkin_types", "id=?", new String[]{String.valueOf(id)});
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }

    public void deleteCheckinRecord(long id) {
        getWritableDatabase().delete("checkins", "id=?", new String[]{String.valueOf(id)});
    }

    public List<TimeSegment> getSegments(long eventId) {
        Cursor cursor = getReadableDatabase().query("time_segments", null, "event_id=?",
                new String[]{String.valueOf(eventId)}, null, null, "start_at ASC");
        try {
            List<TimeSegment> results = new ArrayList<>();
            while (cursor.moveToNext()) {
                results.add(new TimeSegment(
                        cursor.getLong(cursor.getColumnIndexOrThrow("id")),
                        cursor.getLong(cursor.getColumnIndexOrThrow("event_id")),
                        cursor.getLong(cursor.getColumnIndexOrThrow("start_at")),
                        cursor.getLong(cursor.getColumnIndexOrThrow("end_at"))
                ));
            }
            return results;
        } finally {
            cursor.close();
        }
    }

    private String getString(Cursor cursor, String column, String fallback) {
        int index = cursor.getColumnIndex(column);
        if (index < 0 || cursor.isNull(index)) {
            return fallback;
        }
        return cursor.getString(index);
    }

    private long getLong(Cursor cursor, String column, long fallback) {
        int index = cursor.getColumnIndex(column);
        if (index < 0 || cursor.isNull(index)) {
            return fallback;
        }
        return cursor.getLong(index);
    }

    private int getInt(Cursor cursor, String column, int fallback) {
        int index = cursor.getColumnIndex(column);
        if (index < 0 || cursor.isNull(index)) {
            return fallback;
        }
        return cursor.getInt(index);
    }
}
