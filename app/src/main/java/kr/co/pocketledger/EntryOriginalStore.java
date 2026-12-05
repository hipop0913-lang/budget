package kr.co.pocketledger;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Iterator;
import kr.co.pocketledger.NotificationInboxStore;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/* loaded from: classes.dex */
final class EntryOriginalStore {
    static final int MAX_BODY = 32000;
    private final LedgerDb ledger;

    static final class Source {
        final String appName;
        final String appPackage;
        final String body;
        final String kind;
        final long receivedAt;
        final String title;

        Source(String str, String str2, String str3, String str4, String str5, long j) {
            this.kind = str;
            this.appPackage = string(str2, 255);
            this.appName = string(str3, 200);
            String string = string(str4, 300);
            this.title = string;
            String string2 = string(str5, EntryOriginalStore.MAX_BODY);
            this.body = string2;
            this.receivedAt = j;
            if (!Arrays.asList("notification", "paste").contains(str) || j < 0 || (string.isEmpty() && string2.isEmpty())) {
                throw new IllegalArgumentException("문자 원문 정보를 확인해주세요");
            }
        }

        static Source event(NotificationInboxStore.Event event) {
            if (event.title.isEmpty() && event.body.isEmpty()) {
                return null;
            }
            return new Source("notification", event.appPackage, event.appName, event.title, event.body, Math.max(0L, event.postedAt));
        }

        static Source json(String str) {
            try {
                return read(new JSONObject(str));
            } catch (JSONException e) {
                throw new IllegalArgumentException("문자 원문 형식을 확인해주세요", e);
            }
        }

        static Source read(Cursor cursor) {
            return new Source(cursor.getString(cursor.getColumnIndexOrThrow("source_kind")), cursor.getString(cursor.getColumnIndexOrThrow("package_name")), cursor.getString(cursor.getColumnIndexOrThrow("app_name")), cursor.getString(cursor.getColumnIndexOrThrow("title")), cursor.getString(cursor.getColumnIndexOrThrow("body")), cursor.getLong(cursor.getColumnIndexOrThrow("received_at")));
        }

        static Source read(JSONObject jSONObject) throws JSONException {
            return new Source(EntryOriginalStore.text(jSONObject, "source_kind"), EntryOriginalStore.text(jSONObject, "package_name"), EntryOriginalStore.text(jSONObject, "app_name"), EntryOriginalStore.text(jSONObject, "title"), EntryOriginalStore.text(jSONObject, "body"), EntryOriginalStore.integer(jSONObject, "received_at", 0L));
        }

        private static String string(String str, int i) {
            if (str == null) {
                str = "";
            }
            if (str.length() <= i) {
                return str;
            }
            throw new IllegalArgumentException("문자 원문 길이를 확인해주세요");
        }

        String json() {
            try {
                return new JSONObject().put("source_kind", this.kind).put("package_name", this.appPackage).put("app_name", this.appName).put("title", this.title).put("body", this.body).put("received_at", this.receivedAt).toString();
            } catch (JSONException e) {
                throw new IllegalArgumentException(e);
            }
        }

        ContentValues values() {
            ContentValues contentValues = new ContentValues();
            contentValues.put("source_kind", this.kind);
            contentValues.put("package_name", this.appPackage);
            contentValues.put("app_name", this.appName);
            contentValues.put("title", this.title);
            contentValues.put("body", this.body);
            contentValues.put("received_at", Long.valueOf(this.receivedAt));
            return contentValues;
        }
    }

    EntryOriginalStore(LedgerDb ledgerDb) {
        this.ledger = ledgerDb;
    }

