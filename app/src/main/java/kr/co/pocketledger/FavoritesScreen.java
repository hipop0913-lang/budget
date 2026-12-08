package kr.co.pocketledger;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.database.sqlite.SQLiteException;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.text.NumberFormat;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import kr.co.pocketledger.AutoDebitStore;
import kr.co.pocketledger.FavoriteStore;

/* loaded from: classes.dex */
final class FavoritesScreen extends LedgerScreen {
    private final Runnable add;
    private boolean automaticTab;
    private final LedgerDb db;
    private final AutoDebitStore schedules;
    private final Consumer<FavoriteStore.Item> select;
    private final FavoriteStore store;

    private FavoritesScreen(Activity activity, LedgerDb ledgerDb, Consumer<FavoriteStore.Item> consumer, Runnable runnable) {
        super(activity);
        this.db = ledgerDb;
        this.store = new FavoriteStore(ledgerDb);
        this.schedules = new AutoDebitStore(ledgerDb);
        this.select = consumer;
        this.add = runnable;
        render();
    }

    private void connect(final FavoriteStore.Item item) {
        final List<AutoDebitStore.Plan> all = this.schedules.all();
        if (all.isEmpty()) {
            failure("먼저 정기지출 일정을 등록해주세요.");
            return;
        }
        String[] strArr = new String[all.size()];
        for (int i = 0; i < all.size(); i++) {
            strArr[i] = all.get(i).name + " · 매월 " + all.get(i).day + "일 · " + won(all.get(i).amount);
        }
        new AlertDialog.Builder(this.activity).setTitle("연결할 일정 선택").setItems(strArr, new DialogInterface.OnClickListener() { // from class: kr.co.pocketledger.FavoritesScreen$$ExternalSyntheticLambda18
            @Override // android.content.DialogInterface.OnClickListener
            public final void onClick(DialogInterface dialogInterface, int i2) {
                FavoritesScreen.this.lambda$connect$10(all, item, dialogInterface, i2);
            }
        }).setNegativeButton("취소", (DialogInterface.OnClickListener) null).show();
    }

    private void editPlan(final AutoDebitStore.Plan plan, final FavoriteStore.Item item) {
        final Entry source = item == null ? plan == null ? null : this.schedules.source(plan.id) : item.entry;
        new AutoDebitEditor(this.activity, this.db, plan, item != null ? item.entry : null, new Runnable() { // from class: kr.co.pocketledger.FavoritesScreen$$ExternalSyntheticLambda16
            @Override // java.lang.Runnable
            public final void run() {
                FavoritesScreen.this.render();
            }
        }, source == null ? null : new Runnable() { // from class: kr.co.pocketledger.FavoritesScreen$$ExternalSyntheticLambda15
            @Override // java.lang.Runnable
            public final void run() {
                FavoritesScreen.this.lambda$editPlan$4(item, plan, source);
            }
        }).show();
    }

    private void empty(LinearLayout linearLayout, String str, String str2) {
        TextView text = text(str, 17, this.colors.ink);
        text.setPadding(dp(20), dp(20), dp(20), dp(12));
        linearLayout.addView(text);
        TextView text2 = text(str2, 13, this.colors.muted);
        text2.setPadding(dp(20), 0, dp(20), dp(20));
        linearLayout.addView(text2);
    }

    private void heading(LinearLayout linearLayout, String str, String str2) {
        LinearLayout row = row();
        row.setPadding(dp(18), 0, dp(18), 0);
        row.addView(text(str, 12, this.colors.listMuted), new LinearLayout.LayoutParams(0, -2, 1.0f));
        row.addView(text(str2, 11, this.colors.listMuted));
        linearLayout.addView(row, new LinearLayout.LayoutParams(-1, dp(30)));
    }

