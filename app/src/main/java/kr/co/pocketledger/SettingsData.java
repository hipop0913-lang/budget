package kr.co.pocketledger;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.json.JSONException;
import org.json.JSONObject;

/* loaded from: classes.dex */
final class SettingsData {
    SettingsData() {
    }

    static void archiveGroup(LedgerDb ledgerDb, String str, boolean z) {
        if (z && groups(ledgerDb, false).size() <= 1) {
            throw new IllegalArgumentException("사용할 그룹을 하나 이상 남겨주세요");
        }
        SQLiteDatabase writableDatabase = ledgerDb.getWritableDatabase();
        writableDatabase.beginTransaction();
        try {
            ContentValues contentValues = new ContentValues();
            contentValues.put("archived", Integer.valueOf(z ? 1 : 0));
            writableDatabase.update("asset_groups", contentValues, "name=?", new String[]{str});
            if (z) {
                ContentValues contentValues2 = new ContentValues();
                contentValues2.put("archived", (Integer) 1);
                writableDatabase.update("assets", contentValues2, "group_name=?", new String[]{str});
            }
            writableDatabase.setTransactionSuccessful();
        } finally {
            writableDatabase.endTransaction();
        }
    }

    private static boolean autoDebit(JSONObject jSONObject) throws JSONException {
        if (!jSONObject.has("auto_debit")) {
            return false;
        }
        Object obj = jSONObject.get("auto_debit");
        if (obj instanceof Boolean) {
            return ((Boolean) obj).booleanValue();
        }
        throw new IllegalArgumentException("자동이체 여부 형식을 확인해주세요");
    }