    static void attach(SQLiteDatabase sQLiteDatabase, long j, Source source) {
        if (source == null) {
            return;
        }
        if (sourceId(sQLiteDatabase, j) != 0) {
            throw new IllegalArgumentException("이미 문자 원문이 연결된 내역입니다");
        }
        long insertOrThrow = sQLiteDatabase.insertOrThrow("entry_originals", null, source.values());
        ArrayList arrayList = new ArrayList();
        Cursor rawQuery = sQLiteDatabase.rawQuery("SELECT other.entry_id FROM installment_entries base JOIN installment_entries other ON other.installment_id=base.installment_id WHERE base.entry_id=?", new String[]{Long.toString(j)});
        while (rawQuery.moveToNext()) {
            try {
                arrayList.add(Long.valueOf(rawQuery.getLong(0)));
            } catch (Throwable th) {
                if (rawQuery != null) {
                    try {
                        rawQuery.close();
                    } catch (Throwable th2) {
                        th.addSuppressed(th2);
                    }
                }
                throw th;
            }
        }
        if (rawQuery != null) {
            rawQuery.close();
        }
        if (arrayList.isEmpty()) {
            arrayList.add(Long.valueOf(j));
        }
        Iterator it = arrayList.iterator();
        while (it.hasNext()) {
            share(sQLiteDatabase, insertOrThrow, ((Long) it.next()).longValue());
        }
    }

    static void create(SQLiteDatabase sQLiteDatabase) {
        sQLiteDatabase.execSQL("CREATE TABLE IF NOT EXISTS entry_originals(id INTEGER PRIMARY KEY AUTOINCREMENT,source_kind TEXT NOT NULL CHECK(source_kind IN ('notification','paste')),package_name TEXT NOT NULL,app_name TEXT NOT NULL,title TEXT NOT NULL,body TEXT NOT NULL,received_at INTEGER NOT NULL CHECK(received_at>=0),CHECK(length(title)>0 OR length(body)>0))");
        sQLiteDatabase.execSQL("CREATE TABLE IF NOT EXISTS entry_original_links(entry_id INTEGER PRIMARY KEY,original_id INTEGER NOT NULL)");
        sQLiteDatabase.execSQL("CREATE INDEX IF NOT EXISTS entry_original_links_original ON entry_original_links(original_id)");
        sQLiteDatabase.execSQL("CREATE TRIGGER IF NOT EXISTS cleanup_entry_original AFTER DELETE ON entries BEGIN DELETE FROM entry_original_links WHERE entry_id=OLD.id; DELETE FROM entry_originals WHERE NOT EXISTS(SELECT 1 FROM entry_original_links WHERE original_id=entry_originals.id); END");
    }

