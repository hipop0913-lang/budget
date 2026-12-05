package kr.co.pocketledger;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.app.Dialog;
import android.content.DialogInterface;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.text.InputFilter;
import android.view.ContextThemeWrapper;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.DatePicker;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import android.window.OnBackInvokedCallback;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import kr.co.pocketledger.BulkEntryStore;

/* loaded from: classes.dex */
final class BulkEntrySelection {
    private final Activity activity;
    private OnBackInvokedCallback backCallback;
    private final Runnable changed;
    private UiPalette colors;
    private TextView count;
    private final LedgerDb db;
    private LinearLayout dock;
    private LinearLayout header;
    private View pager;
    private PopupWindow popup;
    private FrameLayout sheet;
    private LinearLayout status;
    private final BulkEntryStore store;
    private TextView total;
    private final LinkedHashSet<Long> selected = new LinkedHashSet<>();
    private final Map<Long, Drawable> rowBackgrounds = new HashMap();
    private final Map<Long, Entry> entries = new LinkedHashMap();
    private final Map<Long, View> rows = new HashMap();
    private final List<Dialog> dialogs = new ArrayList();
    private final List<View> normal = new ArrayList();

    BulkEntrySelection(Activity activity, LedgerDb ledgerDb, Runnable runnable) {
        this.activity = activity;
        this.db = ledgerDb;
        this.changed = runnable;
        this.store = new BulkEntryStore(ledgerDb);
        this.colors = new UiPalette(activity);
    }

