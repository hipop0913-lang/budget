package kr.co.pocketledger;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.function.ToIntFunction;
import kr.co.pocketledger.InstallmentStore;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/* loaded from: classes.dex */
final class InstallmentStore {
    static final int MAX_MONTHS = 120;
    private final LedgerDb ledger;

    static final class Info {
        final long groupId;
        final int months;
        final int number;
        final long remaining;
        final LocalDate start;
        final long total;

        Info(long j, int i, int i2, long j2, long j3, LocalDate localDate) {
            this.groupId = j;
            this.number = i;
            this.months = i2;
            this.total = j2;
            this.remaining = j3;
            this.start = localDate;
        }

        String label() {
            return "할부 (" + this.number + "/" + this.months + ")";
        }
    }

    InstallmentStore(LedgerDb ledgerDb) {
        this.ledger = ledgerDb;
    }

    static void create(SQLiteDatabase sQLiteDatabase) {
        sQLiteDatabase.execSQL("CREATE TABLE IF NOT EXISTS installments(id INTEGER PRIMARY KEY AUTOINCREMENT,total_amount INTEGER NOT NULL CHECK(total_amount>0 AND total_amount<=999999999999),months INTEGER NOT NULL CHECK(months>=2 AND months<=120),start_date TEXT NOT NULL)");
        sQLiteDatabase.execSQL("CREATE TABLE IF NOT EXISTS installment_entries(entry_id INTEGER PRIMARY KEY,installment_id INTEGER NOT NULL,number INTEGER NOT NULL CHECK(number>=1 AND number<=120),UNIQUE(installment_id,number))");
        sQLiteDatabase.execSQL("CREATE TRIGGER IF NOT EXISTS cleanup_installment_entry AFTER DELETE ON entries BEGIN DELETE FROM installment_entries WHERE entry_id=OLD.id; DELETE FROM installments WHERE NOT EXISTS(SELECT 1 FROM installment_entries WHERE installment_id=installments.id); END");
    }

    private static long integer(JSONObject jSONObject, String str, long j, long j2) throws JSONException {
        Object obj = jSONObject.get(str);
        if (!(obj instanceof Number)) {
            throw new IllegalArgumentException("할부 숫자 형식을 확인해주세요");
        }
        Number number = (Number) obj;
        long longValue = number.longValue();
        if (!Double.isFinite(number.doubleValue()) || number.doubleValue() != longValue || longValue < j || longValue > j2) {
            throw new IllegalArgumentException("할부 숫자 범위를 확인해주세요");
        }
        return longValue;
    }

