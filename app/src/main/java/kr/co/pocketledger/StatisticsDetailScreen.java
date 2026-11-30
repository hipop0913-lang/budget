package kr.co.pocketledger;

import android.app.Activity;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.text.TextUtils;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.ToLongFunction;

/* loaded from: classes.dex */
final class StatisticsDetailScreen extends LedgerScreen {
    private final LedgerDb db;
    private LocalDate end;
    private final boolean income;
    private final boolean leaf;
    private boolean leaving;
    private final String path;
    private final int range;
    private LocalDate start;

    private final class Trend extends View {
        private final String[] axis;
        private final int graphColor;
        private long max;
        private final String[] months;
        private final Paint paint;
        private final long[] values;

        Trend() {
            super(StatisticsDetailScreen.this.activity);
            this.paint = new Paint(1);
            this.values = new long[8];
            this.months = new String[8];
            this.axis = new String[3];
            this.max = 1L;
            this.graphColor = StatisticsDetailScreen.this.accent();
            YearMonth of = StatisticsDetailScreen.this.range == 2 ? YearMonth.of(StatisticsDetailScreen.this.start.getYear(), 12) : YearMonth.from(StatisticsDetailScreen.this.range == 1 ? StatisticsDetailScreen.this.end.minusDays(1L) : StatisticsDetailScreen.this.start);
            for (Entry entry : StatisticsDetailScreen.this.db.all()) {
                if (StatisticsDetailScreen.matches(entry, StatisticsDetailScreen.this.income, StatisticsDetailScreen.this.path, StatisticsDetailScreen.this.leaf)) {
                    long between = ChronoUnit.MONTHS.between(of.minusMonths(7L), AppSettings.period(StatisticsDetailScreen.this.activity, entry.date));
                    if (between >= 0 && between < 8) {
                        long[] jArr = this.values;
                        int i = (int) between;
                        jArr[i] = jArr[i] + StatisticsDetailScreen.value(entry, StatisticsDetailScreen.this.income);
                    }
                }
            }
            for (long j : this.values) {
                this.max = Math.max(this.max, j);
            }
            for (int i2 = 0; i2 < 8; i2++) {
                this.months[i2] = of.minusMonths(7 - i2).getMonthValue() + "월";
            }
            for (int i3 = 0; i3 < 3; i3++) {
                String[] strArr = this.axis;
                long j2 = this.max;
                long j3 = i3;
                strArr[i3] = (j2 * j3) / 2 >= 10000 ? String.format(Locale.KOREA, "%.1f만", Double.valueOf(((this.max * j3) / 2) / 10000.0d)) : Long.toString((j2 * j3) / 2);
            }
            this.paint.setTextSize(StatisticsDetailScreen.this.dp(10));
        }

