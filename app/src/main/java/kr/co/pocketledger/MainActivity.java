package kr.co.pocketledger;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.database.SQLException;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.TextUtils;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import android.webkit.MimeTypeMap;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.DatePicker;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.SpinnerAdapter;
import android.widget.TextView;
import android.widget.Toast;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.text.NumberFormat;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.chrono.ChronoLocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;
import kr.co.pocketledger.AssetManager;
import kr.co.pocketledger.CategoryManager;
import kr.co.pocketledger.EntryEditorDialog;
import kr.co.pocketledger.EntryImport;
import kr.co.pocketledger.EntryOriginalStore;
import kr.co.pocketledger.FavoriteStore;
import kr.co.pocketledger.FinancialNotificationParser;
import kr.co.pocketledger.InstallmentStore;
import kr.co.pocketledger.NotificationInboxStore;
import kr.co.pocketledger.TabSwipeLayout;

/* loaded from: classes.dex */
public class MainActivity extends androidx.activity.ComponentActivity {
    private int ACCENT;
    private int BG;
    private int BLUE;
    private int INK;
    private int LINE;
    private int MUTED;
    private int RED;
    private int SURFACE;
    private EntryEditorDialog activeEditor;
    private BulkEntrySelection bulk;
    private UiPalette colors;
    private LedgerDb db;
    private TextView notificationBadge;
    private Button notificationShortcut;
    private LinearLayout page;
    private long pendingSavedEntryId;
    private ScrollView recordScroll;
    private boolean registerBulkRows;
    private boolean restoringEditor;
    private boolean resumed;
    private int savedEntryColor;
    private View savedEntryRow;
    private StartupAnimation startup;
    private View startupMaskedRoot;
    private final Runnable notificationUpdates = new Runnable() { // from class: kr.co.pocketledger.MainActivity$$ExternalSyntheticLambda57
        @Override // java.lang.Runnable
        public final void run() {
            MainActivity.this.refreshNotificationBadge();
        }
    };
    private final SavedEntryFeedback savedFeedback = new SavedEntryFeedback();
    private YearMonth month = YearMonth.now();
    private LocalDate selected = LocalDate.now();
    private int screen = 0;
    private int mode = 0;
    private int expandedMonth = 0;
    private int statsRange = 0;
    private boolean incomeStats = false;
    private boolean weeklyCalendar = false;
    private String query = "";
    private String accountFilter = "";
    private Map<Long, InstallmentStore.Info> installmentRows = Collections.emptyMap();
    private String pendingReceipt = "";
    private String pendingReceiptExport = "";

    /* JADX INFO: Access modifiers changed from: private */
    interface CategoryChanged {
        void changed(boolean z, String str, String str2);
    }

    private void accounts(List<Entry> list) {
        Iterator<Asset> it;
        long j;
        List<Entry> all = this.db.all();
        List<Asset> list2 = this.db.assets().list(false);
        Iterator<Asset> it2 = list2.iterator();
        long j2 = 0;
        while (it2.hasNext()) {
            j2 += it2.next().balance(all);
        }
        LinearLayout sheet = sheet();
        sheet.setPadding(dp(16), dp(12), dp(16), dp(12));
        LinearLayout row = row();
        boolean z = true;
        weighted(row, text("자산", 20, this.INK, true));
        row.addView(button("자산설정", new Runnable() { // from class: kr.co.pocketledger.MainActivity$$ExternalSyntheticLambda9
            @Override // java.lang.Runnable
            public final void run() {
                MainActivity.this.manageAssets();
            }
        }));
        sheet.addView(row);
        sheet.addView(text(won(j2), 26, this.INK, false));
        sheet.addView(text("기초 금액과 입력한 내역을 반영한 금액입니다.", 12, this.MUTED, false));
        Iterator<Asset> it3 = list2.iterator();
        while (it3.hasNext()) {
            final Asset next = it3.next();
            int i = 0;
            long j3 = 0;
            long j4 = 0;
            for (Entry entry : list) {
                if (entry.account.equals(next.name)) {
                    i++;
                    if (entry.transfer || !entry.income) {
                        if (entry.transfer) {
                            it = it3;
                            j = entry.amount + entry.fee;
                        } else {
                            it = it3;
                            j = entry.amount;
                        }
                        j4 += j;
                        if (entry.transfer && entry.toAccount.equals(next.name)) {
                            i++;
                            j3 += entry.amount;
                        }
                        it3 = it;
                    } else {
                        j3 += entry.amount;
                    }
                }
                it = it3;
                if (entry.transfer) {
                    i++;
                    j3 += entry.amount;
                }
                it3 = it;
            }
            LinearLayout card = card();
            LinearLayout row2 = row();
            weighted(row2, text(next.name, 17, this.INK, z));
            row2.addView(text(won(next.balance(all)), 17, this.INK, false));
            card.addView(row2);
            card.addView(text(next.group + " · 이번 달 " + i + "건", 12, this.MUTED, false));
            LinearLayout row3 = row();
            totalCell(row3, "수입", j3, this.BLUE);
            totalCell(row3, "지출", j4, this.RED);
            card.addView(row3);
            card.setContentDescription(next.name + " 내역 보기");
            card.setFocusable(true);
            card.setOnClickListener(new View.OnClickListener() { // from class: kr.co.pocketledger.MainActivity$$ExternalSyntheticLambda10
                @Override // android.view.View.OnClickListener
                public final void onClick(View view) {
                    MainActivity.this.lambda$accounts$38(next, view);
                }
            });
            z = true;
            it3 = it3;
        }
        if (list2.isEmpty()) {
            empty("표시할 자산이 없습니다", "자산설정에서 자산을 추가하거나 표시해주세요.");
        }
    }

    private boolean barStatistics() {
        return AppSettings.value(this, "stats_chart", "pie").equals("bar");
    }

    /* JADX INFO: Access modifiers changed from: private */
    /* renamed from: budgetEditor, reason: merged with bridge method [inline-methods] */
    public void lambda$budgets$40(YearMonth yearMonth) {
        budgetEditor(yearMonth, "");
    }

