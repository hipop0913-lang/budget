package kr.co.pocketledger;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteConstraintException;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/* loaded from: classes.dex */
final class LedgerDb extends SQLiteOpenHelper {
    private static final String[] EXPENSE = {"고정지출", "식비", "생활비", "문화/여가", "교통/차량", "패션/미용", "경조사/회비", "교육", "건강", "금융", "육아", "기타"};
    private static final String[] ICONS = {"🏠", "🍜", "🛒", "🖼️", "🚕", "👔", "🎁", "📙", "🧘", "💵", "👶", ""};
    private static final String[][] CHILDREN = {new String[]{"관리비", "전기세", "가스비", "수도세", "보험료", "통신료", "구독료"}, new String[]{"외식", "식료품", "배달/식사", "간식,음료", "점심식대", "배달/간식,음료"}, new String[]{"생활용품", "가전/가구", "편의점"}, new String[]{"공연/관람", "스포츠", "도서", "영화", "게임", "기타", "여행"}, new String[]{"주유", "대중교통", "정비/수리", "렌트", "주차", "세차", "충전", "항공권", "용품"}, new String[]{"의류", "세탁비", "패션잡화", "헤어/뷰티", "화장품"}, new String[]{"용돈", "선물", "축의금", "부의금", "기부", "단체물품"}, new String[]{"학비", "유아", "학원비", "교재비"}, new String[]{"운동", "약국", "다이어트", "병원", "영양제"}, new String[]{"저축", "이자/대출", "세금/과태료"}, new String[]{"기타", "육아용품", "분유"}, new String[0]};
    private static final String[] INCOME = {"급여", "용돈", "부수입", "기타"};

    LedgerDb(Context context) {
        super(context, "ledger.db", (SQLiteDatabase.CursorFactory) null, 16);
    }

    private void applyCategoryMapping(SQLiteDatabase sQLiteDatabase, boolean z, Map<String, String> map) {
        String[] strArr;
        for (Map.Entry<String, String> entry : map.entrySet()) {
            String key = entry.getKey();
            String value = entry.getValue();
            if (!key.equals(value)) {
                String[] strArr2 = new String[2];
                strArr2[0] = z ? "1" : "0";
                strArr2[1] = key;
                ContentValues contentValues = new ContentValues();
                contentValues.put("income", Integer.valueOf(z ? 1 : 0));
                contentValues.put("name", value);
                SQLiteDatabase sQLiteDatabase2 = sQLiteDatabase;
                Cursor query = sQLiteDatabase2.query("categories", new String[]{"icon", "archived", "position"}, "income=? AND name=?", strArr2, null, null, null);
                try {
                    if (query.moveToFirst()) {
                        contentValues.put("icon", query.getString(0));
                        contentValues.put("archived", Integer.valueOf(query.getInt(1)));
                        contentValues.put("position", Integer.valueOf(query.getInt(2)));
                        if (query != null) {
                            query.close();
                        }
                        String[] strArr3 = new String[1];
                        strArr3[0] = z ? "1" : "0";
                        Cursor rawQuery = sQLiteDatabase2.rawQuery("SELECT COALESCE(MAX(position),0)+1 FROM categories WHERE income=?", strArr3);
                        try {
                            rawQuery.moveToFirst();
                            contentValues.put("position", Integer.valueOf(rawQuery.getInt(0)));
                            if (rawQuery != null) {
                                rawQuery.close();
                            }
                            sQLiteDatabase2.insertWithOnConflict("categories", null, contentValues, 4);
                            if (contentValues.getAsInteger("archived").intValue() == 0) {
                                ContentValues contentValues2 = new ContentValues();
                                contentValues2.put("archived", (Integer) 0);
                                String[] strArr4 = new String[2];
                                strArr4[0] = z ? "1" : "0";
                                strArr4[1] = value;
                                sQLiteDatabase2.update("categories", contentValues2, "income=? AND name=?", strArr4);
                            }
                            SettingsData.rewriteTemplates(sQLiteDatabase2, "category", key, value, Boolean.valueOf(z));
                            ContentValues contentValues3 = new ContentValues();
                            contentValues3.put("category", value);
                            sQLiteDatabase2.update("entries", contentValues3, "income=? AND category=?", strArr2);
                            if (z) {
                                strArr = strArr2;
                            } else {
                                LinkedHashMap linkedHashMap = new LinkedHashMap();
                                String str = "amount";
                                Cursor query2 = sQLiteDatabase2.query("budgets", new String[]{"month", "amount"}, "category=?", new String[]{key}, null, null, null);
                                while (query2.moveToNext()) {
                                    try {
                                        linkedHashMap.put(query2.getString(0), Long.valueOf(query2.getLong(1)));
                                    } finally {
                                    }
                                }
                                if (query2 != null) {
                                    query2.close();
                                }
                                for (Map.Entry entry2 : (java.util.Set<Map.Entry>) linkedHashMap.entrySet()) {
                                    long longValue = ((Long) entry2.getValue()).longValue();
                                    String str2 = str;
                                    Cursor query3 = sQLiteDatabase.query("budgets", new String[]{str2}, "month=? AND category=?", new String[]{(String) entry2.getKey(), value}, null, null, null);
                                    try {
                                        long addExact = query3.moveToFirst() ? Math.addExact(longValue, query3.getLong(0)) : longValue;
                                        if (query3 != null) {
                                            query3.close();
                                        }
                                        if (addExact > 999999999999L) {
                                            throw new IllegalArgumentException("합쳐지는 예산의 금액 범위를 확인해주세요");
                                        }
                                        ContentValues contentValues4 = new ContentValues();
                                        contentValues4.put("month", (String) entry2.getKey());
                                        contentValues4.put("category", value);
                                        contentValues4.put(str2, Long.valueOf(addExact));
                                        sQLiteDatabase.insertWithOnConflict("budgets", null, contentValues4, 5);
                                        str = str2;
                                    } finally {
                                    }
                                }
                                sQLiteDatabase2 = sQLiteDatabase;
                                sQLiteDatabase2.delete("budgets", "category=?", new String[]{key});
                                strArr = strArr2;
                            }
                            sQLiteDatabase2.delete("categories", "income=? AND name=?", strArr);
                        } finally {
                        }
                    } else if (query != null) {
                        query.close();
                    }
                } catch (RuntimeException e) {
                    if (query != null) {
                        query.close();
                    }
                    throw e;
                }
            }
        }
    }