    /* JADX WARN: Multi-variable type inference failed */
    /* JADX WARN: Type inference failed for: r15v0, types: [android.widget.LinearLayout] */
    /* JADX WARN: Type inference failed for: r3v18, types: [android.view.View] */
    private void item(LinearLayout linearLayout, final FavoriteStore.Item item, boolean z) {
        LinearLayout.LayoutParams layoutParams;
        View button;
        StringBuilder append;
        String str;
        Entry entry = item.entry;
        int i = entry.transfer ? 2 : entry.income ? 1 : 0;
        int color = TransactionColors.color(this.activity, i);
        LinearLayout col = col();
        col.setBackgroundColor(this.colors.surface);
        col.setPadding(dp(16), dp(6), dp(12), dp(6));
        LinearLayout row = row();
        TextView text = text(i == 2 ? "이체" : i == 1 ? "수입" : "지출", 11, color);
        text.setGravity(17);
        text.setBackground(shape((16777215 & color) | 369098752, 4));
        row.addView(text, new LinearLayout.LayoutParams(dp(32), dp(22)));
        TextView text2 = text(item.name, 15, this.colors.ink);
        text2.setSingleLine();
        text2.setEllipsize(TextUtils.TruncateAt.END);
        text2.setPadding(dp(8), 0, dp(8), 0);
        row.addView(text2, new LinearLayout.LayoutParams(0, -2, 1.0f));
        row.addView(text(NumberFormat.getIntegerInstance(Locale.KOREA).format(entry.amount) + "원", 15, color));
        if (z) {
            View view = new View(this.activity);
            layoutParams = new LinearLayout.LayoutParams(dp(28), dp(28));
            button = view;
        } else {
            Button button2 = button("⋮", new Runnable() { // from class: kr.co.pocketledger.FavoritesScreen$$ExternalSyntheticLambda4
                @Override // java.lang.Runnable
                public final void run() {
                    FavoritesScreen.this.lambda$item$11(item);
                }
            });
            button2.setTextColor(this.colors.muted);
            button2.setTextSize(20.0f);
            button2.setContentDescription("즐겨찾기 관리 " + item.name);
            layoutParams = new LinearLayout.LayoutParams(dp(28), dp(28));
            button = button2;
        }
        row.addView(button, layoutParams);
        col.addView(row);
        if (entry.transfer) {
            append = new StringBuilder().append(entry.account).append(" → ");
            str = entry.toAccount;
        } else {
            append = new StringBuilder().append(this.db.displayCategory(entry.income, entry.category)).append(" · ");
            str = entry.account;
        }
        TextView text3 = text(append.append(str).toString(), 12, this.colors.muted);
        text3.setPadding(dp(40), dp(3), 0, 0);
        col.addView(text3);
        col.setContentDescription((z ? "자동이체" : "즐겨찾기") + " 불러오기 " + item.name);
        col.setFocusable(true);
        col.setOnClickListener(new View.OnClickListener() { // from class: kr.co.pocketledger.FavoritesScreen$$ExternalSyntheticLambda5
            @Override // android.view.View.OnClickListener
            public final void onClick(View view2) {
                FavoritesScreen.this.lambda$item$12(item, view2);
            }
        });
        linearLayout.addView(col);
        divider(linearLayout);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$connect$10(List list, final FavoriteStore.Item item, DialogInterface dialogInterface, int i) {
        final AutoDebitStore.Plan plan = (AutoDebitStore.Plan) list.get(i);
        new AlertDialog.Builder(this.activity).setTitle(plan.name + " 일정에 연결할까요?").setMessage("기존 일정의 날짜와 예정 금액은 유지됩니다.").setNegativeButton("취소", (DialogInterface.OnClickListener) null).setPositiveButton("연결", new DialogInterface.OnClickListener() { // from class: kr.co.pocketledger.FavoritesScreen$$ExternalSyntheticLambda17
            @Override // android.content.DialogInterface.OnClickListener
            public final void onClick(DialogInterface dialogInterface2, int i2) {
                FavoritesScreen.this.lambda$connect$9(plan, item, dialogInterface2, i2);
            }
        }).show();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$connect$9(AutoDebitStore.Plan plan, FavoriteStore.Item item, DialogInterface dialogInterface, int i) {
        try {
            this.schedules.link(plan.id, item.entry);
            render();
        } catch (SQLiteException | IllegalArgumentException unused) {
            failure("일정과 원본 내역을 다시 확인해주세요.");
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$editPlan$4(FavoriteStore.Item item, AutoDebitStore.Plan plan, Entry entry) {
        dismiss();
        this.select.accept(new FavoriteStore.Item(item == null ? -plan.id : item.id, item == null ? plan.name : item.name, entry));
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$item$12(FavoriteStore.Item item, View view) {
        dismiss();
        this.select.accept(item);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$menu$13(FavoriteStore.Item item, DialogInterface dialogInterface, int i) {
        this.store.delete(item.id);
        render();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$menu$14(FavoriteStore.Item item, EditText editText, AlertDialog alertDialog, View view) {
        try {
            this.store.rename(item.id, editText.getText().toString());
            alertDialog.dismiss();
            render();
        } catch (IllegalArgumentException e) {
            editText.setError(e.getMessage());
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$menu$15(final AlertDialog alertDialog, final FavoriteStore.Item item, final EditText editText, DialogInterface dialogInterface) {
        alertDialog.getButton(-1).setOnClickListener(new View.OnClickListener() { // from class: kr.co.pocketledger.FavoritesScreen$$ExternalSyntheticLambda0
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                FavoritesScreen.this.lambda$menu$14(item, editText, alertDialog, view);
            }
        });
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$menu$16(final FavoriteStore.Item item, DialogInterface dialogInterface, int i) {
        if (i == 1) {
            new AlertDialog.Builder(this.activity).setTitle("즐겨찾기를 삭제할까요?").setNegativeButton("취소", (DialogInterface.OnClickListener) null).setPositiveButton("삭제", new DialogInterface.OnClickListener() { // from class: kr.co.pocketledger.FavoritesScreen$$ExternalSyntheticLambda10
                @Override // android.content.DialogInterface.OnClickListener
                public final void onClick(DialogInterface dialogInterface2, int i2) {
                    FavoritesScreen.this.lambda$menu$13(item, dialogInterface2, i2);
                }
            }).show();
            return;
        }
        final EditText editText = new EditText(this.activity);
        editText.setSingleLine();
        editText.setText(item.name);
        final AlertDialog create = new AlertDialog.Builder(this.activity).setTitle("즐겨찾기 이름").setView(editText).setNegativeButton("취소", (DialogInterface.OnClickListener) null).setPositiveButton("저장", (DialogInterface.OnClickListener) null).create();
        create.setOnShowListener(new DialogInterface.OnShowListener() { // from class: kr.co.pocketledger.FavoritesScreen$$ExternalSyntheticLambda11
            @Override // android.content.DialogInterface.OnShowListener
            public final void onShow(DialogInterface dialogInterface2) {
                FavoritesScreen.this.lambda$menu$15(create, item, editText, dialogInterface2);
            }
        });
        create.show();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$planRow$3(AutoDebitStore.Plan plan, View view) {
        editPlan(plan, null);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$render$1() {
        if (this.automaticTab) {
            editPlan(null, null);
        } else {
            dismiss();
            this.add.run();
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$render$2(boolean z) {
        if (this.automaticTab != z) {
            this.automaticTab = z;
            render();
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$sourceActions$7(FavoriteStore.Item item, DialogInterface dialogInterface, int i) {
        try {
            this.schedules.exclude(item.entry);
            render();
        } catch (SQLiteException | IllegalArgumentException unused) {
            failure("내역을 확인한 후 다시 시도해주세요.");
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$sourceActions$8(final FavoriteStore.Item item, DialogInterface dialogInterface, int i) {
        if (i == 0) {
            dismiss();
            this.select.accept(item);
        } else if (i == 1) {
            connect(item);
        } else {
            new AlertDialog.Builder(this.activity).setTitle("목록에서 제외할까요?").setMessage("가계부에 입력한 내역은 유지됩니다.").setNegativeButton("취소", (DialogInterface.OnClickListener) null).setPositiveButton("제외", new DialogInterface.OnClickListener() { // from class: kr.co.pocketledger.FavoritesScreen$$ExternalSyntheticLambda12
                @Override // android.content.DialogInterface.OnClickListener
                public final void onClick(DialogInterface dialogInterface2, int i2) {
                    FavoritesScreen.this.lambda$sourceActions$7(item, dialogInterface2, i2);
                }
            }).show();
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$unassignedRow$6(FavoriteStore.Item item, View view) {
        editPlan(null, item);
    }

    /* JADX INFO: Access modifiers changed from: private */
    /* renamed from: menu, reason: merged with bridge method [inline-methods] */
    public void lambda$item$11(final FavoriteStore.Item item) {
        new AlertDialog.Builder(this.activity).setTitle(item.name).setItems(new String[]{"이름 변경", "삭제"}, new DialogInterface.OnClickListener() { // from class: kr.co.pocketledger.FavoritesScreen$$ExternalSyntheticLambda2
            @Override // android.content.DialogInterface.OnClickListener
            public final void onClick(DialogInterface dialogInterface, int i) {
                FavoritesScreen.this.lambda$menu$16(item, dialogInterface, i);
            }
        }).show();
    }

    private void planRow(LinearLayout linearLayout, final AutoDebitStore.Plan plan) {
        LinearLayout row = row();
        row.setBackgroundColor(this.colors.surface);
        row.setPadding(dp(16), dp(8), dp(16), dp(8));
        row.setMinimumHeight(dp(60));
        LinearLayout col = col();
        col.setGravity(17);
        int dayOfMonth = plan.occurrence(YearMonth.now()).getDayOfMonth();
        TextView text = text(dayOfMonth + "일", 21, this.colors.ink);
        text.setTypeface(Typeface.create("sans-serif-medium", 0));
        col.addView(text);
        TextView text2 = text(plan.day == 31 ? "매월 말일" : dayOfMonth != plan.day ? "매월 " + plan.day + "일" : "매월", 10, this.colors.listMuted);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-2, -2);
        layoutParams.topMargin = dp(2);
        col.addView(text2, layoutParams);
        row.addView(col, new LinearLayout.LayoutParams(dp(48), -2));
        View view = new View(this.activity);
        view.setBackgroundColor(this.colors.line);
        LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(dp(1), dp(34));
        layoutParams2.setMargins(dp(10), 0, dp(14), 0);
        row.addView(view, layoutParams2);
        LinearLayout col2 = col();
        TextView text3 = text(plan.name, 15, this.colors.ink);
        text3.setSingleLine();
        text3.setEllipsize(TextUtils.TruncateAt.END);
        col2.addView(text3);
        TextView text4 = text(this.schedules.method(plan) + " · " + this.schedules.assetName(plan), 12, this.colors.listMuted);
        text4.setMaxLines(2);
        text4.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams layoutParams3 = new LinearLayout.LayoutParams(-1, -2);
        layoutParams3.topMargin = dp(3);
        col2.addView(text4, layoutParams3);
        row.addView(col2, new LinearLayout.LayoutParams(0, -2, 1.0f));
        TextView text5 = text(won(plan.amount), 16, this.colors.red);
        text5.setTypeface(Typeface.create("sans-serif-medium", 0));
        text5.setSingleLine();
        text5.setPadding(dp(8), 0, 0, 0);
        row.addView(text5);
        row.setContentDescription("정기지출 일정 " + plan.name);
        row.setFocusable(true);
        row.setOnClickListener(new View.OnClickListener() { // from class: kr.co.pocketledger.FavoritesScreen$$ExternalSyntheticLambda1
            @Override // android.view.View.OnClickListener
            public final void onClick(View view2) {
                FavoritesScreen.this.lambda$planRow$3(plan, view2);
            }
        });
        linearLayout.addView(row, new LinearLayout.LayoutParams(-1, -2));
        divider(linearLayout);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void render() {
        this.root.removeAllViews();
        this.root.setBackgroundColor(this.colors.background);
        LinearLayout linearLayout = toolbar("즐겨찾기", new Runnable() { // from class: kr.co.pocketledger.FavoritesScreen$$ExternalSyntheticLambda7
            @Override // java.lang.Runnable
            public final void run() {
                FavoritesScreen.this.dismiss();
            }
        });
        linearLayout.setBackgroundColor(this.colors.surface);
        Button button = button("＋ 추가", new Runnable() { // from class: kr.co.pocketledger.FavoritesScreen$$ExternalSyntheticLambda8
            @Override // java.lang.Runnable
            public final void run() {
                FavoritesScreen.this.lambda$render$1();
            }
        });
        button.setTextColor(this.colors.red);
        button.setContentDescription(this.automaticTab ? "정기지출 일정 추가" : "즐겨찾기 새로 추가");
        linearLayout.addView(button, new LinearLayout.LayoutParams(dp(76), dp(42)));
        LinearLayout row = row();
        row.setBackgroundColor(this.colors.surface);
        int i = 0;
        while (i < 2) {
            final boolean z = i == 1;
            LinearLayout col = col();
            Button button2 = button(z ? "정기지출" : "즐겨찾기", new Runnable() { // from class: kr.co.pocketledger.FavoritesScreen$$ExternalSyntheticLambda9
                @Override // java.lang.Runnable
                public final void run() {
                    FavoritesScreen.this.lambda$render$2(z);
                }
            });
            button2.setContentDescription(z ? "정기지출 탭" : "즐겨찾기 탭");
            button2.setSelected(this.automaticTab == z);
            button2.setTextColor(this.automaticTab == z ? this.colors.ink : this.colors.muted);
            button2.setTextSize(15.0f);
            if (this.automaticTab == z) {
                button2.setTypeface(null, 1);
            }
            col.addView(button2, new LinearLayout.LayoutParams(-1, dp(43)));
            View view = new View(this.activity);
            view.setBackgroundColor(this.automaticTab == z ? this.colors.red : this.colors.line);
            col.addView(view, new LinearLayout.LayoutParams(-1, dp(3)));
            row.addView(col, new LinearLayout.LayoutParams(0, -2, 1.0f));
            i++;
        }
        this.root.addView(row);
        ScrollView scrollView = new ScrollView(this.activity);
        scrollView.setFillViewport(true);
        LinearLayout col2 = col();
        scrollView.addView(col2);
        this.root.addView(scrollView, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        if (this.automaticTab) {
            scheduleList(col2);
            return;
        }
        TextView text = text("저장한 내역을 선택해 입력하세요.", 13, this.colors.muted);
        text.setPadding(dp(16), dp(8), dp(16), dp(8));
        col2.addView(text);
        List<FavoriteStore.Item> all = this.store.all();
        section(col2, "즐겨찾기", all.size());
        if (all.isEmpty()) {
            empty(col2, "등록한 즐겨찾기가 없어요", "입력 화면에서 하단 별을 눌러 추가하세요.");
            return;
        }
        Iterator<FavoriteStore.Item> it = all.iterator();
        while (it.hasNext()) {
            item(col2, it.next(), false);
        }
    }

    private void scheduleList(LinearLayout linearLayout) {
        List<AutoDebitStore.Plan> all = this.schedules.all();
        List<FavoriteStore.Item> unassigned = this.schedules.unassigned();
        AutoDebitStore.Totals totals = this.schedules.totals();
        LinearLayout col = col();
        col.setContentDescription("정기지출 구역 " + (all.size() + unassigned.size()) + "건");
        col.setBackgroundColor(this.colors.surface);
        int i = 12;
        col.setPadding(dp(16), dp(12), dp(16), dp(10));
        LinearLayout row = row();
        int i2 = 0;
        row.addView(text("월 예정 금액", 13, this.colors.listMuted), new LinearLayout.LayoutParams(0, -2, 1.0f));
        row.addView(text("매월 반복 " + totals.count + "건", 11, this.colors.listMuted));
        col.addView(row);
        TextView text = text(won(totals.total), 24, this.colors.red);
        text.setTypeface(Typeface.create("sans-serif-medium", 0));
        text.setSingleLine();
        int i3 = 1;
        int i4 = 2;
        text.setAutoSizeTextTypeUniformWithConfiguration(18, 29, 1, 2);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.topMargin = dp(5);
        col.addView(text, layoutParams);
        LinearLayout row2 = row();
        String[][] strArr = {new String[]{"카드", won(totals.card)}, new String[]{"계좌", won(totals.bank)}};
        int i5 = 0;
        while (i5 < i4) {
            String[] strArr2 = strArr[i5];
            LinearLayout row3 = row();
            int i6 = i3;
            TextView text2 = text(strArr2[i2], i, this.colors.listMuted);
            text2.setPadding(i2, i2, dp(9), i2);
            row3.addView(text2);
            TextView text3 = text(strArr2[i6], 13, this.colors.ink);
            text3.setSingleLine();
            text3.setAutoSizeTextTypeUniformWithConfiguration(9, 13, i6, 2);
            row3.addView(text3, new LinearLayout.LayoutParams(0, -2, 1.0f));
            row2.addView(row3, new LinearLayout.LayoutParams(0, -2, 1.0f));
            i5++;
            i3 = 1;
            i4 = 2;
            i = 12;
            i2 = 0;
        }
        LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(-1, -2);
        layoutParams2.topMargin = dp(8);
        col.addView(row2, layoutParams2);
        if (totals.other > 0) {
            TextView text4 = text("기타·삭제된 자산 " + won(totals.other), 12, this.colors.listMuted);
            text4.setPadding(0, dp(10), 0, 0);
            col.addView(text4);
        }
        linearLayout.addView(col);
        heading(linearLayout, "결제·출금 일정", "날짜순");
        Iterator<AutoDebitStore.Plan> it = all.iterator();
        while (it.hasNext()) {
            planRow(linearLayout, it.next());
        }
        if (all.isEmpty()) {
            empty(linearLayout, "등록한 일정이 없어요", "아래 내역의 결제일을 지정하거나 + 추가를 눌러주세요.");
        }
        heading(linearLayout, "일정 미설정", unassigned.size() + "건");
        Iterator<FavoriteStore.Item> it2 = unassigned.iterator();
        while (it2.hasNext()) {
            unassignedRow(linearLayout, it2.next());
        }
        if (unassigned.isEmpty() && all.isEmpty()) {
            empty(linearLayout, "등록한 정기지출이 없어요", "정기지출을 체크하고 지출 내역을 저장하면 표시됩니다.");
        }
        TextView text5 = text("등록한 일정 기준입니다. 항목을 눌러 수정하세요.", 11, this.colors.listMuted);
        text5.setPadding(dp(18), dp(14), dp(18), dp(18));
        linearLayout.addView(text5);
        ArrayList arrayList = new ArrayList();
        for (FavoriteStore.Item item : this.store.automatic()) {
            if (item.entry.income || item.entry.transfer) {
                arrayList.add(item);
            }
        }
        if (arrayList.isEmpty()) {
            return;
        }
        heading(linearLayout, "수입·계좌이동 자동거래", arrayList.size() + "건");
        Iterator it3 = arrayList.iterator();
        while (it3.hasNext()) {
            item(linearLayout, (FavoriteStore.Item) it3.next(), true);
        }
    }

    private void section(LinearLayout linearLayout, String str, int i) {
        LinearLayout row = row();
        row.setPadding(dp(16), 0, dp(16), 0);
        row.addView(text(str, 13, this.colors.muted), new LinearLayout.LayoutParams(0, -2, 1.0f));
        row.addView(text(i + "건", 12, this.colors.muted));
        row.setContentDescription(str + " 구역 " + i + "건");
        linearLayout.addView(row, new LinearLayout.LayoutParams(-1, dp(30)));
    }

    static void show(Activity activity, LedgerDb ledgerDb, Consumer<FavoriteStore.Item> consumer, Runnable runnable, final Runnable runnable2) {
        FavoritesScreen favoritesScreen = new FavoritesScreen(activity, ledgerDb, consumer, runnable);
        favoritesScreen.setOnDismissListener(new DialogInterface.OnDismissListener() { // from class: kr.co.pocketledger.FavoritesScreen$$ExternalSyntheticLambda6
            @Override // android.content.DialogInterface.OnDismissListener
            public final void onDismiss(DialogInterface dialogInterface) {
                runnable2.run();
            }
        });
        favoritesScreen.show();
    }

    /* JADX INFO: Access modifiers changed from: private */
    /* renamed from: sourceActions, reason: merged with bridge method [inline-methods] */
    public void lambda$unassignedRow$5(final FavoriteStore.Item item) {
        new AlertDialog.Builder(this.activity).setTitle(item.name).setItems(new String[]{"내역 불러오기", "기존 일정에 연결", "목록에서 제외"}, new DialogInterface.OnClickListener() { // from class: kr.co.pocketledger.FavoritesScreen$$ExternalSyntheticLambda3
            @Override // android.content.DialogInterface.OnClickListener
            public final void onClick(DialogInterface dialogInterface, int i) {
                FavoritesScreen.this.lambda$sourceActions$8(item, dialogInterface, i);
            }
        }).show();
    }

    private void unassignedRow(LinearLayout linearLayout, final FavoriteStore.Item item) {
        LinearLayout col = col();
        col.setPadding(dp(16), dp(7), dp(12), dp(7));
        col.setBackgroundColor(this.colors.surface);
        LinearLayout row = row();
        TextView text = text(item.name, 14, this.colors.ink);
        text.setSingleLine();
        text.setEllipsize(TextUtils.TruncateAt.END);
        row.addView(text, new LinearLayout.LayoutParams(0, -2, 1.0f));
        row.addView(text(won(item.entry.amount), 14, this.colors.ink));
        Button button = button("⋮", new Runnable() { // from class: kr.co.pocketledger.FavoritesScreen$$ExternalSyntheticLambda13
            @Override // java.lang.Runnable
            public final void run() {
                FavoritesScreen.this.lambda$unassignedRow$5(item);
            }
        });
        button.setTextSize(20.0f);
        button.setContentDescription("정기지출 관리 " + item.name);
        row.addView(button, new LinearLayout.LayoutParams(dp(28), dp(28)));
        col.addView(row);
        TextView text2 = text(item.entry.account + " · 날짜·주기 설정 ›", 12, this.colors.listMuted);
        text2.setPadding(0, dp(3), 0, 0);
        col.addView(text2);
        col.setContentDescription("정기지출 일정 설정 " + item.name);
        col.setOnClickListener(new View.OnClickListener() { // from class: kr.co.pocketledger.FavoritesScreen$$ExternalSyntheticLambda14
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                FavoritesScreen.this.lambda$unassignedRow$6(item, view);
            }
        });
        linearLayout.addView(col);
        divider(linearLayout);
    }

    private static String won(long j) {
        return NumberFormat.getIntegerInstance(Locale.KOREA).format(j) + "원";
    }
}
