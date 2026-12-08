package kr.co.pocketledger;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import kr.co.pocketledger.FavoriteStore;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/* loaded from: classes.dex */
final class AutoDebitStore {
    static final long MAX_AMOUNT = 999999999999L;
    private final LedgerDb ledger;

    static final class Plan {
        final long amount;
        final boolean archived;
        final long assetId;
        final int day;
        final long id;
        final String name;

        Plan(long j, String str, long j2, long j3, int i, boolean z) {
            this.id = j;
            this.name = str;
            this.amount = j2;
            this.assetId = j3;
            this.day = i;
            this.archived = z;
        }

        LocalDate occurrence(YearMonth yearMonth) {
            return yearMonth.atDay(Math.min(this.day, yearMonth.lengthOfMonth()));
        }
    }

    static final class Totals {
        long bank;
        long card;
        int count;
        long other;
        long total;

        Totals() {
        }
    }

    AutoDebitStore(LedgerDb ledgerDb) {
        this.ledger = ledgerDb;
    }

    private static String canonical(String str) {
        return FavoriteStore.key(decode(str));
    }

    static void create(SQLiteDatabase sQLiteDatabase) {
        sQLiteDatabase.execSQL("CREATE TABLE IF NOT EXISTS auto_debit_plans(id INTEGER PRIMARY KEY AUTOINCREMENT,name TEXT NOT NULL,amount INTEGER NOT NULL CHECK(amount BETWEEN 1 AND 999999999999),asset_id INTEGER NOT NULL,day INTEGER NOT NULL CHECK(day BETWEEN 1 AND 31),archived INTEGER NOT NULL DEFAULT 0 CHECK(archived IN (0,1)))");
        sQLiteDatabase.execSQL("CREATE TABLE IF NOT EXISTS auto_debit_links(id INTEGER PRIMARY KEY AUTOINCREMENT,source_key TEXT NOT NULL UNIQUE,entry_id INTEGER NOT NULL,plan_id INTEGER NOT NULL DEFAULT 0)");
    }

    private static Entry decode(String str) {
        try {
            return SettingsData.decode(new JSONObject(str), LocalDate.now());
        } catch (JSONException e) {
            throw new IllegalArgumentException("일정의 원본 내역을 확인해주세요", e);
        }
    }

    private static long integer(JSONObject jSONObject, String str) throws JSONException {
        Object obj = jSONObject.get(str);
        if ((obj instanceof Integer) || (obj instanceof Long)) {
            return ((Number) obj).longValue();
        }
        throw new IllegalArgumentException("일정 숫자 형식을 확인해주세요");
    }

    private void linkInside(SQLiteDatabase sQLiteDatabase, long j, Entry entry) {
        Entry entry2;
        if (entry.id <= 0 || !entry.autoDebit || entry.income || entry.transfer) {
            throw new IllegalArgumentException("정기지출로 표시한 지출 내역을 선택해주세요");
        }
        Iterator<Entry> it = this.ledger.all().iterator();
        while (true) {
            if (!it.hasNext()) {
                entry2 = null;
                break;
            } else {
                entry2 = it.next();
                if (entry2.id == entry.id) {
                    break;
                }
            }
        }
        if (entry2 == null || !entry2.autoDebit || !FavoriteStore.key(entry2).equals(FavoriteStore.key(entry))) {
            throw new IllegalArgumentException("원본 내역이 변경되었습니다. 목록을 다시 열어주세요");
        }
        ContentValues contentValues = new ContentValues();
        contentValues.put("source_key", FavoriteStore.key(entry));
        contentValues.put("entry_id", Long.valueOf(entry.id));
        contentValues.put("plan_id", Long.valueOf(j));
        Cursor query = sQLiteDatabase.query("auto_debit_links", new String[]{"id", "plan_id"}, "source_key=?", new String[]{FavoriteStore.key(entry)}, null, null, null);
        try {
            if (!query.moveToFirst()) {
                sQLiteDatabase.insertOrThrow("auto_debit_links", null, contentValues);
            } else {
                if (query.getLong(1) != j) {
                    throw new IllegalArgumentException("이미 처리한 내역입니다. 목록을 다시 열어주세요");
                }
                sQLiteDatabase.update("auto_debit_links", contentValues, "id=?", new String[]{Long.toString(query.getLong(0))});
            }
            if (query != null) {
                query.close();
            }
        } finally {
        }
    }

    static String name(String str) {
        return FavoriteStore.name(str);
    }

    private Plan read(Cursor cursor) {
        return new Plan(cursor.getLong(cursor.getColumnIndexOrThrow("id")), cursor.getString(cursor.getColumnIndexOrThrow("name")), cursor.getLong(cursor.getColumnIndexOrThrow("amount")), cursor.getLong(cursor.getColumnIndexOrThrow("asset_id")), cursor.getInt(cursor.getColumnIndexOrThrow("day")), cursor.getInt(cursor.getColumnIndexOrThrow("archived")) != 0);
    }