    private String categoryName(String str) {
        String trim = str == null ? "" : str.trim();
        String[] split = trim.split(" › ", -1);
        if (split.length > 2) {
            throw new IllegalArgumentException("소분류는 한 단계만 만들 수 있습니다");
        }
        for (String str2 : split) {
            if (str2.trim().isEmpty() || str2.codePointCount(0, str2.length()) > 20) {
                throw new IllegalArgumentException("분류 이름은 1~20자로 입력하세요");
            }
        }
        return trim;
    }

    private void createAutoDebit(SQLiteDatabase sQLiteDatabase) {
        Cursor rawQuery = sQLiteDatabase.rawQuery("PRAGMA table_info(entries)", null);
        do {
            try {
                if (!rawQuery.moveToNext()) {
                    if (rawQuery != null) {
                        rawQuery.close();
                    }
                    sQLiteDatabase.execSQL("ALTER TABLE entries ADD COLUMN auto_debit INTEGER NOT NULL DEFAULT 0 CHECK(auto_debit IN (0,1))");
                    return;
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
        } while (!rawQuery.getString(1).equals("auto_debit"));
        if (rawQuery != null) {
            rawQuery.close();
        }
    }

    private void createCategories(SQLiteDatabase sQLiteDatabase) {
        sQLiteDatabase.execSQL("CREATE TABLE categories(id INTEGER PRIMARY KEY AUTOINCREMENT, income INTEGER NOT NULL CHECK(income IN (0,1)), name TEXT NOT NULL, UNIQUE(income,name))");
        for (String str : EXPENSE) {
            insertCategory(sQLiteDatabase, false, str);
        }
        for (String str2 : INCOME) {
            insertCategory(sQLiteDatabase, true, str2);
        }
        sQLiteDatabase.execSQL("INSERT OR IGNORE INTO categories(income,name) SELECT DISTINCT income,category FROM entries");
    }

    private void createCategoryIcons(SQLiteDatabase sQLiteDatabase) {
        String str;
        SQLiteDatabase sQLiteDatabase2 = sQLiteDatabase;
        sQLiteDatabase2.execSQL("ALTER TABLE categories ADD COLUMN icon TEXT NOT NULL DEFAULT ''");
        String[][] strArr = {new String[]{"교통", "교통/차량"}, new String[]{"주거·통신", "고정지출"}, new String[]{"문화·여가", "문화/여가"}, new String[]{"쇼핑", "패션/미용"}, new String[]{"카페·간식", "식비 › 간식,음료"}};
        int i = 0;
        for (int i2 = 5; i < i2; i2 = 5) {
            String[] strArr2 = strArr[i];
            LinkedHashMap linkedHashMap = new LinkedHashMap();
            Cursor query = sQLiteDatabase.query("categories", new String[]{"name"}, "income=0", null, null, null, null);
            sQLiteDatabase2 = sQLiteDatabase;
            while (query.moveToNext()) {
                String string = query.getString(0);
                if (string.equals(strArr2[0])) {
                    linkedHashMap.put(string, strArr2[1]);
                } else if (string.startsWith(strArr2[0] + " › ")) {
                    linkedHashMap.put(string, strArr2[1].split(" › ")[0] + " › " + string.substring(strArr2[0].length() + 3));
                }
            }
            if (query != null) {
                query.close();
            }
            applyCategoryMapping(sQLiteDatabase2, false, linkedHashMap);
            i++;
        }
        int i3 = 0;
        while (true) {
            String[] strArr3 = EXPENSE;
            if (i3 >= strArr3.length) {
                ContentValues contentValues = new ContentValues();
                contentValues.put("icon", "💰");
                sQLiteDatabase2.update("categories", contentValues, "income=1 AND name='급여'", null);
                return;
            }
            int i4 = i3 + 1;
            insertReferenceCategory(sQLiteDatabase2, false, strArr3[i3], ICONS[i3], i4);
            int i5 = 0;
            while (true) {
                String[][] strArr4 = CHILDREN;
                if (i5 < strArr4[i3].length) {
                    int i6 = i5 + 1;
                    insertReferenceCategory(sQLiteDatabase, false, EXPENSE[i3] + " › " + strArr4[i3][i5], "", i6);
                    i5 = i6;
                } else {
                    break;
                }
            }
            sQLiteDatabase2 = sQLiteDatabase;
            i3 = i4;
        }
    }

    private void createEditorFields(SQLiteDatabase sQLiteDatabase) {
        sQLiteDatabase.execSQL("ALTER TABLE entries ADD COLUMN transfer INTEGER NOT NULL DEFAULT 0");
        sQLiteDatabase.execSQL("ALTER TABLE entries ADD COLUMN to_account TEXT NOT NULL DEFAULT ''");
        sQLiteDatabase.execSQL("ALTER TABLE entries ADD COLUMN fee INTEGER NOT NULL DEFAULT 0");
        sQLiteDatabase.execSQL("ALTER TABLE entries ADD COLUMN tags TEXT NOT NULL DEFAULT ''");
        sQLiteDatabase.execSQL("ALTER TABLE entries ADD COLUMN memo TEXT NOT NULL DEFAULT ''");
        sQLiteDatabase.execSQL("ALTER TABLE entries ADD COLUMN photo_uri TEXT NOT NULL DEFAULT ''");
        sQLiteDatabase.execSQL("ALTER TABLE categories ADD COLUMN position INTEGER NOT NULL DEFAULT 0");
        sQLiteDatabase.execSQL("ALTER TABLE categories ADD COLUMN archived INTEGER NOT NULL DEFAULT 0");
        sQLiteDatabase.execSQL("UPDATE categories SET position=id");
    }

    private void createPlanning(SQLiteDatabase sQLiteDatabase) {
        sQLiteDatabase.execSQL("CREATE TABLE budgets(month TEXT NOT NULL,category TEXT NOT NULL,amount INTEGER NOT NULL CHECK(amount>0),PRIMARY KEY(month,category))");
        sQLiteDatabase.execSQL("CREATE TABLE notes(id INTEGER PRIMARY KEY AUTOINCREMENT,month TEXT NOT NULL,body TEXT NOT NULL)");
    }

    private void createRemark(SQLiteDatabase sQLiteDatabase) {
        Cursor rawQuery = sQLiteDatabase.rawQuery("PRAGMA table_info(entries)", null);
        do {
            try {
                if (!rawQuery.moveToNext()) {
                    if (rawQuery != null) {
                        rawQuery.close();
                    }
                    sQLiteDatabase.execSQL("ALTER TABLE entries ADD COLUMN remark TEXT NOT NULL DEFAULT ''");
                    return;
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
        } while (!rawQuery.getString(1).equals("remark"));
        if (rawQuery != null) {
            rawQuery.close();
        }
    }

    private void insertCategory(SQLiteDatabase sQLiteDatabase, boolean z, String str) {
        ContentValues contentValues = new ContentValues();
        contentValues.put("income", Integer.valueOf(z ? 1 : 0));
        contentValues.put("name", str);
        sQLiteDatabase.insertWithOnConflict("categories", null, contentValues, 4);
    }

    private void insertReferenceCategory(SQLiteDatabase sQLiteDatabase, boolean z, String str, String str2, int i) {
        insertCategory(sQLiteDatabase, z, str);
        ContentValues contentValues = new ContentValues();
        contentValues.put("icon", str2);
        contentValues.put("position", Integer.valueOf(i));
        String[] strArr = new String[2];
        strArr[0] = z ? "1" : "0";
        strArr[1] = str;
        sQLiteDatabase.update("categories", contentValues, "income=? AND name=?", strArr);
    }

    void addCategory(boolean z, String str) {
        String categoryName = categoryName(str);
        ContentValues contentValues = new ContentValues();
        contentValues.put("income", Integer.valueOf(z ? 1 : 0));
        contentValues.put("name", categoryName);
        try {
            SQLiteDatabase writableDatabase = getWritableDatabase();
            contentValues.put("position", Integer.valueOf(categories(z).size() + 1));
            String[] strArr = {"archived"};
            String[] strArr2 = new String[2];
            String str2 = "1";
            strArr2[0] = z ? "1" : "0";
            strArr2[1] = categoryName;
            Cursor query = writableDatabase.query("categories", strArr, "income=? AND name=?", strArr2, null, null, null);
            try {
                if (!query.moveToFirst() || query.getInt(0) != 1) {
                    if (query != null) {
                        query.close();
                    }
                    writableDatabase.insertOrThrow("categories", null, contentValues);
                    return;
                }
                contentValues.put("archived", (Integer) 0);
                String[] strArr3 = new String[2];
                if (!z) {
                    str2 = "0";
                }
                strArr3[0] = str2;
                strArr3[1] = categoryName;
                writableDatabase.update("categories", contentValues, "income=? AND name=?", strArr3);
                if (query != null) {
                    query.close();
                }
            } finally {
            }
        } catch (SQLiteConstraintException unused) {
            throw new IllegalArgumentException("같은 이름의 분류가 이미 있습니다");
        }
    }

    List<Entry> all() {
        long j;
        boolean z;
        long j2;
        String str;
        LocalDate localDate;
        String str2;
        String str3;
        boolean z2;
        ArrayList arrayList = new ArrayList();
        Cursor query = getReadableDatabase().query("entries", null, null, null, null, null, "date DESC, id DESC");
        while (query.moveToNext()) {
            try {
                long j3 = query.getLong(0);
                long j4 = query.getLong(1);
                if (query.getInt(2) == 1) {
                    j = j4;
                    z = true;
                } else {
                    j = j4;
                    z = false;
                }
                String string = query.getString(3);
                String string2 = query.getString(4);
                LocalDate parse = LocalDate.parse(query.getString(5));
                String string3 = query.getString(query.getColumnIndexOrThrow("account"));
                String string4 = query.getString(query.getColumnIndexOrThrow("counterparty"));
                if (query.getInt(query.getColumnIndexOrThrow("transfer")) == 1) {
                    j2 = j;
                    str = string2;
                    localDate = parse;
                    str2 = string3;
                    str3 = string4;
                    z2 = true;
                } else {
                    j2 = j;
                    str = string2;
                    localDate = parse;
                    str2 = string3;
                    str3 = string4;
                    z2 = false;
                }
                arrayList.add(new Entry(j3, j2, z, string, str, localDate, str2, str3, z2, query.getString(query.getColumnIndexOrThrow("to_account")), query.getLong(query.getColumnIndexOrThrow("fee")), query.getString(query.getColumnIndexOrThrow("tags")), query.getString(query.getColumnIndexOrThrow("memo")), query.getString(query.getColumnIndexOrThrow("photo_uri")), query.getString(query.getColumnIndexOrThrow("entry_time")), query.getInt(query.getColumnIndexOrThrow("auto_debit")) == 1, query.getString(query.getColumnIndexOrThrow("remark"))));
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

    void archiveCategory(boolean z, String str) {
        SQLiteDatabase writableDatabase = getWritableDatabase();
        writableDatabase.beginTransaction();
        try {
            for (String str2 : categories(z)) {
                if (str2.equals(str) || str2.startsWith(str + " › ")) {
                    ContentValues contentValues = new ContentValues();
                    contentValues.put("archived", (Integer) 1);
                    String[] strArr = new String[2];
                    strArr[0] = z ? "1" : "0";
                    strArr[1] = str2;
                    writableDatabase.update("categories", contentValues, "income=? AND name=?", strArr);
                }
            }
            writableDatabase.setTransactionSuccessful();
        } finally {
            writableDatabase.endTransaction();
        }
    }

    AssetStore assets() {
        return new AssetStore(this);
    }

    Map<String, Long> budgets(String str) {
        LinkedHashMap linkedHashMap = new LinkedHashMap();
        Cursor query = getReadableDatabase().query("budgets", new String[]{"category", "amount"}, "month=?", new String[]{str}, null, null, "category ASC");
        while (query.moveToNext()) {
            try {
                linkedHashMap.put(query.getString(0), Long.valueOf(query.getLong(1)));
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
        return linkedHashMap;
    }

    List<String> categories(boolean z) {
        ArrayList arrayList = new ArrayList();
        SQLiteDatabase readableDatabase = getReadableDatabase();
        String[] strArr = {"name"};
        String[] strArr2 = new String[1];
        strArr2[0] = z ? "1" : "0";
        Cursor query = readableDatabase.query("categories", strArr, "income=? AND archived=0", strArr2, null, null, "position ASC,id ASC");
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

    String categoryIcon(boolean z, String str) {
        SQLiteDatabase readableDatabase = getReadableDatabase();
        String[] strArr = {"icon"};
        String[] strArr2 = new String[2];
        strArr2[0] = z ? "1" : "0";
        strArr2[1] = str;
        Cursor query = readableDatabase.query("categories", strArr, "income=? AND name=?", strArr2, null, null, null);
        try {
            String string = query.moveToFirst() ? query.getString(0) : "";
            if (query != null) {
                query.close();
            }
            return string;
        } finally {
        }
    }

    List<String> children(boolean z, String str) {
        ArrayList arrayList = new ArrayList();
        for (String str2 : categories(z)) {
            if (str2.startsWith(str + " › ")) {
                arrayList.add(str2);
            }
        }
        return arrayList;
    }

    void delete(long j) {
        getWritableDatabase().delete("entries", "id=?", new String[]{Long.toString(j)});
    }

    void deleteNote(long j) {
        getWritableDatabase().delete("notes", "id=?", new String[]{Long.toString(j)});
    }

    String displayCategory(boolean z, String str) {
        if (str.isEmpty()) {
            return "";
        }
        String[] split = str.split(" › ", 2);
        return categoryIcon(z, split[0]) + split[0] + (split.length == 2 ? " › " + categoryIcon(z, str) + split[1] : "");
    }

    String editableCategory(boolean z, String str) {
        StringBuilder append = new StringBuilder().append(categoryIcon(z, str));
        if (str.contains(" › ")) {
            str = str.substring(str.lastIndexOf(" › ") + 3);
        }
        return append.append(str).toString();
    }

    void moveCategory(boolean z, String str, String str2, int i) {
        List<String> roots = str.isEmpty() ? roots(z) : children(z, str);
        if (roots.remove(str2)) {
            roots.add(Math.max(0, Math.min(roots.size(), i)), str2);
            SQLiteDatabase writableDatabase = getWritableDatabase();
            writableDatabase.beginTransaction();
            try {
                int i2 = 1;
                for (String str3 : roots) {
                    ContentValues contentValues = new ContentValues();
                    int i3 = i2 + 1;
                    contentValues.put("position", Integer.valueOf(i2));
                    String[] strArr = new String[2];
                    strArr[0] = z ? "1" : "0";
                    strArr[1] = str3;
                    writableDatabase.update("categories", contentValues, "income=? AND name=?", strArr);
                    i2 = i3;
                }
                writableDatabase.setTransactionSuccessful();
            } finally {
                writableDatabase.endTransaction();
            }
        }
    }

    Map<String, String> moveCategoryUnder(boolean z, String str, String str2, String str3, String str4) {
        SQLiteDatabase writableDatabase = getWritableDatabase();
        writableDatabase.beginTransaction();
        try {
            if (!roots(z).contains(str2) || str.equals(str2) || str.startsWith(str2 + " › ")) {
                throw new IllegalArgumentException("이동할 대분류를 확인해주세요");
            }
            if (!categories(z).contains(str)) {
                throw new IllegalArgumentException("분류를 찾을 수 없습니다");
            }
            String str5 = str2 + " › " + CategoryNames.parse(str3).name;
            LinkedHashMap linkedHashMap = new LinkedHashMap();
            if (!str.contains(" › ")) {
                String[] strArr = {"name"};
                String[] strArr2 = new String[1];
                strArr2[0] = z ? "1" : "0";
                Cursor query = writableDatabase.query("categories", strArr, "income=?", strArr2, null, null, null);
                while (query.moveToNext()) {
                    try {
                        String string = query.getString(0);
                        if (string.startsWith(str + " › ")) {
                            linkedHashMap.put(string, str2 + " › " + string.substring(str.length() + 3));
                        }
                    } finally {
                    }
                }
                if (query != null) {
                    query.close();
                }
            }
            linkedHashMap.put(str, str5);
            applyCategoryMapping(writableDatabase, z, linkedHashMap);
            setCategoryIcon(z, str5, str4);
            writableDatabase.setTransactionSuccessful();
            return linkedHashMap;
        } finally {
            writableDatabase.endTransaction();
        }
    }

    Map<Long, String> notes(String str) {
        LinkedHashMap linkedHashMap = new LinkedHashMap();
        Cursor query = getReadableDatabase().query("notes", new String[]{"id", "body"}, "month=?", new String[]{str}, null, null, "id DESC");
        while (query.moveToNext()) {
            try {
                linkedHashMap.put(Long.valueOf(query.getLong(0)), query.getString(1));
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
        return linkedHashMap;
    }

    @Override // android.database.sqlite.SQLiteOpenHelper
    public void onCreate(SQLiteDatabase sQLiteDatabase) {
        sQLiteDatabase.execSQL("CREATE TABLE entries(id INTEGER PRIMARY KEY AUTOINCREMENT, amount INTEGER NOT NULL CHECK(amount>0), income INTEGER NOT NULL CHECK(income IN (0,1)), category TEXT NOT NULL, note TEXT NOT NULL, date TEXT NOT NULL, account TEXT NOT NULL DEFAULT '미지정', counterparty TEXT NOT NULL DEFAULT '')");
        createCategories(sQLiteDatabase);
        createPlanning(sQLiteDatabase);
        createEditorFields(sQLiteDatabase);
        createCategoryIcons(sQLiteDatabase);
        AssetStore.create(sQLiteDatabase);
        SettingsData.create(sQLiteDatabase);
        FavoriteStore.create(sQLiteDatabase);
        createAutoDebit(sQLiteDatabase);
        createRemark(sQLiteDatabase);
        NotificationInboxStore.create(sQLiteDatabase);
        AutoDebitStore.create(sQLiteDatabase);
        InstallmentStore.create(sQLiteDatabase);
        EntryOriginalStore.create(sQLiteDatabase);
    }

    @Override // android.database.sqlite.SQLiteOpenHelper
    public void onUpgrade(SQLiteDatabase sQLiteDatabase, int i, int i2) {
        if (i < 2) {
            sQLiteDatabase.execSQL("ALTER TABLE entries ADD COLUMN account TEXT NOT NULL DEFAULT '미지정'");
        }
        if (i < 3) {
            createCategories(sQLiteDatabase);
        }
        if (i < 4) {
            sQLiteDatabase.execSQL("ALTER TABLE entries ADD COLUMN counterparty TEXT NOT NULL DEFAULT ''");
        }
        if (i < 5) {
            createPlanning(sQLiteDatabase);
        }
        if (i < 6) {
            createEditorFields(sQLiteDatabase);
        }
        if (i < 7) {
            createCategoryIcons(sQLiteDatabase);
        }
        if (i < 8) {
            AssetStore.create(sQLiteDatabase);
        }
        if (i < 9) {
            SettingsData.create(sQLiteDatabase);
        }
        if (i < 10) {
            FavoriteStore.create(sQLiteDatabase);
        }
        if (i < 11) {
            createAutoDebit(sQLiteDatabase);
        }
        if (i < 12) {
            createRemark(sQLiteDatabase);
        }
        if (i < 13) {
            NotificationInboxStore.create(sQLiteDatabase);
        }
        if (i < 14) {
            AutoDebitStore.create(sQLiteDatabase);
        }
        if (i < 15) {
            InstallmentStore.create(sQLiteDatabase);
        }
        if (i < 16) {
            EntryOriginalStore.create(sQLiteDatabase);
            EntryOriginalStore.migrate(sQLiteDatabase);
        }
    }

    void renameCategory(boolean z, String str, String str2) {
        String categoryName = categoryName(str2);
        SQLiteDatabase writableDatabase = getWritableDatabase();
        writableDatabase.beginTransaction();
        try {
            ArrayList<String> arrayList = new ArrayList();
            String[] strArr = {"name"};
            String[] strArr2 = new String[1];
            strArr2[0] = z ? "1" : "0";
            Cursor query = writableDatabase.query("categories", strArr, "income=?", strArr2, null, null, null);
            while (query.moveToNext()) {
                try {
                    arrayList.add(query.getString(0));
                } finally {
                }
            }
            if (query != null) {
                query.close();
            }
            if (!arrayList.contains(str)) {
                throw new IllegalArgumentException("분류를 찾을 수 없습니다");
            }
            for (String str3 : arrayList) {
                if (str3.equals(str) || str3.startsWith(str + " › ")) {
                    String str4 = categoryName + str3.substring(str.length());
                    ContentValues contentValues = new ContentValues();
                    contentValues.put("name", str4);
                    try {
                        String[] strArr3 = new String[2];
                        strArr3[0] = z ? "1" : "0";
                        strArr3[1] = str3;
                        writableDatabase.update("categories", contentValues, "income=? AND name=?", strArr3);
                        SettingsData.rewriteTemplates(writableDatabase, "category", str3, str4, Boolean.valueOf(z));
                        ContentValues contentValues2 = new ContentValues();
                        contentValues2.put("category", str4);
                        String[] strArr4 = new String[2];
                        strArr4[0] = z ? "1" : "0";
                        strArr4[1] = str3;
                        writableDatabase.update("entries", contentValues2, "income=? AND category=?", strArr4);
                        if (!z) {
                            ContentValues contentValues3 = new ContentValues();
                            contentValues3.put("category", str4);
                            writableDatabase.update("budgets", contentValues3, "category=?", new String[]{str3});
                        }
                    } catch (SQLiteConstraintException unused) {
                        throw new IllegalArgumentException("같은 이름의 분류가 이미 있습니다");
                    }
                }
            }
            writableDatabase.setTransactionSuccessful();
        } finally {
            writableDatabase.endTransaction();
        }
    }

    List<String> roots(boolean z) {
        ArrayList arrayList = new ArrayList();
        for (String str : categories(z)) {
            if (!str.contains(" › ")) {
                arrayList.add(str);
            }
        }
        return arrayList;
    }

    long save(Entry entry) {
        if (entry.id > 0 && ((entry.income || entry.transfer) && InstallmentStore.linked(getReadableDatabase(), entry.id))) {
            throw new IllegalArgumentException("할부 내역은 지출로만 저장할 수 있습니다");
        }
        ContentValues contentValues = new ContentValues();
        contentValues.put("amount", Long.valueOf(entry.amount));
        contentValues.put("income", Integer.valueOf(entry.income ? 1 : 0));
        contentValues.put("category", entry.category);
        contentValues.put("note", entry.note);
        contentValues.put("date", entry.date.toString());
        contentValues.put("account", entry.account);
        contentValues.put("counterparty", entry.counterparty);
        contentValues.put("transfer", Integer.valueOf(entry.transfer ? 1 : 0));
        contentValues.put("to_account", entry.toAccount);
        contentValues.put("fee", Long.valueOf(entry.fee));
        contentValues.put("tags", entry.tags);
        contentValues.put("memo", entry.memo);
        contentValues.put("photo_uri", entry.photoUri);
        contentValues.put("entry_time", entry.time);
        contentValues.put("auto_debit", Integer.valueOf(entry.autoDebit ? 1 : 0));
        contentValues.put("remark", entry.remark);
        AssetStore.ensure(getWritableDatabase(), entry.account);
        if (entry.transfer) {
            AssetStore.ensure(getWritableDatabase(), entry.toAccount);
        }
        if (!entry.transfer) {
            insertCategory(getWritableDatabase(), entry.income, entry.category);
        }
        if (entry.id == 0) {
            return getWritableDatabase().insertOrThrow("entries", null, contentValues);
        }
        if (getWritableDatabase().update("entries", contentValues, "id=?", new String[]{Long.toString(entry.id)}) == 1) {
            return entry.id;
        }
        throw new IllegalStateException("내역을 찾을 수 없습니다");
    }

    void saveCategory(boolean z, String str, String str2, String str3) {
        SQLiteDatabase writableDatabase = getWritableDatabase();
        writableDatabase.beginTransaction();
        try {
            if (str == null) {
                addCategory(z, str2);
            } else if (!str.equals(str2)) {
                renameCategory(z, str, str2);
            }
            setCategoryIcon(z, str2, str3);
            writableDatabase.setTransactionSuccessful();
        } finally {
            writableDatabase.endTransaction();
        }
    }

    void saveNote(long j, String str, String str2) {
        String trim = str2.trim();
        if (trim.isEmpty() || trim.length() > 2000) {
            throw new IllegalArgumentException("메모는 1~2000자로 입력하세요");
        }
        ContentValues contentValues = new ContentValues();
        contentValues.put("month", str);
        contentValues.put("body", trim);
        if (j == 0) {
            getWritableDatabase().insertOrThrow("notes", null, contentValues);
        } else if (getWritableDatabase().update("notes", contentValues, "id=?", new String[]{Long.toString(j)}) != 1) {
            throw new IllegalArgumentException("메모를 찾을 수 없습니다");
        }
    }

    void setBudget(String str, String str2, long j) {
        if (j < 0 || j > 999999999999L) {
            throw new IllegalArgumentException("예산 금액을 확인해주세요");
        }
        if (j == 0) {
            getWritableDatabase().delete("budgets", "month=? AND category=?", new String[]{str, str2});
            return;
        }
        ContentValues contentValues = new ContentValues();
        contentValues.put("month", str);
        contentValues.put("category", str2);
        contentValues.put("amount", Long.valueOf(j));
        getWritableDatabase().replaceOrThrow("budgets", null, contentValues);
    }

    void setCategoryIcon(boolean z, String str, String str2) {
        ContentValues contentValues = new ContentValues();
        contentValues.put("icon", str2);
        SQLiteDatabase writableDatabase = getWritableDatabase();
        String[] strArr = new String[2];
        strArr[0] = z ? "1" : "0";
        strArr[1] = str;
        if (writableDatabase.update("categories", contentValues, "income=? AND name=?", strArr) != 1) {
            throw new IllegalArgumentException("분류를 찾을 수 없습니다");
        }
    }
}