    static boolean linked(SQLiteDatabase sQLiteDatabase, long j) {
        Cursor rawQuery = sQLiteDatabase.rawQuery("SELECT 1 FROM installment_entries WHERE entry_id=?", new String[]{Long.toString(j)});
        try {
            boolean moveToFirst = rawQuery.moveToFirst();
            if (rawQuery != null) {
                rawQuery.close();
            }
            return moveToFirst;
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

    static void months(int i) {
        if (i < 2 || i > MAX_MONTHS) {
            throw new IllegalArgumentException("할부 개월 수는 2~120개월로 입력해주세요");
        }
    }

    static List<Entry> split(Entry entry, int i) {
        int i2 = i;
        months(i2);
        if (entry.income || entry.transfer) {
            throw new IllegalArgumentException("할부는 지출 내역에만 사용할 수 있습니다");
        }
        long j = i2;
        if (entry.amount < j) {
            throw new IllegalArgumentException("할부 개월 수보다 큰 금액을 입력해주세요");
        }
        long j2 = entry.amount / j;
        long j3 = entry.amount % j;
        ArrayList arrayList = new ArrayList();
        int i3 = 0;
        while (i3 < i2) {
            try {
                long j4 = i3;
                arrayList.add(new Entry(i3 == 0 ? entry.id : 0L, j2 + (j4 < j3 ? 1 : 0), false, entry.category, entry.note, entry.date.plusMonths(j4), entry.account, entry.counterparty, false, "", 0L, entry.tags, entry.memo, entry.photoUri, entry.time, entry.autoDebit, entry.remark));
                i3++;
                i2 = i;
            } catch (DateTimeException e) {
                throw new IllegalArgumentException("할부 기간의 날짜 범위를 확인해주세요", e);
            }
        }
        return arrayList;
    }

    static void validateBackup(JSONArray jSONArray, JSONArray jSONArray2, JSONArray jSONArray3) throws JSONException {
        HashMap hashMap = new HashMap();
        int i = 0;
        for (int i2 = 0; i2 < jSONArray3.length(); i2++) {
            JSONObject jSONObject = jSONArray3.getJSONObject(i2);
            hashMap.put(Long.valueOf(jSONObject.getLong("id")), jSONObject);
        }
        HashMap hashMap2 = new HashMap();
        for (int i3 = 0; i3 < jSONArray.length(); i3++) {
            JSONObject jSONObject2 = jSONArray.getJSONObject(i3);
            if (hashMap2.put(Long.valueOf(integer(jSONObject2, "id", 1L, Long.MAX_VALUE)), Integer.valueOf((int) integer(jSONObject2, "months", 2L, 120L))) != null) {
                throw new IllegalArgumentException("중복된 할부입니다");
            }
            integer(jSONObject2, "total_amount", 1L, 999999999999L);
            LocalDate.parse(jSONObject2.getString("start_date"));
        }
        HashSet hashSet = new HashSet();
        HashSet hashSet2 = new HashSet();
        HashSet hashSet3 = new HashSet();
        while (i < jSONArray2.length()) {
            JSONObject jSONObject3 = jSONArray2.getJSONObject(i);
            long integer = integer(jSONObject3, "entry_id", 1L, Long.MAX_VALUE);
            long integer2 = integer(jSONObject3, "installment_id", 1L, Long.MAX_VALUE);
            Integer r10 = (Integer) hashMap2.get(Long.valueOf(integer2));
            if (r10 == null) {
                throw new IllegalArgumentException("할부 연결 정보를 확인해주세요");
            }
            int i4 = i;
            HashMap hashMap3 = hashMap2;
            int integer3 = (int) integer(jSONObject3, "number", 1L, r10.intValue());
            JSONObject jSONObject4 = (JSONObject) hashMap.get(Long.valueOf(integer));
            if (jSONObject4 == null || jSONObject4.getInt("income") != 0 || jSONObject4.getInt("transfer") != 0 || !hashSet.add(Long.valueOf(integer)) || !hashSet3.add(integer2 + ":" + integer3)) {
                throw new IllegalArgumentException("할부 내역 연결을 확인해주세요");
            }
            hashSet2.add(Long.valueOf(integer2));
            i = i4 + 1;
            hashMap2 = hashMap3;
        }
        if (hashSet2.size() != hashMap2.size()) {
            throw new IllegalArgumentException("내역이 없는 할부입니다");
        }
    }

    Map<Long, Info> all() {
        long j;
        HashMap hashMap = new HashMap();
        Cursor rawQuery = this.ledger.getReadableDatabase().rawQuery("SELECT l.entry_id,l.installment_id,l.number,p.months,p.total_amount,p.start_date,e.amount FROM installment_entries l JOIN installments p ON p.id=l.installment_id JOIN entries e ON e.id=l.entry_id ORDER BY l.installment_id,l.number DESC", null);
        long j2 = -1;
        long j3 = 0;
        while (rawQuery.moveToNext()) {
            try {
                long j4 = rawQuery.getLong(1);
                if (j4 != j2) {
                    j = 0;
                    j2 = j4;
                } else {
                    j = j3;
                }
                hashMap.put(Long.valueOf(rawQuery.getLong(0)), new Info(j4, rawQuery.getInt(2), rawQuery.getInt(3), rawQuery.getLong(4), j, LocalDate.parse(rawQuery.getString(5))));
                j3 = j + rawQuery.getLong(6);
            } finally {
            }
        }
        if (rawQuery != null) {
            rawQuery.close();
        }
        return hashMap;
    }

    Info info(long j) {
        return all().get(Long.valueOf(j));
    }

    List<Entry> parts(long j, int i) {
        final Map<Long, Info> all = all();
        ArrayList arrayList = new ArrayList();
        for (Entry entry : this.ledger.all()) {
            Info info = all.get(Long.valueOf(entry.id));
            if (info != null && info.groupId == j && info.number >= i) {
                arrayList.add(entry);
            }
        }
        arrayList.sort(Comparator.comparingInt(new ToIntFunction() { // from class: kr.co.pocketledger.InstallmentStore$$ExternalSyntheticLambda0
            @Override // java.util.function.ToIntFunction
            public final int applyAsInt(Object obj) {
                int i2;
                i2 = ((InstallmentStore.Info) all.get(Long.valueOf(((Entry) obj).id))).number;
                return i2;
            }
        }));
        return arrayList;
    }

    long save(Entry entry, int i) {
        List<Entry> split = split(entry, i);
        SQLiteDatabase writableDatabase = this.ledger.getWritableDatabase();
        writableDatabase.beginTransaction();
        try {
            long j = 0;
            int i2 = 0;
            if (entry.id != 0) {
                if (linked(writableDatabase, entry.id)) {
                    throw new IllegalArgumentException("이미 할부로 등록된 내역입니다");
                }
                Cursor rawQuery = writableDatabase.rawQuery("SELECT id FROM entries WHERE id=?", new String[]{Long.toString(entry.id)});
                try {
                    if (!rawQuery.moveToFirst()) {
                        throw new IllegalArgumentException("내역을 찾을 수 없습니다");
                    }
                    if (rawQuery != null) {
                        rawQuery.close();
                    }
                } finally {
                }
            }
            ContentValues contentValues = new ContentValues();
            contentValues.put("total_amount", Long.valueOf(entry.amount));
            contentValues.put("months", Integer.valueOf(i));
            contentValues.put("start_date", entry.date.toString());
            long insertOrThrow = writableDatabase.insertOrThrow("installments", null, contentValues);
            long sourceId = EntryOriginalStore.sourceId(writableDatabase, entry.id);
            while (i2 < split.size()) {
                long save = this.ledger.save(split.get(i2));
                if (i2 == 0) {
                    j = save;
                }
                ContentValues contentValues2 = new ContentValues();
                contentValues2.put("entry_id", Long.valueOf(save));
                contentValues2.put("installment_id", Long.valueOf(insertOrThrow));
                i2++;
                contentValues2.put("number", Integer.valueOf(i2));
                writableDatabase.insertOrThrow("installment_entries", null, contentValues2);
                EntryOriginalStore.share(writableDatabase, sourceId, save);
            }
            writableDatabase.setTransactionSuccessful();
            return j;
        } finally {
            writableDatabase.endTransaction();
        }
    }
}