    static void rewriteSources(SQLiteDatabase sQLiteDatabase, String str, String str2, String str3, Boolean bool) {
        Cursor rawQuery = sQLiteDatabase.rawQuery("SELECT name FROM sqlite_master WHERE type='table' AND name='auto_debit_links'", null);
        try {
            if (!rawQuery.moveToFirst()) {
                if (rawQuery != null) {
                    rawQuery.close();
                    return;
                }
                return;
            }
            if (rawQuery != null) {
                rawQuery.close();
            }
            try {
                Cursor query = sQLiteDatabase.query("auto_debit_links", new String[]{"id", "source_key"}, null, null, null, null, null);
                while (query.moveToNext()) {
                    try {
                        JSONObject jSONObject = new JSONObject(query.getString(1));
                        if (bool == null || jSONObject.getBoolean("income") == bool.booleanValue()) {
                            if (jSONObject.optString(str).equals(str2)) {
                                jSONObject.put(str, str3);
                                ContentValues contentValues = new ContentValues();
                                contentValues.put("source_key", canonical(jSONObject.toString()));
                                sQLiteDatabase.updateWithOnConflict("auto_debit_links", contentValues, "id=?", new String[]{query.getString(0)}, 4);
                            }
                        }
                    } finally {
                    }
                }
                if (query != null) {
                    query.close();
                }
            } catch (JSONException e) {
                throw new IllegalArgumentException("정기지출 연결을 확인해주세요", e);
            }
        } catch (Throwable th) {
            if (rawQuery == null) {
                throw th;
            }
            try {
                rawQuery.close();
                throw th;
            } catch (Throwable th2) {
                th.addSuppressed(th2);
                throw th;
            }
        }
    }

    private void validate(String str, long j, long j2, int i) {
        name(str);
        if (j < 1 || j > MAX_AMOUNT) {
            throw new IllegalArgumentException("예정 금액은 1~999,999,999,999원으로 입력하세요");
        }
        if (i < 1 || i > 31) {
            throw new IllegalArgumentException("결제일을 선택해주세요");
        }
        Asset find = this.ledger.assets().find(j2);
        if (find == null || find.archived || find.name.equals("미지정")) {
            throw new IllegalArgumentException("사용할 카드나 계좌를 선택해주세요");
        }
    }

    static void validateBackup(JSONArray jSONArray, JSONArray jSONArray2, Set<Long> set) throws JSONException {
        HashSet hashSet = new HashSet();
        int i = 0;
        int i2 = 0;
        while (true) {
            long j = 0;
            if (i2 >= jSONArray.length()) {
                HashSet hashSet2 = new HashSet();
                HashSet hashSet3 = new HashSet();
                while (i < jSONArray2.length()) {
                    JSONObject jSONObject = jSONArray2.getJSONObject(i);
                    long integer = integer(jSONObject, "id");
                    long integer2 = integer(jSONObject, "plan_id");
                    long integer3 = integer(jSONObject, "entry_id");
                    long j2 = j;
                    if (!(jSONObject.get("source_key") instanceof String) || integer <= j2 || !hashSet2.add(Long.valueOf(integer)) || integer3 <= j2 || integer2 < j2 || !(integer2 == j2 || hashSet.contains(Long.valueOf(integer2)))) {
                        throw new IllegalArgumentException("정기지출 원본 연결을 확인해주세요");
                    }
                    String canonical = canonical(jSONObject.getString("source_key"));
                    Entry decode = decode(canonical);
                    if (!decode.autoDebit || decode.income || decode.transfer || !hashSet3.add(canonical)) {
                        throw new IllegalArgumentException("정기지출 원본 연결이 올바르지 않습니다");
                    }
                    i++;
                    j = j2;
                }
                return;
            }
            JSONObject jSONObject2 = jSONArray.getJSONObject(i2);
            long integer4 = integer(jSONObject2, "id");
            long integer5 = integer(jSONObject2, "amount");
            long integer6 = integer(jSONObject2, "asset_id");
            long integer7 = integer(jSONObject2, "day");
            long integer8 = integer(jSONObject2, "archived");
            if (integer4 <= 0 || !hashSet.add(Long.valueOf(integer4)) || integer5 < 1 || integer5 > MAX_AMOUNT || integer7 < 1 || integer7 > 31 || integer8 < 0 || integer8 > 1 || !set.contains(Long.valueOf(integer6))) {
                break;
            }
            if (!(jSONObject2.get("name") instanceof String)) {
                throw new IllegalArgumentException("일정 이름을 확인해주세요");
            }
            name(jSONObject2.getString("name"));
            i2++;
        }
        throw new IllegalArgumentException("정기지출 일정 형식을 확인해주세요");
    }

