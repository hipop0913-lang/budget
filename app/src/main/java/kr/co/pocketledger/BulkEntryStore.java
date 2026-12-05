package kr.co.pocketledger;

import android.content.ContentValues;
import android.database.sqlite.SQLiteDatabase;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import org.json.JSONArray;

/* loaded from: classes.dex */
final class BulkEntryStore {
    private final LedgerDb db;

    enum Field {
        DATE,
        CATEGORY,
        ACCOUNT,
        TO_ACCOUNT,
        NOTE,
        DELETE
    }

    BulkEntryStore(LedgerDb ledgerDb) {
        this.db = ledgerDb;
    }

    private static String signature(Entry entry) {
        return new JSONArray().put(entry.id).put(entry.amount).put(entry.income).put(entry.category).put(entry.note).put(entry.date.toString()).put(entry.account).put(entry.counterparty).put(entry.transfer).put(entry.toAccount).put(entry.fee).put(entry.tags).put(entry.memo).put(entry.photoUri).put(entry.time).put(entry.autoDebit).put(entry.remark).toString();
    }

    void apply(List<Entry> list, Field field, String str) {
        if (list.isEmpty()) {
            throw new IllegalArgumentException("내역을 선택해주세요");
        }
        SQLiteDatabase writableDatabase = this.db.getWritableDatabase();
        writableDatabase.beginTransaction();
        try {
            LinkedHashSet<Long> linkedHashSet = new LinkedHashSet<>();
            Iterator<Entry> it = list.iterator();
            while (it.hasNext()) {
                if (!linkedHashSet.add(Long.valueOf(it.next().id))) {
                    throw new IllegalArgumentException("중복 선택을 확인해주세요");
                }
            }
            HashMap hashMap = new HashMap();
            for (Entry entry : snapshot(linkedHashSet)) {
                hashMap.put(Long.valueOf(entry.id), entry);
            }
            for (Entry entry2 : list) {
                if (!signature(entry2).equals(signature((Entry) hashMap.get(Long.valueOf(entry2.id))))) {
                    throw new IllegalArgumentException("선택한 내역이 변경되었습니다. 다시 선택해주세요.");
                }
            }
            ContentValues contentValues = new ContentValues();
            int ordinal = field.ordinal();
            if (ordinal == 0) {
                contentValues.put("date", LocalDate.parse(str).toString());
            } else if (ordinal == 1) {
                boolean z = list.get(0).income;
                for (Entry entry3 : list) {
                    if (entry3.transfer || entry3.income != z) {
                        throw new IllegalArgumentException("분류는 수입 또는 지출을 따로 선택해 변경해주세요");
                    }
                }
                if (!this.db.categories(z).contains(str)) {
                    throw new IllegalArgumentException("사용할 분류를 다시 선택해주세요");
                }
                contentValues.put("category", str);
            } else if (ordinal == 2 || ordinal == 3) {
                Asset find = this.db.assets().find(str);
                if (find == null || find.hidden || find.archived) {
                    throw new IllegalArgumentException("사용할 자산을 다시 선택해주세요");
                }
                for (Entry entry4 : list) {
                    if (field == Field.TO_ACCOUNT && !entry4.transfer) {
                        throw new IllegalArgumentException("입금 자산은 이체 내역만 선택해 변경해주세요");
                    }
                    if (entry4.transfer) {
                        if (str.equals(field == Field.ACCOUNT ? entry4.toAccount : entry4.account)) {
                            throw new IllegalArgumentException("출금과 입금은 서로 다른 자산을 선택해주세요");
                        }
                    }
                }
                contentValues.put(field == Field.ACCOUNT ? "account" : "to_account", str);
            } else if (ordinal == 4) {
                if (str == null || str.length() > 200) {
                    throw new IllegalArgumentException("내용은 최대 200자입니다");
                }
                contentValues.put("note", str.trim());
            }
            Iterator<Entry> it2 = list.iterator();
            while (it2.hasNext()) {
                String[] strArr = {Long.toString(it2.next().id)};
                if ((field == Field.DELETE ? writableDatabase.delete("entries", "id=?", strArr) : writableDatabase.update("entries", contentValues, "id=?", strArr)) != 1) {
                    throw new IllegalStateException("선택한 내역을 찾을 수 없습니다");
                }
            }
            writableDatabase.setTransactionSuccessful();
        } finally {
            writableDatabase.endTransaction();
        }
    }

    List<Entry> snapshot(Collection<Long> collection) {
        if (collection.isEmpty()) {
            throw new IllegalArgumentException("내역을 선택해주세요");
        }
        LinkedHashSet linkedHashSet = new LinkedHashSet(collection);
        ArrayList arrayList = new ArrayList();
        for (Entry entry : this.db.all()) {
            if (linkedHashSet.contains(Long.valueOf(entry.id))) {
                arrayList.add(entry);
            }
        }
        if (arrayList.size() == linkedHashSet.size()) {
            return arrayList;
        }
        throw new IllegalArgumentException("선택한 내역이 변경되었습니다. 다시 선택해주세요.");
    }
}
