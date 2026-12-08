package kr.co.pocketledger;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import kr.co.pocketledger.EntryOriginalStore;
import kr.co.pocketledger.FinancialNotificationParser;
import kr.co.pocketledger.InstallmentStore;

/* loaded from: classes.dex */
final class NotificationInboxStore {
    private final LedgerDb ledger;

    static final class Event {
        final long amount;
        final String appName;
        final String appPackage;
        final String body;
        final String date;
        final boolean dateFromText;
        final long entryId;
        final String fingerprint;
        final long id;
        final String kind;
        final String party;
        final long postedAt;
        final String status;
        final String time;
        final String title;

        Event(Cursor cursor) {
            this.fingerprint = cursor.getString(cursor.getColumnIndexOrThrow("event_key"));
            this.id = cursor.getLong(cursor.getColumnIndexOrThrow("id"));
            this.postedAt = cursor.getLong(cursor.getColumnIndexOrThrow("posted_at"));
            this.amount = cursor.getLong(cursor.getColumnIndexOrThrow("amount"));
            this.entryId = cursor.getLong(cursor.getColumnIndexOrThrow("entry_id"));
            this.appPackage = cursor.getString(cursor.getColumnIndexOrThrow("package_name"));
            this.appName = cursor.getString(cursor.getColumnIndexOrThrow("app_name"));
            this.title = cursor.getString(cursor.getColumnIndexOrThrow("title"));
            this.body = cursor.getString(cursor.getColumnIndexOrThrow("body"));
            this.kind = cursor.getString(cursor.getColumnIndexOrThrow("kind"));
            this.party = cursor.getString(cursor.getColumnIndexOrThrow("party"));
            this.date = cursor.getString(cursor.getColumnIndexOrThrow("occurred_date"));
            this.time = cursor.getString(cursor.getColumnIndexOrThrow("occurred_time"));
            this.status = cursor.getString(cursor.getColumnIndexOrThrow("status"));
            this.dateFromText = cursor.getInt(cursor.getColumnIndexOrThrow("date_from_text")) == 1;
        }

        String label() {
            return this.kind.equals("income") ? "입금" : this.kind.equals("expense") ? "출금·결제" : this.kind.equals("cancel") ? "취소" : this.kind.equals("transfer") ? "이체 확인" : this.kind.equals("card_bill") ? "카드대금 확인" : "확인 필요";
        }
    }

    NotificationInboxStore(LedgerDb ledgerDb) {
        this.ledger = ledgerDb;
    }

    private static String cap(String str, int i) {
        return str == null ? "" : str.substring(0, Math.min(i, str.length()));
    }

    static void create(SQLiteDatabase sQLiteDatabase) {
        sQLiteDatabase.execSQL("CREATE TABLE IF NOT EXISTS notification_inbox(id INTEGER PRIMARY KEY AUTOINCREMENT,event_key TEXT NOT NULL UNIQUE,package_name TEXT NOT NULL,source_key TEXT NOT NULL,app_name TEXT NOT NULL,title TEXT NOT NULL,body TEXT NOT NULL,posted_at INTEGER NOT NULL,kind TEXT NOT NULL,amount INTEGER NOT NULL DEFAULT 0,party TEXT NOT NULL DEFAULT '',occurred_date TEXT NOT NULL,occurred_time TEXT NOT NULL DEFAULT '',date_from_text INTEGER NOT NULL DEFAULT 0,status TEXT NOT NULL DEFAULT 'pending' CHECK(status IN ('pending','saved','ignored','checked')),entry_id INTEGER NOT NULL DEFAULT 0,hidden INTEGER NOT NULL DEFAULT 0)");
        sQLiteDatabase.execSQL("CREATE TABLE IF NOT EXISTS notification_seen(event_key TEXT PRIMARY KEY,event_id INTEGER NOT NULL)");
        sQLiteDatabase.execSQL("CREATE INDEX IF NOT EXISTS notification_inbox_status ON notification_inbox(status,hidden,posted_at)");
    }

