package kr.co.pocketledger;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.database.sqlite.SQLiteException;
import android.text.InputFilter;
import android.view.KeyEvent;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import kr.co.pocketledger.AutoDebitStore;

/* loaded from: classes.dex */
final class AutoDebitEditor extends LedgerScreen {
    private final EditText amount;
    private final Button assetButton;
    private long assetId;
    private final Runnable changed;
    private final Button dateButton;
    private int day;
    private final LedgerDb ledger;
    private final EditText name;
    private final AutoDebitStore.Plan plan;
    private boolean saving;
    private final Entry source;
    private final AutoDebitStore store;

    AutoDebitEditor(Activity activity, LedgerDb ledgerDb, AutoDebitStore.Plan plan, Entry entry, Runnable runnable, final Runnable runnable2) {
        super(activity);
        CharSequence format;
        this.ledger = ledgerDb;
        this.store = new AutoDebitStore(ledgerDb);
        this.plan = plan;
        this.source = entry;
        this.changed = runnable;
        this.day = plan == null ? 0 : plan.day;
        this.assetId = plan == null ? 0L : plan.assetId;
        LinearLayout linearLayout = toolbar("정기지출 일정", new Runnable() { // from class: kr.co.pocketledger.AutoDebitEditor$$ExternalSyntheticLambda0
            @Override // java.lang.Runnable
            public final void run() {
                AutoDebitEditor.this.dismiss();
            }
        });
        if (plan != null || runnable2 != null) {
            Button button = button("⋮", new Runnable() { // from class: kr.co.pocketledger.AutoDebitEditor$$ExternalSyntheticLambda2
                @Override // java.lang.Runnable
                public final void run() {
                    AutoDebitEditor.this.lambda$new$0(runnable2);
                }
            });
            button.setTextSize(22.0f);
            button.setContentDescription("정기지출 일정 관리");
            linearLayout.addView(button, new LinearLayout.LayoutParams(dp(44), dp(42)));
        }
        ScrollView scrollView = new ScrollView(activity);
        LinearLayout col = col();
        scrollView.addView(col);
        this.root.addView(scrollView, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        TextView text = text("결제일과 금액, 결제수단을 관리하세요.", 13, this.colors.listMuted);
        text.setPadding(dp(18), dp(22), dp(18), dp(16));
        col.addView(text);
        EditText input = input("정기지출 요금명", false);
        this.name = input;
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(80)});
        String contentDisplay = plan != null ? plan.name : entry == null ? "" : !entry.remark.isEmpty() ? entry.contentDisplay() : !entry.note.trim().isEmpty() ? entry.note : !entry.partyDisplay().isEmpty() ? entry.partyDisplay() : entry.category;
        input.setText(contentDisplay.codePointCount(0, contentDisplay.length()) > 40 ? contentDisplay.substring(0, contentDisplay.offsetByCodePoints(0, 40)) : contentDisplay);
        field(col, "요금명", input, false);
        field(col, "반복 주기", text("매월", 15, this.colors.ink), false);
        Button button2 = button("", new Runnable() { // from class: kr.co.pocketledger.AutoDebitEditor$$ExternalSyntheticLambda3
            @Override // java.lang.Runnable
            public final void run() {
                AutoDebitEditor.this.chooseDay();
            }
        });
        this.dateButton = button2;
        button2.setContentDescription("정기지출 결제일 선택");
        button2.setGravity(8388627);
        button2.setPadding(0, 0, 0, 0);
        field(col, "결제·출금일", button2, true);
        EditText input2 = input("정기지출 예정 금액", true);
        this.amount = input2;
        MoneyInput.attach(input2, false, true);
        if (plan != null) {
            input2.setText(String.format(Locale.US, "%d", Long.valueOf(plan.amount)));
        } else if (entry != null) {
            input2.setText(String.format(Locale.US, "%d", Long.valueOf(entry.amount)));
        }
        field(col, "예정 금액", input2, false);
        if (plan == null && entry != null) {
            Asset find = ledgerDb.assets().find(entry.account);
            if (find != null && !find.archived && !find.name.equals("미지정")) {
                this.assetId = find.id;
            }
        }
        Button button32 = button("", new Runnable() { // from class: kr.co.pocketledger.AutoDebitEditor$$ExternalSyntheticLambda4
            @Override // java.lang.Runnable
            public final void run() {
                AutoDebitEditor.this.chooseAsset();
            }
        });
        this.assetButton = button32;
        button32.setContentDescription("정기지출 결제수단 선택");
        button32.setGravity(8388627);
        button32.setPadding(0, 0, 0, 0);
        field(col, "결제수단", button32, true);
        refreshChoices();
        input.setOnEditorActionListener(new TextView.OnEditorActionListener() { // from class: kr.co.pocketledger.AutoDebitEditor$$ExternalSyntheticLambda5
            @Override // android.widget.TextView.OnEditorActionListener
            public final boolean onEditorAction(TextView textView, int i, KeyEvent keyEvent) {
                boolean lambda$new$1;
                lambda$new$1 = AutoDebitEditor.this.lambda$new$1(textView, i, keyEvent);
                return lambda$new$1;
            }
        });
        input2.setOnEditorActionListener(new TextView.OnEditorActionListener() { // from class: kr.co.pocketledger.AutoDebitEditor$$ExternalSyntheticLambda6
            @Override // android.widget.TextView.OnEditorActionListener
            public final boolean onEditorAction(TextView textView, int i, KeyEvent keyEvent) {
                boolean lambda$new$2;
                lambda$new$2 = AutoDebitEditor.this.lambda$new$2(textView, i, keyEvent);
                return lambda$new$2;
            }
        });
        TextView text22 = text("변동 요금은 청구 금액이 정해지면 수정할 수 있어요.\n29~31일이 없는 달은 말일 기준입니다.", 12, this.colors.listMuted);
        text22.setPadding(dp(18), dp(20), dp(18), dp(20));
        text22.setLineSpacing(dp(4), 1.0f);
        col.addView(text22);
        this.positive = button("저장하기", new Runnable() { // from class: kr.co.pocketledger.AutoDebitEditor$$ExternalSyntheticLambda7
            @Override // java.lang.Runnable
            public final void run() {
                AutoDebitEditor.this.save();
            }
        });
        this.positive.setTextColor(-1);
        this.positive.setTextSize(15.0f);
        this.positive.setBackground(shape(this.colors.red, 7));
        this.positive.setContentDescription("정기지출 일정 저장");
        LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(-1, dp(44));
        layoutParams2.setMargins(dp(16), dp(12), dp(16), dp(24));
        col.addView(this.positive, layoutParams2);
    }

    /* JADX INFO: Access modifiers changed from: private */
    /* renamed from: actions, reason: merged with bridge method [inline-methods] */
    public void lambda$new$0(final Runnable runnable) {
        final ArrayList arrayList = new ArrayList();
        if (runnable != null) {
            arrayList.add("원본 내역 불러오기");
        }
        if (this.plan != null) {
            arrayList.add("일정 삭제");
        }
        new AlertDialog.Builder(this.activity).setTitle("정기지출 일정").setItems((CharSequence[]) arrayList.toArray(new String[0]), new DialogInterface.OnClickListener() { // from class: kr.co.pocketledger.AutoDebitEditor$$ExternalSyntheticLambda8
            @Override // android.content.DialogInterface.OnClickListener
            public final void onClick(DialogInterface dialogInterface, int i) {
                AutoDebitEditor.this.lambda$actions$6(arrayList, runnable, dialogInterface, i);
            }
        }).show();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void chooseAsset() {
        hideKeyboard();
        final ArrayList arrayList = new ArrayList();
        for (Asset asset : this.ledger.assets().list(false)) {
            if (!asset.name.equals("미지정")) {
                arrayList.add(asset);
            }
        }
        if (arrayList.isEmpty()) {
            failure("자산설정에서 카드나 계좌를 먼저 추가해주세요.");
            return;
        }
        String[] strArr = new String[arrayList.size()];
        for (int i = 0; i < arrayList.size(); i++) {
            strArr[i] = ((Asset) arrayList.get(i)).group + " · " + ((Asset) arrayList.get(i)).name;
        }
        new AlertDialog.Builder(this.activity).setTitle("결제수단 선택").setItems(strArr, new DialogInterface.OnClickListener() { // from class: kr.co.pocketledger.AutoDebitEditor$$ExternalSyntheticLambda10
            @Override // android.content.DialogInterface.OnClickListener
            public final void onClick(DialogInterface dialogInterface, int i2) {
                AutoDebitEditor.this.lambda$chooseAsset$4(arrayList, dialogInterface, i2);
            }
        }).setNegativeButton("취소", (DialogInterface.OnClickListener) null).show();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void chooseDay() {
        hideKeyboard();
        String[] strArr = new String[31];
        int i = 0;
        while (i < 31) {
            int i2 = i + 1;
            strArr[i] = i2 + "일";
            i = i2;
        }
        new AlertDialog.Builder(this.activity).setTitle("매월 결제·출금일").setSingleChoiceItems(strArr, this.day - 1, new DialogInterface.OnClickListener() { // from class: kr.co.pocketledger.AutoDebitEditor$$ExternalSyntheticLambda1
            @Override // android.content.DialogInterface.OnClickListener
            public final void onClick(DialogInterface dialogInterface, int i3) {
                AutoDebitEditor.this.lambda$chooseDay$3(dialogInterface, i3);
            }
        }).setNegativeButton("취소", (DialogInterface.OnClickListener) null).show();
    }

    private void field(LinearLayout linearLayout, String str, View view, boolean z) {
        LinearLayout row = row();
        row.setPadding(dp(18), 0, dp(18), 0);
        row.addView(text(str, 13, this.colors.listMuted), new LinearLayout.LayoutParams(dp(100), -2));
        row.addView(view, new LinearLayout.LayoutParams(0, -1, 1.0f));
        if (view instanceof TextView) {
            ((TextView) view).setGravity(16);
        }
        if (z) {
            row.addView(text("›", 20, this.colors.listMuted));
        }
        linearLayout.addView(row, new LinearLayout.LayoutParams(-1, dp(60)));
        divider(linearLayout);
    }

    private EditText input(String str, boolean z) {
        EditText editText = new EditText(this.activity);
        editText.setContentDescription(str);
        editText.setSingleLine();
        editText.setTextSize(15.0f);
        editText.setTextColor(this.colors.ink);
        editText.setHint("");
        editText.setPadding(0, 0, 0, 0);
        editText.setBackgroundColor(0);
        editText.setInputType(z ? 2 : 1);
        editText.setImeOptions(5);
        return editText;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$actions$5(DialogInterface dialogInterface, int i) {
        try {
            this.store.archive(this.plan.id);
            dismiss();
            this.changed.run();
        } catch (SQLiteException | IllegalArgumentException unused) {
            failure("일정을 삭제하지 못했습니다.");
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$actions$6(List list, Runnable runnable, DialogInterface dialogInterface, int i) {
        if (!((String) list.get(i)).equals("원본 내역 불러오기")) {
            new AlertDialog.Builder(this.activity).setTitle("일정을 삭제할까요?").setMessage("가계부에 입력한 내역은 유지됩니다.").setNegativeButton("취소", (DialogInterface.OnClickListener) null).setPositiveButton("삭제", new DialogInterface.OnClickListener() { // from class: kr.co.pocketledger.AutoDebitEditor$$ExternalSyntheticLambda9
                @Override // android.content.DialogInterface.OnClickListener
                public final void onClick(DialogInterface dialogInterface2, int i2) {
                    AutoDebitEditor.this.lambda$actions$5(dialogInterface2, i2);
                }
            }).show();
        } else {
            dismiss();
            runnable.run();
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$chooseAsset$4(List list, DialogInterface dialogInterface, int i) {
        this.assetId = ((Asset) list.get(i)).id;
        refreshChoices();
        this.root.requestFocus();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$chooseDay$3(DialogInterface dialogInterface, int i) {
        this.day = i + 1;
        refreshChoices();
        dialogInterface.dismiss();
        keyboard(this.amount);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ boolean lambda$new$1(TextView textView, int i, KeyEvent keyEvent) {
        if (i != 5) {
            return false;
        }
        chooseDay();
        return true;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ boolean lambda$new$2(TextView textView, int i, KeyEvent keyEvent) {
        if (i != 5) {
            return false;
        }
        chooseAsset();
        return true;
    }

    private void refreshChoices() {
        String str;
        this.dateButton.setText(this.day == 0 ? "결제일 선택" : "매월 " + this.day + "일");
        Asset find = this.ledger.assets().find(this.assetId);
        Button button = this.assetButton;
        if (find == null) {
            str = "카드·계좌 선택";
        } else {
            str = find.name + (find.archived ? " (삭제됨)" : "");
        }
        button.setText(str);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void save() {
        if (this.saving) {
            return;
        }
        this.saving = true;
        hideKeyboard();
        try {
            try {
                try {
                    AutoDebitStore autoDebitStore = this.store;
                    AutoDebitStore.Plan plan = this.plan;
                    autoDebitStore.save(plan == null ? 0L : plan.id, this.name.getText().toString(), MoneyInput.number(this.amount.getText()), this.assetId, this.day, this.plan == null ? this.source : null);
                    dismiss();
                    this.changed.run();
                    if (isShowing()) {
                        this.saving = false;
                    }
                } catch (NumberFormatException unused) {
                    this.amount.setError("예정 금액을 입력해주세요");
                    if (!isShowing()) {
                        return;
                    }
                    this.saving = false;
                }
            } catch (SQLiteException unused2) {
                failure("일정을 저장하지 못했습니다. 저장 공간을 확인해주세요.");
                if (!isShowing()) {
                    return;
                }
                this.saving = false;
            } catch (IllegalArgumentException e) {
                failure(e.getMessage());
                if (!isShowing()) {
                    return;
                }
                this.saving = false;
            }
        } catch (Throwable th) {
            if (isShowing()) {
                this.saving = false;
            }
            throw th;
        }
    }
}
