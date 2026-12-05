package kr.co.pocketledger;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Locale;

/* loaded from: classes.dex */
public final class FinanceWidget extends AppWidgetProvider {
    static void update(Context context) {
        AppWidgetManager appWidgetManager = AppWidgetManager.getInstance(context);
        new FinanceWidget().onUpdate(context, appWidgetManager, appWidgetManager.getAppWidgetIds(new ComponentName(context, (Class<?>) FinanceWidget.class)));
    }

    @Override // android.appwidget.AppWidgetProvider
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] iArr) {
        String str;
        for (int i : iArr) {
            RemoteViews remoteViews = new RemoteViews(context.getPackageName(), R.layout.ledger_widget);
            if (AppLock.enabled(context)) {
                str = "앱을 열어 확인하세요";
            } else {
                LedgerDb ledgerDb = new LedgerDb(context);
                ArrayList arrayList = new ArrayList();
                YearMonth period = AppSettings.period(context, LocalDate.now());
                for (Entry entry : AppSettings.report(context, ledgerDb, ledgerDb.all())) {
                    if (AppSettings.period(context, entry.date).equals(period)) {
                        arrayList.add(entry);
                    }
                }
                Summary summary = Summary.total(arrayList);
                str = (AppSettings.on(context, "widget_balance", true) ? new StringBuilder("이번 달 합계  ").append(NumberFormat.getIntegerInstance(Locale.KOREA).format(summary.balance())) : new StringBuilder("수입 ").append(summary.income).append("원 · 지출 ").append(summary.expense)).append("원").toString();
                ledgerDb.close();
            }
            remoteViews.setTextViewText(R.id.widget_amount, str);
            remoteViews.setOnClickPendingIntent(R.id.widget_root, PendingIntent.getActivity(context, i, new Intent(context, (Class<?>) MainActivity.class), 201326592));
            appWidgetManager.updateAppWidget(i, remoteViews);
        }
    }
}