    static void create(SQLiteDatabase sQLiteDatabase) {
        sQLiteDatabase.execSQL("CREATE TABLE IF NOT EXISTS asset_groups(id INTEGER PRIMARY KEY AUTOINCREMENT,name TEXT NOT NULL UNIQUE,is_card INTEGER NOT NULL DEFAULT 0,position INTEGER NOT NULL DEFAULT 0,archived INTEGER NOT NULL DEFAULT 0)");
        sQLiteDatabase.execSQL("INSERT OR IGNORE INTO asset_groups(name,is_card,position) VALUES('현금',0,1),('카드',1,2)");
        sQLiteDatabase.execSQL("ALTER TABLE assets RENAME TO assets_old");
        sQLiteDatabase.execSQL("CREATE TABLE assets(id INTEGER PRIMARY KEY AUTOINCREMENT,name TEXT NOT NULL UNIQUE,group_name TEXT NOT NULL,opening_balance INTEGER NOT NULL DEFAULT 0,memo TEXT NOT NULL DEFAULT '',position INTEGER NOT NULL DEFAULT 0,hidden INTEGER NOT NULL DEFAULT 0,archived INTEGER NOT NULL DEFAULT 0)");
        sQLiteDatabase.execSQL("INSERT INTO assets SELECT * FROM assets_old");
        sQLiteDatabase.execSQL("DROP TABLE assets_old");
        Cursor rawQuery = sQLiteDatabase.rawQuery("PRAGMA table_info(entries)", null);
        boolean z = false;
        while (rawQuery.moveToNext()) {
            try {
                if (rawQuery.getString(1).equals("entry_time")) {
                    z = true;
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
        if (!z) {
            sQLiteDatabase.execSQL("ALTER TABLE entries ADD COLUMN entry_time TEXT NOT NULL DEFAULT ''");
        }
        sQLiteDatabase.execSQL("CREATE TABLE IF NOT EXISTS recurring(id INTEGER PRIMARY KEY AUTOINCREMENT,template TEXT NOT NULL,frequency TEXT NOT NULL,next_date TEXT NOT NULL,enabled INTEGER NOT NULL DEFAULT 1)");
    }

    static Entry decode(JSONObject jSONObject, LocalDate localDate) throws JSONException {
        return new Entry(0L, jSONObject.getLong("amount"), jSONObject.getBoolean("income"), jSONObject.getString("category"), jSONObject.optString("note"), localDate, jSONObject.getString("account"), jSONObject.optString("party"), jSONObject.optBoolean("transfer"), jSONObject.optString("to"), jSONObject.optLong("fee"), jSONObject.optString("tags"), jSONObject.optString("memo"), jSONObject.optString("photo"), jSONObject.optString("time"), autoDebit(jSONObject), remark(jSONObject));
    }

    static JSONObject encode(Entry entry) {
        JSONObject jSONObject = new JSONObject();
        try {
            jSONObject.put("amount", entry.amount).put("income", entry.income).put("category", entry.category).put("note", entry.note).put("account", entry.account).put("party", entry.counterparty).put("transfer", entry.transfer).put("to", entry.toAccount).put("fee", entry.fee).put("tags", entry.tags).put("memo", entry.memo).put("photo", entry.photoUri).put("time", entry.time).put("auto_debit", entry.autoDebit).put("remark", entry.remark);
            return jSONObject;
        } catch (JSONException e) {
            throw new IllegalArgumentException(e);
        }
    }

    static int generate(LedgerDb ledgerDb, LocalDate localDate) {
        SQLiteDatabase writableDatabase = ledgerDb.getWritableDatabase();
        writableDatabase.beginTransaction();
        try {
            int count = 0;
            try (Cursor query = writableDatabase.query("recurring", null, "enabled=1 AND next_date<=?", new String[]{localDate.toString()}, null, null, "id")) {
                while (query.moveToNext()) {
                    long id = query.getLong(0);
                    JSONObject jSONObject = new JSONObject(query.getString(1));
                    String repeat = query.getString(2);
                    LocalDate next = LocalDate.parse(query.getString(3));
                    Entry decode = decode(jSONObject, next);
                    Asset find = ledgerDb.assets().find(decode.account);
                    Asset find2 = decode.transfer ? ledgerDb.assets().find(decode.toAccount) : null;
                    if (find == null || find.archived || (decode.transfer && (find2 == null || find2.archived))) {
                        ContentValues disabled = new ContentValues();
                        disabled.put("enabled", (Integer) 0);
                        writableDatabase.update("recurring", disabled, "id=?", new String[]{Long.toString(id)});
                        continue;
                    }
                    int anchorDay = jSONObject.optInt("anchor_day", next.getDayOfMonth());
                    int guard = 0;
                    while (!next.isAfter(localDate)) {
                        int g = guard;
                        guard++;
                        if (g >= 366) {
                            break;
                        }
                        ledgerDb.save(decode(jSONObject, next));
                        count++;
                        if (repeat.equals("매월")) {
                            YearMonth nextMonth = YearMonth.from(next).plusMonths(1L);
                            next = nextMonth.atDay(Math.min(anchorDay, nextMonth.lengthOfMonth()));
                        } else if (repeat.equals("매주")) {
                            next = next.plusWeeks(1L);
                        } else {
                            next = next.plusDays(1L);
                        }
                    }
                    ContentValues contentValues = new ContentValues();
                    contentValues.put("next_date", next.toString());
                    writableDatabase.update("recurring", contentValues, "id=?", new String[]{Long.toString(id)});
                }
            }
            writableDatabase.setTransactionSuccessful();
            return count;
        } catch (JSONException e) {
            throw new IllegalArgumentException("반복 내역을 읽지 못했습니다", e);
        } finally {
            writableDatabase.endTransaction();
        }
    }

    static void group(LedgerDb ledgerDb, String str, String str2, boolean z) {
        String trim = str2.trim();
        if (trim.isEmpty() || trim.length() > 40) {
            throw new IllegalArgumentException("그룹 이름은 1~40자로 입력하세요");
        }
        SQLiteDatabase writableDatabase = ledgerDb.getWritableDatabase();
        writableDatabase.beginTransaction();
        try {
            ContentValues contentValues = new ContentValues();
            contentValues.put("name", trim);
            contentValues.put("is_card", Integer.valueOf(z ? 1 : 0));
            if (str == null) {
                contentValues.put("position", Integer.valueOf(groups(ledgerDb, false).size() + 1));
                writableDatabase.insertOrThrow("asset_groups", null, contentValues);
            } else {
                writableDatabase.update("asset_groups", contentValues, "name=?", new String[]{str});
                ContentValues contentValues2 = new ContentValues();
                contentValues2.put("group_name", trim);
                writableDatabase.update("assets", contentValues2, "group_name=?", new String[]{str});
            }
            writableDatabase.setTransactionSuccessful();
        } finally {
            writableDatabase.endTransaction();
        }
    }

    static List<String> groups(LedgerDb ledgerDb, boolean z) {
        ArrayList arrayList = new ArrayList();
        SQLiteDatabase readableDatabase = ledgerDb.getReadableDatabase();
        String[] strArr = {"name"};
        String[] strArr2 = new String[1];
        strArr2[0] = z ? "1" : "0";
        Cursor query = readableDatabase.query("asset_groups", strArr, "archived=?", strArr2, null, null, "position,id");
        while (query.moveToNext()) {
            try {
                arrayList.add(query.getString(0));
            } finally {
            }
        }
        if (query != null) {
            query.close();
        }
        return arrayList;
    }

    static boolean isCard(LedgerDb ledgerDb, String str) {
        try (Cursor query = ledgerDb.getReadableDatabase().query("asset_groups", new String[]{"is_card"}, "name=?", new String[]{str}, null, null, null)) {
            return query.moveToFirst() && query.getInt(0) != 0;
        }
    }

    static void recurring(LedgerDb ledgerDb, Entry entry, String str, LocalDate localDate) {
        if (!Arrays.asList("매일", "매주", "매월").contains(str)) {
            throw new IllegalArgumentException("반복 주기를 확인해주세요");
        }
        ContentValues contentValues = new ContentValues();
        JSONObject encode = encode(entry);
        try {
            encode.put("anchor_day", localDate.getDayOfMonth());
            contentValues.put("template", encode.toString());
            contentValues.put("frequency", str);
            contentValues.put("next_date", localDate.toString());
            ledgerDb.getWritableDatabase().insertOrThrow("recurring", null, contentValues);
        } catch (JSONException e) {
            throw new IllegalArgumentException(e);
        }
    }

    static String remark(JSONObject jSONObject) throws JSONException {
        if (!jSONObject.has("remark")) {
            return "";
        }
        Object obj = jSONObject.get("remark");
        if (obj instanceof String) {
            return (String) obj;
        }
        throw new IllegalArgumentException("대상 형식을 확인해주세요");
    }

    static void restoreAsset(LedgerDb ledgerDb, long j) {
        Asset find = ledgerDb.assets().find(j);
        if (find == null) {
            throw new IllegalArgumentException("자산을 찾을 수 없습니다");
        }
        archiveGroup(ledgerDb, find.group, false);
        ContentValues contentValues = new ContentValues();
        contentValues.put("archived", (Integer) 0);
        contentValues.put("hidden", (Integer) 0);
        ledgerDb.getWritableDatabase().update("assets", contentValues, "id=?", new String[]{Long.toString(j)});
    }

    static void rewriteTemplates(SQLiteDatabase sQLiteDatabase, String str, String str2, String str3, Boolean bool) {
        String[] strArr = {"recurring", "favorites"};
        for (int i = 0; i < 2; i++) {
            String str4 = strArr[i];
            Cursor rawQuery = sQLiteDatabase.rawQuery("SELECT name FROM sqlite_master WHERE type='table' AND name=?", new String[]{str4});
            try {
                if (rawQuery.moveToFirst()) {
                    if (rawQuery != null) {
                        rawQuery.close();
                    }
                    try {
                        Cursor query = sQLiteDatabase.query(str4, new String[]{"id", "template"}, null, null, null, null, null);
                        while (query.moveToNext()) {
                            try {
                                JSONObject jSONObject = new JSONObject(query.getString(1));
                                if (bool != null && jSONObject.getBoolean("income") != bool.booleanValue()) {
                                }
                                if (jSONObject.optString(str).equals(str2)) {
                                    jSONObject.put(str, str3);
                                    ContentValues contentValues = new ContentValues();
                                    contentValues.put("template", jSONObject.toString());
                                    sQLiteDatabase.update(str4, contentValues, "id=?", new String[]{query.getString(0)});
                                }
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
                    } catch (JSONException e) {
                        throw new IllegalArgumentException("저장한 내역을 확인해주세요", e);
                    }
                } else if (rawQuery != null) {
                    rawQuery.close();
                }
            } finally {
            }
        }
        AutoDebitStore.rewriteSources(sQLiteDatabase, str, str2, str3, bool);
    }
}