    private void budgetEditor(final YearMonth yearMonth, String str) {
        LinearLayout column = column();
        column.setPadding(dp(24), 0, dp(24), 0);
        final Spinner spinner = new Spinner(this);
        final ArrayList<String> arrayList = new ArrayList();
        arrayList.add("");
        arrayList.addAll(this.db.categories(false));
        if (!str.isEmpty() && !arrayList.contains(str)) {
            arrayList.add(str);
        }
        ArrayList arrayList2 = new ArrayList();
        for (String str2 : arrayList) {
            arrayList2.add(str2.isEmpty() ? "전체예산" : this.db.displayCategory(false, str2));
        }
        spinner.setAdapter((SpinnerAdapter) new ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, arrayList2));
        spinner.setContentDescription("예산 분류");
        column.addView(spinner);
        final EditText editText = new EditText(this);
        editText.setHint("예산 금액 (0원은 해제)");
        editText.setContentDescription("예산 금액");
        editText.setInputType(2);
        MoneyInput.attach(editText, false);
        column.addView(editText);
        spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() { // from class: kr.co.pocketledger.MainActivity.2
            @Override // android.widget.AdapterView.OnItemSelectedListener
            public void onItemSelected(AdapterView<?> adapterView, View view, int i, long j) {
                Long l = MainActivity.this.db.budgets(yearMonth.toString()).get(arrayList.get(i));
                editText.setText(l == null ? "" : Long.toString(l.longValue()));
            }

            @Override // android.widget.AdapterView.OnItemSelectedListener
            public void onNothingSelected(AdapterView<?> adapterView) {
            }
        });
        spinner.setSelection(Math.max(0, arrayList.indexOf(str)));
        final AlertDialog create = new AlertDialog.Builder(this).setTitle(yearMonth + " 예산 설정").setView(column).setNegativeButton("취소", (DialogInterface.OnClickListener) null).setPositiveButton("저장", (DialogInterface.OnClickListener) null).create();
        create.setOnShowListener(new DialogInterface.OnShowListener() { // from class: kr.co.pocketledger.MainActivity$$ExternalSyntheticLambda11
            @Override // android.content.DialogInterface.OnShowListener
            public final void onShow(DialogInterface dialogInterface) {
                MainActivity.this.lambda$budgetEditor$43(create, yearMonth, arrayList, spinner, editText, dialogInterface);
            }
        });
        create.show();
    }

    private void budgets(List<Entry> list) {
        final YearMonth yearMonth = this.month;
        LinearLayout sheet = sheet();
        LinearLayout row = row();
        int i = 16;
        boolean z = false;
        row.setPadding(dp(16), dp(8), dp(16), 0);
        weighted(row, text("예산", 20, this.INK, true));
        row.addView(button("예산설정 ›", new Runnable() { // from class: kr.co.pocketledger.MainActivity$$ExternalSyntheticLambda20
            @Override // java.lang.Runnable
            public final void run() {
                MainActivity.this.lambda$budgets$40(yearMonth);
            }
        }));
        sheet.addView(row);
        Map<String, Long> budgets = this.db.budgets(yearMonth.toString());
        if (budgets.isEmpty()) {
            empty("예산을 설정해보세요", "전체 예산이나 분류별 예산을 입력하면 사용액과 남은 금액을 확인할 수 있어요.");
            return;
        }
        for (Map.Entry<String, Long> entry : budgets.entrySet()) {
            long j = 0;
            for (Entry entry2 : list) {
                if (entry.getKey().isEmpty() || entry.getKey().equals(entry2.expenseCategory()) || entry2.expenseCategory().startsWith(entry.getKey() + " › ")) {
                    j += entry2.expenseAmount();
                }
            }
            LinearLayout sheet2 = sheet();
            sheet2.setPadding(dp(i), dp(12), dp(i), dp(12));
            LinearLayout row2 = row();
            weighted(row2, text(entry.getKey().isEmpty() ? "전체예산" : this.db.displayCategory(z, entry.getKey()), 14, this.MUTED, z));
            double d = j;
            row2.addView(text(Math.round((100.0d * d) / entry.getValue().longValue()) + "%", 14, this.INK, z));
            sheet2.addView(row2);
            ProgressBar progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
            progressBar.setMax(1000);
            progressBar.setProgress((int) Math.min(1000.0d, (d * 1000.0d) / entry.getValue().longValue()));
            progressBar.setProgressTintList(ColorStateList.valueOf(j > entry.getValue().longValue() ? this.RED : this.BLUE));
            sheet2.addView(progressBar, new LinearLayout.LayoutParams(-1, dp(18)));
            LinearLayout row3 = row();
            weighted(row3, text(won(entry.getValue().longValue()), 14, this.INK, false));
            weighted(row3, text(won(j), 14, j > entry.getValue().longValue() ? this.RED : this.BLUE, false));
            weighted(row3, text((j > entry.getValue().longValue() ? "초과 " : "남음 ") + won(Math.abs(entry.getValue().longValue() - j)), 13, this.INK, false));
            sheet2.addView(row3);
            final String key = entry.getKey();
            sheet2.setContentDescription((key.isEmpty() ? "전체" : key) + " 예산 수정");
            sheet2.setFocusable(true);
            sheet2.setOnClickListener(new View.OnClickListener() { // from class: kr.co.pocketledger.MainActivity$$ExternalSyntheticLambda21
                @Override // android.view.View.OnClickListener
                public final void onClick(View view) {
                    MainActivity.this.lambda$budgets$41(yearMonth, key, view);
                }
            });
            z = false;
            i = 16;
        }
    }

    private Button button(String str, final Runnable runnable) {
        Button button = new Button(this);
        button.setText(str);
        button.setAllCaps(false);
        button.setTextSize(14.0f);
        button.setTextColor(this.INK);
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setMinHeight(dp(48));
        button.setPadding(dp(8), dp(4), dp(8), dp(4));
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(405812283), shape(0, 8), null));
        button.setOnClickListener(new View.OnClickListener() { // from class: kr.co.pocketledger.MainActivity$$ExternalSyntheticLambda5
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                runnable.run();
            }
        });
        return button;
    }

    private void calendar(List<Entry> list) {
        int i = 0;
        LinearLayout sheet = sheet();
        sheet.setPadding(dp(10), dp(10), dp(10), dp(8));
        LinearLayout row = row();
        row.setPadding(dp(6), 0, 0, dp(6));
        weighted(row, text(this.weeklyCalendar ? "이번 주" : this.month.getMonthValue() + "월 달력", 13, this.colors.listMuted, true));
        LinearLayout toggle = row();
        toggle.setBackground(shape(this.colors.panel, 14));
        toggle.setPadding(dp(3), dp(3), dp(3), dp(3));
        String[] scope = {"월", "주"};
        for (int t = 0; t < 2; t++) {
            final boolean weekly = t == 1;
            boolean on = weekly == this.weeklyCalendar;
            Button b = button(scope[t], new Runnable() {
                @Override
                public void run() {
                    if (weekly) {
                        MainActivity.this.lambda$calendar$26();
                    } else {
                        MainActivity.this.lambda$calendar$27();
                    }
                }
            });
            b.setMinHeight(0);
            b.setMinimumHeight(0);
            b.setTextSize(12.0f);
            b.setTypeface(null, on ? 1 : 0);
            b.setTextColor(on ? (((getResources().getConfiguration().uiMode & 48) == 32) ? 0xFF0B0C0F : 0xFFFFFFFF) : this.colors.listMuted);
            b.setBackground(on ? shape(this.ACCENT, 11) : null);
            b.setContentDescription((weekly ? "주간" : "월간") + " 달력" + (on ? ", 선택됨" : ""));
            toggle.addView(b, new LinearLayout.LayoutParams(dp(40), dp(28)));
        }
        row.addView(toggle);
        sheet.addView(row);
        LinearLayout row2 = row();
        int i2 = 7;
        int i3 = 6;
        String[] strArr = {"일", "월", "화", "수", "목", "금", "토"};
        for (int i4 = 0; i4 < 7; i4++) {
            TextView text = text(strArr[(AppSettings.number(this, "week_start", 0) + i4) % 7], 12, (AppSettings.number(this, "week_start", 0) + i4) % 7 == 0 ? this.RED : (AppSettings.number(this, "week_start", 0) + i4) % 7 == 6 ? this.BLUE : this.MUTED, true);
            text.setGravity(17);
            weighted(row2, text);
        }
        sheet.addView(row2);
        HashMap hashMap = new HashMap();
        for (Entry entry : list) {
            long[] jArr = (long[]) hashMap.computeIfAbsent(entry.date, new Function() { // from class: kr.co.pocketledger.MainActivity$$ExternalSyntheticLambda35
                @Override // java.util.function.Function
                public final Object apply(Object obj) {
                    return MainActivity.lambda$calendar$28((LocalDate) obj);
                }
            });
            char c = (entry.transfer || !entry.income) ? (char) 1 : (char) 0;
            int i5 = i3;
            jArr[c] = jArr[c] + (entry.transfer ? entry.fee : entry.amount);
            i3 = i5;
        }
        int i6 = i3;
        LocalDate start = AppSettings.start(this, this.month);
        ChronoLocalDate start2 = AppSettings.start(this, this.month.plusMonths(1L));
        int number = AppSettings.number(this, "week_start", 0);
        int value = (((start.getDayOfWeek().getValue() % 7) - number) + 7) % 7;
        int between = this.weeklyCalendar ? 1 : ((((int) ChronoUnit.DAYS.between(start, start2)) + value) + 6) / 7;
        int i7 = 0;
        while (i7 < between) {
            LinearLayout row3 = row();
            int i8 = i;
            while (i8 < i2) {
                int i9 = ((i7 * 7) + i8) - value;
                LinearLayout column = column();
                int i10 = i2;
                column.setGravity(48);
                int i11 = number;
                int i12 = value;
                column.setPadding(dp(1), dp(5), dp(1), dp(2));
                column.setGravity(1);
                row3.addView(column, new LinearLayout.LayoutParams(0, dp(this.weeklyCalendar ? 96 : 60), 1.0f));
                final LocalDate plusDays = this.weeklyCalendar ? weekStart(this.selected).plusDays(i8) : start.plusDays(i9);
                int i13 = (i8 + i11) % 7;
                TextView text2 = text(Integer.toString(plusDays.getDayOfMonth()), 13, i13 == 0 ? this.colors.sunday : i13 == i6 ? this.colors.saturday : this.INK, true);
                text2.setGravity(17);
                text2.setPadding(0, 0, 0, 0);
                text2.setIncludeFontPadding(false);
                if (plusDays.isBefore(start) || !plusDays.isBefore(start2)) {
                    column.setAlpha(0.4f);
                }
                if (plusDays.equals(this.selected)) {
                    text2.setTextColor(((getResources().getConfiguration().uiMode & 48) == 32) ? 0xFF0B0C0F : 0xFFFFFFFF);
                    text2.setBackground(shape(this.ACCENT, 11));
                    column.setBackground(shape(this.colors.info, 10));
                }
                column.addView(text2, new LinearLayout.LayoutParams(dp(22), dp(22)));
                column.addView(new View(this), new LinearLayout.LayoutParams(-1, dp(3)));
                long[] jArr2 = (long[]) hashMap.get(plusDays);
                if (jArr2 != null) {
                    long j = jArr2[0];
                    if (j > 0) {
                        calendarAmount(column, j, this.BLUE, "+");
                    }
                    long j2 = jArr2[1];
                    if (j2 > 0) {
                        calendarAmount(column, j2, this.colors.listMuted, "-");
                    }
                }
                column.setContentDescription(plusDays + " 내역 보기");
                column.setFocusable(true);
                column.setOnClickListener(new View.OnClickListener() { // from class: kr.co.pocketledger.MainActivity$$ExternalSyntheticLambda36
                    @Override // android.view.View.OnClickListener
                    public final void onClick(View view) {
                        MainActivity.this.lambda$calendar$29(plusDays, view);
                    }
                });
                i8++;
                i2 = i10;
                number = i11;
                value = i12;
                i6 = 6;
            }
            View weekLine = new View(this);
            weekLine.setBackgroundColor(this.LINE);
            sheet.addView(weekLine, new LinearLayout.LayoutParams(-1, dp(1)));
            sheet.addView(row3);
            i7++;
            i = 0;
            i6 = 6;
        }
        TextView hint = text("날짜를 누르면 아래에 그날 내역 · 큰 금액은 만·억 단위", 11, this.MUTED, false);
        hint.setPadding(dp(6), dp(6), 0, 0);
        sheet.addView(hint);
        daily(list, this.selected);
    }

    private void calendarAmount(LinearLayout linearLayout, long j, int i) {
        calendarAmount(linearLayout, j, i, "");
    }

    private void calendarAmount(LinearLayout linearLayout, long j, int i, String sign) {
        String number;
        if (j >= 1000000) {
            long j2 = j < 100000000 ? 10000L : 100000000L;
            number = MainActivity$$ExternalSyntheticBackportWithForwarding0.m(BigDecimal.valueOf(j).divide(BigDecimal.valueOf(j2), 1, RoundingMode.DOWN)).toPlainString() + (j2 == 10000 ? "만" : "억");
        } else {
            number = number(j);
        }
        TextView text = text(sign + number, 10, i, sign.equals("+"));
        text.setGravity(17);
        text.setPadding(0, 0, 0, 0);
        text.setSingleLine();
        text.setIncludeFontPadding(false);
        text.setAutoSizeTextTypeUniformWithConfiguration(6, 10, 1, 2);
        linearLayout.addView(text, new LinearLayout.LayoutParams(-1, dp(14)));
    }

    private LinearLayout card() {
        LinearLayout column = column();
        column.setPadding(dp(16), dp(12), dp(16), dp(12));
        column.setBackground(shape(this.SURFACE, 12));
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.setMargins(dp(16), dp(8), dp(16), dp(8));
        this.page.addView(column, layoutParams);
        return column;
    }

    private void changeMonth(long j) {
        YearMonth plusMonths = this.month.plusMonths(j);
        this.month = plusMonths;
        this.selected = plusMonths.atDay(Math.min(this.selected.getDayOfMonth(), this.month.lengthOfMonth()));
        render();
    }

    private Button chip(String str, boolean z, Runnable runnable) {
        Button button = button(str, runnable);
        button.setTextColor(z ? this.ACCENT : this.MUTED);
        button.setTypeface(null, z ? 1 : 0);
        button.setBackground(new RippleDrawable(ColorStateList.valueOf((this.ACCENT & 16777215) | 402653184), shape(z ? this.colors.panel : 0, 8), null));
        return button;
    }

    private LinearLayout column() {
        LinearLayout linearLayout = new LinearLayout(this);
        linearLayout.setOrientation(1);
        return linearLayout;
    }

    private void daily(List<Entry> list, LocalDate localDate) {
        TreeMap treeMap = new TreeMap(Collections.reverseOrder());
        for (Entry entry : list) {
            if (localDate == null || localDate.equals(entry.date)) {
                ((List) treeMap.computeIfAbsent(entry.date, new Function() { // from class: kr.co.pocketledger.MainActivity$$ExternalSyntheticLambda60
                    @Override // java.util.function.Function
                    public final Object apply(Object obj) {
                        return MainActivity.lambda$daily$19((LocalDate) obj);
                    }
                })).add(entry);
            }
        }
        if (treeMap.isEmpty()) {
            if (this.mode != 0 || (this.query.isEmpty() && this.accountFilter.isEmpty())) {
                empty("아직 기록이 없어요", localDate == null ? "아래 기록 버튼으로 첫 내역을 남겨보세요." : "선택한 날짜에 기록을 추가해보세요.");
                return;
            } else {
                empty("조건에 맞는 기록이 없어요", "필터나 검색어를 변경해보세요.");
                return;
            }
        }
        if (!AppSettings.value(this, "time", "off").equals("off")) {
            for (List list2 : (java.util.Collection<List>) treeMap.values()) {
                Comparator comparing = Comparator.comparing(new Function() { // from class: kr.co.pocketledger.MainActivity$$ExternalSyntheticLambda61
                    @Override // java.util.function.Function
                    public final Object apply(Object obj) {
                        String str;
                        str = ((Entry) obj).time;
                        return str;
                    }
                });
                if (AppSettings.value(this, "time", "off").equals("desc")) {
                    comparing = comparing.reversed();
                }
                list2.sort(comparing);
            }
        }
        for (Map.Entry entry2 : (java.util.Set<Map.Entry>) treeMap.entrySet()) {
            LinearLayout sheet = sheet();
            LinearLayout row = row();
            row.setPadding(dp(18), dp(8), dp(18), 0);
            LocalDate localDate2 = (LocalDate) entry2.getKey();
            long j = 0;
            long j2 = 0;
            for (Entry entry3 : (List<Entry>) entry2.getValue()) {
                if (entry3.transfer || !entry3.income) {
                    j2 += entry3.expenseAmount();
                } else {
                    j += entry3.amount;
                }
            }
            DayOfWeek dow = localDate2.getDayOfWeek();
            TextView dayText = text(localDate2.format(DateTimeFormatter.ofPattern("M.d")), 13, this.INK, true);
            row.addView(dayText);
            TextView dowText = text(" " + localDate2.format(DateTimeFormatter.ofPattern("E", Locale.KOREAN)), 13, dow == DayOfWeek.SUNDAY ? this.colors.sunday : dow == DayOfWeek.SATURDAY ? this.colors.saturday : this.colors.listMuted, false);
            row.addView(dowText);
            row.addView(new View(this), new LinearLayout.LayoutParams(0, dp(1), 1.0f));
            long net = j - j2;
            TextView netText = text((net > 0 ? "+" : net < 0 ? "-" : "") + won(Math.abs(net)), 13, this.colors.listMuted, false);
            netText.setGravity(8388613);
            netText.setContentDescription(localDate2.getDayOfMonth() + "일 수입 " + won(j) + ", 지출 " + won(j2));
            row.addView(netText);
            sheet.addView(row, new LinearLayout.LayoutParams(-1, dp(32)));
            Iterator it = ((List) entry2.getValue()).iterator();
            while (it.hasNext()) {
                transaction(sheet, (Entry) it.next());
            }
        }
    }

    private void divider(LinearLayout linearLayout) {
        View view = new View(this);
        view.setBackgroundColor(this.LINE);
        linearLayout.addView(view, new LinearLayout.LayoutParams(-1, dp(1)));
    }

    private int dp(int i) {
        return Math.round(i * getResources().getDisplayMetrics().density);
    }

    private void editor(Entry entry) {
        editor(entry, newEntryDate());
    }

    private void editor(Entry entry, LocalDate localDate) {
        Entry entry2 = entry;
        if (entry != null) {
            for (Entry entry3 : this.db.all()) {
                if (entry3.id == entry.id) {
                    entry2 = entry3;
                    break;
                }
            }
        }
        EntryEditorDialog entryEditorDialog = new EntryEditorDialog(this, this.db, entry2, localDate, new EntryEditorDialog.Host() { // from class: kr.co.pocketledger.MainActivity.3
            @Override // kr.co.pocketledger.EntryEditorDialog.Host
            public void photo() {
                MainActivity.this.receiptPicker();
            }

            @Override // kr.co.pocketledger.EntryEditorDialog.Host
            public void saved(LocalDate localDate2) {
                MainActivity.this.pendingSavedEntryId = 0L;
                MainActivity mainActivity = MainActivity.this;
                mainActivity.month = AppSettings.period(mainActivity, localDate2);
                MainActivity.this.selected = localDate2;
                MainActivity.this.render();
                FinanceWidget.update(MainActivity.this);
            }

            @Override // kr.co.pocketledger.EntryEditorDialog.Host
            public void saved(LocalDate localDate2, long j) {
                MainActivity.this.followSavedEntry(j);
            }

            @Override // kr.co.pocketledger.EntryEditorDialog.Host
            public void voice() {
                try {
                    MainActivity.this.startActivityForResult(new Intent("android.speech.action.RECOGNIZE_SPEECH").putExtra("android.speech.extra.LANGUAGE_MODEL", "free_form").putExtra("android.speech.extra.LANGUAGE", "ko-KR"), 503);
                } catch (ActivityNotFoundException unused) {
                    Toast.makeText(MainActivity.this, "이 기기에서 음성 입력을 지원하지 않습니다", 1).show();
                }
            }
        });
        this.activeEditor = entryEditorDialog;
        entryEditorDialog.setOnDismissListener(new DialogInterface.OnDismissListener() { // from class: kr.co.pocketledger.MainActivity$$ExternalSyntheticLambda13
            @Override // android.content.DialogInterface.OnDismissListener
            public final void onDismiss(DialogInterface dialogInterface) {
                MainActivity.this.lambda$editor$54(dialogInterface);
            }
        });
        this.activeEditor.show();
    }

    private void empty(String str, String str2) {
        LinearLayout column = column();
        column.setGravity(1);
        column.setPadding(dp(28), dp(96), dp(28), dp(40));
        ImageView imageView = new ImageView(this);
        imageView.setImageResource(R.drawable.ic_records);
        imageView.setImageTintList(ColorStateList.valueOf(-3157545));
        column.addView(imageView, new LinearLayout.LayoutParams(dp(48), dp(48)));
        TextView text = text(str, 16, this.MUTED, false);
        text.setGravity(17);
        column.addView(text);
        TextView text2 = text(str2, 12, this.MUTED, false);
        text2.setGravity(17);
        column.addView(text2);
        this.page.addView(column);
    }

    private void finishStartupProtection() {
        AppLock.enforce(this);
        View view = this.startupMaskedRoot;
        if (view != null) {
            view.setVisibility(0);
            this.startupMaskedRoot = null;
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void followSavedEntry(long j) {
        Entry entry;
        Iterator<Entry> it = this.db.all().iterator();
        while (true) {
            if (!it.hasNext()) {
                entry = null;
                break;
            } else {
                entry = it.next();
                if (entry.id == j) {
                    break;
                }
            }
        }
        if (entry == null) {
            return;
        }
        Entry entry2 = AppSettings.report(this, this.db, Collections.singletonList(entry)).get(0);
        this.pendingSavedEntryId = j;
        LocalDate localDate = entry2.date;
        this.selected = localDate;
        this.month = AppSettings.period(this, localDate);
        this.screen = 0;
        if (this.mode != 1) {
            this.mode = 0;
        }
        this.query = "";
        this.accountFilter = "";
        this.bulk.clear();
        render();
        FinanceWidget.update(this);
    }

    private int generalMuted() {
        return (getResources().getConfiguration().uiMode & 48) == 32 ? this.colors.listMuted : this.colors.muted;
    }

    private Button iconButton(int i, Runnable runnable) {
        Button button = button("", runnable);
        Drawable drawable = getDrawable(i);
        drawable.setTint(this.INK);
        drawable.setBounds(0, 0, dp(22), dp(22));
        button.setCompoundDrawables(drawable, null, null, null);
        button.setPadding(dp(9), 0, dp(9), 0);
        return button;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$accounts$38(Asset asset, View view) {
        this.accountFilter = asset.name;
        this.query = "";
        this.screen = 0;
        this.mode = 0;
        render();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$budgetEditor$42(YearMonth yearMonth, List list, Spinner spinner, EditText editText, AlertDialog alertDialog, View view) {
        String str;
        try {
            this.db.setBudget(yearMonth.toString(), (String) list.get(spinner.getSelectedItemPosition()), MoneyInput.number(editText.getText()));
            alertDialog.dismiss();
            render();
        } catch (SQLException unused) {
            str = "예산을 저장하지 못했습니다";
            editText.setError(str);
        } catch (IllegalArgumentException unused2) {
            str = "0~999,999,999,999원 사이의 정수로 입력하세요";
            editText.setError(str);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$budgetEditor$43(final AlertDialog alertDialog, final YearMonth yearMonth, final List list, final Spinner spinner, final EditText editText, DialogInterface dialogInterface) {
        alertDialog.getButton(-1).setOnClickListener(new View.OnClickListener() { // from class: kr.co.pocketledger.MainActivity$$ExternalSyntheticLambda30
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                MainActivity.this.lambda$budgetEditor$42(yearMonth, list, spinner, editText, alertDialog, view);
            }
        });
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$budgets$41(YearMonth yearMonth, String str, View view) {
        budgetEditor(yearMonth, str);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$calendar$26() {
        this.weeklyCalendar = true;
        render();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$calendar$27() {
        this.weeklyCalendar = false;
        render();
    }

    static /* synthetic */ long[] lambda$calendar$28(LocalDate localDate) {
        return new long[2];
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$calendar$29(LocalDate localDate, View view) {
        this.selected = localDate;
        this.month = AppSettings.period(this, localDate);
        render();
    }

    static /* synthetic */ List lambda$daily$19(LocalDate localDate) {
        return new ArrayList();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$editor$54(DialogInterface dialogInterface) {
        if (isDestroyed() || isFinishing()) {
            return;
        }
        revealSavedEntry();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$manageAssets$39(String str, String str2) {
        if (str != null && this.accountFilter.equals(str)) {
            this.accountFilter = str2;
        }
        render();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$manageCategories$53(CategoryChanged categoryChanged, boolean z, String str, String str2) {
        if (categoryChanged != null) {
            categoryChanged.changed(z, str, str2);
        }
        render();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$noteEditor$46(long j, YearMonth yearMonth, EditText editText, AlertDialog alertDialog, View view) {
        String message;
        try {
            this.db.saveNote(j, yearMonth.toString(), editText.getText().toString());
            alertDialog.dismiss();
            render();
        } catch (SQLException unused) {
            message = "메모를 저장하지 못했습니다";
            editText.setError(message);
        } catch (IllegalArgumentException e) {
            message = e.getMessage();
            editText.setError(message);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$noteEditor$47(long j, AlertDialog alertDialog, DialogInterface dialogInterface, int i) {
        this.db.deleteNote(j);
        alertDialog.dismiss();
        render();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$noteEditor$48(final long j, final AlertDialog alertDialog, View view) {
        new AlertDialog.Builder(this).setTitle("메모를 삭제할까요?").setNegativeButton("취소", (DialogInterface.OnClickListener) null).setPositiveButton("삭제", new DialogInterface.OnClickListener() { // from class: kr.co.pocketledger.MainActivity$$ExternalSyntheticLambda55
            @Override // android.content.DialogInterface.OnClickListener
            public final void onClick(DialogInterface dialogInterface, int i) {
                MainActivity.this.lambda$noteEditor$47(j, alertDialog, dialogInterface, i);
            }
        }).show();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$noteEditor$49(final AlertDialog alertDialog, final long j, final YearMonth yearMonth, final EditText editText, DialogInterface dialogInterface) {
        alertDialog.getButton(-1).setOnClickListener(new View.OnClickListener() { // from class: kr.co.pocketledger.MainActivity$$ExternalSyntheticLambda14
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                MainActivity.this.lambda$noteEditor$46(j, yearMonth, editText, alertDialog, view);
            }
        });
        if (j > 0) {
            alertDialog.getButton(-3).setOnClickListener(new View.OnClickListener() { // from class: kr.co.pocketledger.MainActivity$$ExternalSyntheticLambda15
                @Override // android.view.View.OnClickListener
                public final void onClick(View view) {
                    MainActivity.this.lambda$noteEditor$48(j, alertDialog, view);
                }
            });
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$notes$44(YearMonth yearMonth) {
        noteEditor(yearMonth, 0L, "");
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$notes$45(YearMonth yearMonth, Map.Entry entry, View view) {
        noteEditor(yearMonth, ((Long) entry.getKey()).longValue(), (String) entry.getValue());
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$notificationShortcut$51() {
        NotificationInboxScreen.show(this, this.db);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreate$0() {
        render();
        FinanceWidget.update(this);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreate$1() {
        this.startup = null;
        if (this.resumed) {
            finishStartupProtection();
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$periodPage$18() {
        this.query = "";
        this.accountFilter = "";
        render();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$receiptPicker$2(DialogInterface dialogInterface, int i) {
        try {
            if (i != 0) {
                startActivityForResult(new Intent("android.intent.action.OPEN_DOCUMENT").setType("image/*").addCategory("android.intent.category.OPENABLE").addFlags(1), 502);
                return;
            }
            Uri create = ReceiptProvider.create(this);
            this.pendingReceipt = create.toString();
            Intent addFlags = new Intent("android.media.action.IMAGE_CAPTURE").putExtra("output", create).addFlags(3);
            addFlags.setClipData(ClipData.newRawUri("영수증", create));
            startActivityForResult(addFlags, 504);
        } catch (Exception unused) {
            Toast.makeText(this, "사진 앱을 열지 못했습니다", 1).show();
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$recentEntries$21(FavoriteStore.Item item) {
        editor(null);
        this.activeEditor.lambda$showFavorites$18(item);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$recentEntries$22() {
        editor(null);
        Toast.makeText(this, "입력한 뒤 하단 별을 눌러 즐겨찾기에 추가하세요.", 1).show();
    }

    static /* synthetic */ void lambda$recentEntries$23() {
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$render$10() {
        new AlertDialog.Builder(this).setTitle("통계 기간").setSingleChoiceItems(new String[]{"월간", "주간", "연간"}, this.statsRange, new DialogInterface.OnClickListener() { // from class: kr.co.pocketledger.MainActivity$$ExternalSyntheticLambda58
            @Override // android.content.DialogInterface.OnClickListener
            public final void onClick(DialogInterface dialogInterface, int i) {
                MainActivity.this.lambda$render$9(dialogInterface, i);
            }
        }).setNegativeButton("취소", (DialogInterface.OnClickListener) null).show();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$render$11() {
        this.screen = 3;
        render();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$render$12(int i) {
        this.mode = i;
        render();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$render$13() {
        this.incomeStats = true;
        render();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$render$14() {
        this.incomeStats = false;
        render();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$render$16() {
        int i = this.screen;
        if (i == 0 && this.mode == 4) {
            noteEditor(this.month, 0L, "");
        } else if (i == 0 && this.mode == 3) {
            lambda$budgets$40(this.month);
        } else {
            editor(null);
        }
    }

    static /* synthetic */ WindowInsets lambda$render$4(View view, WindowInsets windowInsets) {
        view.setPadding(windowInsets.getSystemWindowInsetLeft(), windowInsets.getSystemWindowInsetTop(), windowInsets.getSystemWindowInsetRight(), windowInsets.getSystemWindowInsetBottom());
        return windowInsets;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$render$5() {
        navigatePeriod(-1);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$render$6(DatePicker datePicker, int i, int i2, int i3) {
        LocalDate of = LocalDate.of(i, i2 + 1, i3);
        this.selected = of;
        this.month = YearMonth.from(of);
        render();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$render$7(View view) {
        new InstantDatePicker(this, new DatePickerDialog.OnDateSetListener() { // from class: kr.co.pocketledger.MainActivity$$ExternalSyntheticLambda56
            @Override // android.app.DatePickerDialog.OnDateSetListener
            public final void onDateSet(DatePicker datePicker, int i, int i2, int i3) {
                MainActivity.this.lambda$render$6(datePicker, i, i2, i3);
            }
        }, this.selected.getYear(), this.selected.getMonthValue() - 1, this.selected.getDayOfMonth()).show();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$render$8() {
        navigatePeriod(1);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$render$9(DialogInterface dialogInterface, int i) {
        this.statsRange = i;
        dialogInterface.dismiss();
        render();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$revealSavedEntry$52(long j) {
        if (this.pendingSavedEntryId == j) {
            this.pendingSavedEntryId = 0L;
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$reviewEntryImport$50(EntryImport entryImport, DialogInterface dialogInterface, int i) {
        try {
            EntryImport.Result apply = entryImport.apply(this.db);
            LedgerScreen.closeAll(this);
            render();
            FinanceWidget.update(this);
            Toast.makeText(this, "추가 " + apply.added + "건 · 중복 제외 " + apply.skipped + "건", 1).show();
        } catch (Exception unused) {
            Toast.makeText(this, "가져오지 못했습니다. 기존 내역은 유지됩니다.", 1).show();
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$reviewStatisticsEntry$35(Runnable runnable, DialogInterface dialogInterface) {
        if (isDestroyed() || isFinishing()) {
            return;
        }
        runnable.run();
        revealSavedEntry();
    }

    static /* synthetic */ int lambda$statistics$33(Map.Entry entry, Map.Entry entry2) {
        int compare = Long.compare(((Long) entry2.getValue()).longValue(), ((Long) entry.getValue()).longValue());
        return compare == 0 ? ((String) entry.getKey()).compareTo((String) entry2.getKey()) : compare;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$statistics$34(Map.Entry entry, View view) {
        openStatisticsDetail((String) entry.getKey());
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$statisticsBarRow$37(String str, View view) {
        openStatisticsDetail(str);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$statisticsModeSelector$36(String str) {
        if (AppSettings.value(this, "stats_chart", "pie").equals(str)) {
            return;
        }
        AppSettings.prefs(this).edit().putString("stats_chart", str).apply();
        render();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$transaction$24(Entry entry) {
        editor(entry);
        this.activeEditor.focusMemo();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$transaction$25(Entry entry, View view) {
        if (this.bulk.active()) {
            this.bulk.toggle(entry.id);
        } else {
            editor(entry);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$yearly$30(YearMonth yearMonth, View view) {
        this.month = yearMonth;
        this.selected = yearMonth.atDay(1);
        this.mode = 0;
        this.query = "";
        this.accountFilter = "";
        render();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$yearly$31(int i) {
        if (this.expandedMonth == i) {
            i = 0;
        }
        this.expandedMonth = i;
        render();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$yearly$32(LocalDate localDate, View view) {
        this.selected = localDate;
        this.month = YearMonth.from(localDate);
        this.mode = 1;
        this.weeklyCalendar = true;
        render();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void manageAssets() {
        AssetManager.show(this, this.db, new AssetManager.Changed() { // from class: kr.co.pocketledger.MainActivity$$ExternalSyntheticLambda31
            @Override // kr.co.pocketledger.AssetManager.Changed
            public final void changed(String str, String str2) {
                MainActivity.this.lambda$manageAssets$39(str, str2);
            }
        });
    }

    private void manageCategories(boolean z, final CategoryChanged categoryChanged) {
        CategoryManager.show(this, this.db, z, new CategoryManager.Changed() { // from class: kr.co.pocketledger.MainActivity$$ExternalSyntheticLambda1
            @Override // kr.co.pocketledger.CategoryManager.Changed
            public final void changed(boolean z2, String str, String str2) {
                MainActivity.this.lambda$manageCategories$53(categoryChanged, z2, str, str2);
            }
        });
    }

    private boolean matches(Entry entry) {
        return (this.accountFilter.isEmpty() || this.accountFilter.equals(entry.account) || this.accountFilter.equals(entry.toAccount)) && entry.searchable().toLowerCase(Locale.ROOT).contains(this.query.toLowerCase(Locale.ROOT));
    }

    private List<Entry> monthly(List<Entry> list, boolean z) {
        ArrayList arrayList = new ArrayList();
        for (Entry entry : list) {
            if (AppSettings.period(this, entry.date).equals(this.month) && (!z || matches(entry))) {
                arrayList.add(entry);
            }
        }
        return arrayList;
    }

    private void more() {
        this.page.addView(text("설정", 20, this.INK, true));
    }

    private void navigatePeriod(int i) {
        int i2 = this.screen;
        if ((i2 == 0 && this.mode == 1 && this.weeklyCalendar) || (i2 == 1 && this.statsRange == 1)) {
            LocalDate plusWeeks = this.selected.plusWeeks(i);
            this.selected = plusWeeks;
            this.month = YearMonth.from(plusWeeks);
            render();
            return;
        }
        if ((i2 != 0 || this.mode != 2) && (i2 != 1 || this.statsRange != 2)) {
            changeMonth(i);
            return;
        }
        YearMonth plusYears = this.month.plusYears(i);
        this.month = plusYears;
        this.selected = plusYears.atDay(1);
        render();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void navigateSwipe(int i) {
        if (this.screen != 0 || !AppSettings.value(this, "swipe", "date").equals("tabs")) {
            navigatePeriod(i);
        } else {
            this.mode = Math.max(0, Math.min(4, this.mode + i));
            render();
        }
    }

    private LocalDate newEntryDate() {
        if (this.screen != 0) {
            return LocalDate.now();
        }
        if (this.mode == 1 || AppSettings.period(this, this.selected).equals(this.month)) {
            return this.selected;
        }
        LocalDate atDay = this.month.atDay(Math.min(this.selected.getDayOfMonth(), this.month.lengthOfMonth()));
        LocalDate start = AppSettings.start(this, this.month);
        return atDay.isBefore(start) ? start : atDay;
    }

    private void noteEditor(final YearMonth yearMonth, final long j, String str) {
        final EditText editText = new EditText(this);
        editText.setHint("이번 달 메모");
        editText.setContentDescription("월 메모");
        editText.setText(str);
        editText.setInputType(131073);
        editText.setMinLines(4);
        editText.setMaxLines(12);
        editText.setGravity(48);
        editText.setFilters(new InputFilter[]{new InputFilter.LengthFilter(2000)});
        AlertDialog.Builder positiveButton = new AlertDialog.Builder(this).setTitle(yearMonth + " 메모").setView(editText).setNegativeButton("취소", (DialogInterface.OnClickListener) null).setPositiveButton("저장", (DialogInterface.OnClickListener) null);
        if (j > 0) {
            positiveButton.setNeutralButton("삭제", (DialogInterface.OnClickListener) null);
        }
        final AlertDialog create = positiveButton.create();
        create.setOnShowListener(new DialogInterface.OnShowListener() { // from class: kr.co.pocketledger.MainActivity$$ExternalSyntheticLambda26
            @Override // android.content.DialogInterface.OnShowListener
            public final void onShow(DialogInterface dialogInterface) {
                MainActivity.this.lambda$noteEditor$49(create, j, yearMonth, editText, dialogInterface);
            }
        });
        create.show();
    }

    private void notes() {
        final YearMonth yearMonth = this.month;
        LinearLayout sheet = sheet();
        sheet.setPadding(dp(16), 0, dp(16), 0);
        sheet.addView(button("＋ 메모 추가", new Runnable() { // from class: kr.co.pocketledger.MainActivity$$ExternalSyntheticLambda23
            @Override // java.lang.Runnable
            public final void run() {
                MainActivity.this.lambda$notes$44(yearMonth);
            }
        }));
        Map<Long, String> notes = this.db.notes(yearMonth.toString());
        if (notes.isEmpty()) {
            empty("메모가 없습니다", "이번 달에 기억할 내용을 남겨보세요.");
        }
        for (final Map.Entry<Long, String> entry : notes.entrySet()) {
            LinearLayout sheet2 = sheet();
            sheet2.setPadding(dp(20), dp(16), dp(20), dp(16));
            sheet2.addView(text(entry.getValue(), 15, this.INK, false));
            sheet2.setFocusable(true);
            sheet2.setContentDescription("메모 수정 " + entry.getKey());
            sheet2.setOnClickListener(new View.OnClickListener() { // from class: kr.co.pocketledger.MainActivity$$ExternalSyntheticLambda24
                @Override // android.view.View.OnClickListener
                public final void onClick(View view) {
                    MainActivity.this.lambda$notes$45(yearMonth, entry, view);
                }
            });
        }
    }

    private View notificationShortcut() {
        FrameLayout frameLayout = new FrameLayout(this);
        Button iconButton = iconButton(R.drawable.ic_mail, new Runnable() { // from class: kr.co.pocketledger.MainActivity$$ExternalSyntheticLambda18
            @Override // java.lang.Runnable
            public final void run() {
                MainActivity.this.lambda$notificationShortcut$51();
            }
        });
        this.notificationShortcut = iconButton;
        iconButton.setStateListAnimator(null);
        this.notificationShortcut.setElevation(0.0f);
        this.notificationShortcut.setId(R.id.notification_shortcut);
        frameLayout.addView(this.notificationShortcut, new FrameLayout.LayoutParams(-1, -1));
        TextView text = text("", 9, -1, false);
        this.notificationBadge = text;
        text.setId(R.id.notification_pending_badge);
        this.notificationBadge.setTypeface(Typeface.create("sans-serif-medium", 0));
        this.notificationBadge.setGravity(17);
        this.notificationBadge.setClickable(false);
        this.notificationBadge.setFocusable(false);
        this.notificationBadge.setImportantForAccessibility(2);
        GradientDrawable shape = shape(this.ACCENT, 8);
        shape.setStroke(dp(1), this.SURFACE);
        this.notificationBadge.setBackground(shape);
        frameLayout.addView(this.notificationBadge);
        refreshNotificationBadge();
        return frameLayout;
    }

    private String number(long j) {
        return NumberFormat.getIntegerInstance(Locale.KOREA).format(j);
    }

    private void openStatisticsDetail(String str) {
        LocalDate start;
        LocalDate start2;
        int i = this.statsRange;
        if (i == 1) {
            start = weekStart(this.selected);
        } else {
            start = AppSettings.start(this, i == 2 ? YearMonth.of(this.month.getYear(), 1) : this.month);
        }
        LocalDate localDate = start;
        int i2 = this.statsRange;
        if (i2 == 1) {
            start2 = localDate.plusDays(7L);
        } else {
            start2 = AppSettings.start(this, i2 == 2 ? YearMonth.of(this.month.getYear() + 1, 1) : this.month.plusMonths(1L));
        }
        new StatisticsDetailScreen(this, this.db, this.incomeStats, str, false, this.statsRange, localDate, start2).show();
    }

    private Button periodArrow(int i, Runnable runnable) {
        Button button = button("", runnable);
        button.setPadding(0, 0, 0, 0);
        Drawable drawable = getDrawable(i);
        drawable.setTint(this.INK);
        button.setForeground(new InsetDrawable(drawable, dp(7), dp(15), dp(7), dp(15)));
        return button;
    }

    private View periodPage(int i) {
        YearMonth yearMonth = this.month;
        LocalDate localDate = this.selected;
        LinearLayout linearLayout = this.page;
        try {
            int i2 = this.screen;
            if ((i2 == 0 && this.mode == 1 && this.weeklyCalendar) || (i2 == 1 && this.statsRange == 1)) {
                LocalDate plusWeeks = localDate.plusWeeks(i);
                this.selected = plusWeeks;
                this.month = YearMonth.from(plusWeeks);
            } else if ((i2 == 0 && this.mode == 2) || (i2 == 1 && this.statsRange == 2)) {
                YearMonth plusYears = yearMonth.plusYears(i);
                this.month = plusYears;
                this.selected = plusYears.atDay(Math.min(this.selected.getDayOfMonth(), this.month.lengthOfMonth()));
            } else {
                YearMonth plusMonths = yearMonth.plusMonths(i);
                this.month = plusMonths;
                this.selected = plusMonths.atDay(Math.min(this.selected.getDayOfMonth(), this.month.lengthOfMonth()));
            }
            ScrollView scrollView = new ScrollView(this) { // from class: kr.co.pocketledger.MainActivity.1
                @Override // android.widget.ScrollView, android.view.ViewGroup
                public boolean onInterceptTouchEvent(MotionEvent motionEvent) {
                    if (motionEvent.getActionMasked() == 0) {
                        MainActivity.this.savedFeedback.cancel();
                    }
                    return super.onInterceptTouchEvent(motionEvent);
                }
            };
            scrollView.setFillViewport(true);
            if (i == 0 && this.screen == 0 && this.mode < 2) {
                this.recordScroll = scrollView;
            }
            LinearLayout column = column();
            this.page = column;
            column.setBackgroundColor(this.screen == 1 ? this.SURFACE : this.BG);
            this.page.setPadding(0, this.screen == 0 ? dp(10) : 0, 0, this.screen == 1 ? 0 : dp(88));
            scrollView.addView(this.page);
            LedgerDb ledgerDb = this.db;
            List<Entry> report = AppSettings.report(this, ledgerDb, ledgerDb.all());
            int i3 = this.screen;
            List<Entry> weekEntries = ((i3 == 0 && this.mode == 1 && this.weeklyCalendar) || (i3 == 1 && this.statsRange == 1)) ? weekEntries(report, this.selected) : monthly(report, false);
            int i4 = this.screen;
            if (i4 == 0) {
                int i5 = this.mode;
                if (i5 == 0) {
                    if (!this.query.isEmpty() || !this.accountFilter.isEmpty()) {
                        this.page.addView(button("검색 조건 해제", new Runnable() { // from class: kr.co.pocketledger.MainActivity$$ExternalSyntheticLambda19
                            @Override // java.lang.Runnable
                            public final void run() {
                                MainActivity.this.lambda$periodPage$18();
                            }
                        }));
                    }
                    daily(monthly(report, true), null);
                } else if (i5 == 1) {
                    calendar(weekEntries);
                } else if (i5 == 2) {
                    yearly(report);
                } else if (i5 == 3) {
                    budgets(weekEntries);
                } else {
                    notes();
                }
            } else if (i4 == 1) {
                statistics(statsEntries(report));
            } else if (i4 == 2) {
                accounts(weekEntries);
            } else {
                more();
            }
            return scrollView;
        } finally {
            this.month = yearMonth;
            this.selected = localDate;
            this.page = linearLayout;
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void receiptPicker() {
        new AlertDialog.Builder(this).setTitle("영수증 첨부").setItems(new String[]{"카메라로 촬영", "사진에서 선택"}, new DialogInterface.OnClickListener() { // from class: kr.co.pocketledger.MainActivity$$ExternalSyntheticLambda59
            @Override // android.content.DialogInterface.OnClickListener
            public final void onClick(DialogInterface dialogInterface, int i) {
                MainActivity.this.lambda$receiptPicker$2(dialogInterface, i);
            }
        }).show();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void recentEntries() {
        FavoritesScreen.show(this, this.db, new Consumer() { // from class: kr.co.pocketledger.MainActivity$$ExternalSyntheticLambda2
            @Override // java.util.function.Consumer
            public final void accept(Object obj) {
                MainActivity.this.lambda$recentEntries$21((FavoriteStore.Item) obj);
            }
        }, new Runnable() { // from class: kr.co.pocketledger.MainActivity$$ExternalSyntheticLambda3
            @Override // java.lang.Runnable
            public final void run() {
                MainActivity.this.lambda$recentEntries$22();
            }
        }, new Runnable() { // from class: kr.co.pocketledger.MainActivity$$ExternalSyntheticLambda4
            @Override // java.lang.Runnable
            public final void run() {
                MainActivity.lambda$recentEntries$23();
            }
        });
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void refreshNotificationBadge() {
        if (this.ledgerPending != null && this.db != null && !isDestroyed()) {
            fillPending(this.ledgerPending);
        }
        if (this.notificationBadge == null || this.db == null || isDestroyed()) {
            return;
        }
        int count = new NotificationInboxStore(this.db).count(false);
        this.notificationBadge.setText(count > 99 ? "99+" : Integer.toString(count));
        this.notificationBadge.setVisibility(count == 0 ? 8 : 0);
        FrameLayout.LayoutParams layoutParams = new FrameLayout.LayoutParams(dp(count > 99 ? 22 : 16), dp(16), 8388661);
        layoutParams.topMargin = dp(16) - (layoutParams.height / 2);
        layoutParams.setMarginEnd(dp(12) - (layoutParams.width / 2));
        this.notificationBadge.setLayoutParams(layoutParams);
        this.notificationShortcut.setContentDescription(count == 0 ? "문자·알림" : "문자·알림, 확인 대기 " + count + "건");
    }

    /* JADX INFO: Access modifiers changed from: private */
    /* JADX WARN: Removed duplicated region for block: B:91:0x042e  */
    /*
        Code decompiled incorrectly, please refer to instructions dump.
    */
    public void render() {
        List<Entry> list;
        long j;
        YearMonth yearMonth = null;
        LocalDate weekStart;
        this.installmentRows = new InstallmentStore(this.db).all();
        this.ledgerPending = null;
        this.savedFeedback.cancel();
        this.savedEntryRow = null;
        this.recordScroll = null;
        this.bulk.beginRender();
        if (this.screen != 0 || this.mode > 1) {
            this.bulk.clear();
        }
        StartupAnimation startupAnimation = this.startup;
        if (startupAnimation != null) {
            startupAnimation.cancel();
        }
        this.notificationShortcut = null;
        this.notificationBadge = null;
        LinearLayout column = column();
        column.setBackgroundColor(this.BG);
        column.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() { // from class: kr.co.pocketledger.MainActivity$$ExternalSyntheticLambda38
            @Override // android.view.View.OnApplyWindowInsetsListener
            public final WindowInsets onApplyWindowInsets(View view, WindowInsets windowInsets) {
                return MainActivity.lambda$render$4(view, windowInsets);
            }
        });
        setContentView(column);
        if (this.screen == 3) {
            MoreHome.attach(this, this.db, column);
            return;
        }
        LinearLayout row = row();
        row.setPadding(dp(4), 0, dp(4), 0);
        row.setBackgroundColor(this.SURFACE);
        Button periodArrow = periodArrow(R.drawable.ic_chevron_left, new Runnable() { // from class: kr.co.pocketledger.MainActivity$$ExternalSyntheticLambda45
            @Override // java.lang.Runnable
            public final void run() {
                MainActivity.this.lambda$render$5();
            }
        });
        int i = this.screen;
        periodArrow.setContentDescription(((i == 0 && this.mode == 1 && this.weeklyCalendar) || (i == 1 && this.statsRange == 1)) ? "이전 주" : ((i == 0 && this.mode == 2) || (i == 1 && this.statsRange == 2)) ? "이전 해" : "이전 달");
        row.addView(periodArrow, new LinearLayout.LayoutParams(dp(28), dp(44)));
        int i2 = this.screen;
        TextView text = text(((i2 == 0 && this.mode == 1 && this.weeklyCalendar) || (i2 == 1 && this.statsRange == 1)) ? weekStart(this.selected).format(DateTimeFormatter.ofPattern("M.d")) + " ~ " + weekStart(this.selected).plusDays(6L).format(DateTimeFormatter.ofPattern("M.d")) : this.month.format(DateTimeFormatter.ofPattern(((i2 == 0 && this.mode == 2) || (i2 == 1 && this.statsRange == 2)) ? "yyyy년" : "yyyy년 M월")), 16, this.INK, false);
        text.setGravity(17);
        text.setMaxLines(1);
        text.setAutoSizeTextTypeUniformWithConfiguration(10, 16, 1, 2);
        row.addView(text, new LinearLayout.LayoutParams(dp(94), dp(44)));
        text.setOnClickListener(new View.OnClickListener() { // from class: kr.co.pocketledger.MainActivity$$ExternalSyntheticLambda46
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                MainActivity.this.lambda$render$7(view);
            }
        });
        Button periodArrow2 = periodArrow(R.drawable.ic_chevron_right, new Runnable() { // from class: kr.co.pocketledger.MainActivity$$ExternalSyntheticLambda47
            @Override // java.lang.Runnable
            public final void run() {
                MainActivity.this.lambda$render$8();
            }
        });
        int i3 = this.screen;
        periodArrow2.setContentDescription(((i3 == 0 && this.mode == 1 && this.weeklyCalendar) || (i3 == 1 && this.statsRange == 1)) ? "다음 주" : ((i3 == 0 && this.mode == 2) || (i3 == 1 && this.statsRange == 2)) ? "다음 해" : "다음 달");
        row.addView(periodArrow2, new LinearLayout.LayoutParams(dp(28), dp(44)));
        row.addView(new View(this), new LinearLayout.LayoutParams(0, dp(1), 1.0f));
        if (this.screen == 1) {
            Button button = button(new String[]{"월간 ⌄", "주간 ⌄", "연간 ⌄"}[this.statsRange], new Runnable() { // from class: kr.co.pocketledger.MainActivity$$ExternalSyntheticLambda48
                @Override // java.lang.Runnable
                public final void run() {
                    MainActivity.this.lambda$render$10();
                }
            });
            button.setContentDescription("통계 기간 선택");
            GradientDrawable shape = shape(this.SURFACE, 6);
            shape.setStroke(dp(1), this.MUTED);
            button.setBackground(shape);
            LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(dp(62), dp(30));
            layoutParams.setMargins(0, dp(6), dp(10), dp(6));
            row.addView(button, layoutParams);
        } else {
            row.addView(notificationShortcut(), new LinearLayout.LayoutParams(dp(40), dp(44)));
            Button iconButton = iconButton(R.drawable.ic_favorite, new Runnable() { // from class: kr.co.pocketledger.MainActivity$$ExternalSyntheticLambda49
                @Override // java.lang.Runnable
                public final void run() {
                    MainActivity.this.recentEntries();
                }
            });
            iconButton.setContentDescription("즐겨찾기 목록");
            row.addView(iconButton, new LinearLayout.LayoutParams(dp(40), dp(44)));
            Button iconButton2 = iconButton(R.drawable.ic_search, new Runnable() { // from class: kr.co.pocketledger.MainActivity$$ExternalSyntheticLambda50
                @Override // java.lang.Runnable
                public final void run() {
                    MainActivity.this.search();
                }
            });
            iconButton2.setContentDescription("검색");
            row.addView(iconButton2, new LinearLayout.LayoutParams(dp(40), dp(44)));
            Button iconButton3 = iconButton(R.drawable.ic_settings, new Runnable() { // from class: kr.co.pocketledger.MainActivity$$ExternalSyntheticLambda51
                @Override // java.lang.Runnable
                public final void run() {
                    MainActivity.this.lambda$render$11();
                }
            });
            iconButton3.setContentDescription("설정");
            row.addView(iconButton3, new LinearLayout.LayoutParams(dp(40), dp(44)));
        }
        if (this.screen != 0) {
            column.addView(row);
        }

        LedgerDb ledgerDb = this.db;
        List<Entry> report = AppSettings.report(this, ledgerDb, ledgerDb.all());
        int i6 = this.screen;
        List<Entry> weekEntries = ((i6 == 0 && this.mode == 1 && this.weeklyCalendar) || (i6 == 1 && this.statsRange == 1)) ? weekEntries(report, this.selected) : monthly(report, false);
        int i7 = this.screen;
        if ((i7 == 0 && this.mode == 2) || (i7 == 1 && this.statsRange == 2)) {
            weekEntries = new ArrayList<>();
            for (Entry entry : report) {
                if (AppSettings.period(this, entry.date).getYear() == this.month.getYear()) {
                    weekEntries.add(entry);
                }
            }
        }
        if (this.screen == 1) {
            weekEntries = statsEntries(report);
        }
        List<Entry> list2 = weekEntries;
        Summary summary = Summary.total(list2);
        if (this.screen == 1) {
            LinearLayout row3 = row();
            row3.setBackgroundColor(this.SURFACE);
            list = list2;
            LinearLayout tab = tab("수입 " + won(summary.income), this.incomeStats, new Runnable() { // from class: kr.co.pocketledger.MainActivity$$ExternalSyntheticLambda53
                @Override // java.lang.Runnable
                public final void run() {
                    MainActivity.this.lambda$render$13();
                }
            });
            tab.getChildAt(0).setContentDescription("수입 통계");
            LinearLayout tab2 = tab("지출 " + won(summary.expense), !this.incomeStats, new Runnable() { // from class: kr.co.pocketledger.MainActivity$$ExternalSyntheticLambda39
                @Override // java.lang.Runnable
                public final void run() {
                    MainActivity.this.lambda$render$14();
                }
            });
            tab2.getChildAt(0).setContentDescription("지출 통계");
            weighted(row3, tab);
            weighted(row3, tab2);
            column.addView(row3);
            divider(column);
            column.addView(statisticsModeSelector());
            divider(column);
        } else {
            list = list2;
        }
        if (this.screen != 1) {
            LinearLayout row4 = row();
            row4.setPadding(dp(8), dp(4), dp(8), dp(4));
            row4.setBackgroundColor(this.SURFACE);
            totalCell(row4, "수입", summary.income, this.BLUE);
            totalCell(row4, "지출", summary.expense, this.RED);
            if (AppSettings.on(this, "carry", false)) {
                int i8 = this.screen;
                boolean weeklyCarry = false;
                if ((i8 == 0 && this.mode == 2) || (i8 == 1 && this.statsRange == 2)) {
                    yearMonth = YearMonth.of(this.month.getYear(), 1);
                } else if ((i8 == 0 && this.mode == 1 && this.weeklyCalendar) || (i8 == 1 && this.statsRange == 1)) {
                    weeklyCarry = true;
                    weekStart = weekStart(this.selected);
                    ArrayList arrayList = new ArrayList();
                    for (Entry entry2 : report) {
                        if (entry2.date.isBefore(weekStart)) {
                            arrayList.add(entry2);
                        }
                    }
                    j = Summary.total(arrayList).balance();
                } else {
                    yearMonth = this.month;
                }
                j = 0;
                if (!weeklyCarry) {
                    weekStart = AppSettings.start(this, yearMonth);
                    ArrayList arrayList2 = new ArrayList();
                    for (Entry entry2 : report) {
                        if (entry2.date.isBefore(weekStart)) {
                            arrayList2.add(entry2);
                        }
                    }
                    j = Summary.total(arrayList2).balance();
                }
            } else {
                j = 0;
            }
            long j2 = j;
            totalCell(row4, "합계", summary.balance() + j2, this.INK);
            String value = AppSettings.value(this, "secondary_currency", "사용안함");
            if (this.screen == 0) {
                String note = null;
                if (j2 != 0) {
                    note = "이월 " + won(j2) + " 포함";
                }
                if (!value.equals("사용안함")) {
                    String fx = value + " " + BigDecimal.valueOf(summary.balance() + j2).divide(new BigDecimal(AppSettings.value(this, "exchange_rate", "1400")), 2, RoundingMode.HALF_UP).toPlainString() + " · 설정 환율";
                    note = note == null ? fx : note + " · " + fx;
                }
                column.addView(ledgerTop(report, summary, summary.balance() + j2, note), 0);
                value = "사용안함";
            } else {
                column.addView(row4, new LinearLayout.LayoutParams(-1, dp(44)));
                divider(column);
            }
            if (!value.equals("사용안함")) {
                TextView text2 = text(value + " " + BigDecimal.valueOf(summary.balance() + j2).divide(new BigDecimal(AppSettings.value(this, "exchange_rate", "1400")), 2, RoundingMode.HALF_UP).toPlainString() + " · 설정 환율 적용", 11, this.MUTED, false);
                text2.setGravity(8388613);
                column.addView(text2);
            }
        }

        FrameLayout frameLayout = new FrameLayout(this);
        column.addView(frameLayout, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        FrameLayout frameLayout2 = AppSettings.value(this, "swipe", "date").equals("none") ? new FrameLayout(this) : new TabSwipeLayout(this, new TabSwipeLayout.Listener() { // from class: kr.co.pocketledger.MainActivity$$ExternalSyntheticLambda40
            @Override // kr.co.pocketledger.TabSwipeLayout.Listener
            public final void move(int i9) {
                MainActivity.this.navigateSwipe(i9);
            }
        }, new TabSwipeLayout.Preview() { // from class: kr.co.pocketledger.MainActivity$$ExternalSyntheticLambda41
            @Override // kr.co.pocketledger.TabSwipeLayout.Preview
            public final View create(int i9) {
                View lambda$render$15;
                lambda$render$15 = MainActivity.this.lambda$render$15(i9);
                return lambda$render$15;
            }
        });
        frameLayout2.setId(R.id.ledger_swipe_area);
        frameLayout.addView(frameLayout2, new FrameLayout.LayoutParams(-1, -1));
        this.registerBulkRows = this.screen == 0 && this.mode < 2;
        try {
            frameLayout2.addView(periodPage(0), new FrameLayout.LayoutParams(-1, -1));
            this.registerBulkRows = false;
            Button button2 = button("", new Runnable() { // from class: kr.co.pocketledger.MainActivity$$ExternalSyntheticLambda42
                @Override // java.lang.Runnable
                public final void run() {
                    MainActivity.this.lambda$render$16();
                }
            });
            int i9 = this.screen;
            button2.setContentDescription((i9 == 0 && this.mode == 4) ? "메모 추가" : (i9 == 0 && this.mode == 3) ? "예산 설정" : "수입·지출 기록하기");
            button2.setPadding(0, 0, 0, 0);
            button2.setIncludeFontPadding(false);
            button2.setGravity(17);
            button2.setMinHeight(0);
            button2.setMinimumHeight(0);
            button2.setStateListAnimator(null);
            button2.setForeground(getDrawable(R.drawable.ic_add_entry));
            button2.setForegroundGravity(17);
            button2.setElevation(dp(6));
            button2.setBackground(new RippleDrawable(ColorStateList.valueOf(822083583), shape(this.ACCENT, 32), null));
            FrameLayout.LayoutParams layoutParams2 = new FrameLayout.LayoutParams(dp(56), dp(56), 8388693);
            layoutParams2.setMargins(dp(16), dp(16), dp(16), dp(16));
            if (this.screen == 0) {
                final Runnable addAction = new Runnable() {
                    @Override
                    public void run() {
                        MainActivity.this.lambda$render$16();
                    }
                };
                frameLayout.addView(kr.co.pocketledger.ui.LedgerShell.nav(this, 0, button2.getContentDescription().toString(), new java.util.function.IntConsumer() {
                    @Override
                    public void accept(int tab) {
                        MainActivity.this.lambda$render$17(tab);
                    }
                }, addAction), new FrameLayout.LayoutParams(-1, -2, 80));
            } else if (this.screen != 1) {
                frameLayout.addView(button2, layoutParams2);
            }
            LinearLayout row6 = row();
            row6.setBackgroundColor(this.SURFACE);
            row6.setPadding(0, 0, 0, 0);
            String[] strArr2 = {"가계부", "통계", "자산", "더보기"};
            int[] iArr = {R.drawable.ic_records, R.drawable.ic_statistics, R.drawable.ic_coins, R.drawable.ic_more};
            for (int i10_ = 0; i10_ < 4; i10_++) {
                final int i10 = i10_;
                Button button3 = button(strArr2[i10], new Runnable() { // from class: kr.co.pocketledger.MainActivity$$ExternalSyntheticLambda43
                    @Override // java.lang.Runnable
                    public final void run() {
                        MainActivity.this.lambda$render$17(i10);
                    }
                });
                button3.setTextSize(12.0f);
                button3.setTextColor(this.screen == i10 ? this.colors.navSelected : this.colors.navMuted);
                Drawable drawable = getDrawable(iArr[i10]);
                drawable.setTint(this.screen == i10 ? this.colors.navSelected : this.colors.navMuted);
                drawable.setBounds(0, 0, dp(22), dp(22));
                button3.setCompoundDrawables(null, drawable, null, null);
                button3.setCompoundDrawablePadding(dp(3));
                weighted(row6, button3);
            }
            if (this.screen == 0) {
                column.addView(new View(this), new LinearLayout.LayoutParams(-1, 0));
                column.addView(row6, new LinearLayout.LayoutParams(-1, 0));
            } else {
                divider(column);
                column.addView(row6, new LinearLayout.LayoutParams(-1, dp(51)));
            }
            if (this.screen == 0 && this.mode < 2) {
                this.bulk.mount(column, frameLayout, row6);
            }
            revealSavedEntry();
        } catch (Throwable th) {
            this.registerBulkRows = false;
            throw th;
        }
    }


    /** 새 디자인 상단(월 이동 · 전환 탭 · 요약 카드 · 알림 띠)의 알림 상태. */
    private kr.co.pocketledger.ui.LedgerShell.Pending ledgerPending;
    private long ledgerPendingId;
    private String ledgerPendingKind = "";

    private void fillPending(kr.co.pocketledger.ui.LedgerShell.Pending pending) {
        NotificationInboxStore store = new NotificationInboxStore(this.db);
        int count = store.count(false);
        String title = "";
        this.ledgerPendingId = 0L;
        this.ledgerPendingKind = "";
        if (count > 0) {
            List<NotificationInboxStore.Event> events = store.all(false, 1);
            if (!events.isEmpty()) {
                NotificationInboxStore.Event e = events.get(0);
                this.ledgerPendingId = e.id;
                this.ledgerPendingKind = e.kind;
                String who = !e.party.isEmpty() ? e.party : e.appName;
                title = e.label() + (e.amount > 0 ? " " + won(e.amount) : "") + (who.isEmpty() ? "" : " · " + who);
            }
        }
        pending.set(count, title);
    }

    private void savePendingNotification() {
        if (this.ledgerPendingId == 0L) {
            NotificationInboxScreen.show(this, this.db);
            return;
        }
        String k = this.ledgerPendingKind;
        int type = k.equals("income") ? 1 : k.equals("transfer") ? 2 : k.equals("expense") || k.equals("card_bill") ? 0 : -1;
        if (type < 0) {
            NotificationInboxScreen.show(this, this.db);
        } else {
            importNotification(this.ledgerPendingId, type);
        }
    }

    private View ledgerTop(List<Entry> report, Summary summary, long balance, String note) {
        boolean weekly = this.mode == 1 && this.weeklyCalendar;
        boolean yearly = this.mode == 2;
        String label = weekly ? weekStart(this.selected).format(DateTimeFormatter.ofPattern("M.d")) + " ~ " + weekStart(this.selected).plusDays(6L).format(DateTimeFormatter.ofPattern("M.d"))
                : this.month.format(DateTimeFormatter.ofPattern(yearly ? "yyyy년" : "yyyy년 M월"));
        String unit = weekly ? "주" : yearly ? "해" : "달";
        long budgetTotal = 0L;
        long budgetUsed = 0L;
        Long whole = this.db.budgets(this.month.toString()).get("");
        if (whole != null && whole.longValue() > 0 && !yearly && !weekly) {
            budgetTotal = whole.longValue();
            for (Entry e : monthly(report, false)) {
                budgetUsed += e.expenseAmount();
            }
        }
        this.ledgerPending = new kr.co.pocketledger.ui.LedgerShell.Pending();
        fillPending(this.ledgerPending);
        kr.co.pocketledger.ui.LedgerShell.Top top = new kr.co.pocketledger.ui.LedgerShell.Top(label, "이전 " + unit, "다음 " + unit, this.mode,
                summary.expense, summary.income, balance, yearly ? "올해 잔액" : weekly ? "이번 주 잔액" : "잔액", note, budgetTotal, budgetUsed);
        kr.co.pocketledger.ui.LedgerShell.TopActions actions = new kr.co.pocketledger.ui.LedgerShell.TopActions(
                new Runnable() { @Override public void run() { MainActivity.this.navigatePeriod(-1); } },
                new Runnable() { @Override public void run() { MainActivity.this.navigatePeriod(1); } },
                new Runnable() { @Override public void run() { MainActivity.this.lambda$render$7(null); } },
                new Runnable() { @Override public void run() { NotificationInboxScreen.show(MainActivity.this, MainActivity.this.db); } },
                new Runnable() { @Override public void run() { MainActivity.this.recentEntries(); } },
                new Runnable() { @Override public void run() { MainActivity.this.search(); } },
                new java.util.function.IntConsumer() { @Override public void accept(int m) { MainActivity.this.lambda$render$12(m); } },
                new Runnable() { @Override public void run() { MainActivity.this.savePendingNotification(); } });
        return kr.co.pocketledger.ui.LedgerShell.top(this, top, this.ledgerPending, actions);
    }


    // 분류 파스텔 [배경, 글자] — 주황 · 노랑 · 파랑 · 보라 · 초록(수입) · 청록
    private static final int[][] TONE_LIGHT = {{0xFFFFEBD6, 0xFF9A4A0C}, {0xFFFFF3CC, 0xFF7A5600}, {0xFFE3ECFF, 0xFF2541A3}, {0xFFEEE6FD, 0xFF5B2E9E}, {0xFFDDF4E8, 0xFF16613B}, {0xFFE0F3F5, 0xFF1F6370}};
    private static final int[][] TONE_DARK = {{0xFF3D2A1F, 0xFFFFD49A}, {0xFF3A311A, 0xFFFFD27A}, {0xFF22304D, 0xFFCFE0FF}, {0xFF33264A, 0xFFD9C8FF}, {0xFF21392C, 0xFFA8EBC4}, {0xFF1E3438, 0xFFA6E6EC}};

    /** 분류 이름별로 늘 같은 파스텔 색 [배경, 글자]. 이체는 회색. */
    private int[] categoryTone(String root, boolean income) {
        boolean night = (getResources().getConfiguration().uiMode & 48) == 32;
        if (root.isEmpty()) {
            return night ? new int[]{0xFF20232B, 0xFF9AA3B5} : new int[]{0xFFEEF1F6, 0xFF5C6577};
        }
        int[][] tones = night ? TONE_DARK : TONE_LIGHT;
        if (income) {
            return tones[4];
        }
        int idx = Math.floorMod(root.hashCode(), 6);
        if (idx == 4) {
            idx = 5;
        }
        return tones[idx];
    }

    /** 더보기 → 메모: 가계부 화면의 메모 보기(mode 4)로 이동. */
    void openMemo() {
        this.screen = 0;
        this.mode = 4;
        render();
    }

    private void revealSavedEntry() {
        if (this.restoringEditor || this.pendingSavedEntryId == 0 || this.savedEntryRow == null || this.recordScroll == null || this.screen != 0) {
            return;
        }
        EntryEditorDialog entryEditorDialog = this.activeEditor;
        if (entryEditorDialog == null || !entryEditorDialog.isShowing()) {
            final long j = this.pendingSavedEntryId;
            this.savedFeedback.show(this.recordScroll, this.savedEntryRow, this.savedEntryColor, new Runnable() { // from class: kr.co.pocketledger.MainActivity$$ExternalSyntheticLambda27
                @Override // java.lang.Runnable
                public final void run() {
                    MainActivity.this.lambda$revealSavedEntry$52(j);
                }
            });
        }
    }

    private LinearLayout row() {
        LinearLayout linearLayout = new LinearLayout(this);
        linearLayout.setGravity(16);
        return linearLayout;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void search() {
        startActivityForResult(new Intent(this, (Class<?>) SearchActivity.class), 501);
    }

    private GradientDrawable shape(int i, int i2) {
        GradientDrawable gradientDrawable = new GradientDrawable();
        gradientDrawable.setColor(i);
        gradientDrawable.setCornerRadius(dp(i2));
        return gradientDrawable;
    }

    private LinearLayout sheet() {
        LinearLayout column = column();
        column.setBackground(shape(this.SURFACE, 22));
        column.setClipToOutline(true);
        column.setPadding(0, dp(4), 0, dp(6));
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.setMargins(dp(16), 0, dp(16), dp(10));
        this.page.addView(column, layoutParams);
        return column;
    }

    private void statistics(List<Entry> list) {
        char c;
        boolean z;
        ArrayList arrayList;
        long j;
        boolean z2;
        char c2;
        char c3;
        char c4;
        char c5;
        HashMap hashMap = new HashMap();
        Iterator<Entry> it = list.iterator();
        long j2 = 0;
        while (true) {
            c = 2;
            z = false;
            if (!it.hasNext()) {
                break;
            }
            Entry next = it.next();
            long expenseAmount = this.incomeStats ? (next.transfer || !next.income) ? 0L : next.amount : next.expenseAmount();
            if (expenseAmount > 0) {
                hashMap.merge((this.incomeStats ? next.category : next.expenseCategory()).split(" › ", 2)[0], Long.valueOf(expenseAmount), new BiFunction() { // from class: kr.co.pocketledger.MainActivity$$ExternalSyntheticLambda6
                    @Override // java.util.function.BiFunction
                    public final Object apply(Object obj, Object obj2) {
                        long sum;
                        sum = Long.sum(((Long) obj).longValue(), ((Long) obj2).longValue());
                        return Long.valueOf(sum);
                    }
                });
                j2 += expenseAmount;
            }
        }
        if (hashMap.isEmpty()) {
            empty("통계 내역이 없어요", "선택한 기간에 수입이나 지출을 기록해주세요.");
            return;
        }
        ArrayList arrayList2 = new ArrayList(hashMap.entrySet());
        arrayList2.sort(new Comparator() { // from class: kr.co.pocketledger.MainActivity$$ExternalSyntheticLambda7
            @Override // java.util.Comparator
            public final int compare(Object obj, Object obj2) {
                return MainActivity.lambda$statistics$33((Map.Entry) obj, (Map.Entry) obj2);
            }
        });
        ArrayList arrayList3 = new ArrayList();
        ArrayList arrayList4 = new ArrayList();
        Iterator it2 = arrayList2.iterator();
        while (it2.hasNext()) {
            Map.Entry entry = (Map.Entry) it2.next();
            arrayList3.add(this.db.displayCategory(this.incomeStats, (String) entry.getKey()));
            arrayList4.add((Long) entry.getValue());
        }
        boolean barStatistics = barStatistics();
        char c6 = '\b';
        char c7 = 65534;
        char c8 = 65535;
        if (!barStatistics) {
            this.page.addView(new StatisticsPie(this, arrayList3, arrayList4, this.colors), new LinearLayout.LayoutParams(-1, -2));
            View view = new View(this);
            view.setBackgroundColor(this.BG);
            this.page.addView(view, new LinearLayout.LayoutParams(-1, dp(8)));
        }
        int i = 0;
        while (i < arrayList2.size()) {
            final Map.Entry entry2 = (Map.Entry) arrayList2.get(i);
            if (barStatistics) {
                statisticsBarRow((String) arrayList3.get(i), ((Long) entry2.getValue()).longValue(), j2, i, (String) entry2.getKey());
                j = j2;
                c3 = c;
                z2 = z;
                arrayList = arrayList2;
                c2 = c6;
                c4 = c7;
                c5 = c8;
            } else {
                LinearLayout row = row();
                row.setPadding(dp(14), dp(10), dp(18), dp(10));
                row.setMinimumHeight(dp(44));
                TextView text = text(Math.round((((Long) entry2.getValue()).longValue() * 100.0d) / j2) + "%", 11, this.SURFACE, z);
                text.setGravity(17);
                text.setBackground(shape(StatisticsPie.color(this, i), 3));
                arrayList = arrayList2;
                j = j2;
                row.addView(text, new LinearLayout.LayoutParams(Math.max(dp(38), (int) Math.ceil(text.getPaint().measureText(text.getText().toString()) + dp(12))), Math.max(dp(23), (int) Math.ceil((text.getPaint().getFontMetrics().descent - text.getPaint().getFontMetrics().ascent) + dp(6)))));
                z2 = false;
                TextView text2 = text((String) arrayList3.get(i), 14, this.INK, false);
                c2 = '\b';
                text2.setPadding(dp(12), 0, dp(8), 0);
                c3 = 2;
                text2.setMaxLines(2);
                text2.setEllipsize(TextUtils.TruncateAt.END);
                weighted(row, text2);
                TextView text3 = text(won(((Long) entry2.getValue()).longValue()), 14, this.INK, false);
                text3.setSingleLine();
                row.addView(text3);
                row.setOnClickListener(new View.OnClickListener() { // from class: kr.co.pocketledger.MainActivity$$ExternalSyntheticLambda8
                    @Override // android.view.View.OnClickListener
                    public final void onClick(View view2) {
                        MainActivity.this.lambda$statistics$34(entry2, view2);
                    }
                });
                row.setContentDescription(((String) arrayList3.get(i)) + " " + won(((Long) entry2.getValue()).longValue()));
                c4 = 65534;
                c5 = 65535;
                this.page.addView(row, new LinearLayout.LayoutParams(-1, -2));
                divider(this.page);
            }
            i++;
            c7 = c4;
            c6 = c2;
            c8 = c5;
            arrayList2 = arrayList;
            c = c3;
            z = z2;
            j2 = j;
        }
    }

    private void statisticsBarRow(String str, long j, long j2, int i, final String str2) {
        LinearLayout column = column();
        column.setPadding(dp(16), dp(16), dp(16), dp(18));
        LinearLayout row = row();
        TextView text = text(str, 14, this.INK, false);
        text.setTypeface(Typeface.create("sans-serif-medium", 0));
        text.setMaxLines(2);
        text.setEllipsize(TextUtils.TruncateAt.END);
        weighted(row, text);
        TextView text2 = text(won(j), 15, this.INK, false);
        text2.setTypeface(Typeface.create("sans-serif-medium", 0));
        text2.setSingleLine();
        text2.setPadding(dp(12), 0, 0, 0);
        row.addView(text2);
        column.addView(row, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout row2 = row();
        row2.addView(new StatisticsBar(this, j, j2, StatisticsPie.color(this, i)), new LinearLayout.LayoutParams(0, dp(12), 1.0f));
        TextView text3 = text(getString(R.string.statistics_percent, new Object[]{Double.valueOf((j * 100.0d) / j2)}), 12, this.INK, false);
        text3.setGravity(8388629);
        int max = Math.max(dp(56), (int) Math.ceil(text3.getPaint().measureText(text3.getText().toString()) + dp(12)));
        int max2 = Math.max(dp(24), (int) Math.ceil(text3.getPaint().getFontMetrics().descent - text3.getPaint().getFontMetrics().ascent));
        row2.addView(text3, new LinearLayout.LayoutParams(max, max2));
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, max2);
        layoutParams.topMargin = dp(10);
        column.addView(row2, layoutParams);
        column.setOnClickListener(new View.OnClickListener() { // from class: kr.co.pocketledger.MainActivity$$ExternalSyntheticLambda12
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                MainActivity.this.lambda$statisticsBarRow$37(str2, view);
            }
        });
        column.setContentDescription(str + " " + won(j));
        this.page.addView(column, new LinearLayout.LayoutParams(-1, -2));
        divider(this.page);
    }

    /* JADX WARN: Multi-variable type inference failed */
    /* JADX WARN: Type inference failed for: r6v0 */
    /* JADX WARN: Type inference failed for: r6v1, types: [boolean, int] */
    /* JADX WARN: Type inference failed for: r6v8 */
    private View statisticsModeSelector() {
        boolean barStatistics = barStatistics();
        LinearLayout row = row();
        int r6 = 0;
        row.setPadding(dp(16), 0, dp(16), 0);
        row.setBackgroundColor(this.SURFACE);
        TextView text = text(getString(R.string.statistics_share), 12, this.colors.muted, false);
        boolean z = true;
        text.setMaxLines(1);
        text.setEllipsize(TextUtils.TruncateAt.END);
        row.addView(text, new LinearLayout.LayoutParams(0, -2, 1.0f));
        LinearLayout row2 = row();
        int i = 2;
        row2.setPadding(dp(2), dp(2), dp(2), dp(2));
        row2.setBackground(shape(this.colors.panel, 6));
        View[] viewArr = new Button[2];
        String[] strArr = {getString(R.string.statistics_pie), getString(R.string.statistics_bar)};
        String[] strArr2 = {"pie", "bar"};
        int dp = dp(64);
        int dp2 = dp(26);
        int i2 = 0;
        while (i2 < i) {
            final String str = strArr2[i2];
            boolean z2 = barStatistics == (i2 == 1);
            Button button = button(strArr[i2], new Runnable() { // from class: kr.co.pocketledger.MainActivity$$ExternalSyntheticLambda25
                @Override // java.lang.Runnable
                public final void run() {
                    MainActivity.this.lambda$statisticsModeSelector$36(str);
                }
            });
            viewArr[i2] = button;
            button.setTextSize(12.0f);
            button.setIncludeFontPadding(false);
            button.setMinWidth(r6);
            button.setMinimumWidth(r6);
            button.setMinHeight(r6);
            button.setMinimumHeight(r6);
            button.setPadding(dp(8), r6, dp(8), r6);
            button.setStateListAnimator(null);
            button.setSelected(z2);
            button.setTextColor(z2 ? this.INK : this.colors.muted);
            button.setTypeface(Typeface.create(z2 ? "sans-serif-medium" : "sans-serif", (int) r6));
            button.setContentDescription(getString(i2 == 0 ? R.string.statistics_choose_pie : R.string.statistics_choose_bar));
            GradientDrawable shape = shape(z2 ? this.SURFACE : r6, 4);
            if (z2) {
                shape.setStroke(dp(1), this.LINE);
            }
            button.setBackground(shape);
            dp = Math.max(dp, (int) Math.ceil(button.getPaint().measureText(strArr[i2]) + dp(16)));
            dp2 = Math.max(dp2, (int) Math.ceil((button.getPaint().getFontMetrics().descent - button.getPaint().getFontMetrics().ascent) + dp(6)));
            i2++;
            z = true;
            r6 = 0;
            i = 2;
        }
        int i3 = i;
        for (int i4 = 0; i4 < i3; i4++) {
            row2.addView(viewArr[i4], new LinearLayout.LayoutParams(dp, dp2));
        }
        row.addView(row2, new LinearLayout.LayoutParams((dp * i3) + dp(4), dp(4) + dp2));
        row.setLayoutParams(new LinearLayout.LayoutParams(-1, Math.max(dp(46), dp2 + dp(20))));
        return row;
    }

    private List<Entry> statsEntries(List<Entry> list) {
        int i = this.statsRange;
        if (i == 1) {
            return weekEntries(list, this.selected);
        }
        if (i != 2) {
            return monthly(list, false);
        }
        ArrayList arrayList = new ArrayList();
        for (Entry entry : list) {
            if (AppSettings.period(this, entry.date).getYear() == this.month.getYear()) {
                arrayList.add(entry);
            }
        }
        return arrayList;
    }

    /* JADX INFO: Access modifiers changed from: private */
    /* renamed from: swipePage, reason: merged with bridge method [inline-methods] */
    public View lambda$render$15(int i) {
        if (this.screen != 0 || !AppSettings.value(this, "swipe", "date").equals("tabs")) {
            return periodPage(i);
        }
        int i2 = this.mode;
        try {
            this.mode = Math.max(0, Math.min(4, i + i2));
            return periodPage(0);
        } finally {
            this.mode = i2;
        }
    }

    private LinearLayout tab(String str, boolean z, Runnable runnable) {
        LinearLayout column = column();
        Button button = button(str, runnable);
        button.setTextColor(z ? this.INK : this.colors.tabMuted);
        button.setTypeface(null, z ? 1 : 0);
        column.addView(button, new LinearLayout.LayoutParams(-1, dp(34)));
        View view = new View(this);
        view.setBackgroundColor(z ? this.ACCENT : 0);
        column.addView(view, new LinearLayout.LayoutParams(-1, dp(3)));
        return column;
    }

    private TextView text(String str, int i, int i2, boolean z) {
        TextView textView = new TextView(this);
        textView.setText(str);
        textView.setTextSize(i);
        textView.setTextColor(i2);
        if (z) {
            textView.setTypeface(null, 1);
        }
        textView.setPadding(0, 0, 0, 0);
        textView.setIncludeFontPadding(false);
        return textView;
    }

    private void totalCell(LinearLayout linearLayout, String str, long j, int i) {
        LinearLayout column = column();
        TextView text = text(str, 12, this.colors.totalLabel, false);
        text.setPadding(0, 0, 0, dp(4));
        text.setGravity(17);
        column.addView(text);
        TextView text2 = text(number(j), 14, i, false);
        text2.setGravity(17);
        text2.setMaxLines(1);
        text2.setAutoSizeTextTypeUniformWithConfiguration(9, 14, 1, 2);
        column.addView(text2);
        weighted(linearLayout, column);
    }

    /* JADX WARN: Type inference failed for: r13v1 */
    /* JADX WARN: Type inference failed for: r13v2, types: [boolean, int] */
    /* JADX WARN: Type inference failed for: r13v9 */
    private void transaction(LinearLayout linearLayout, final Entry entry) {
        LinearLayout.LayoutParams layoutParams;
        int r13;
        LinearLayout row = row();
        row.setPadding(dp(16), 0, dp(16), 0);
        String[] split = entry.category.split(" › ", 2);
        String rootName = split[0];
        String rootIcon = entry.transfer ? "↔" : this.db.categoryIcon(entry.income, split[0]);
        int[] tone = categoryTone(entry.transfer ? "" : split[0], entry.income);
        String badgeText = !rootIcon.isEmpty() ? rootIcon : rootName.isEmpty() ? "·" : rootName.substring(0, rootName.offsetByCodePoints(0, 1));
        TextView badge = text(badgeText, 15, tone[1], true);
        badge.setGravity(17);
        badge.setIncludeFontPadding(false);
        badge.setBackground(shape(tone[0], 14));
        badge.setImportantForAccessibility(2);
        LinearLayout.LayoutParams badgeParams = new LinearLayout.LayoutParams(dp(40), dp(40));
        badgeParams.gravity = 16;
        badgeParams.rightMargin = dp(12);
        row.addView(badge, badgeParams);
        LinearLayout column2 = column();
        column2.setGravity(16);
        LinearLayout row2 = row();
        String partyDisplay = entry.partyDisplay();
        String contentDisplay = entry.contentDisplay();
        InstallmentStore.Info info = this.installmentRows.get(Long.valueOf(entry.id));
        if (info != null) {
            contentDisplay = contentDisplay + " (" + info.number + "/" + info.months + ")";
        }
        TextView text3 = text(contentDisplay, 14, this.INK, false);
        text3.setSingleLine();
        text3.setEllipsize(TextUtils.TruncateAt.END);
        if (partyDisplay.isEmpty() || (entry.note.trim().isEmpty() && entry.remark.isEmpty())) {
            layoutParams = new LinearLayout.LayoutParams(-1, -2);
        } else {
            row2.addView(text3, new LinearLayout.LayoutParams(-2, -2));
            text3 = text(" " + partyDisplay, 11, this.colors.listMuted, false);
            text3.setSingleLine();
            text3.setEllipsize(TextUtils.TruncateAt.END);
            layoutParams = new LinearLayout.LayoutParams(0, -2, 1.0f);
        }
        row2.addView(text3, layoutParams);
        column2.addView(row2);
        text3.setTypeface(Typeface.create("sans-serif-medium", 0));
        text3.setTextSize(15.0f);
        if (!entry.transfer) {
            TextView meta = text(rootName + (split.length > 1 ? " › " + split[1] : "") + " · " + entry.account, 12, this.colors.listMuted, false);
            meta.setSingleLine();
            meta.setEllipsize(TextUtils.TruncateAt.END);
            meta.setPadding(0, dp(2), 0, 0);
            column2.addView(meta);
        }
        if (entry.transfer) {
            TextView text4 = text(entry.account + " → " + entry.toAccount, 11, this.colors.listMuted, false);
            text4.setSingleLine();
            text4.setEllipsize(TextUtils.TruncateAt.END);
            text4.setPadding(0, dp(2), 0, 0);
            column2.addView(text4);
        }
        int i = (!AppSettings.on(this, "show_memo", true) || entry.memo.isEmpty()) ? 0 : 1;
        if (i != 0) {
            int color = getColor(R.color.ledger_memo_text);
            LinearLayout row3 = row();
            row3.setBaselineAligned(false);
            row3.setPadding(0, dp(5), 0, 0);
            ImageView imageView = new ImageView(this);
            imageView.setImageResource(R.drawable.ic_memo);
            imageView.setImageTintList(ColorStateList.valueOf(color));
            imageView.setImportantForAccessibility(2);
            LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(dp(14), dp(14));
            layoutParams2.rightMargin = dp(4);
            row3.addView(imageView, layoutParams2);
            TextView text5 = text(entry.memo, 11, color, false);
            text5.setSingleLine();
            text5.setEllipsize(TextUtils.TruncateAt.END);
            text5.setContentDescription("내역 메모 " + entry.memo);
            row3.addView(text5, new LinearLayout.LayoutParams(0, -2, 1.0f));
            column2.addView(row3);
        }
        if (!entry.transfer || entry.fee <= 0) {
            r13 = 0;
        } else {
            r13 = 0;
            column2.addView(text("수수료 " + won(entry.fee), 10, this.colors.listMuted, false));
        }
        row.addView(column2, new LinearLayout.LayoutParams(r13, -1, 1.0f));
        if (AppSettings.on(this, "memo_button", false)) {
            Button iconButton = iconButton(R.drawable.ic_edit, new Runnable() { // from class: kr.co.pocketledger.MainActivity$$ExternalSyntheticLambda28
                @Override // java.lang.Runnable
                public final void run() {
                    MainActivity.this.lambda$transaction$24(entry);
                }
            });
            iconButton.setContentDescription("내역 메모 수정 " + entry.id);
            row.addView(iconButton, new LinearLayout.LayoutParams(dp(30), dp(44)));
        }
        TextView text6 = text((entry.transfer ? "" : entry.income ? "+" : "-") + number(entry.amount), 15, entry.transfer ? this.colors.listMuted : entry.income ? this.BLUE : this.INK, true);
        text6.setGravity(8388629);
        text6.setSingleLine();
        text6.setAutoSizeTextTypeUniformWithConfiguration(9, 14, 1, 2);
        row.addView(text6, new LinearLayout.LayoutParams(dp(95), -1));
        row.setBackground(new RippleDrawable(ColorStateList.valueOf(355480635), null, shape(this.SURFACE, 0)));
        row.setFocusable(true);
        row.setContentDescription("내역 수정: " + entry.category + " " + (entry.remark.isEmpty() ? entry.note : entry.contentDisplay()) + " " + won(entry.amount) + (entry.remark.isEmpty() ? "" : " " + partyDisplay) + (info != null ? " " + info.label() : ""));
        row.setOnClickListener(new View.OnClickListener() { // from class: kr.co.pocketledger.MainActivity$$ExternalSyntheticLambda29
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                MainActivity.this.lambda$transaction$25(entry, view);
            }
        });
        if (this.registerBulkRows) {
            this.bulk.bind(row, entry);
            if (entry.id == this.pendingSavedEntryId) {
                this.savedEntryRow = row;
                this.savedEntryColor = TransactionColors.color(this, entry.transfer ? 2 : entry.income ? 1 : 0);
            }
        }
        int i2 = 1 + i + ((!entry.transfer || entry.fee <= 0) ? 0 : 1);
        linearLayout.addView(row, new LinearLayout.LayoutParams(-1, dp(Math.max(i2 > 1 ? ((i2 - 2) * 16) + 62 : 60, Math.round((((i2 * 12) + 14) * (getResources().getDisplayMetrics().scaledDensity / getResources().getDisplayMetrics().density) * 1.25f) + 14.0f)))));
    }

    private List<Entry> weekEntries(List<Entry> list, LocalDate localDate) {
        ArrayList arrayList = new ArrayList();
        LocalDate weekStart = weekStart(localDate);
        for (Entry entry : list) {
            if (!entry.date.isBefore(weekStart) && entry.date.isBefore(weekStart.plusDays(7L))) {
                arrayList.add(entry);
            }
        }
        return arrayList;
    }

    private LocalDate weekStart(LocalDate localDate) {
        return AppSettings.week(this, localDate);
    }

    private void weighted(LinearLayout linearLayout, View view) {
        linearLayout.addView(view, new LinearLayout.LayoutParams(0, -2, 1.0f));
    }

    private String won(long j) {
        return number(j) + "원";
    }

    private void yearly(List<Entry> list) {
        int i;
        for (int i2_ = 12; i2_ >= 1; i2_--) {
            final int i2 = i2_;
            final YearMonth of = YearMonth.of(this.month.getYear(), i2);
            ArrayList arrayList = new ArrayList();
            for (Entry entry : list) {
                if (AppSettings.period(this, entry.date).equals(of)) {
                    arrayList.add(entry);
                }
            }
            Summary summary = Summary.total(arrayList);
            LinearLayout sheet = sheet();
            LinearLayout row = row();
            int i3 = 14;
            row.setPadding(dp(14), dp(6), dp(4), dp(6));
            LinearLayout column = column();
            column.addView(text(i2 + "월", 17, this.INK, true));
            column.addView(text(of.atDay(1).format(DateTimeFormatter.ofPattern("MM.dd")) + " ~ " + of.atEndOfMonth().format(DateTimeFormatter.ofPattern("MM.dd")), 10, this.MUTED, false));
            weighted(row, column);
            TextView text = text(won(summary.income), 14, this.BLUE, false);
            text.setGravity(8388613);
            weighted(row, text);
            LinearLayout column2 = column();
            TextView text2 = text(won(summary.expense), 14, this.RED, false);
            text2.setGravity(8388613);
            column2.addView(text2);
            TextView text3 = text(won(summary.balance()), 11, this.MUTED, false);
            text3.setGravity(8388613);
            column2.addView(text3);
            weighted(row, column2);
            row.setFocusable(true);
            row.setContentDescription(i2 + "월 일일 내역");
            row.setOnClickListener(new View.OnClickListener() { // from class: kr.co.pocketledger.MainActivity$$ExternalSyntheticLambda22
                @Override // android.view.View.OnClickListener
                public final void onClick(View view) {
                    MainActivity.this.lambda$yearly$30(of, view);
                }
            });
            sheet.addView(row);
            Button button = button(this.expandedMonth == i2 ? "⌃" : "⌄", new Runnable() { // from class: kr.co.pocketledger.MainActivity$$ExternalSyntheticLambda33
                @Override // java.lang.Runnable
                public final void run() {
                    MainActivity.this.lambda$yearly$31(i2);
                }
            });
            button.setContentDescription(i2 + "월 주별 내역 전환");
            button.setTextSize(11.0f);
            button.setTextColor(this.MUTED);
            row.addView(button, new LinearLayout.LayoutParams(dp(40), dp(48)));
            divider(sheet);
            if (this.expandedMonth == i2) {
                LocalDate weekStart = weekStart(of.atDay(1));
                for (LocalDate ws_ = weekStart(of.atEndOfMonth()); !ws_.isBefore(weekStart); ws_ = ws_.minusWeeks(1L)) {
                    final LocalDate weekStart2 = ws_;
                    long j = 0;
                    long j2 = 0;
                    for (Entry entry2 : weekEntries(list, weekStart2)) {
                        if (entry2.transfer || !entry2.income) {
                            j += entry2.expenseAmount();
                        } else {
                            j2 += entry2.amount;
                        }
                    }
                    LinearLayout row2 = row();
                    row2.setBackgroundColor(this.BG);
                    row2.setPadding(dp(24), dp(4), dp(i3), dp(4));
                    weighted(row2, text(weekStart2.format(DateTimeFormatter.ofPattern("MM.dd")) + " ~ " + weekStart2.plusDays(6L).format(DateTimeFormatter.ofPattern("MM.dd")), 12, this.INK, false));
                    TextView text4 = text(won(j2), 12, this.BLUE, false);
                    text4.setGravity(8388613);
                    weighted(row2, text4);
                    TextView text5 = text(won(j), 12, this.RED, false);
                    text5.setGravity(8388613);
                    weighted(row2, text5);
                    row2.setMinimumHeight(dp(48));
                    row2.setContentDescription(weekStart2 + " 주간 달력 보기");
                    row2.setFocusable(true);
                    row2.setOnClickListener(new View.OnClickListener() { // from class: kr.co.pocketledger.MainActivity$$ExternalSyntheticLambda44
                        @Override // android.view.View.OnClickListener
                        public final void onClick(View view) {
                            MainActivity.this.lambda$yearly$32(weekStart2, view);
                        }
                    });
                    sheet.addView(row2);
                    divider(sheet);
                    i3 = 14;
                }
                i = i2;
                TextView text6 = text("주 합계에는 다른 달에 속한 날짜도 포함됩니다.", 10, this.MUTED, false);
                text6.setPadding(dp(14), dp(4), dp(14), dp(4));
                sheet.addView(text6);
            } else {
                i = i2;
            }
        }
    }

    @Override // android.app.Activity, android.view.ContextThemeWrapper, android.content.ContextWrapper
    protected void attachBaseContext(Context context) {
        super.attachBaseContext(AppSettings.wrap(context));
    }

    void backupFile(boolean z) {
        Intent addCategory = new Intent(z ? "android.intent.action.OPEN_DOCUMENT" : "android.intent.action.CREATE_DOCUMENT").setType("application/json").addCategory("android.intent.category.OPENABLE");
        if (!z) {
            addCategory.putExtra("android.intent.extra.TITLE", "chagok-backup-" + LocalDate.now() + ".json");
        }
        try {
            startActivityForResult(addCategory, z ? 702 : 701);
        } catch (ActivityNotFoundException unused) {
            Toast.makeText(this, "파일 선택 앱을 찾을 수 없습니다", 1).show();
        }
    }

    void exportReceipt(Uri uri) {
        try {
            String type = ReceiptImages.type(this, uri);
            String extensionFromMimeType = type.equals("image/png") ? "png" : type.equals("image/jpeg") ? "jpg" : MimeTypeMap.getSingleton().getExtensionFromMimeType(type);
            if (extensionFromMimeType == null) {
                extensionFromMimeType = "image";
            }
            this.pendingReceiptExport = uri.toString();
            startActivityForResult(new Intent("android.intent.action.CREATE_DOCUMENT").addCategory("android.intent.category.OPENABLE").setType(type).putExtra("android.intent.extra.TITLE", "영수증-" + System.currentTimeMillis() + "." + extensionFromMimeType), 505);
        } catch (Exception unused) {
            Toast.makeText(this, "저장 위치를 열 수 없습니다", 1).show();
        }
    }

    void importDraft(Bundle bundle) {
        editor(null);
        this.activeEditor.restore(bundle);
    }

    void importEntriesFile() {
        try {
            startActivityForResult(new Intent("android.intent.action.OPEN_DOCUMENT").setType("application/json").addCategory("android.intent.category.OPENABLE"), 706);
        } catch (Exception unused) {
            Toast.makeText(this, "파일 선택 앱을 열 수 없습니다", 1).show();
        }
    }

    void importNotification(long j, int i) {
        NotificationInboxStore.Event event = new NotificationInboxStore(this.db).get(j);
        if (event == null || !event.status.equals("pending")) {
            Toast.makeText(this, "이미 처리되었거나 없는 알림입니다", 0).show();
            return;
        }
        if (event.kind.equals("cancel")) {
            Toast.makeText(this, "취소 알림은 관련 내역을 먼저 확인해주세요", 0).show();
            return;
        }
        LedgerScreen.closeAll(this);
        Bundle bundle = new Bundle();
        bundle.putLong("notification_id", j);
        EntryOriginalStore.Source event2 = EntryOriginalStore.Source.event(event);
        if (event2 != null) {
            bundle.putString("original_preview", event2.json());
        }
        bundle.putString("notification_fingerprint", event.fingerprint);
        bundle.putInt("type", i);
        bundle.putString("date", event.date);
        FinancialNotificationParser.Result parse = FinancialNotificationParser.parse(event.title, event.body, event.postedAt, ZoneId.systemDefault());
        bundle.putString("time", parse == null ? event.time : parse.time);
        bundle.putString("field0", event.amount > 0 ? Long.toString(event.amount) : "");
        bundle.putString("field1", i == 2 ? "" : parse == null ? event.party : parse.party);
        bundle.putString("account", i == 2 ? "" : ImportedAsset.match(this.db.assets().list(false), event.appName + "\n" + event.title + "\n" + event.body));
        bundle.putString("destination", "");
        bundle.putBoolean("automatic_account", false);
        importDraft(bundle);
    }

    @Override // android.app.Activity
    protected void onActivityResult(int i, int i2, Intent intent) {
        InputStream openInputStream;
        ArrayList<String> stringArrayListExtra;
        super.onActivityResult(i, i2, intent);
        if (i == 505) {
            if (i2 == -1 && intent != null && intent.getData() != null && !this.pendingReceiptExport.isEmpty()) {
                try {
                    openInputStream = getContentResolver().openInputStream(Uri.parse(this.pendingReceiptExport));
                    try {
                        OutputStream openOutputStream = getContentResolver().openOutputStream(intent.getData());
                        try {
                            if (openInputStream == null || openOutputStream == null) {
                                throw new IOException();
                            }
                            byte[] bArr = new byte[8192];
                            while (true) {
                                int read = openInputStream.read(bArr);
                                if (read == -1) {
                                    break;
                                } else {
                                    openOutputStream.write(bArr, 0, read);
                                }
                            }
                            Toast.makeText(this, "영수증 사진을 저장했습니다", 0).show();
                            if (openOutputStream != null) {
                                openOutputStream.close();
                            }
                            if (openInputStream != null) {
                                openInputStream.close();
                            }
                        } finally {
                        }
                    } finally {
                    }
                } catch (Exception unused) {
                    Toast.makeText(this, "영수증 저장에 실패했습니다", 1).show();
                }
            }
            this.pendingReceiptExport = "";
            return;
        }
        if (i == 504) {
            try {
                if (!this.pendingReceipt.isEmpty()) {
                    Uri parse = Uri.parse(this.pendingReceipt);
                    if (i2 != -1 || this.activeEditor == null) {
                        ReceiptProvider.file(this, parse).delete();
                    } else {
                        ReceiptProvider.validate(this, parse);
                        this.activeEditor.photo(parse);
                    }
                }
            } catch (Exception unused2) {
                Toast.makeText(this, "영수증 사진을 저장하지 못했습니다", 1).show();
            }
            this.pendingReceipt = "";
            return;
        }
        if (i2 != -1 || intent == null) {
            return;
        }
        if (i == 706) {
            try {
                InputStream openInputStream2 = getContentResolver().openInputStream(intent.getData());
                try {
                    if (openInputStream2 == null) {
                        throw new IOException();
                    }
                    reviewEntryImport(BackupStore.read(openInputStream2));
                    if (openInputStream2 != null) {
                        openInputStream2.close();
                        return;
                    }
                    return;
                } finally {
                    if (openInputStream2 != null) {
                        try {
                            openInputStream2.close();
                        } catch (Throwable th) {
                            th.addSuppressed(th);
                        }
                    }
                }
            } catch (Exception unused3) {
                Toast.makeText(this, "가져오기 파일을 읽지 못했습니다", 1).show();
                return;
            }
        }
        if (i != 701 && i != 702) {
            if (i == 501) {
                render();
                for (Entry entry : this.db.all()) {
                    if (entry.id == intent.getLongExtra("entryId", -1L)) {
                        editor(entry);
                        return;
                    }
                }
                return;
            }
            if (i == 502 && this.activeEditor != null && intent.getData() != null) {
                try {
                    this.activeEditor.photo(ReceiptProvider.copy(this, intent.getData()));
                    return;
                } catch (Exception unused4) {
                    Toast.makeText(this, "영수증 사진을 가져오지 못했습니다 (최대 20MB)", 1).show();
                    return;
                }
            } else {
                if (i != 503 || this.activeEditor == null || (stringArrayListExtra = intent.getStringArrayListExtra("android.speech.extra.RESULTS")) == null || stringArrayListExtra.isEmpty()) {
                    return;
                }
                this.activeEditor.voice(stringArrayListExtra.get(0));
                return;
            }
        }
        try {
            if (i == 701) {
                try (OutputStream openOutputStream2 = getContentResolver().openOutputStream(intent.getData())) {
                    if (openOutputStream2 == null) {
                        throw new IOException("파일을 열 수 없습니다");
                    }
                    openOutputStream2.write(BackupStore.export(this, this.db).getBytes(StandardCharsets.UTF_8));
                }
                AppSettings.prefs(this).edit().putString("backup_at", ZonedDateTime.now(ZoneId.of("Asia/Seoul")).format(DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm"))).apply();
                render();
                Toast.makeText(this, "백업을 저장했습니다", 1).show();
                return;
            }
            String read2;
            try (InputStream openInputStream2 = getContentResolver().openInputStream(intent.getData())) {
                if (openInputStream2 == null) {
                    throw new IOException("파일을 열 수 없습니다");
                }
                read2 = BackupStore.read(openInputStream2);
            }
            BackupStore.restore(this, this.db, read2);
            Toast.makeText(this, "백업을 복원했습니다", 1).show();
            recreate();
        } catch (Exception e) {
            Toast.makeText(this, "백업/복원 실패: " + e.getMessage(), 1).show();
        }
    }

    @Override // android.app.Activity
    public void onBackPressed() {
        BulkEntrySelection bulkEntrySelection = this.bulk;
        if (bulkEntrySelection == null || !bulkEntrySelection.lambda$sync$3()) {
            super.onBackPressed();
        }
    }

    @Override // android.app.Activity
    public void onCreate(Bundle bundle) {
        setTheme(R.style.AppTheme);
        super.onCreate(bundle);
        if (bundle != null) {
            this.pendingReceipt = bundle.getString("pending_receipt", "");
            this.pendingReceiptExport = bundle.getString("receipt_export", "");
        }
        UiPalette uiPalette = new UiPalette(this);
        this.colors = uiPalette;
        uiPalette.configureWindow(getWindow());
        this.INK = this.colors.listInk;
        this.ACCENT = this.colors.accent;
        this.MUTED = generalMuted();
        this.BLUE = this.colors.blue;
        this.RED = this.colors.red;
        this.BG = this.colors.background;
        this.LINE = this.colors.line;
        this.SURFACE = this.colors.surface;
        this.db = new LedgerDb(this);
        if (bundle == null) {
            this.mode = AppSettings.number(this, "first_tab", 0);
            this.month = AppSettings.period(this, LocalDate.now());
        }
        SettingsData.generate(this.db, LocalDate.now());
        BulkEntrySelection bulkEntrySelection = new BulkEntrySelection(this, this.db, new Runnable() { // from class: kr.co.pocketledger.MainActivity$$ExternalSyntheticLambda16
            @Override // java.lang.Runnable
            public final void run() {
                MainActivity.this.lambda$onCreate$0();
            }
        });
        this.bulk = bulkEntrySelection;
        if (bundle != null) {
            bulkEntrySelection.restore(bundle);
            this.pendingSavedEntryId = bundle.getLong("pending_saved_entry", 0L);
            this.month = YearMonth.parse(bundle.getString("month", this.month.toString()));
            this.selected = LocalDate.parse(bundle.getString("selected", this.selected.toString()));
            this.expandedMonth = bundle.getInt("expandedMonth");
            this.screen = bundle.getInt("screen");
            this.mode = bundle.getInt("mode");
            this.query = bundle.getString("query", "");
            this.accountFilter = bundle.getString("accountFilter", "");
            this.statsRange = bundle.getInt("statsRange");
            this.incomeStats = bundle.getBoolean("incomeStats");
            this.weeklyCalendar = bundle.getBoolean("weeklyCalendar");
        }
        this.restoringEditor = bundle != null && bundle.containsKey("editorDraft");
        render();
        DeviceFeatures.refresh(this);
        Entry entry = null;
        if (getIntent().getBooleanExtra("quick_entry", false) && bundle == null) {
            editor(null, LocalDate.now());
        }
        if (bundle != null && bundle.containsKey("editorDraft")) {
            Bundle bundle2 = bundle.getBundle("editorDraft");
            for (Entry entry2 : this.db.all()) {
                if (entry2.id == bundle2.getLong("id")) {
                    entry = entry2;
                }
            }
            editor(entry);
            this.activeEditor.restore(bundle2);
        }
        this.restoringEditor = false;
        revealSavedEntry();
        if (StartupAnimation.shouldShow(getIntent(), bundle)) {
            if (AppLock.enabled(this)) {
                getWindow().addFlags(8192);
                if (!AppLock.unlocked) {
                    View childAt = ((FrameLayout) findViewById(android.R.id.content)).getChildAt(0);
                    this.startupMaskedRoot = childAt;
                    childAt.setVisibility(4);
                }
            }
            StartupAnimation startupAnimation = new StartupAnimation(this, new Runnable() { // from class: kr.co.pocketledger.MainActivity$$ExternalSyntheticLambda17
                @Override // java.lang.Runnable
                public final void run() {
                    MainActivity.this.lambda$onCreate$1();
                }
            });
            this.startup = startupAnimation;
            startupAnimation.launch();
        }
    }

    @Override // android.app.Activity
    protected void onDestroy() {
        this.pendingSavedEntryId = 0L;
        this.savedFeedback.cancel();
        BulkEntrySelection bulkEntrySelection = this.bulk;
        if (bulkEntrySelection != null) {
            bulkEntrySelection.destroy();
        }
        NotificationCollection.unobserve(this.notificationUpdates);
        this.notificationShortcut = null;
        this.notificationBadge = null;
        StartupAnimation startupAnimation = this.startup;
        if (startupAnimation != null) {
            startupAnimation.cancel();
        }
        CategoryManager.closeAll(this);
        LedgerScreen.closeAll(this);
        EntryEditorDialog entryEditorDialog = this.activeEditor;
        if (entryEditorDialog != null && entryEditorDialog.isShowing()) {
            this.activeEditor.dismiss();
        }
        this.db.close();
        super.onDestroy();
    }

    @Override // android.app.Activity
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        boolean z = this.resumed;
        this.resumed = false;
        StartupAnimation startupAnimation = this.startup;
        if (startupAnimation != null) {
            startupAnimation.cancel();
        }
        this.resumed = z;
        setIntent(intent);
        if (intent.getBooleanExtra("quick_entry", false)) {
            editor(null, LocalDate.now());
        }
        finishStartupProtection();
    }

    @Override // android.app.Activity
    protected void onPause() {
        this.savedFeedback.cancel();
        this.resumed = false;
        StartupAnimation startupAnimation = this.startup;
        if (startupAnimation != null) {
            startupAnimation.cancel();
        }
        super.onPause();
    }

    @Override // android.app.Activity
    protected void onResume() {
        super.onResume();
        this.resumed = true;
        NotificationCollection.ensureBound(this);
        if (this.startup == null) {
            finishStartupProtection();
        }
        revealSavedEntry();
    }

    @Override // android.app.Activity
    protected void onSaveInstanceState(Bundle bundle) {
        super.onSaveInstanceState(bundle);
        bundle.putString("pending_receipt", this.pendingReceipt);
        bundle.putString("receipt_export", this.pendingReceiptExport);
        this.bulk.save(bundle);
        bundle.putLong("pending_saved_entry", this.pendingSavedEntryId);
        EntryEditorDialog entryEditorDialog = this.activeEditor;
        if (entryEditorDialog != null && entryEditorDialog.isShowing()) {
            bundle.putBundle("editorDraft", this.activeEditor.draft());
        }
        bundle.putString("month", this.month.toString());
        bundle.putString("selected", this.selected.toString());
        bundle.putInt("expandedMonth", this.expandedMonth);
        bundle.putInt("screen", this.screen);
        bundle.putInt("mode", this.mode);
        bundle.putString("query", this.query);
        bundle.putString("accountFilter", this.accountFilter);
        bundle.putInt("statsRange", this.statsRange);
        bundle.putBoolean("incomeStats", this.incomeStats);
        bundle.putBoolean("weeklyCalendar", this.weeklyCalendar);
    }

    @Override // android.app.Activity
    protected void onStart() {
        super.onStart();
        NotificationCollection.observe(this.notificationUpdates);
        refreshNotificationBadge();
    }

    @Override // android.app.Activity
    protected void onStop() {
        NotificationCollection.unobserve(this.notificationUpdates);
        super.onStop();
    }

    void openBudgetSettings() {
        lambda$budgets$40(this.month);
    }

    /* JADX INFO: Access modifiers changed from: package-private */
    /* renamed from: openSection, reason: merged with bridge method [inline-methods] */
    public void lambda$render$17(int i) {
        this.pendingSavedEntryId = 0L;
        this.savedFeedback.cancel();
        this.bulk.clear();
        EntryEditorDialog entryEditorDialog = this.activeEditor;
        if (entryEditorDialog != null && entryEditorDialog.isShowing()) {
            this.activeEditor.dismiss();
        }
        LocalDate now = LocalDate.now();
        this.selected = now;
        this.month = AppSettings.period(this, now);
        this.expandedMonth = 0;
        this.screen = i;
        render();
    }

    void refreshSettings() {
        UiPalette uiPalette = new UiPalette(this);
        this.colors = uiPalette;
        this.INK = uiPalette.listInk;
        this.ACCENT = this.colors.accent;
        this.MUTED = generalMuted();
        this.BLUE = this.colors.blue;
        this.RED = this.colors.red;
        this.BG = this.colors.background;
        this.LINE = this.colors.line;
        this.SURFACE = this.colors.surface;
        render();
        FinanceWidget.update(this);
    }

    void reviewEntryImport(String str) {
        try {
            final EntryImport entryImport = new EntryImport(str);
            EntryImport.Result preview = entryImport.preview(this.db);
            new AlertDialog.Builder(this).setTitle("편한가계부 내역 가져오기").setMessage("파일 " + entryImport.entries.size() + "건\n새로 추가 " + preview.added + "건 · 같은 내역 제외 " + preview.skipped + "건\n\n기존 내역은 삭제하거나 덮어쓰지 않습니다. 날짜·시각·금액·분류·자산·내용·메모가 모두 같은 내역은 중복 수만큼 제외합니다. 할부 내역은 파일에 적힌 월별 기록 그대로 추가합니다. 사진·자산의 기초 잔액은 포함되지 않습니다.").setNegativeButton("취소", (DialogInterface.OnClickListener) null).setPositiveButton("내역 추가", new DialogInterface.OnClickListener() { // from class: kr.co.pocketledger.MainActivity$$ExternalSyntheticLambda54
                @Override // android.content.DialogInterface.OnClickListener
                public final void onClick(DialogInterface dialogInterface, int i) {
                    MainActivity.this.lambda$reviewEntryImport$50(entryImport, dialogInterface, i);
                }
            }).show();
        } catch (Exception e) {
            Toast.makeText(this, "가져오기 파일을 확인해주세요: " + e.getMessage(), 1).show();
        }
    }

    void reviewNotificationEntry(Entry entry) {
        LedgerScreen.closeAll(this);
        editor(entry);
    }

    void reviewStatisticsEntry(Entry entry, final Runnable runnable) {
        editor(entry);
        this.activeEditor.setOnDismissListener(new DialogInterface.OnDismissListener() { // from class: kr.co.pocketledger.MainActivity$$ExternalSyntheticLambda37
            @Override // android.content.DialogInterface.OnDismissListener
            public final void onDismiss(DialogInterface dialogInterface) {
                MainActivity.this.lambda$reviewStatisticsEntry$35(runnable, dialogInterface);
            }
        });
    }
}