    private static long integer(JSONObject jSONObject, String str) throws JSONException {
        return integer(jSONObject, str, 1L);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static long integer(JSONObject jSONObject, String str, long j) throws JSONException {
        Object obj = jSONObject.get(str);
        if (!(obj instanceof Number)) {
            throw new IllegalArgumentException("문자 원문 연결 정보를 확인해주세요");
        }
        Number number = (Number) obj;
        long longValue = number.longValue();
        if (longValue >= j && Double.isFinite(number.doubleValue()) && number.doubleValue() == longValue) {
            return longValue;
        }
        throw new IllegalArgumentException("문자 원문 연결 정보를 확인해주세요");
    }

    static void migrate(SQLiteDatabase sQLiteDatabase) {
        Cursor rawQuery = sQLiteDatabase.rawQuery("SELECT n.* FROM notification_inbox n JOIN entries e ON e.id=n.entry_id WHERE n.status='saved' AND (n.title<>'' OR n.body<>'') ORDER BY n.id", null);
        while (rawQuery.moveToNext()) {
            try {
                NotificationInboxStore.Event event = new NotificationInboxStore.Event(rawQuery);
                if (sourceId(sQLiteDatabase, event.entryId) == 0) {
                    attach(sQLiteDatabase, event.entryId, Source.event(event));
                }
            } catch (Throwable th) {
                if (rawQuery != null) {
                    try {
                        rawQuery.close();
                    } catch (Throwable th2) {
                        th.addSuppressed(th2);
                    }
                }
                throw th;
            }
        }
        if (rawQuery != null) {
            rawQuery.close();
        }
    }

    static void share(SQLiteDatabase sQLiteDatabase, long j, long j2) {
        if (j == 0) {
            return;
        }
        long sourceId = sourceId(sQLiteDatabase, j2);
        if (sourceId == j) {
            return;
        }
        if (sourceId != 0) {
            throw new IllegalArgumentException("이미 다른 문자 원문이 연결된 내역입니다");
        }
        ContentValues contentValues = new ContentValues();
        contentValues.put("entry_id", Long.valueOf(j2));
        contentValues.put("original_id", Long.valueOf(j));
        sQLiteDatabase.insertOrThrow("entry_original_links", null, contentValues);
    }

    static long sourceId(SQLiteDatabase sQLiteDatabase, long j) {
        Cursor rawQuery = sQLiteDatabase.rawQuery("SELECT original_id FROM entry_original_links WHERE entry_id=?", new String[]{Long.toString(j)});
        try {
            long j2 = rawQuery.moveToFirst() ? rawQuery.getLong(0) : 0L;
            if (rawQuery != null) {
                rawQuery.close();
            }
            return j2;
        } catch (Throwable th) {
            if (rawQuery != null) {
                try {
                    rawQuery.close();
                } catch (Throwable th2) {
                    th.addSuppressed(th2);
                }
            }
            throw th;
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static String text(JSONObject jSONObject, String str) throws JSONException {
        Object obj = jSONObject.get(str);
        if (obj instanceof String) {
            return (String) obj;
        }
        throw new IllegalArgumentException("문자 원문 형식을 확인해주세요");
    }

    static void validateBackup(JSONArray jSONArray, JSONArray jSONArray2, JSONArray jSONArray3) throws JSONException {
        HashSet hashSet = new HashSet();
        HashSet hashSet2 = new HashSet();
        HashSet hashSet3 = new HashSet();
        HashSet hashSet4 = new HashSet();
        for (int i = 0; i < jSONArray3.length(); i++) {
            hashSet.add(Long.valueOf(jSONArray3.getJSONObject(i).getLong("id")));
        }
        for (int i2 = 0; i2 < jSONArray.length(); i2++) {
            JSONObject jSONObject = jSONArray.getJSONObject(i2);
            if (!hashSet2.add(Long.valueOf(integer(jSONObject, "id")))) {
                throw new IllegalArgumentException("중복된 문자 원문입니다");
            }
            Source.read(jSONObject);
        }
        for (int i3 = 0; i3 < jSONArray2.length(); i3++) {
            JSONObject jSONObject2 = jSONArray2.getJSONObject(i3);
            long integer = integer(jSONObject2, "entry_id");
            long integer2 = integer(jSONObject2, "original_id");
            if (!hashSet.contains(Long.valueOf(integer)) || !hashSet2.contains(Long.valueOf(integer2)) || !hashSet3.add(Long.valueOf(integer))) {
                throw new IllegalArgumentException("문자 원문 연결 정보를 확인해주세요");
            }
            hashSet4.add(Long.valueOf(integer2));
        }
        if (!hashSet4.equals(hashSet2)) {
            throw new IllegalArgumentException("연결된 내역이 없는 문자 원문입니다");
        }
    }

    Source get(long j) {
        Cursor rawQuery = this.ledger.getReadableDatabase().rawQuery("SELECT o.* FROM entry_originals o JOIN entry_original_links l ON l.original_id=o.id WHERE l.entry_id=?", new String[]{Long.toString(j)});
        try {
            Source read = rawQuery.moveToFirst() ? Source.read(rawQuery) : null;
            if (rawQuery != null) {
                rawQuery.close();
            }
            return read;
        } catch (Throwable th) {
            if (rawQuery != null) {
                try {
                    rawQuery.close();
                } catch (Throwable th2) {
                    th.addSuppressed(th2);
                }
            }
            throw th;
        }
    }

    long save(Entry entry, int i, Source source) {
        if (source == null) {
            return i > 1 ? new InstallmentStore(this.ledger).save(entry, i) : this.ledger.save(entry);
        }
        if (entry.id != 0) {
            throw new IllegalArgumentException("문자 원문은 새 내역에 연결해주세요");
        }
        SQLiteDatabase writableDatabase = this.ledger.getWritableDatabase();
        writableDatabase.beginTransaction();
        try {
            long save = i > 1 ? new InstallmentStore(this.ledger).save(entry, i) : this.ledger.save(entry);
            attach(writableDatabase, save, source);
            writableDatabase.setTransactionSuccessful();
            return save;
        } finally {
            writableDatabase.endTransaction();
        }
    }
}
