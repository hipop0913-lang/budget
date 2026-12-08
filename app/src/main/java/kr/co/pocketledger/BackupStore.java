package kr.co.pocketledger;

import android.app.Activity;
import android.content.ContentValues;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/* loaded from: classes.dex */
final class BackupStore {
    static final String[] TABLES = {"asset_groups", "assets", "categories", "entries", "budgets", "notes", "recurring", "favorites", "auto_debit_plans", "auto_debit_links", "installments", "installment_entries", "entry_originals", "entry_original_links"};

    BackupStore() {
    }

    private static void apply(SharedPreferences sharedPreferences, JSONObject jSONObject) throws JSONException {
        if (jSONObject == null) {
            return;
        }
        SharedPreferences.Editor edit = sharedPreferences.edit();
        Iterator<String> keys = jSONObject.keys();
        while (keys.hasNext()) {
            String next = keys.next();
            if (!next.startsWith("notification_") && !next.startsWith("lock_") && !next.equals("reminder") && !next.equals("quick_input")) {
                Object obj = jSONObject.get(next);
                if (obj instanceof Boolean) {
                    edit.putBoolean(next, ((Boolean) obj).booleanValue());
                } else if (obj instanceof Integer) {
                    edit.putInt(next, ((Integer) obj).intValue());
                } else if (obj instanceof Long) {
                    edit.putLong(next, ((Long) obj).longValue());
                } else if (obj instanceof Number) {
                    edit.putFloat(next, ((Number) obj).floatValue());
                } else if (obj instanceof JSONArray) {
                    HashSet hashSet = new HashSet();
                    int i = 0;
                    while (true) {
                        JSONArray jSONArray = (JSONArray) obj;
                        if (i >= jSONArray.length()) {
                            break;
                        }
                        hashSet.add(jSONArray.getString(i));
                        i++;
                    }
                    edit.putStringSet(next, hashSet);
                } else if (obj instanceof String) {
                    edit.putString(next, (String) obj);
                }
            }
        }
        edit.apply();
    }

    private static boolean autoDebit(JSONObject jSONObject) throws JSONException {
        if (!jSONObject.has("auto_debit")) {
            return false;
        }
        Object obj = jSONObject.get("auto_debit");
        if (obj instanceof Number) {
            Number number = (Number) obj;
            if (number.doubleValue() == 0.0d || number.doubleValue() == 1.0d) {
                return number.intValue() == 1;
            }
        }
        throw new IllegalArgumentException("자동이체 여부 형식을 확인해주세요");
    }

    static String export(Activity activity, LedgerDb ledgerDb) throws JSONException {
        JSONObject put = new JSONObject().put("format", "pocket-ledger").put("version", 4).put("created", ZonedDateTime.now(ZoneId.of("Asia/Seoul")).toString());
        JSONObject jSONObject = new JSONObject();
        for (String str : TABLES) {
            JSONArray jSONArray = new JSONArray();
            Cursor query = ledgerDb.getReadableDatabase().query(str, null, null, null, null, null, null);
            while (query.moveToNext()) {
                try {
                    JSONObject jSONObject2 = new JSONObject();
                    for (int i = 0; i < query.getColumnCount(); i++) {
                        jSONObject2.put(query.getColumnName(i), query.isNull(i) ? JSONObject.NULL : query.getType(i) == 1 ? Long.valueOf(query.getLong(i)) : query.getString(i));
                    }
                    jSONArray.put(jSONObject2);
                } finally {
                }
            }
            if (query != null) {
                query.close();
            }
            jSONObject.put(str, jSONArray);
        }
        put.put("tables", jSONObject);
        put.put("settings", preferences(AppSettings.prefs(activity)));
        put.put("ui", preferences(activity.getPreferences(0)));
        return put.toString();
    }

    private static JSONObject preferences(SharedPreferences sharedPreferences) throws JSONException {
        JSONObject jSONObject = new JSONObject();
        for (Map.Entry<String, ?> entry : sharedPreferences.getAll().entrySet()) {
            if (!entry.getKey().startsWith("notification_") && !entry.getKey().startsWith("lock_") && !entry.getKey().equals("reminder") && !entry.getKey().equals("quick_input")) {
                Object value = entry.getValue();
                String key = entry.getKey();
                if (value instanceof Set) {
                    value = new JSONArray((Collection) value);
                }
                jSONObject.put(key, value);
            }
        }
        return jSONObject;
    }

