package kr.co.pocketledger;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import org.json.JSONException;
import org.json.JSONObject;

/* loaded from: classes.dex */
final class FavoriteStore {
    private final LedgerDb ledger;

    static final class Item {
        final Entry entry;
        final long id;
        final String name;

        Item(long j, String str, Entry entry) {
            this.id = j;
            this.name = str;
            this.entry = entry;
        }
    }

    FavoriteStore(LedgerDb ledgerDb) {
        this.ledger = ledgerDb;
    }

    static void create(SQLiteDatabase sQLiteDatabase) {
        sQLiteDatabase.execSQL("CREATE TABLE IF NOT EXISTS favorites(id INTEGER PRIMARY KEY AUTOINCREMENT,name TEXT NOT NULL,template TEXT NOT NULL,position INTEGER NOT NULL DEFAULT 0)");
    }

    private static Entry decodeTemplate(String str) throws JSONException {
        JSONObject jSONObject = new JSONObject(str);
        jSONObject.remove("photo");
        return SettingsData.decode(jSONObject, LocalDate.now());
    }

    static String key(Entry entry) {
        JSONObject encode = SettingsData.encode(entry);
        encode.remove("photo");
        return encode.toString();
    }

    static Item match(List<Item> list, Entry entry) {
        String key = key(entry);
        for (Item item : list) {
            if (key.equals(key(item.entry))) {
                return item;
            }
        }
        return null;
    }

    static String name(String str) {
        String trim = str.trim();
        if (trim.isEmpty() || trim.codePointCount(0, trim.length()) > 40) {
            throw new IllegalArgumentException("즐겨찾기 이름은 1~40자로 입력하세요");
        }
        return trim;
    }

    List<Item> all() {
        ArrayList arrayList = new ArrayList();
        Cursor query = this.ledger.getReadableDatabase().query("favorites", null, null, null, null, null, "position,id");
        while (query.moveToNext()) {
            try {
                try {
                    arrayList.add(new Item(query.getLong(0), query.getString(1), decodeTemplate(query.getString(2))));
                } catch (JSONException e) {
                    throw new IllegalArgumentException("즐겨찾기 내용을 확인해주세요", e);
                }
            } finally {
            }
        }
        if (query != null) {
            query.close();
        }
        return arrayList;
    }

    List<Item> automatic() {
        LinkedHashMap linkedHashMap = new LinkedHashMap();
        for (Entry entry : this.ledger.all()) {
            if (entry.autoDebit) {
                String key = key(entry);
                if (!linkedHashMap.containsKey(key)) {
                    linkedHashMap.put(key, new Item(-entry.id, !entry.remark.isEmpty() ? entry.contentDisplay() : !entry.note.trim().isEmpty() ? entry.note : !entry.partyDisplay().isEmpty() ? entry.partyDisplay() : entry.category, entry));
                }
            }
        }
        return new ArrayList(linkedHashMap.values());
    }

    void delete(long j) {
        this.ledger.getWritableDatabase().delete("favorites", "id=?", new String[]{Long.toString(j)});
    }

    void rename(long j, String str) {
        ContentValues contentValues = new ContentValues();
        contentValues.put("name", name(str));
        this.ledger.getWritableDatabase().update("favorites", contentValues, "id=?", new String[]{Long.toString(j)});
    }

    long save(String str, Entry entry) {
        String name = name(str);
        Item match = match(all(), entry);
        ContentValues contentValues = new ContentValues();
        contentValues.put("name", name);
        contentValues.put("template", key(entry));
        if (match != null) {
            this.ledger.getWritableDatabase().update("favorites", contentValues, "id=?", new String[]{Long.toString(match.id)});
            return match.id;
        }
        Cursor rawQuery = this.ledger.getReadableDatabase().rawQuery("SELECT COALESCE(MAX(position),0)+1 FROM favorites", null);
        try {
            rawQuery.moveToFirst();
            contentValues.put("position", Integer.valueOf(rawQuery.getInt(0)));
            if (rawQuery != null) {
                rawQuery.close();
            }
            return this.ledger.getWritableDatabase().insertOrThrow("favorites", null, contentValues);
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
}
