package kr.co.pocketledger;

import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.function.BiFunction;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/* loaded from: classes.dex */
final class EntryImport {
    final List<Entry> entries = new ArrayList();

    static final class Result {
        final int added;
        final int skipped;

        Result(int i, int i2) {
            this.added = i;
            this.skipped = i2;
        }
    }

    EntryImport(String str) throws JSONException {
        JSONObject jSONObject = new JSONObject(str);
        if (!jSONObject.getString("format").equals("chagok-entry-import") || jSONObject.getInt("version") != 1) {
            throw new IllegalArgumentException("차곡 가져오기 전용 파일을 선택해주세요");
        }
        JSONArray jSONArray = jSONObject.getJSONArray("entries");
        if (jSONArray.length() == 0 || jSONArray.length() > 100000) {
            throw new IllegalArgumentException("가져올 내역 수를 확인해주세요");
        }
        for (int i = 0; i < jSONArray.length(); i++) {
            JSONObject jSONObject2 = jSONArray.getJSONObject(i);
            Object obj = jSONObject2.get("amount");
            if (obj instanceof Number) {
                if (((Number) obj).doubleValue() == ((Number) obj).longValue()) {
                    Entry entry = new Entry(0L, jSONObject2.getLong("amount"), jSONObject2.getBoolean("income"), jSONObject2.getString("category"), jSONObject2.optString("note"), LocalDate.parse(jSONObject2.getString("date")), jSONObject2.getString("account"), jSONObject2.optString("party"), false, "", 0L, jSONObject2.optString("tags"), jSONObject2.optString("memo"), "", jSONObject2.optString("time"), false, "");
                    if (jSONObject2.optBoolean("transfer") || jSONObject2.optLong("fee") != 0 || !jSONObject2.optString("photo").isEmpty()) {
                        throw new IllegalArgumentException("지원하지 않는 이체·사진 정보입니다");
                    }
                    if (entry.account.codePointCount(0, entry.account.length()) > 40 || entry.note.length() > 200 || entry.memo.length() > 2000) {
                        throw new IllegalArgumentException("입력 길이를 확인해주세요");
                    }
                    String[] split = entry.category.split(" › ", -1);
                    if (split.length > 2) {
                        throw new IllegalArgumentException("분류 단계를 확인해주세요");
                    }
                    for (String str2 : split) {
                        if (str2.trim().isEmpty() || str2.codePointCount(0, str2.length()) > 20) {
                            throw new IllegalArgumentException("분류 이름을 확인해주세요");
                        }
                    }
                    this.entries.add(entry);
                }
            }
            throw new IllegalArgumentException("금액은 정수 원 단위여야 합니다");
        }
    }

    private static String key(Entry entry) {
        return new JSONArray((Collection) Arrays.asList(Boolean.valueOf(entry.income), Boolean.valueOf(entry.transfer), Long.valueOf(entry.amount), entry.date.toString(), entry.time, entry.category, entry.account, entry.counterparty, entry.note, entry.tags, entry.memo, Long.valueOf(entry.fee), entry.toAccount)).toString();
    }

    private Result run(LedgerDb ledgerDb, boolean z) {
        HashMap hashMap = new HashMap();
        Iterator<Entry> it = ledgerDb.all().iterator();
        while (it.hasNext()) {
            hashMap.merge(key(it.next()), 1, new BiFunction() { // from class: kr.co.pocketledger.EntryImport$$ExternalSyntheticLambda0
                @Override // java.util.function.BiFunction
                public final Object apply(Object obj, Object obj2) {
                    int sum;
                    sum = Integer.sum(((Integer) obj).intValue(), ((Integer) obj2).intValue());
                    return Integer.valueOf(sum);
                }
            });
        }
        HashSet hashSet = new HashSet();
        if (z) {
            Cursor rawQuery = ledgerDb.getReadableDatabase().rawQuery("SELECT income,name FROM categories", null);
            while (rawQuery.moveToNext()) {
                try {
                    hashSet.add(rawQuery.getInt(0) + ":" + rawQuery.getString(1));
                } finally {
                }
            }
            if (rawQuery != null) {
                rawQuery.close();
            }
        }
        int i = 0;
        int i2 = 0;
        for (Entry entry : this.entries) {
            String key = key(entry);
            int intValue = ((Integer) hashMap.getOrDefault(key, 0)).intValue();
            if (intValue > 0) {
                hashMap.put(key, Integer.valueOf(intValue - 1));
                i2++;
            } else {
                if (z) {
                    if (ledgerDb.assets().find(entry.account) == null) {
                        ledgerDb.assets().save(0L, entry.account.contains("카드") ? "카드" : "현금", entry.account, 0L, "");
                    }
                    Iterator it2 = new LinkedHashSet(Arrays.asList(entry.category.split(" › ", 2)[0], entry.category)).iterator();
                    while (it2.hasNext()) {
                        String str = (String) it2.next();
                        if (hashSet.add((entry.income ? 1 : 0) + ":" + str)) {
                            ledgerDb.addCategory(entry.income, str);
                        }
                    }
                    ledgerDb.save(entry);
                }
                i++;
            }
        }
        return new Result(i, i2);
    }

    Result apply(LedgerDb ledgerDb) {
        SQLiteDatabase writableDatabase = ledgerDb.getWritableDatabase();
        writableDatabase.beginTransaction();
        try {
            Result run = run(ledgerDb, true);
            writableDatabase.setTransactionSuccessful();
            return run;
        } finally {
            writableDatabase.endTransaction();
        }
    }

    Result preview(LedgerDb ledgerDb) {
        return run(ledgerDb, false);
    }
}