    static String read(InputStream inputStream) throws IOException {
        ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
        byte[] bArr = new byte[8192];
        while (true) {
            int read = inputStream.read(bArr);
            if (read == -1) {
                return byteArrayOutputStream.toString(StandardCharsets.UTF_8.name());
            }
            if (byteArrayOutputStream.size() + read > 16777216) {
                throw new IOException("백업 파일은 최대 16MB까지 지원합니다");
            }
            byteArrayOutputStream.write(bArr, 0, read);
        }
    }

    static void restore(Activity activity, LedgerDb ledgerDb, String str) throws JSONException {
        JSONObject jSONObject;
        String str2;
        int i;
        JSONObject jSONObject2 = new JSONObject(str);
        if (jSONObject2.optString("format").equals("pocket-ledger")) {
            char c = 2;
            if (jSONObject2.optInt("version") == 1 || jSONObject2.optInt("version") == 2 || jSONObject2.optInt("version") == 3 || jSONObject2.optInt("version") == 4) {
                JSONObject jSONObject3 = jSONObject2.getJSONObject("tables");
                if (!jSONObject3.has("favorites")) {
                    jSONObject3.put("favorites", new JSONArray());
                }
                if (jSONObject2.optInt("version") == 1 && !jSONObject3.has("auto_debit_plans")) {
                    jSONObject3.put("auto_debit_plans", new JSONArray());
                }
                String str3 = "auto_debit_links";
                if (jSONObject2.optInt("version") == 1 && !jSONObject3.has("auto_debit_links")) {
                    jSONObject3.put("auto_debit_links", new JSONArray());
                }
                if (jSONObject2.optInt("version") < 3) {
                    if (!jSONObject3.has("installments")) {
                        jSONObject3.put("installments", new JSONArray());
                    }
                    if (!jSONObject3.has("installment_entries")) {
                        jSONObject3.put("installment_entries", new JSONArray());
                    }
                }
                if (jSONObject2.optInt("version") < 4) {
                    if (!jSONObject3.has("entry_originals")) {
                        jSONObject3.put("entry_originals", new JSONArray());
                    }
                    if (!jSONObject3.has("entry_original_links")) {
                        jSONObject3.put("entry_original_links", new JSONArray());
                    }
                }
                String[] strArr = TABLES;
                int length = strArr.length;
                int i2 = 0;
                while (i2 < length) {
                    char c2 = c;
                    if (!(jSONObject3.get(strArr[i2]) instanceof JSONArray)) {
                        throw new IllegalArgumentException("백업에 필요한 항목이 없습니다");
                    }
                    i2++;
                    c = c2;
                }
                char c3 = c;
                String str4 = "settings";
                validatePreferences(jSONObject2.optJSONObject("settings"));
                String str5 = "ui";
                validatePreferences(jSONObject2.optJSONObject("ui"));
                HashSet hashSet = new HashSet();
                JSONArray jSONArray = jSONObject3.getJSONArray("asset_groups");
                boolean z = false;
                for (int i3 = 0; i3 < jSONArray.length(); i3++) {
                    JSONObject jSONObject4 = jSONArray.getJSONObject(i3);
                    hashSet.add(jSONObject4.getString("name"));
                    if (jSONObject4.getInt("archived") == 0) {
                        z = true;
                    }
                }
                if (!z || hashSet.isEmpty()) {
                    throw new IllegalArgumentException("자산 그룹이 없습니다");
                }
                JSONArray jSONArray2 = jSONObject3.getJSONArray("assets");
                int i4 = 0;
                while (i4 < jSONArray2.length()) {
                    JSONObject jSONObject5 = jSONArray2.getJSONObject(i4);
                    int i5 = i4;
                    if (!hashSet.contains(jSONObject5.getString("group_name")) || jSONObject5.getLong("opening_balance") < -999999999999L || jSONObject5.getLong("opening_balance") > 999999999999L) {
                        throw new IllegalArgumentException("자산 정보를 확인해주세요");
                    }
                    i4 = i5 + 1;
                }
                JSONArray jSONArray3 = jSONObject3.getJSONArray("entries");
                int i6 = 0;
                while (true) {
                    String str6 = str5;
                    if (i6 >= jSONArray3.length()) {
                        JSONObject jSONObject6 = jSONObject2;
                        String str7 = str4;
                        String str8 = str3;
                        JSONArray jSONArray4 = jSONObject3.getJSONArray("recurring");
                        int i7 = 0;
                        while (i7 < jSONArray4.length()) {
                            JSONObject jSONObject7 = jSONArray4.getJSONObject(i7);
                            JSONArray jSONArray5 = jSONArray4;
                            SettingsData.decode(new JSONObject(jSONObject7.getString("template")), LocalDate.parse(jSONObject7.getString("next_date")));
                            String[] strArr2 = new String[3];
                            strArr2[0] = "매일";
                            strArr2[1] = "매주";
                            strArr2[c3] = "매월";
                            if (!Arrays.asList(strArr2).contains(jSONObject7.getString("frequency"))) {
                                throw new IllegalArgumentException("반복 주기를 확인해주세요");
                            }
                            i7++;
                            jSONArray4 = jSONArray5;
                        }
                        JSONArray jSONArray6 = jSONObject3.getJSONArray("favorites");
                        for (int i8 = 0; i8 < jSONArray6.length(); i8++) {
                            JSONObject jSONObject8 = jSONArray6.getJSONObject(i8);
                            FavoriteStore.name(jSONObject8.getString("name"));
                            SettingsData.decode(new JSONObject(jSONObject8.getString("template")), LocalDate.now());
                        }
                        InstallmentStore.validateBackup(jSONObject3.getJSONArray("installments"), jSONObject3.getJSONArray("installment_entries"), jSONArray3);
                        EntryOriginalStore.validateBackup(jSONObject3.getJSONArray("entry_originals"), jSONObject3.getJSONArray("entry_original_links"), jSONArray3);
                        HashSet hashSet2 = new HashSet();
                        for (int i9 = 0; i9 < jSONArray2.length(); i9++) {
                            hashSet2.add(Long.valueOf(jSONArray2.getJSONObject(i9).getLong("id")));
                        }
                        AutoDebitStore.validateBackup(jSONObject3.getJSONArray("auto_debit_plans"), jSONObject3.getJSONArray(str8), hashSet2);
                        SQLiteDatabase writableDatabase = ledgerDb.getWritableDatabase();
                        writableDatabase.beginTransaction();
                        try {
                            for (String str9 : TABLES) {
                                writableDatabase.delete(str9, null, null);
                                HashSet hashSet3 = new HashSet();
                                Cursor rawQuery = writableDatabase.rawQuery("PRAGMA table_info(" + str9 + ")", null);
                                while (rawQuery.moveToNext()) {
                                    try {
                                        hashSet3.add(rawQuery.getString(1));
                                    } finally {
                                    }
                                }
                                if (rawQuery != null) {
                                    rawQuery.close();
                                }
                                JSONArray jSONArray7 = jSONObject3.getJSONArray(str9);
                                for (int i10 = 0; i10 < jSONArray7.length(); i10++) {
                                    JSONObject jSONObject9 = jSONArray7.getJSONObject(i10);
                                    ContentValues contentValues = new ContentValues();
                                    Iterator<String> keys = jSONObject9.keys();
                                    while (keys.hasNext()) {
                                        String next = keys.next();
                                        if (!hashSet3.contains(next)) {
                                            throw new IllegalArgumentException("지원하지 않는 백업 항목입니다");
                                        }
                                        Object obj = jSONObject9.get(next);
                                        if (obj == JSONObject.NULL) {
                                            contentValues.putNull(next);
                                        } else if (obj instanceof Number) {
                                            contentValues.put(next, Long.valueOf(((Number) obj).longValue()));
                                        } else {
                                            if (!(obj instanceof String)) {
                                                throw new IllegalArgumentException("백업 값의 형식이 올바르지 않습니다");
                                            }
                                            contentValues.put(next, (String) obj);
                                        }
                                    }
                                    writableDatabase.insertOrThrow(str9, null, contentValues);
                                }
                            }
                            writableDatabase.delete("notification_inbox", null, null);
                            writableDatabase.delete("notification_seen", null, null);
                            writableDatabase.setTransactionSuccessful();
                            writableDatabase.endTransaction();
                            apply(AppSettings.prefs(activity), jSONObject6.optJSONObject(str7));
                            apply(activity.getPreferences(0), jSONObject6.optJSONObject(str6));
                            // 알림 수집 설정(notification_*)은 기기 전용이라 백업에 들어가지 않는다.
                            // 예전에는 복원할 때 수집을 꺼버려서 사용자가 모르는 사이 수집이 멈췄다.
                            // 이제 켜짐/꺼짐 상태는 그대로 두고 시작 시각만 새로 기록한다.
                            AppSettings.prefs(activity).edit().putLong("notification_enabled_at", System.currentTimeMillis()).apply();
                            NotificationCollection.changed(activity);
                            return;
                        } catch (Throwable th) {
                            writableDatabase.endTransaction();
                            throw th;
                        }
                    }
                    JSONObject jSONObject10 = jSONArray3.getJSONObject(i6);
                    int i11 = i6;
                    if (jSONObject10.getInt("income") != 0) {
                        jSONObject = jSONObject2;
                        str2 = str4;
                        i = 1;
                        if (jSONObject10.getInt("income") != 1) {
                            break;
                        }
                    } else {
                        jSONObject = jSONObject2;
                        str2 = str4;
                        i = 1;
                    }
                    String str10 = str3;
                    if (jSONObject10.getInt("transfer") != 0 && jSONObject10.getInt("transfer") != i) {
                        break;
                    }
                    new Entry(jSONObject10.getLong("id"), jSONObject10.getLong("amount"), jSONObject10.getInt("income") == 1, jSONObject10.getString("category"), jSONObject10.getString("note"), LocalDate.parse(jSONObject10.getString("date")), jSONObject10.getString("account"), jSONObject10.getString("counterparty"), jSONObject10.getInt("transfer") == 1, jSONObject10.getString("to_account"), jSONObject10.getLong("fee"), jSONObject10.getString("tags"), jSONObject10.getString("memo"), jSONObject10.getString("photo_uri"), jSONObject10.optString("entry_time"), autoDebit(jSONObject10), SettingsData.remark(jSONObject10));
                    i6 = i11 + 1;
                    str5 = str6;
                    jSONObject2 = jSONObject;
                    str4 = str2;
                    str3 = str10;
                }
                throw new IllegalArgumentException("내역 형식이 올바르지 않습니다");
            }
        }
        throw new IllegalArgumentException("차곡 가계부 백업 파일이 아닙니다");
    }

