package kr.co.pocketledger;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;

/* loaded from: classes.dex */
final class AssetStore {
    static final String[] GROUPS = {"현금", "카드"};
    private final LedgerDb ledger;

    AssetStore(LedgerDb ledgerDb) {
        this.ledger = ledgerDb;
    }

    static void create(SQLiteDatabase sQLiteDatabase) {
        sQLiteDatabase.execSQL("CREATE TABLE assets(id INTEGER PRIMARY KEY AUTOINCREMENT,name TEXT NOT NULL UNIQUE,group_name TEXT NOT NULL CHECK(group_name IN ('현금','카드')),opening_balance INTEGER NOT NULL DEFAULT 0,memo TEXT NOT NULL DEFAULT '',position INTEGER NOT NULL DEFAULT 0,hidden INTEGER NOT NULL DEFAULT 0,archived INTEGER NOT NULL DEFAULT 0)");
        LinkedHashSet linkedHashSet = new LinkedHashSet(Arrays.asList("현금", "체크카드", "신용카드", "은행", "기타", "미지정"));
        Cursor query = sQLiteDatabase.query("entries", new String[]{"account", "to_account"}, null, null, null, null, "id ASC");
        while (query.moveToNext()) {
            try {
                linkedHashSet.add(query.getString(0));
                if (!query.getString(1).isEmpty()) {
                    linkedHashSet.add(query.getString(1));
                }
            } finally {
            }
        }
        if (query != null) {
            query.close();
        }
        Iterator it = linkedHashSet.iterator();
        while (it.hasNext()) {
            ensure(sQLiteDatabase, (String) it.next());
        }
    }