    static String fingerprint(String str, String str2, long j, String str3, String str4) {
        try {
            MessageDigest messageDigest = MessageDigest.getInstance("SHA-256");
            String[] strArr = {str, str2, Long.toString(j), str3, str4};
            for (int i = 0; i < 5; i++) {
                byte[] bytes = strArr[i].getBytes(StandardCharsets.UTF_8);
                messageDigest.update(ByteBuffer.allocate(4).putInt(bytes.length).array());
                messageDigest.update(bytes);
            }
            StringBuilder sb = new StringBuilder();
            for (byte b : messageDigest.digest()) {
                sb.append(String.format(Locale.US, "%02x", Integer.valueOf(b & 255)));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static boolean matchesInstallment(InstallmentStore.Info info, long j) {
        return info != null && info.number == 1 && info.total == j;
    }

    List<Event> all(boolean z, int i) {
        ArrayList arrayList = new ArrayList();
        Cursor query = this.ledger.getReadableDatabase().query("notification_inbox", null, "hidden=0 AND status" + (z ? "<>" : "=") + "'pending'", null, null, null, "posted_at DESC,id DESC", Integer.toString(Math.max(1, i)));
        while (query.moveToNext()) {
            try {
                arrayList.add(new Event(query));
            } finally {
            }
        }
        if (query != null) {
            query.close();
        }
        return arrayList;
    }

    void clearHistory() {
        ContentValues contentValues = new ContentValues();
        contentValues.put("hidden", (Integer) 1);
        contentValues.put("title", "");
        contentValues.put("body", "");
        contentValues.put("party", "");
        contentValues.put("app_name", "");
        contentValues.put("amount", (Integer) 0);
        this.ledger.getWritableDatabase().update("notification_inbox", contentValues, "status<>'pending'", null);
    }

    int count(boolean z) {
        Cursor rawQuery = this.ledger.getReadableDatabase().rawQuery("SELECT COUNT(*) FROM notification_inbox WHERE hidden=0 AND status" + (z ? "<>" : "=") + "'pending'", null);
        try {
            rawQuery.moveToFirst();
            int i = rawQuery.getInt(0);
            if (rawQuery != null) {
                rawQuery.close();
            }
            return i;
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

    boolean deletePending(long j, String str) {
        ContentValues contentValues = new ContentValues();
        contentValues.put("status", "ignored");
        contentValues.put("hidden", (Integer) 1);
        contentValues.put("title", "");
        contentValues.put("body", "");
        contentValues.put("party", "");
        contentValues.put("app_name", "");
        contentValues.put("amount", (Integer) 0);
        return this.ledger.getWritableDatabase().update("notification_inbox", contentValues, "id=? AND event_key=? AND status='pending'", new String[]{Long.toString(j), str}) == 1;
    }

    Event get(long j) {
        Cursor query = this.ledger.getReadableDatabase().query("notification_inbox", null, "id=?", new String[]{Long.toString(j)}, null, null, null);
        try {
            Event event = query.moveToFirst() ? new Event(query) : null;
            if (query != null) {
                query.close();
            }
            return event;
        } catch (Throwable th) {
            if (query == null) {
                throw th;
            }
            try {
                query.close();
                throw th;
            } catch (Throwable th2) {
                th.addSuppressed(th2);
                throw th;
            }
        }
    }

    boolean mark(long j, String str) {
        if (!str.equals("ignored") && !str.equals("checked")) {
            throw new IllegalArgumentException("처리 상태를 확인해주세요");
        }
        ContentValues contentValues = new ContentValues();
        contentValues.put("status", str);
        return this.ledger.getWritableDatabase().update("notification_inbox", contentValues, "id=? AND status='pending'", new String[]{Long.toString(j)}) == 1;
    }

    long offer(String str, String str2, String str3, long j, String str4, String str5, FinancialNotificationParser.Result result) {
        String fingerprint = fingerprint(str, str3, j, str4, str5);
        SQLiteDatabase writableDatabase = this.ledger.getWritableDatabase();
        writableDatabase.beginTransaction();
        try {
            try (Cursor query = writableDatabase.query("notification_seen", new String[]{"event_id"}, "event_key=?", new String[]{fingerprint}, null, null, null)) {
                if (query.moveToFirst()) {
                    writableDatabase.setTransactionSuccessful();
                    return query.getLong(0);
                }
            }
            ContentValues contentValues = new ContentValues();
            contentValues.put("event_key", fingerprint);
            contentValues.put("package_name", str);
            contentValues.put("source_key", str3);
            contentValues.put("app_name", cap(str2, 200));
            contentValues.put("title", cap(str4, 300));
            contentValues.put("body", cap(str5, 32000));
            contentValues.put("posted_at", Long.valueOf(j));
            contentValues.put("kind", result.kind);
            contentValues.put("amount", Long.valueOf(result.amount));
            contentValues.put("party", result.party);
            contentValues.put("occurred_date", result.date);
            contentValues.put("occurred_time", result.time);
            contentValues.put("date_from_text", Integer.valueOf(result.dateFromText ? 1 : 0));
            long j3;
            try (Cursor query2 = writableDatabase.query("notification_inbox", new String[]{"id"}, "package_name=? AND source_key=? AND posted_at=? AND status='pending'", new String[]{str, str3, Long.toString(j)}, null, null, "id DESC", "1")) {
                j3 = query2.moveToFirst() ? query2.getLong(0) : 0L;
            }
            if (j3 > 0) {
                writableDatabase.update("notification_inbox", contentValues, "id=?", new String[]{Long.toString(j3)});
            } else {
                j3 = writableDatabase.insertOrThrow("notification_inbox", null, contentValues);
            }
            ContentValues contentValues2 = new ContentValues();
            contentValues2.put("event_key", fingerprint);
            contentValues2.put("event_id", Long.valueOf(j3));
            writableDatabase.insertOrThrow("notification_seen", null, contentValues2);
            writableDatabase.setTransactionSuccessful();
            return j3;
        } finally {
            writableDatabase.endTransaction();
        }
    }

    boolean possibleDuplicate(Event event) {
        if (event.amount == 0) {
            return false;
        }
        Map<Long, InstallmentStore.Info> all = new InstallmentStore(this.ledger).all();
        for (Entry entry : this.ledger.all()) {
            if (entry.amount == event.amount || matchesInstallment(all.get(Long.valueOf(entry.id)), event.amount)) {
                if (entry.date.toString().equals(event.date) && !event.party.isEmpty() && entry.counterparty.equals(event.party)) {
                    return true;
                }
            }
        }
        return false;
    }

    List<Entry> related(Event event) {
        ArrayList arrayList = new ArrayList();
        LocalDate parse = LocalDate.parse(event.date);
        Map<Long, InstallmentStore.Info> all = new InstallmentStore(this.ledger).all();
        for (Entry entry : this.ledger.all()) {
            if (event.amount == 0 || entry.amount == event.amount || matchesInstallment(all.get(Long.valueOf(entry.id)), event.amount)) {
                if (Math.abs(ChronoUnit.DAYS.between(parse, entry.date)) <= 31) {
                    arrayList.add(entry);
                    if (arrayList.size() == 30) {
                        break;
                    }
                } else {
                    continue;
                }
            }
        }
        return arrayList;
    }

    long save(long j, String str, Entry entry) {
        return save(j, str, entry, 1);
    }

    long save(long j, String str, Entry entry, int i) {
        if (entry.id != 0) {
            throw new IllegalArgumentException("알림은 새 내역으로 등록해주세요");
        }
        SQLiteDatabase writableDatabase = this.ledger.getWritableDatabase();
        writableDatabase.beginTransaction();
        try {
            Event event = get(j);
            if (event == null || !event.status.equals("pending")) {
                throw new IllegalArgumentException("이미 처리되었거나 없는 알림입니다");
            }
            if (!event.fingerprint.equals(str)) {
                throw new IllegalArgumentException("알림 내용이 변경되었습니다. 목록에서 다시 확인해주세요");
            }
            if (event.kind.equals("cancel")) {
                throw new IllegalArgumentException("취소 알림은 관련 내역을 먼저 확인해주세요");
            }
            long save = i > 1 ? new InstallmentStore(this.ledger).save(entry, i) : this.ledger.save(entry);
            EntryOriginalStore.attach(writableDatabase, save, EntryOriginalStore.Source.event(event));
            ContentValues contentValues = new ContentValues();
            contentValues.put("status", "saved");
            contentValues.put("entry_id", Long.valueOf(save));
            if (writableDatabase.update("notification_inbox", contentValues, "id=? AND status='pending'", new String[]{Long.toString(j)}) != 1) {
                throw new IllegalArgumentException("이미 처리된 알림입니다");
            }
            writableDatabase.setTransactionSuccessful();
            return save;
        } finally {
            writableDatabase.endTransaction();
        }
    }
}