    private static void validatePreferences(JSONObject jSONObject) throws JSONException {
        if (jSONObject == null) {
            return;
        }
        Iterator<String> keys = jSONObject.keys();
        int i = 1;
        int i2 = 6;
        HashSet hashSet = new HashSet(Arrays.asList("transfer_fee", "carry", "show_memo", "autocomplete", "memo_button", "widget_balance", "assetGroups", "subcategories"));
        HashSet hashSet2 = new HashSet(Arrays.asList("month_start", "week_start", "payment_day", "reminder_hour", "reminder_minute", "first_tab"));
        while (keys.hasNext()) {
            String next = keys.next();
            if (!next.startsWith("notification_")) {
                Object obj = jSONObject.get(next);
                if (hashSet.contains(next) && !(obj instanceof Boolean)) {
                    throw new IllegalArgumentException("설정 형식이 올바르지 않습니다");
                }
                if (hashSet2.contains(next)) {
                    if (!(obj instanceof Integer)) {
                        throw new IllegalArgumentException("설정 숫자를 확인해주세요");
                    }
                    int intValue = ((Integer) obj).intValue();
                    if (!next.equals("first_tab")) {
                        if (next.equals("week_start")) {
                            i = i2;
                        } else {
                            i = next.equals("reminder_hour") ? 23 : next.equals("reminder_minute") ? 59 : 31;
                        }
                    }
                    if (intValue < ((next.equals("month_start") || next.equals("payment_day")) ? 1 : 0) || intValue > i) {
                        throw new IllegalArgumentException("설정 범위를 확인해주세요");
                    }
                }
                if (!hashSet.contains(next) && !hashSet2.contains(next) && !next.equals("tags") && !(obj instanceof String)) {
                    throw new IllegalArgumentException("설정 형식이 올바르지 않습니다");
                }
                if (next.equals("tags") && !(obj instanceof JSONArray)) {
                    throw new IllegalArgumentException("태그 형식이 올바르지 않습니다");
                }
                if (!(obj instanceof String) && !(obj instanceof Boolean) && !(obj instanceof Number) && !(obj instanceof JSONArray)) {
                    throw new IllegalArgumentException("설정 형식이 올바르지 않습니다");
                }
                i = 1;
                i2 = 6;
            }
        }
    }
}