    List<Plan> all() {
        ArrayList arrayList = new ArrayList();
        Cursor query = this.ledger.getReadableDatabase().query("auto_debit_plans", null, "archived=0", null, null, null, "day,name,id");
        while (query.moveToNext()) {
            try {
                arrayList.add(read(query));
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
        if (query != null) {
            query.close();
        }
        return arrayList;
    }

    void archive(long j) {
        ContentValues contentValues = new ContentValues();
        contentValues.put("archived", (Integer) 1);
        if (this.ledger.getWritableDatabase().update("auto_debit_plans", contentValues, "id=? AND archived=0", new String[]{Long.toString(j)}) != 1) {
            throw new IllegalArgumentException("일정을 찾을 수 없습니다");
        }
    }

    String assetName(Plan plan) {
        Asset find = this.ledger.assets().find(plan.assetId);
        if (find == null) {
            return "자산 없음";
        }
        return find.name + (find.archived ? " (삭제됨)" : find.hidden ? " (숨김)" : "");
    }

    void exclude(Entry entry) {
        SQLiteDatabase writableDatabase = this.ledger.getWritableDatabase();
        writableDatabase.beginTransaction();
        try {
            linkInside(writableDatabase, 0L, entry);
            writableDatabase.setTransactionSuccessful();
        } finally {
            writableDatabase.endTransaction();
        }
    }

    Plan find(long j) {
        Cursor query = this.ledger.getReadableDatabase().query("auto_debit_plans", null, "id=?", new String[]{Long.toString(j)}, null, null, null);
        try {
            Plan read = query.moveToFirst() ? read(query) : null;
            if (query != null) {
                query.close();
            }
            return read;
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

    void link(long j, Entry entry) {
        SQLiteDatabase writableDatabase = this.ledger.getWritableDatabase();
        writableDatabase.beginTransaction();
        try {
            Plan find = find(j);
            if (find == null || find.archived) {
                throw new IllegalArgumentException("일정을 찾을 수 없습니다");
            }
            linkInside(writableDatabase, j, entry);
            writableDatabase.setTransactionSuccessful();
        } finally {
            writableDatabase.endTransaction();
        }
    }

    String method(Plan plan) {
        Asset find = this.ledger.assets().find(plan.assetId);
        if (find != null && !find.archived) {
            if (SettingsData.isCard(this.ledger, find.group)) {
                return "카드";
            }
            if (!find.name.equals("현금") && !find.name.equals("기타") && !find.name.equals("미지정")) {
                return "계좌";
            }
        }
        return "기타";
    }

    long save(long j, String str, long j2, long j3, int i, Entry entry) {
        validate(str, j2, j3, i);
        SQLiteDatabase writableDatabase = this.ledger.getWritableDatabase();
        writableDatabase.beginTransaction();
        if (j != 0) {
            try {
                Plan find = find(j);
                if (find == null || find.archived) {
                    throw new IllegalArgumentException("일정을 찾을 수 없습니다");
                }
            } finally {
                writableDatabase.endTransaction();
            }
        }
        ContentValues contentValues = new ContentValues();
        contentValues.put("name", name(str));
        contentValues.put("amount", Long.valueOf(j2));
        contentValues.put("asset_id", Long.valueOf(j3));
        contentValues.put("day", Integer.valueOf(i));
        if (j == 0) {
            j = writableDatabase.insertOrThrow("auto_debit_plans", null, contentValues);
        } else if (writableDatabase.update("auto_debit_plans", contentValues, "id=? AND archived=0", new String[]{Long.toString(j)}) != 1) {
            throw new IllegalArgumentException("일정이 변경되었습니다");
        }
        if (entry != null) {
            linkInside(writableDatabase, j, entry);
        }
        writableDatabase.setTransactionSuccessful();
        return j;
    }

    Entry source(long j) {
        Cursor query = this.ledger.getReadableDatabase().query("auto_debit_links", new String[]{"source_key"}, "plan_id=?", new String[]{Long.toString(j)}, null, null, "id", "1");
        try {
            Entry decode = query.moveToFirst() ? decode(query.getString(0)) : null;
            if (query != null) {
                query.close();
            }
            return decode;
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

    Totals totals() {
        Totals totals = new Totals();
        for (Plan plan : all()) {
            totals.count++;
            totals.total = Math.addExact(totals.total, plan.amount);
            String method = method(plan);
            if (method.equals("카드")) {
                totals.card = Math.addExact(totals.card, plan.amount);
            } else if (method.equals("계좌")) {
                totals.bank = Math.addExact(totals.bank, plan.amount);
            } else {
                totals.other = Math.addExact(totals.other, plan.amount);
            }
        }
        return totals;
    }

    List<FavoriteStore.Item> unassigned() {
        HashSet hashSet = new HashSet();
        Cursor query = this.ledger.getReadableDatabase().query("auto_debit_links", new String[]{"source_key", "entry_id"}, null, null, null, null, null);
        while (query.moveToNext()) {
            try {
                hashSet.add(canonical(query.getString(0)));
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
        if (query != null) {
            query.close();
        }
        ArrayList arrayList = new ArrayList();
        for (FavoriteStore.Item item : new FavoriteStore(this.ledger).automatic()) {
            if (!item.entry.income && !item.entry.transfer && !hashSet.contains(FavoriteStore.key(item.entry))) {
                arrayList.add(item);
            }
        }
        return arrayList;
    }
}