        @Override // android.view.View
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float dp = StatisticsDetailScreen.this.dp(42);
            float width = getWidth() - StatisticsDetailScreen.this.dp(20);
            float dp2 = StatisticsDetailScreen.this.dp(18);
            float height = getHeight() - StatisticsDetailScreen.this.dp(30);
            this.paint.setStrokeWidth(StatisticsDetailScreen.this.dp(1));
            int i = 0;
            int i2 = 0;
            while (i2 < 3) {
                float f = height - (((height - dp2) * i2) / 2.0f);
                this.paint.setColor(StatisticsDetailScreen.this.colors.line);
                canvas.drawLine(dp, f, width, f, this.paint);
                this.paint.setColor(StatisticsDetailScreen.this.colors.muted);
                canvas.drawText(this.axis[i2], StatisticsDetailScreen.this.dp(2), f, this.paint);
                i2++;
                dp = dp;
                width = width;
            }
            float f2 = dp;
            float f3 = width;
            float f4 = 0.0f;
            float f5 = 0.0f;
            while (i < 8) {
                float f6 = (((f3 - f2) * i) / 7.0f) + f2;
                float f7 = height - dp2;
                float f8 = dp2;
                float f9 = f2;
                float f10 = height - (f7 * ((float) (this.values[i] / this.max)));
                this.paint.setColor(this.graphColor);
                this.paint.setStrokeWidth(StatisticsDetailScreen.this.dp(2));
                if (i > 0) {
                    canvas.drawLine(f4, f5, f6, f10, this.paint);
                }
                canvas.drawCircle(f6, f10, StatisticsDetailScreen.this.dp(3), this.paint);
                this.paint.setColor(StatisticsDetailScreen.this.colors.muted);
                canvas.drawText(this.months[i], f6 - StatisticsDetailScreen.this.dp(7), StatisticsDetailScreen.this.dp(20) + height, this.paint);
                i++;
                f4 = f6;
                f5 = f10;
                f2 = f9;
                dp2 = f8;
            }
        }
    }

    StatisticsDetailScreen(Activity activity, LedgerDb ledgerDb, boolean z, String str, boolean z2, int i, LocalDate localDate, LocalDate localDate2) {
        super(activity);
        this.db = ledgerDb;
        this.income = z;
        this.path = str;
        this.leaf = z2;
        this.range = i;
        this.start = localDate;
        this.end = localDate2;
        draw();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public int accent() {
        return TransactionColors.color(this.activity, this.income ? 1 : 0);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void back() {
        if (this.leaving) {
            return;
        }
        this.leaving = true;
        this.root.animate().translationX(this.root.getWidth()).setDuration(180L).withEndAction(new Runnable() { // from class: kr.co.pocketledger.StatisticsDetailScreen$$ExternalSyntheticLambda3
            @Override // java.lang.Runnable
            public final void run() {
                StatisticsDetailScreen.this.dismiss();
            }
        }).start();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void draw() {
        String displayCategory;
        StringBuilder append;
        String str;
        StringBuilder append2;
        if (this.leaving) {
            return;
        }
        this.root.removeAllViews();
        if (this.leaf && this.path.contains(" › ")) {
            String str2 = this.path;
            displayCategory = str2.substring(str2.lastIndexOf(" › ") + 3);
        } else {
            displayCategory = this.db.displayCategory(this.income, this.path);
        }
        LinearLayout linearLayout = toolbar(displayCategory, new Runnable() { // from class: kr.co.pocketledger.StatisticsDetailScreen$$ExternalSyntheticLambda8
            @Override // java.lang.Runnable
            public final void run() {
                StatisticsDetailScreen.this.back();
            }
        });
        ((TextView) linearLayout.getChildAt(1)).setSingleLine(true);
        ((TextView) linearLayout.getChildAt(1)).setEllipsize(TextUtils.TruncateAt.END);
        Button button = button("‹", new Runnable() { // from class: kr.co.pocketledger.StatisticsDetailScreen$$ExternalSyntheticLambda9
            @Override // java.lang.Runnable
            public final void run() {
                StatisticsDetailScreen.this.lambda$draw$2();
            }
        });
        button.setContentDescription("통계 상세 이전 기간");
        linearLayout.addView(button, new LinearLayout.LayoutParams(dp(32), dp(42)));
        int i = this.range;
        if (i == 1) {
            append2 = new StringBuilder().append(this.start).append(" ~ ").append(this.end.minusDays(1L));
        } else {
            if (i == 2) {
                append = new StringBuilder().append(this.start.getYear());
                str = "년";
            } else {
                append = new StringBuilder().append(YearMonth.from(this.start).getYear()).append("년 ").append(YearMonth.from(this.start).getMonthValue());
                str = "월";
            }
            append2 = append.append(str);
        }
        TextView text = text(append2.toString(), 12, this.colors.ink);
        text.setGravity(17);
        text.setSingleLine(true);
        text.setEllipsize(TextUtils.TruncateAt.END);
        linearLayout.addView(text, new LinearLayout.LayoutParams(dp(114), dp(42)));
        Button button2 = button("›", new Runnable() { // from class: kr.co.pocketledger.StatisticsDetailScreen$$ExternalSyntheticLambda10
            @Override // java.lang.Runnable
            public final void run() {
                StatisticsDetailScreen.this.lambda$draw$3();
            }
        });
        button2.setContentDescription("통계 상세 다음 기간");
        linearLayout.addView(button2, new LinearLayout.LayoutParams(dp(32), dp(42)));
        ScrollView scrollView = new ScrollView(this.activity);
        scrollView.setContentDescription("통계 분류 상세");
        LinearLayout col = col();
        scrollView.addView(col);
        this.root.addView(scrollView, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        List<Entry> records = records();
        Iterator<Entry> it = records.iterator();
        long j = 0;
        while (it.hasNext()) {
            j += value(it.next(), this.income);
        }
        TextView text2 = text((this.income ? "수입액" : "지출액") + "\n" + won(j), 22, this.colors.ink);
        text2.setPadding(dp(16), dp(20), dp(16), dp(16));
        col.addView(text2);
        LinearLayout summary = summary("전체", j, j);
        summary.setBackgroundColor((accent() & 16777215) | 855638016);
        col.addView(summary);
        if (!this.leaf) {
            TreeMap treeMap = new TreeMap();
            for (Entry entry : records) {
                treeMap.merge(this.income ? entry.category : entry.expenseCategory(), Long.valueOf(value(entry, this.income)), new BiFunction() { // from class: kr.co.pocketledger.StatisticsDetailScreen$$ExternalSyntheticLambda11
                    @Override // java.util.function.BiFunction
                    public final Object apply(Object obj, Object obj2) {
                        long sum;
                        sum = Long.sum(((Long) obj).longValue(), ((Long) obj2).longValue());
                        return Long.valueOf(sum);
                    }
                });
            }
            ArrayList<Map.Entry> arrayList = new ArrayList(treeMap.entrySet());
            arrayList.sort(new Comparator() { // from class: kr.co.pocketledger.StatisticsDetailScreen$$ExternalSyntheticLambda12
                @Override // java.util.Comparator
                public final int compare(Object obj, Object obj2) {
                    int compare;
                    compare = Long.compare(((Long) ((Map.Entry) obj2).getValue()).longValue(), ((Long) ((Map.Entry) obj).getValue()).longValue());
                    return compare;
                }
            });
            for (final Map.Entry entry2 : arrayList) {
                String substring = ((String) entry2.getKey()).equals(this.path) ? "미분류" : ((String) entry2.getKey()).substring(this.path.length() + 3);
                long j2 = j;
                LinearLayout summary2 = summary(substring, ((Long) entry2.getValue()).longValue(), j2);
                summary2.setContentDescription("통계 소분류 " + substring);
                summary2.setOnClickListener(new View.OnClickListener() { // from class: kr.co.pocketledger.StatisticsDetailScreen$$ExternalSyntheticLambda1
                    @Override // android.view.View.OnClickListener
                    public final void onClick(View view) {
                        StatisticsDetailScreen.this.lambda$draw$5(entry2, view);
                    }
                });
                col.addView(summary2);
                divider(col);
                j = j2;
            }
        }
        Trend trend = new Trend();
        trend.setContentDescription("최근 8개월 " + this.path + " 월별 추이");
        col.addView(trend, new LinearLayout.LayoutParams(-1, dp(190)));
        if (records.isEmpty()) {
            TextView text3 = text("선택한 기간의 내역이 없습니다", 14, this.colors.muted);
            text3.setPadding(dp(20), dp(24), dp(20), dp(24));
            col.addView(text3);
        }
        LocalDate localDate = null;
        for (final Entry entry3 : records) {
            if (!entry3.date.equals(localDate)) {
                localDate = entry3.date;
                TextView text4 = text(String.format(Locale.KOREA, "%02d  %s", Integer.valueOf(localDate.getDayOfMonth()), localDate.getDayOfWeek().getDisplayName(TextStyle.FULL, Locale.KOREA)), 16, this.colors.ink);
                text4.setPadding(dp(16), dp(16), dp(16), dp(8));
                col.addView(text4);
                divider(col);
            }
            LinearLayout row = row();
            row.setPadding(dp(16), dp(12), dp(16), dp(12));
            LinearLayout col2 = col();
            col2.addView(text(entry3.contentDisplay(), 15, this.colors.ink));
            if (!entry3.partyDisplay().isEmpty() && !entry3.note.isEmpty()) {
                col2.addView(text(entry3.partyDisplay(), 12, this.colors.muted));
            }
            if (!entry3.memo.isEmpty()) {
                col2.addView(text(entry3.memo, 12, this.colors.muted));
            }
            row.addView(col2, new LinearLayout.LayoutParams(0, -2, 1.0f));
            row.addView(text(won(value(entry3, this.income)), 14, accent()));
            row.setContentDescription("통계 내역 " + entry3.id);
            row.setOnClickListener(new View.OnClickListener() { // from class: kr.co.pocketledger.StatisticsDetailScreen$$ExternalSyntheticLambda2
                @Override // android.view.View.OnClickListener
                public final void onClick(View view) {
                    StatisticsDetailScreen.this.lambda$draw$6(entry3, view);
                }
            });
            col.addView(row);
            divider(col);
        }
        tabs();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$draw$2() {
        move(-1);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$draw$3() {
        move(1);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$draw$5(Map.Entry entry, View view) {
        new StatisticsDetailScreen(this.activity, this.db, this.income, (String) entry.getKey(), true, this.range, this.start, this.end).show();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$draw$6(Entry entry, View view) {
        if (this.activity instanceof MainActivity) {
            ((MainActivity) this.activity).reviewStatisticsEntry(entry, new Runnable() { // from class: kr.co.pocketledger.StatisticsDetailScreen$$ExternalSyntheticLambda0
                @Override // java.lang.Runnable
                public final void run() {
                    StatisticsDetailScreen.this.draw();
                }
            });
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$show$8() {
        this.root.setTranslationX(this.root.getWidth());
        this.root.animate().translationX(0.0f).setDuration(210L).start();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$tabs$7(int i) {
        LedgerScreen.closeAll(this.activity);
        if (this.activity instanceof MainActivity) {
            ((MainActivity) this.activity).lambda$render$17(i);
        }
    }

    static boolean matches(Entry entry, boolean z, String str, boolean z2) {
        String expenseCategory = z ? entry.category : entry.expenseCategory();
        if (value(entry, z) <= 0) {
            return false;
        }
        if (expenseCategory.equals(str)) {
            return true;
        }
        return !z2 && expenseCategory.startsWith(new StringBuilder().append(str).append(" › ").toString());
    }

    private void move(int i) {
        LocalDate start;
        int i2 = this.range;
        if (i2 == 1) {
            long j = i;
            this.start = this.start.plusWeeks(j);
            start = this.end.plusWeeks(j);
        } else if (i2 == 2) {
            long j2 = i;
            this.start = this.start.plusYears(j2);
            start = this.end.plusYears(j2);
        } else {
            YearMonth plusMonths = YearMonth.from(this.start).plusMonths(i);
            this.start = AppSettings.start(this.activity, plusMonths);
            start = AppSettings.start(this.activity, plusMonths.plusMonths(1L));
        }
        this.end = start;
        draw();
    }

    private List<Entry> records() {
        ArrayList arrayList = new ArrayList();
        for (Entry entry : this.db.all()) {
            if (matches(entry, this.income, this.path, this.leaf) && !entry.date.isBefore(this.start) && entry.date.isBefore(this.end)) {
                arrayList.add(entry);
            }
        }
        arrayList.sort(Comparator.comparing(new Function() { // from class: kr.co.pocketledger.StatisticsDetailScreen$$ExternalSyntheticLambda6
            @Override // java.util.function.Function
            public final Object apply(Object obj) {
                LocalDate localDate;
                localDate = ((Entry) obj).date;
                return localDate;
            }
        }).reversed().thenComparing(Comparator.comparingLong(new ToLongFunction() { // from class: kr.co.pocketledger.StatisticsDetailScreen$$ExternalSyntheticLambda7
            @Override // java.util.function.ToLongFunction
            public final long applyAsLong(Object obj) {
                long j;
                j = ((Entry) obj).id;
                return j;
            }
        }).reversed()));
        return arrayList;
    }

    private LinearLayout summary(String str, long j, long j2) {
        LinearLayout row = row();
        row.setPadding(dp(16), dp(12), dp(16), dp(12));
        row.addView(text(str, 14, this.colors.ink), new LinearLayout.LayoutParams(0, -2, 1.0f));
        row.addView(text(String.format(Locale.KOREA, "%.1f%%", Double.valueOf(j2 == 0 ? 0.0d : (j * 100.0d) / j2)), 12, this.colors.muted));
        TextView text = text(won(j), 14, this.colors.ink);
        text.setGravity(8388613);
        row.addView(text, new LinearLayout.LayoutParams(dp(120), -2));
        return row;
    }

    private void tabs() {
        LinearLayout row = row();
        String[] strArr = {"가계부", "통계", "자산", "더보기"};
        int[] iArr = {R.drawable.ic_records, R.drawable.ic_statistics, R.drawable.ic_coins, R.drawable.ic_more};
        for (int i_ = 0; i_ < 4; i_++) {
            final int i = i_;
            Button button = button(strArr[i], new Runnable() { // from class: kr.co.pocketledger.StatisticsDetailScreen$$ExternalSyntheticLambda5
                @Override // java.lang.Runnable
                public final void run() {
                    StatisticsDetailScreen.this.lambda$tabs$7(i);
                }
            });
            UiPalette uiPalette = this.colors;
            int i2 = i == 1 ? uiPalette.navSelected : uiPalette.navMuted;
            button.setTextSize(11.0f);
            button.setTextColor(i2);
            Drawable mutate = this.activity.getDrawable(iArr[i]).mutate();
            mutate.setTint(i2);
            mutate.setBounds(0, 0, dp(21), dp(21));
            button.setCompoundDrawables(null, mutate, null, null);
            button.setCompoundDrawablePadding(dp(3));
            row.addView(button, new LinearLayout.LayoutParams(0, dp(51), 1.0f));
        }
        divider(this.root);
        this.root.addView(row);
    }

    static long value(Entry entry, boolean z) {
        if (!z) {
            return entry.expenseAmount();
        }
        if (entry.transfer || !entry.income) {
            return 0L;
        }
        return entry.amount;
    }

    private String won(long j) {
        return NumberFormat.getIntegerInstance(Locale.KOREA).format(j) + "원";
    }

    @Override // android.app.Dialog
    public void onBackPressed() {
        back();
    }

    @Override // kr.co.pocketledger.LedgerScreen, android.app.Dialog, android.view.Window.Callback
    public void onWindowFocusChanged(boolean z) {
        super.onWindowFocusChanged(z);
        if (!z || this.leaving) {
            return;
        }
        draw();
    }

    @Override // android.app.Dialog
    public void show() {
        super.show();
        this.root.post(new Runnable() { // from class: kr.co.pocketledger.StatisticsDetailScreen$$ExternalSyntheticLambda4
            @Override // java.lang.Runnable
            public final void run() {
                StatisticsDetailScreen.this.lambda$show$8();
            }
        });
    }
}