    static void ensure(SQLiteDatabase sQLiteDatabase, String str) {
        if (str == null || str.trim().isEmpty()) {
            return;
        }
        ContentValues contentValues = new ContentValues();
        contentValues.put("name", str);
        contentValues.put("group_name", str.contains("카드") ? "카드" : "현금");
        Cursor rawQuery = sQLiteDatabase.rawQuery("SELECT COALESCE(MAX(position),0)+1 FROM assets", null);
        try {
            rawQuery.moveToFirst();
            contentValues.put("position", Integer.valueOf(rawQuery.getInt(0)));
            if (rawQuery != null) {
                rawQuery.close();
            }
            sQLiteDatabase.insertWithOnConflict("assets", null, contentValues, 4);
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

    private Asset read(Cursor cursor) {
        return new Asset(cursor.getLong(cursor.getColumnIndexOrThrow("id")), cursor.getString(cursor.getColumnIndexOrThrow("group_name")), cursor.getString(cursor.getColumnIndexOrThrow("name")), cursor.getLong(cursor.getColumnIndexOrThrow("opening_balance")), cursor.getString(cursor.getColumnIndexOrThrow("memo")), cursor.getInt(cursor.getColumnIndexOrThrow("position")), cursor.getInt(cursor.getColumnIndexOrThrow("hidden")) != 0, cursor.getInt(cursor.getColumnIndexOrThrow("archived")) != 0);
    }

    void archive(long j) {
        ContentValues contentValues = new ContentValues();
        contentValues.put("archived", (Integer) 1);
        if (this.ledger.getWritableDatabase().update("assets", contentValues, "id=? AND archived=0", new String[]{Long.toString(j)}) != 1) {
            throw new IllegalArgumentException("자산을 찾을 수 없습니다");
        }
    }

    Asset find(long j) {
        Cursor query = this.ledger.getReadableDatabase().query("assets", null, "id=?", new String[]{Long.toString(j)}, null, null, null);
        try {
            Asset read = query.moveToFirst() ? read(query) : null;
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

    Asset find(String str) {
        Cursor query = this.ledger.getReadableDatabase().query("assets", null, "name=?", new String[]{str}, null, null, null);
        try {
            Asset read = query.moveToFirst() ? read(query) : null;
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

    List<String> groups() {
        return SettingsData.groups(this.ledger, false);
    }

    void hidden(long j, boolean z) {
        ContentValues contentValues = new ContentValues();
        contentValues.put("hidden", Integer.valueOf(z ? 1 : 0));
        if (this.ledger.getWritableDatabase().update("assets", contentValues, "id=? AND archived=0", new String[]{Long.toString(j)}) != 1) {
            throw new IllegalArgumentException("자산을 찾을 수 없습니다");
        }
    }

    List<Asset> list(boolean z) {
        ArrayList arrayList = new ArrayList();
        Cursor query = this.ledger.getReadableDatabase().query("assets", null, "archived=0".concat(z ? "" : " AND hidden=0"), null, null, null, "CASE group_name WHEN '현금' THEN 0 ELSE 1 END,position ASC,id ASC");
        while (query.moveToNext()) {
            try {
                arrayList.add(read(query));
            } finally {
            }
        }
        if (query != null) {
            query.close();
        }
        return arrayList;
    }

    void move(long j, int i) {
        Asset find = find(j);
        if (find == null || find.archived) {
            throw new IllegalArgumentException("자산을 찾을 수 없습니다");
        }
        ArrayList arrayList = new ArrayList();
        for (Asset asset : list(true)) {
            if (asset.group.equals(find.group) && asset.id != j) {
                arrayList.add(asset);
            }
        }
        arrayList.add(Math.max(0, Math.min(arrayList.size(), i)), find);
        SQLiteDatabase writableDatabase = this.ledger.getWritableDatabase();
        writableDatabase.beginTransaction();
        int i2 = 0;
        while (i2 < arrayList.size()) {
            try {
                ContentValues contentValues = new ContentValues();
                int i3 = i2 + 1;
                contentValues.put("position", Integer.valueOf(i3));
                writableDatabase.update("assets", contentValues, "id=?", new String[]{Long.toString(((Asset) arrayList.get(i2)).id)});
                i2 = i3;
            } finally {
                writableDatabase.endTransaction();
            }
        }
        writableDatabase.setTransactionSuccessful();
    }

    Asset save(long j, String str, String str2, long j2, String str3) {
        Asset find;
        long j3;
        String trim = str2 == null ? "" : str2.trim();
        String trim2 = str3 != null ? str3.trim() : "";
        if (trim.isEmpty() || trim.codePointCount(0, trim.length()) > 40) {
            throw new IllegalArgumentException("자산 이름은 1~40자로 입력하세요");
        }
        if (!groups().contains(str)) {
            throw new IllegalArgumentException("그룹을 선택해주세요");
        }
        if (j2 < -999999999999L || j2 > 999999999999L) {
            throw new IllegalArgumentException("금액 범위를 확인해주세요");
        }
        if (trim2.length() > 2000) {
            throw new IllegalArgumentException("메모는 최대 2000자입니다");
        }
        SQLiteDatabase writableDatabase = this.ledger.getWritableDatabase();
        writableDatabase.beginTransaction();
        if (j == 0) {
            find = null;
        } else {
            try {
                find = find(j);
            } finally {
                writableDatabase.endTransaction();
            }
        }
        if (j != 0 && (find == null || find.archived)) {
            throw new IllegalArgumentException("자산을 찾을 수 없습니다");
        }
        Asset find2 = find(trim);
        if (find2 == null || find2.id == j) {
            j3 = j;
        } else {
            if (j != 0 || !find2.archived) {
                throw new IllegalArgumentException("같은 이름의 자산이 있습니다");
            }
            j3 = find2.id;
            find = find2;
        }
        ContentValues contentValues = new ContentValues();
        contentValues.put("name", trim);
        contentValues.put("group_name", str);
        contentValues.put("opening_balance", Long.valueOf(j2));
        contentValues.put("memo", trim2);
        contentValues.put("archived", (Integer) 0);
        if (find == null || find.archived) {
            contentValues.put("hidden", (Integer) 0);
            Cursor rawQuery = writableDatabase.rawQuery("SELECT COALESCE(MAX(position),0)+1 FROM assets", null);
            try {
                rawQuery.moveToFirst();
                contentValues.put("position", Integer.valueOf(rawQuery.getInt(0)));
                if (rawQuery != null) {
                    rawQuery.close();
                }
            } finally {
            }
        }
        if (j3 == 0) {
            j3 = writableDatabase.insertOrThrow("assets", null, contentValues);
        } else {
            writableDatabase.update("assets", contentValues, "id=?", new String[]{Long.toString(j3)});
        }
        if (find != null && !find.name.equals(trim)) {
            SettingsData.rewriteTemplates(writableDatabase, "account", find.name, trim, null);
            SettingsData.rewriteTemplates(writableDatabase, "to", find.name, trim, null);
            ContentValues contentValues2 = new ContentValues();
            contentValues2.put("account", trim);
            writableDatabase.update("entries", contentValues2, "account=?", new String[]{find.name});
            ContentValues contentValues3 = new ContentValues();
            contentValues3.put("to_account", trim);
            writableDatabase.update("entries", contentValues3, "to_account=?", new String[]{find.name});
        }
        Asset find3 = find(j3);
        writableDatabase.setTransactionSuccessful();
        return find3;
    }
}