    private boolean apply(List<Entry> list, BulkEntryStore.Field field, String str) {
        try {
            this.store.apply(list, field, str);
            closeTransient();
            this.changed.run();
            toast(field == BulkEntryStore.Field.DELETE ? "선택한 내역을 삭제했습니다" : "선택한 내역을 수정했습니다");
            return true;
        } catch (RuntimeException e) {
            failure(e);
            return false;
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void asset() {
        closePopup();
        final List<Entry> targets = targets();
        if (targets.isEmpty()) {
            return;
        }
        boolean zAll = true;
        boolean z2 = false;
        for (Entry entry : targets) {
            z2 |= entry.transfer;
            zAll &= entry.transfer;
        }
        final boolean z = zAll;
        if (!z2) {
            assetPanel(targets, BulkEntryStore.Field.ACCOUNT);
            return;
        }
        AlertDialog.Builder title = builder().setTitle("변경할 자산");
        String[] strArr = new String[2];
        strArr[0] = z ? "출금 자산 변경" : "자산·출금 자산 변경";
        strArr[1] = "입금 자산 변경 (이체)";
        show(title.setItems(strArr, new DialogInterface.OnClickListener() { // from class: kr.co.pocketledger.BulkEntrySelection$$ExternalSyntheticLambda17
            @Override // android.content.DialogInterface.OnClickListener
            public final void onClick(DialogInterface dialogInterface, int i) {
                BulkEntrySelection.this.lambda$asset$12(z, targets, dialogInterface, i);
            }
        }).setNegativeButton("취소", (DialogInterface.OnClickListener) null).create());
    }

    private void assetPanel(List<Entry> list, BulkEntryStore.Field field) {
        String str = field == BulkEntryStore.Field.TO_ACCOUNT ? "입금 자산" : "자산";
        final LinearLayout[] columns = columns(panel(str, "선택한 " + list.size() + "개 내역 · " + str + " 변경"));
        final List<Asset> list2 = this.db.assets().list(false);
        for (final String str2 : this.db.assets().groups()) {
            final Button option = option(str2 + "   ›", new Runnable() { // from class: kr.co.pocketledger.BulkEntrySelection$$ExternalSyntheticLambda25
                @Override // java.lang.Runnable
                public final void run() {
                    BulkEntrySelection.lambda$assetPanel$13();
                }
            });
            option.setContentDescription("일괄 자산 그룹 " + str2);
            final List<Entry> list3 = list;
            final BulkEntryStore.Field field2 = field;
            option.setOnClickListener(new View.OnClickListener() { // from class: kr.co.pocketledger.BulkEntrySelection$$ExternalSyntheticLambda26
                @Override // android.view.View.OnClickListener
                public final void onClick(View view) {
                    BulkEntrySelection.this.lambda$assetPanel$15(columns, option, list2, str2, list3, field2, view);
                }
            });
            columns[0].addView(option, new LinearLayout.LayoutParams(-1, dp(47)));
            rule(columns[0]);
            list = list3;
            field = field2;
        }
        if (columns[0].getChildCount() > 0) {
            columns[0].getChildAt(0).performClick();
        }
    }

    private AlertDialog.Builder builder() {
        return new AlertDialog.Builder(this.activity) { // from class: kr.co.pocketledger.BulkEntrySelection.1
            @Override // android.app.AlertDialog.Builder
            public AlertDialog create() {
                AlertDialog create = super.create();
                if (AppLock.enabled(BulkEntrySelection.this.activity)) {
                    create.getWindow().addFlags(8192);
                }
                return create;
            }
        };
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void category() {
        closePopup();
        final List<Entry> targets = targets();
        if (targets.isEmpty()) {
            return;
        }
        final boolean z = targets.get(0).income;
        for (Entry entry : targets) {
            if (entry.transfer || entry.income != z) {
                toast("분류는 수입 또는 지출을 따로 선택해 변경해주세요");
                return;
            }
        }
        final int color = TransactionColors.color(this.activity, z ? 1 : 0);
        final LinearLayout[] columns = columns(panel("분류", (z ? "수입 " : "지출 ") + targets.size() + "건 · 분류 변경"));
        List<String> roots = this.db.roots(z);
        for (final String str : roots) {
            final Button option = option(this.db.displayCategory(z, str) + "   ›", new Runnable() { // from class: kr.co.pocketledger.BulkEntrySelection$$ExternalSyntheticLambda5
                @Override // java.lang.Runnable
                public final void run() {
                    BulkEntrySelection.lambda$category$7();
                }
            });
            option.setContentDescription("일괄 분류 그룹 " + str);
            final Runnable runnable = new Runnable() { // from class: kr.co.pocketledger.BulkEntrySelection$$ExternalSyntheticLambda6
                @Override // java.lang.Runnable
                public final void run() {
                    BulkEntrySelection.this.lambda$category$9(columns, option, color, z, str, targets);
                }
            };
            option.setOnLongClickListener(new View.OnLongClickListener() { // from class: kr.co.pocketledger.BulkEntrySelection$$ExternalSyntheticLambda7
                @Override // android.view.View.OnLongClickListener
                public final boolean onLongClick(View view) {
                    boolean lambda$category$10;
                    lambda$category$10 = BulkEntrySelection.this.lambda$category$10(targets, str, view);
                    return lambda$category$10;
                }
            });
            option.setOnClickListener(new View.OnClickListener() { // from class: kr.co.pocketledger.BulkEntrySelection$$ExternalSyntheticLambda8
                @Override // android.view.View.OnClickListener
                public final void onClick(View view) {
                    runnable.run();
                }
            });
            columns[0].addView(option, new LinearLayout.LayoutParams(-1, dp(47)));
            rule(columns[0]);
        }
        if (roots.isEmpty() || this.db.children(z, roots.get(0)).isEmpty()) {
            return;
        }
        columns[0].getChildAt(0).performClick();
    }

    private void closePopup() {
        PopupWindow popupWindow = this.popup;
        if (popupWindow != null) {
            popupWindow.dismiss();
            this.popup = null;
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void closeSheet() {
        FrameLayout frameLayout = this.sheet;
        if (frameLayout != null) {
            ViewGroup viewGroup = (ViewGroup) frameLayout.getParent();
            if (viewGroup != null) {
                viewGroup.removeView(this.sheet);
            }
            this.sheet = null;
        }
    }

    private void closeTransient() {
        closePopup();
        closeSheet();
        Iterator it = new ArrayList(this.dialogs).iterator();
        while (it.hasNext()) {
            ((Dialog) it.next()).dismiss();
        }
        this.dialogs.clear();
    }

    private LinearLayout col() {
        LinearLayout linearLayout = new LinearLayout(this.activity);
        linearLayout.setOrientation(1);
        return linearLayout;
    }

    private LinearLayout[] columns(LinearLayout linearLayout) {
        LinearLayout[] linearLayoutArr = {col(), col()};
        for (int i = 0; i < 2; i++) {
            if (i == 1) {
                View view = new View(this.activity);
                view.setBackgroundColor(this.colors.line);
                linearLayout.addView(view, new LinearLayout.LayoutParams(dp(1), -1));
            }
            ScrollView scrollView = new ScrollView(this.activity);
            scrollView.addView(linearLayoutArr[i]);
            linearLayout.addView(scrollView, new LinearLayout.LayoutParams(0, -1, 1.0f));
        }
        return linearLayoutArr;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void date() {
        closePopup();
        final List<Entry> targets = targets();
        if (targets.isEmpty()) {
            return;
        }
        LocalDate localDate = targets.get(0).date;
        Activity activity = this.activity;
        InstantDatePicker instantDatePicker = new InstantDatePicker(new ContextThemeWrapper(activity, TransactionColors.entryTheme(activity, type(targets))), new DatePickerDialog.OnDateSetListener() { // from class: kr.co.pocketledger.BulkEntrySelection$$ExternalSyntheticLambda3
            @Override // android.app.DatePickerDialog.OnDateSetListener
            public final void onDateSet(DatePicker datePicker, int i, int i2, int i3) {
                BulkEntrySelection.this.lambda$date$6(targets, datePicker, i, i2, i3);
            }
        }, localDate.getYear(), localDate.getMonthValue() - 1, localDate.getDayOfMonth());
        if (AppLock.enabled(this.activity)) {
            instantDatePicker.getWindow().addFlags(8192);
        }
        show(instantDatePicker);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void delete() {
        closePopup();
        final List<Entry> targets = targets();
        if (targets.isEmpty()) {
            return;
        }
        show(builder().setMessage("선택한 " + targets.size() + "개 항목을 삭제하시겠습니까?").setNegativeButton("취소", (DialogInterface.OnClickListener) null).setPositiveButton("삭제", new DialogInterface.OnClickListener() { // from class: kr.co.pocketledger.BulkEntrySelection$$ExternalSyntheticLambda12
            @Override // android.content.DialogInterface.OnClickListener
            public final void onClick(DialogInterface dialogInterface, int i) {
                BulkEntrySelection.this.lambda$delete$5(targets, dialogInterface, i);
            }
        }).create());
    }

    private int dp(int i) {
        return Math.round(i * this.activity.getResources().getDisplayMetrics().density);
    }

    private void failure(RuntimeException runtimeException) {
        toast(runtimeException instanceof IllegalArgumentException ? runtimeException.getMessage() : "일괄 변경을 완료하지 못했습니다. 다시 확인해주세요.");
    }

    private Button icon(int i, String str, int i2, Runnable runnable) {
        Button option = option("", runnable);
        option.setContentDescription(str);
        option.setPadding(dp(13), 0, dp(13), 0);
        Drawable mutate = this.activity.getDrawable(i).mutate();
        mutate.setTint(i2);
        mutate.setBounds(0, 0, dp(22), dp(22));
        option.setCompoundDrawables(mutate, null, null, null);
        return option;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$asset$12(boolean z, List list, DialogInterface dialogInterface, int i) {
        if (i != 1 || z) {
            assetPanel(list, i == 0 ? BulkEntryStore.Field.ACCOUNT : BulkEntryStore.Field.TO_ACCOUNT);
        } else {
            toast("입금 자산은 이체 내역만 선택해 변경해주세요");
        }
    }

    static /* synthetic */ void lambda$assetPanel$13() {
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$assetPanel$14(List list, BulkEntryStore.Field field, Asset asset) {
        apply(list, field, asset.name);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$assetPanel$15(LinearLayout[] linearLayoutArr, Button button, List list, String str, final List list2, final BulkEntryStore.Field field, View view) {
        for (int i = 0; i < linearLayoutArr[0].getChildCount(); i++) {
            View childAt = linearLayoutArr[0].getChildAt(i);
            if (childAt instanceof Button) {
                childAt.setBackgroundColor(childAt == button ? tint(this.colors.accent) : 0);
            }
        }
        linearLayoutArr[1].removeAllViews();
        Iterator it = list.iterator();
        while (it.hasNext()) {
            final Asset asset = (Asset) it.next();
            if (asset.group.equals(str)) {
                Button option = option(asset.name, new Runnable() { // from class: kr.co.pocketledger.BulkEntrySelection$$ExternalSyntheticLambda9
                    @Override // java.lang.Runnable
                    public final void run() {
                        BulkEntrySelection.this.lambda$assetPanel$14(list2, field, asset);
                    }
                });
                option.setContentDescription("일괄 자산 " + asset.name);
                linearLayoutArr[1].addView(option, new LinearLayout.LayoutParams(-1, dp(47)));
                rule(linearLayoutArr[1]);
            }
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ boolean lambda$bind$0(Entry entry, View view) {
        toggle(entry.id);
        return true;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ boolean lambda$category$10(List list, String str, View view) {
        apply(list, BulkEntryStore.Field.CATEGORY, str);
        return true;
    }

    static /* synthetic */ void lambda$category$7() {
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$category$8(List list, String str) {
        apply(list, BulkEntryStore.Field.CATEGORY, str);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$category$9(LinearLayout[] linearLayoutArr, Button button, int i, boolean z, String str, final List list) {
        for (int i2 = 0; i2 < linearLayoutArr[0].getChildCount(); i2++) {
            View childAt = linearLayoutArr[0].getChildAt(i2);
            if (childAt instanceof Button) {
                childAt.setBackgroundColor(childAt == button ? tint(i) : 0);
            }
        }
        linearLayoutArr[1].removeAllViews();
        List<String> children = this.db.children(z, str);
        if (children.isEmpty()) {
            apply(list, BulkEntryStore.Field.CATEGORY, str);
            return;
        }
        for (final String str2 : children) {
            Button option = option(this.db.displayCategory(z, str2), new Runnable() { // from class: kr.co.pocketledger.BulkEntrySelection$$ExternalSyntheticLambda10
                @Override // java.lang.Runnable
                public final void run() {
                    BulkEntrySelection.this.lambda$category$8(list, str2);
                }
            });
            option.setContentDescription("일괄 분류 " + str2);
            linearLayoutArr[1].addView(option, new LinearLayout.LayoutParams(-1, dp(47)));
            rule(linearLayoutArr[1]);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$date$6(List list, DatePicker datePicker, int i, int i2, int i3) {
        apply(list, BulkEntryStore.Field.DATE, LocalDate.of(i, i2 + 1, i3).toString());
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$delete$5(List list, DialogInterface dialogInterface, int i) {
        apply(list, BulkEntryStore.Field.DELETE, "");
    }

    static /* synthetic */ void lambda$mount$1() {
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$mount$2(Button button, View view) {
        menu(button);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$note$18(List list, EditText editText, AlertDialog alertDialog, View view) {
        if (apply(list, BulkEntryStore.Field.NOTE, editText.getText().toString())) {
            alertDialog.dismiss();
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$note$19(AlertDialog alertDialog, EditText editText) {
        InputMethodManager inputMethodManager;
        if (!alertDialog.isShowing() || (inputMethodManager = (InputMethodManager) this.activity.getSystemService("input_method")) == null) {
            return;
        }
        inputMethodManager.showSoftInput(editText, 1);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$note$20(final AlertDialog alertDialog, final List list, final EditText editText, DialogInterface dialogInterface) {
        alertDialog.getButton(-1).setOnClickListener(new View.OnClickListener() { // from class: kr.co.pocketledger.BulkEntrySelection$$ExternalSyntheticLambda0
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                BulkEntrySelection.this.lambda$note$18(list, editText, alertDialog, view);
            }
        });
        editText.requestFocus();
        alertDialog.getWindow().setSoftInputMode(21);
        editText.post(new Runnable() { // from class: kr.co.pocketledger.BulkEntrySelection$$ExternalSyntheticLambda11
            @Override // java.lang.Runnable
            public final void run() {
                BulkEntrySelection.this.lambda$note$19(alertDialog, editText);
            }
        });
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$panel$16(View view) {
        closeSheet();
    }

    static /* synthetic */ void lambda$panel$17(View view) {
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$show$4(Dialog dialog, DialogInterface dialogInterface) {
        InputMethodManager inputMethodManager;
        this.dialogs.remove(dialog);
        if (dialog.getWindow() == null || (inputMethodManager = (InputMethodManager) this.activity.getSystemService("input_method")) == null) {
            return;
        }
        inputMethodManager.hideSoftInputFromWindow(dialog.getWindow().getDecorView().getWindowToken(), 0);
    }

    private boolean light() {
        return (this.activity.getResources().getConfiguration().uiMode & 48) != 32;
    }

    private void menu(View view) {
        LinearLayout col = col();
        col.setPadding(0, dp(6), 0, dp(6));
        col.setBackground(shape(this.colors.surface, 3));
        col.addView(option("날짜일괄수정", new Runnable() { // from class: kr.co.pocketledger.BulkEntrySelection$$ExternalSyntheticLambda28
            @Override // java.lang.Runnable
            public final void run() {
                BulkEntrySelection.this.date();
            }
        }), new LinearLayout.LayoutParams(-1, dp(48)));
        col.addView(option("분류일괄수정", new Runnable() { // from class: kr.co.pocketledger.BulkEntrySelection$$ExternalSyntheticLambda29
            @Override // java.lang.Runnable
            public final void run() {
                BulkEntrySelection.this.category();
            }
        }), new LinearLayout.LayoutParams(-1, dp(48)));
        col.addView(option("자산일괄수정", new Runnable() { // from class: kr.co.pocketledger.BulkEntrySelection$$ExternalSyntheticLambda1
            @Override // java.lang.Runnable
            public final void run() {
                BulkEntrySelection.this.asset();
            }
        }), new LinearLayout.LayoutParams(-1, dp(48)));
        col.addView(option("내용일괄수정", new Runnable() { // from class: kr.co.pocketledger.BulkEntrySelection$$ExternalSyntheticLambda2
            @Override // java.lang.Runnable
            public final void run() {
                BulkEntrySelection.this.note();
            }
        }), new LinearLayout.LayoutParams(-1, dp(48)));
        col.measure(View.MeasureSpec.makeMeasureSpec(dp(186), 1073741824), View.MeasureSpec.makeMeasureSpec(0, 0));
        int height = this.status.getHeight() > 0 ? this.status.getHeight() : dp(32);
        PopupWindow popupWindow = new PopupWindow((View) col, dp(186), -2, true);
        this.popup = popupWindow;
        popupWindow.setBackgroundDrawable(shape(this.colors.surface, 3));
        this.popup.setElevation(dp(10));
        this.popup.setOutsideTouchable(true);
        this.popup.showAsDropDown(view, 0, (((-view.getHeight()) - col.getMeasuredHeight()) - height) - dp(4), 8388613);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void note() {
        closePopup();
        final List<Entry> targets = targets();
        if (targets.isEmpty()) {
            return;
        }
        LinearLayout col = col();
        col.setPadding(dp(24), dp(8), dp(24), 0);
        col.addView(text("선택한 " + targets.size() + "개 내역의 내용을 변경합니다.", 12, this.colors.muted), new LinearLayout.LayoutParams(-1, dp(30)));
        final EditText editText = new EditText(this.activity);
        editText.setTextSize(14.0f);
        editText.setTextColor(this.colors.ink);
        editText.setSingleLine();
        editText.setFilters(new InputFilter[]{new InputFilter.LengthFilter(200)});
        editText.setContentDescription("일괄 수정할 내용");
        editText.setBackgroundTintList(ColorStateList.valueOf(this.colors.accent));
        col.addView(editText, new LinearLayout.LayoutParams(-1, dp(44)));
        final AlertDialog create = builder().setTitle("내용 일괄수정").setView(col).setNegativeButton("취소", (DialogInterface.OnClickListener) null).setPositiveButton("수정", (DialogInterface.OnClickListener) null).create();
        create.setOnShowListener(new DialogInterface.OnShowListener() { // from class: kr.co.pocketledger.BulkEntrySelection$$ExternalSyntheticLambda24
            @Override // android.content.DialogInterface.OnShowListener
            public final void onShow(DialogInterface dialogInterface) {
                BulkEntrySelection.this.lambda$note$20(create, targets, editText, dialogInterface);
            }
        });
        show(create);
    }

    private String number(long j) {
        return NumberFormat.getIntegerInstance(Locale.KOREA).format(j);
    }

    private Button option(String str, final Runnable runnable) {
        Button button = new Button(this.activity);
        button.setText(str);
        button.setTextSize(14.0f);
        button.setTextColor(this.colors.ink);
        button.setAllCaps(false);
        button.setGravity(8388627);
        button.setPadding(dp(18), 0, dp(12), 0);
        button.setMinHeight(0);
        button.setMinimumHeight(0);
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setBackgroundColor(0);
        button.setOnClickListener(new View.OnClickListener() { // from class: kr.co.pocketledger.BulkEntrySelection$$ExternalSyntheticLambda4
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                runnable.run();
            }
        });
        return button;
    }

    private LinearLayout panel(String str, String str2) {
        closeSheet();
        FrameLayout frameLayout = new FrameLayout(this.activity);
        this.sheet = frameLayout;
        frameLayout.setOnApplyWindowInsetsListener(new BulkEntrySelection$$ExternalSyntheticLambda18());
        this.sheet.setOnClickListener(new View.OnClickListener() { // from class: kr.co.pocketledger.BulkEntrySelection$$ExternalSyntheticLambda19
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                BulkEntrySelection.this.lambda$panel$16(view);
            }
        });
        LinearLayout col = col();
        col.setOnClickListener(new View.OnClickListener() { // from class: kr.co.pocketledger.BulkEntrySelection$$ExternalSyntheticLambda20
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                BulkEntrySelection.lambda$panel$17(view);
            }
        });
        col.setBackgroundColor(this.colors.surface);
        LinearLayout row = row();
        row.setBackgroundColor(-16777216);
        TextView text = text(str, 15, -1);
        text.setPadding(dp(18), 0, 0, 0);
        row.addView(text, new LinearLayout.LayoutParams(0, -2, 1.0f));
        Button option = option("×", new Runnable() { // from class: kr.co.pocketledger.BulkEntrySelection$$ExternalSyntheticLambda21
            @Override // java.lang.Runnable
            public final void run() {
                BulkEntrySelection.this.closeSheet();
            }
        });
        option.setTextColor(-1);
        option.setTextSize(24.0f);
        option.setContentDescription("일괄 선택창 닫기");
        row.addView(option, new LinearLayout.LayoutParams(dp(44), dp(42)));
        col.addView(row, new LinearLayout.LayoutParams(-1, dp(42)));
        TextView text2 = text(str2, 12, this.colors.muted);
        text2.setGravity(16);
        text2.setPadding(dp(18), 0, 0, 0);
        col.addView(text2, new LinearLayout.LayoutParams(-1, dp(34)));
        rule(col);
        LinearLayout row2 = row();
        row2.setGravity(48);
        col.addView(row2, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        this.sheet.addView(col, new FrameLayout.LayoutParams(-1, Math.min(dp(380), Math.round(this.activity.getResources().getDisplayMetrics().heightPixels * 0.7f)), 80));
        ((FrameLayout) this.activity.findViewById(android.R.id.content)).addView(this.sheet, new FrameLayout.LayoutParams(-1, -1));
        this.sheet.requestApplyInsets();
        return row2;
    }

    private LinearLayout row() {
        LinearLayout linearLayout = new LinearLayout(this.activity);
        linearLayout.setGravity(16);
        linearLayout.setBaselineAligned(false);
        return linearLayout;
    }

    private void rule(LinearLayout linearLayout) {
        View view = new View(this.activity);
        view.setBackgroundColor(this.colors.line);
        linearLayout.addView(view, new LinearLayout.LayoutParams(-1, dp(1)));
    }

    private GradientDrawable shape(int i, int i2) {
        GradientDrawable gradientDrawable = new GradientDrawable();
        gradientDrawable.setColor(i);
        gradientDrawable.setCornerRadius(dp(i2));
        return gradientDrawable;
    }

    private void show(final Dialog dialog) {
        this.dialogs.add(dialog);
        dialog.setOnDismissListener(new DialogInterface.OnDismissListener() { // from class: kr.co.pocketledger.BulkEntrySelection$$ExternalSyntheticLambda22
            @Override // android.content.DialogInterface.OnDismissListener
            public final void onDismiss(DialogInterface dialogInterface) {
                BulkEntrySelection.this.lambda$show$4(dialog, dialogInterface);
            }
        });
        dialog.show();
    }

    private void sync() {
        int i;
        int i2;
        boolean active = active();
        if (this.header != null) {
            this.dock.setVisibility(active ? 0 : 8);
            this.header.setVisibility(active ? 0 : 8);
            this.status.setVisibility(active ? 0 : 8);
            Iterator<View> it = this.normal.iterator();
            while (it.hasNext()) {
                it.next().setVisibility(active ? 8 : 0);
            }
            this.pager.setEnabled(!active);
            ArrayList arrayList = new ArrayList();
            Iterator<Long> it2 = this.selected.iterator();
            while (it2.hasNext()) {
                Entry entry = this.entries.get(Long.valueOf(it2.next().longValue()));
                if (entry != null) {
                    arrayList.add(entry);
                }
            }
            this.count.setText(this.activity.getString(R.string.bulk_selected_count, new Object[]{Integer.valueOf(this.selected.size())}));
            this.total.setText(this.activity.getString(R.string.bulk_selected_total, new Object[]{number(Summary.total(arrayList).balance())}));
            for (Map.Entry<Long, View> entry2 : this.rows.entrySet()) {
                View value = entry2.getValue();
                boolean contains = this.selected.contains(entry2.getKey());
                value.setSelected(contains);
                value.setActivated(contains);
                if (contains) {
                    Entry entry3 = this.entries.get(entry2.getKey());
                    if (entry3.transfer) {
                        value.setBackgroundColor(tint(TransactionColors.color(this.activity, 2)));
                    } else if (entry3.income) {
                        value.setBackgroundColor(tint(this.colors.blue));
                    } else {
                        value.setBackgroundColor(light() ? -6430 : -11458252);
                    }
                } else {
                    value.setBackground(this.rowBackgrounds.get(entry2.getKey()));
                }
            }
        }
        if (Build.VERSION.SDK_INT >= 33) {
            if (active && this.backCallback == null) {
                this.backCallback = new OnBackInvokedCallback() { // from class: kr.co.pocketledger.BulkEntrySelection$$ExternalSyntheticLambda23
                    @Override // android.window.OnBackInvokedCallback
                    public final void onBackInvoked() {
                        BulkEntrySelection.this.lambda$sync$3();
                    }
                };
                this.activity.getOnBackInvokedDispatcher().registerOnBackInvokedCallback(0, this.backCallback);
            } else {
                if (active || this.backCallback == null) {
                    return;
                }
                this.activity.getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(this.backCallback);
                this.backCallback = null;
            }
        }
    }

    private List<Entry> targets() {
        try {
            return this.store.snapshot(this.selected);
        } catch (RuntimeException e) {
            failure(e);
            return Collections.emptyList();
        }
    }

    private TextView text(String str, int i, int i2) {
        TextView textView = new TextView(this.activity);
        textView.setText(str);
        textView.setTextSize(i);
        textView.setTextColor(i2);
        textView.setIncludeFontPadding(false);
        return textView;
    }

    private int tint(int i) {
        float f = light() ? 0.09f : 0.22f;
        float f2 = 1.0f - f;
        return Color.rgb(Math.round((Color.red(this.colors.surface) * f2) + (Color.red(i) * f)), Math.round((Color.green(this.colors.surface) * f2) + (Color.green(i) * f)), Math.round((Color.blue(this.colors.surface) * f2) + (Color.blue(i) * f)));
    }

    private void toast(String str) {
        Toast.makeText(this.activity, str, 1).show();
    }

    private int type(List<Entry> list) {
        if (list.isEmpty()) {
            return 2;
        }
        int i = list.get(0).transfer ? 2 : list.get(0).income ? 1 : 0;
        for (Entry entry : list) {
            if ((entry.transfer ? 2 : entry.income ? 1 : 0) != i) {
                return 2;
            }
        }
        return i;
    }

    boolean active() {
        return !this.selected.isEmpty();
    }

    /* JADX INFO: Access modifiers changed from: package-private */
    /* renamed from: back, reason: merged with bridge method [inline-methods] */
    public boolean lambda$sync$3() {
        if (this.sheet != null) {
            closeSheet();
            return true;
        }
        if (!active()) {
            return false;
        }
        clear();
        return true;
    }

    void beginRender() {
        closeTransient();
        this.rows.clear();
        this.entries.clear();
        this.rowBackgrounds.clear();
        this.normal.clear();
        this.dock = null;
        this.header = null;
        this.status = null;
        this.pager = null;
    }

    void bind(View view, final Entry entry) {
        this.entries.put(Long.valueOf(entry.id), entry);
        this.rows.put(Long.valueOf(entry.id), view);
        this.rowBackgrounds.put(Long.valueOf(entry.id), view.getBackground());
        view.setTag(R.id.bulk_entry_id, Long.valueOf(entry.id));
        view.setOnLongClickListener(new View.OnLongClickListener() { // from class: kr.co.pocketledger.BulkEntrySelection$$ExternalSyntheticLambda27
            @Override // android.view.View.OnLongClickListener
            public final boolean onLongClick(View view2) {
                boolean lambda$bind$0;
                lambda$bind$0 = BulkEntrySelection.this.lambda$bind$0(entry, view2);
                return lambda$bind$0;
            }
        });
    }

    void clear() {
        closeTransient();
        this.selected.clear();
        sync();
    }

    void destroy() {
        closeTransient();
        this.selected.clear();
        sync();
        this.rows.clear();
        this.entries.clear();
        this.rowBackgrounds.clear();
        this.normal.clear();
    }

    void mount(LinearLayout linearLayout, FrameLayout frameLayout, LinearLayout linearLayout2) {
        this.colors = new UiPalette(this.activity);
        this.selected.retainAll(this.entries.keySet());
        int indexOfChild = linearLayout.indexOfChild(linearLayout2);
        this.normal.add(linearLayout2);
        int i = indexOfChild - 1;
        this.normal.add(linearLayout.getChildAt(i));
        if (frameLayout.getChildCount() > 1) {
            this.normal.add(frameLayout.getChildAt(1));
        }
        this.pager = frameLayout.getChildAt(0);
        LinearLayout row = row();
        this.header = row;
        row.setBackgroundColor(-13158061);
        this.header.setId(R.id.bulk_selection_toolbar);
        this.header.addView(icon(R.drawable.ic_back, "선택 모드 닫기", -1, new Runnable() { // from class: kr.co.pocketledger.BulkEntrySelection$$ExternalSyntheticLambda13
            @Override // java.lang.Runnable
            public final void run() {
                BulkEntrySelection.this.clear();
            }
        }), new LinearLayout.LayoutParams(dp(48), dp(48)));
        this.header.addView(text("수정", 16, -1), new LinearLayout.LayoutParams(0, -2, 1.0f));
        this.header.addView(icon(R.drawable.ic_delete, "선택 내역 삭제", -1, new Runnable() { // from class: kr.co.pocketledger.BulkEntrySelection$$ExternalSyntheticLambda14
            @Override // java.lang.Runnable
            public final void run() {
                BulkEntrySelection.this.delete();
            }
        }), new LinearLayout.LayoutParams(dp(48), dp(48)));
        final Button icon = icon(R.drawable.ic_more_vertical, "일괄수정 메뉴", -1, new Runnable() { // from class: kr.co.pocketledger.BulkEntrySelection$$ExternalSyntheticLambda15
            @Override // java.lang.Runnable
            public final void run() {
                BulkEntrySelection.lambda$mount$1();
            }
        });
        icon.setOnClickListener(new View.OnClickListener() { // from class: kr.co.pocketledger.BulkEntrySelection$$ExternalSyntheticLambda16
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                BulkEntrySelection.this.lambda$mount$2(icon, view);
            }
        });
        this.header.addView(icon, new LinearLayout.LayoutParams(dp(48), dp(48)));
        LinearLayout row2 = row();
        this.status = row2;
        row2.setPadding(dp(14), 0, dp(14), 0);
        this.status.setBackgroundColor(light() ? -1117958 : -11973520);
        TextView text = text("", 12, light() ? -13158061 : -1);
        this.count = text;
        text.setId(R.id.bulk_selection_count);
        TextView text2 = text("", 12, light() ? -13158061 : -1);
        this.total = text2;
        text2.setId(R.id.bulk_selection_total);
        this.status.addView(this.count, new LinearLayout.LayoutParams(0, -2, 1.0f));
        this.status.addView(this.total);
        LinearLayout col = col();
        this.dock = col;
        col.setId(R.id.bulk_selection_dock);
        this.dock.addView(this.status, new LinearLayout.LayoutParams(-1, dp(32)));
        this.dock.addView(this.header, new LinearLayout.LayoutParams(-1, dp(48)));
        linearLayout.addView(this.dock, i, new LinearLayout.LayoutParams(-1, -2));
        sync();
    }

    void restore(Bundle bundle) {
        long[] longArray = bundle.getLongArray("bulk_selected");
        if (longArray != null) {
            for (long j : longArray) {
                this.selected.add(Long.valueOf(j));
            }
        }
    }

    void save(Bundle bundle) {
        long[] jArr = new long[this.selected.size()];
        Iterator<Long> it = this.selected.iterator();
        int i = 0;
        while (it.hasNext()) {
            jArr[i] = it.next().longValue();
            i++;
        }
        bundle.putLongArray("bulk_selected", jArr);
    }

    void toggle(long j) {
        if (this.rows.containsKey(Long.valueOf(j))) {
            if (!this.selected.remove(Long.valueOf(j))) {
                this.selected.add(Long.valueOf(j));
            }
            sync();
        }
    }
}
