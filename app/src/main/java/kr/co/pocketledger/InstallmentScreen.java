package kr.co.pocketledger;

import android.app.Activity;
import android.content.DialogInterface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.InputFilter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.text.NumberFormat;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;
import kr.co.pocketledger.InstallmentScreen;
import kr.co.pocketledger.InstallmentStore;

/* loaded from: classes.dex */
final class InstallmentScreen {

    private static final class Details extends LedgerScreen {
        Details(Activity activity, LedgerDb ledgerDb, InstallmentStore.Info info) {
            super(activity);
            toolbar(info.label(), new Runnable() { // from class: kr.co.pocketledger.InstallmentScreen$Details$$ExternalSyntheticLambda0
                @Override // java.lang.Runnable
                public final void run() {
                    InstallmentScreen.Details.this.dismiss();
                }
            });
            TextView text = text("총액 " + InstallmentScreen.won(info.total) + "\n이 회차 이후 남은 금액 " + InstallmentScreen.won(info.remaining), 16, this.colors.ink);
            text.setPadding(dp(18), dp(20), dp(18), dp(20));
            text.setLineSpacing(dp(8), 1.0f);
            this.root.addView(text);
            divider(this.root);
            ScrollView scrollView = new ScrollView(activity);
            LinearLayout col = col();
            scrollView.addView(col);
            this.root.addView(scrollView, new LinearLayout.LayoutParams(-1, 0, 1.0f));
            Map<Long, InstallmentStore.Info> all = new InstallmentStore(ledgerDb).all();
            for (Entry entry : new InstallmentStore(ledgerDb).parts(info.groupId, 1)) {
                InstallmentStore.Info info2 = all.get(Long.valueOf(entry.id));
                LinearLayout row = row();
                row.setPadding(dp(18), 0, dp(18), 0);
                row.setBackgroundColor(info2.number == info.number ? this.colors.panel : this.colors.surface);
                row.addView(text(info2.number + "/" + info2.months + "   " + entry.date.format(DateTimeFormatter.ofPattern("yyyy. M. d.")), 14, this.colors.ink), new LinearLayout.LayoutParams(0, -2, 1.0f));
                row.addView(text(InstallmentScreen.won(entry.amount), 14, this.colors.red));
                row.setContentDescription("할부 회차 " + info2.number);
                col.addView(row, new LinearLayout.LayoutParams(-1, dp(48)));
                divider(col);
            }
            TextView text2 = text("각 내역을 수정하면 해당 회차에만 반영됩니다.", 12, this.colors.muted);
            text2.setPadding(dp(18), dp(14), dp(18), dp(14));
            this.root.addView(text2);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    static final class Months extends LedgerScreen {
        final IntConsumer changed;
        RepeatingBackspace erase;
        final EditText input;

        Months(Activity activity, int i, final IntConsumer intConsumer) {
            super(activity);
            this.changed = intConsumer;
            toolbar("할부", new Runnable() { // from class: kr.co.pocketledger.InstallmentScreen$Months$$ExternalSyntheticLambda0
                @Override // java.lang.Runnable
                public final void run() {
                    InstallmentScreen.Months.this.dismiss();
                }
            });
            ScrollView scrollView = new ScrollView(activity);
            scrollView.setFillViewport(true);
            LinearLayout col = col();
            scrollView.addView(col);
            int i2 = -1;
            int i3 = 0;
            this.root.addView(scrollView, new LinearLayout.LayoutParams(-1, 0, 1.0f));
            LinearLayout row = row();
            row.setPadding(dp(18), dp(10), dp(18), 0);
            EditText editText = new EditText(activity);
            this.input = editText;
            editText.setContentDescription("할부 개월 수");
            editText.setHint("할부 입력 (개월 수)");
            editText.setTextSize(16.0f);
            editText.setTextColor(this.colors.ink);
            editText.setHintTextColor(this.colors.muted);
            editText.setSingleLine();
            editText.setInputType(2);
            int i4 = 2;
            editText.setFilters(new InputFilter[]{new InputFilter.LengthFilter(3)});
            editText.setShowSoftInputOnFocus(false);
            editText.setBackgroundColor(0);
            editText.setText(i > 1 ? Integer.toString(i) : "");
            row.addView(editText, new LinearLayout.LayoutParams(0, dp(48), 1.0f));
            row.addView(text("개월", 14, this.colors.muted));
            col.addView(row);
            divider(col);
            TextView text = text("총금액을 개월 수로 나눠 매월 기록합니다. (2~120개월)", 12, this.colors.muted);
            text.setPadding(dp(18), dp(12), dp(18), dp(10));
            col.addView(text);
            this.positive = button("저장", new Runnable() { // from class: kr.co.pocketledger.InstallmentScreen$Months$$ExternalSyntheticLambda1
                @Override // java.lang.Runnable
                public final void run() {
                    InstallmentScreen.Months.this.save();
                }
            });
            this.positive.setContentDescription("할부 설정 저장");
            this.positive.setTextColor(-1);
            this.positive.setBackground(shape(this.colors.red, 6));
            LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, dp(44));
            layoutParams.setMargins(dp(14), dp(18), dp(14), 0);
            col.addView(this.positive, layoutParams);
            Button button = button("할부 사용 안 함", new Runnable() { // from class: kr.co.pocketledger.InstallmentScreen$Months$$ExternalSyntheticLambda2
                @Override // java.lang.Runnable
                public final void run() {
                    InstallmentScreen.Months.this.lambda$new$0(intConsumer);
                }
            });
            button.setContentDescription("할부 해제");
            col.addView(button, new LinearLayout.LayoutParams(-1, dp(44)));
            LinearLayout col2 = col();
            this.root.addView(col2, new LinearLayout.LayoutParams(-1, Math.min(dp(252), Math.round(activity.getResources().getDisplayMetrics().heightPixels * 0.44f))));
            TextView text2 = text("할부", 14, -1);
            text2.setGravity(16);
            text2.setPadding(dp(16), 0, 0, 0);
            text2.setBackgroundColor(-16777216);
            col2.addView(text2, new LinearLayout.LayoutParams(-1, dp(32)));
            int i5 = 4;
            String[][] strArr = {new String[]{"1", "2", "3", "⌫"}, new String[]{"4", "5", "6", "C"}, new String[]{"7", "8", "9", ""}, new String[]{"", "0", "", "저장"}};
            int i6 = 0;
            while (i6 < i5) {
                String[] strArr2 = strArr[i6];
                LinearLayout row2 = row();
                int length = strArr2.length;
                int i7 = i3;
                while (i7 < length) {
                    final String str = strArr2[i7];
                    Button button2 = button(str, new Runnable() { // from class: kr.co.pocketledger.InstallmentScreen$Months$$ExternalSyntheticLambda3
                        @Override // java.lang.Runnable
                        public final void run() {
                            InstallmentScreen.Months.this.lambda$new$1(str);
                        }
                    });
                    button2.setContentDescription("할부 키 " + str);
                    button2.setTextSize(18.0f);
                    GradientDrawable shape = shape(str.equals("저장") ? this.colors.red : this.colors.surface, 0);
                    String[][] strArr3 = strArr;
                    shape.setStroke(1, this.colors.line);
                    button2.setBackground(shape);
                    if (str.equals("저장")) {
                        button2.setTextColor(-1);
                    }
                    if (str.isEmpty()) {
                        button2.setEnabled(false);
                        button2.setImportantForAccessibility(i4);
                    }
                    if (str.equals("⌫")) {
                        button2.setText("");
                        Drawable drawable = activity.getDrawable(R.drawable.ic_backspace);
                        drawable.setTint(this.colors.ink);
                        button2.setForeground(drawable);
                        button2.setForegroundGravity(17);
                        i3 = 0;
                        button2.setPadding(0, 0, 0, 0);
                        this.erase = new RepeatingBackspace(button2, new BooleanSupplier() { // from class: kr.co.pocketledger.InstallmentScreen$Months$$ExternalSyntheticLambda4
                            @Override // java.util.function.BooleanSupplier
                            public final boolean getAsBoolean() {
                                boolean lambda$new$2;
                                lambda$new$2 = InstallmentScreen.Months.this.lambda$new$2();
                                return lambda$new$2;
                            }
                        });
                    } else {
                        i3 = 0;
                    }
                    row2.addView(button2, new LinearLayout.LayoutParams(i3, -1, 1.0f));
                    i7++;
                    i2 = -1;
                    i4 = 2;
                    strArr = strArr3;
                }
                col2.addView(row2, new LinearLayout.LayoutParams(i2, i3, 1.0f));
                i6++;
                i5 = 4;
                i4 = 2;
                strArr = strArr;
            }
            setOnShowListener(new DialogInterface.OnShowListener() { // from class: kr.co.pocketledger.InstallmentScreen$Months$$ExternalSyntheticLambda5
                @Override // android.content.DialogInterface.OnShowListener
                public final void onShow(DialogInterface dialogInterface) {
                    InstallmentScreen.Months.this.lambda$new$3(dialogInterface);
                }
            });
        }

        /* JADX INFO: Access modifiers changed from: private */
        public /* synthetic */ void lambda$new$0(IntConsumer intConsumer) {
            intConsumer.accept(1);
            dismiss();
        }

        /* JADX INFO: Access modifiers changed from: private */
        public /* synthetic */ void lambda$new$1(String str) {
            if (str.equals("저장")) {
                save();
                return;
            }
            if (str.equals("C")) {
                this.input.setText("");
            } else {
                if (str.equals("⌫") || this.input.length() >= 3) {
                    return;
                }
                this.input.append(str);
            }
        }

        /* JADX INFO: Access modifiers changed from: private */
        public /* synthetic */ boolean lambda$new$2() {
            if (this.input.length() > 0) {
                this.input.getText().delete(this.input.length() - 1, this.input.length());
            }
            return this.input.length() > 0;
        }

        /* JADX INFO: Access modifiers changed from: private */
        public /* synthetic */ void lambda$new$3(DialogInterface dialogInterface) {
            this.input.requestFocus();
            EditText editText = this.input;
            editText.setSelection(editText.length());
        }

        @Override // kr.co.pocketledger.LedgerScreen, android.app.Dialog, android.content.DialogInterface
        public void dismiss() {
            RepeatingBackspace repeatingBackspace = this.erase;
            if (repeatingBackspace != null) {
                repeatingBackspace.cancel();
            }
            super.dismiss();
        }

        @Override // android.app.Dialog
        protected void onStop() {
            RepeatingBackspace repeatingBackspace = this.erase;
            if (repeatingBackspace != null) {
                repeatingBackspace.cancel();
            }
            super.onStop();
        }

        @Override // kr.co.pocketledger.LedgerScreen, android.app.Dialog, android.view.Window.Callback
        public void onWindowFocusChanged(boolean z) {
            RepeatingBackspace repeatingBackspace;
            super.onWindowFocusChanged(z);
            if (z || (repeatingBackspace = this.erase) == null) {
                return;
            }
            repeatingBackspace.cancel();
        }

        void save() {
            try {
                int parseInt = Integer.parseInt(this.input.getText().toString());
                InstallmentStore.months(parseInt);
                this.changed.accept(parseInt);
                dismiss();
            } catch (IllegalArgumentException unused) {
                this.input.setError("할부 개월 수를 2~120으로 입력해주세요");
            }
        }
    }

    InstallmentScreen() {
    }

    static void details(Activity activity, LedgerDb ledgerDb, InstallmentStore.Info info) {
        new Details(activity, ledgerDb, info).show();
    }

    static void months(Activity activity, int i, IntConsumer intConsumer) {
        new Months(activity, i, intConsumer).show();
    }

    static String won(long j) {
        return NumberFormat.getIntegerInstance(Locale.KOREA).format(j) + "원";
    }
}
