package kr.co.pocketledger;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

/* loaded from: classes.dex */
final class AppSettings {
    AppSettings() {
    }

    static int number(Context context, String str, int i) {
        return prefs(context).getInt(str, i);
    }

    static boolean on(Context context, String str, boolean z) {
        return prefs(context).getBoolean(str, z);
    }

    static YearMonth period(Context context, LocalDate localDate) {
        YearMonth from = YearMonth.from(localDate);
        return localDate.isBefore(start(context, from)) ? from.minusMonths(1L) : from;
    }

    static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("ledger_settings", 0);
    }

    static List<Entry> report(Context context, LedgerDb ledgerDb, List<Entry> list) {
        Asset find;
        Context context2 = context;
        ArrayList arrayList = new ArrayList();
        for (Entry entry : list) {
            LocalDate localDate = entry.date;
            if (!entry.transfer && !entry.income && value(context2, "card_posting", "use").equals("payment") && (find = ledgerDb.assets().find(entry.account)) != null) {
                if (SettingsData.isCard(ledgerDb, find.group)) {
                    YearMonth plusMonths = YearMonth.from(entry.date).plusMonths(1L);
                    localDate = plusMonths.atDay(Math.min(number(context2, "payment_day", 25), plusMonths.lengthOfMonth()));
                }
            }
            arrayList.add(new Entry(entry.id, entry.amount, entry.income, entry.category, entry.note, localDate, entry.account, entry.counterparty, entry.transfer, entry.toAccount, (!entry.transfer || on(context2, "transfer_fee", true)) ? entry.fee : 0L, entry.tags, entry.memo, entry.photoUri, entry.time, entry.autoDebit, entry.remark));
            context2 = context;
        }
        return arrayList;
    }

    static LocalDate start(Context context, YearMonth yearMonth) {
        return yearMonth.atDay(Math.min(number(context, "month_start", 1), yearMonth.lengthOfMonth()));
    }

    static String value(Context context, String str, String str2) {
        return prefs(context).getString(str, str2);
    }

    static String version(Context context) {
        try {
            return context.getPackageManager().getPackageInfo(context.getPackageName(), 0).versionName;
        } catch (Exception unused) {
            return "2.8";
        }
    }

    static LocalDate week(Context context, LocalDate localDate) {
        return localDate.minusDays((((localDate.getDayOfWeek().getValue() % 7) - number(context, "week_start", 0)) + 7) % 7);
    }

    static Context wrap(Context context) {
        Configuration configuration = new Configuration(context.getResources().getConfiguration());
        String value = value(context, "style", "system");
        if (!value.equals("system")) {
            configuration.uiMode = (value.equals("dark") ? 32 : 16) | (configuration.uiMode & (-49));
        }
        return context.createConfigurationContext(configuration);
    }
}
