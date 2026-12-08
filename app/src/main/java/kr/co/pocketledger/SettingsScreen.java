package kr.co.pocketledger;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.ContentValues;
import android.content.DialogInterface;
import android.content.Intent;
import android.database.Cursor;
import android.os.Build;
import android.view.View;
import android.widget.DatePicker;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.TimePicker;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import kr.co.pocketledger.AssetManager;
import kr.co.pocketledger.CategoryManager;
import kr.co.pocketledger.SettingsScreen;

/* loaded from: classes.dex */
final class SettingsScreen extends LedgerScreen {
    final LedgerDb db;
    LinearLayout list;
    ScrollView scroll;

    interface Choice {
        void picked(int i);
    }

    final class GroupScreen extends LedgerScreen {
        final boolean archived;

        GroupScreen(boolean z) {
            super(SettingsScreen.this.activity);
            this.archived = z;
            draw();
        }

        /* JADX INFO: Access modifiers changed from: private */
        public /* synthetic */ void lambda$draw$0() {
            editGroup(null);
        }

        /* JADX INFO: Access modifiers changed from: private */
        public /* synthetic */ void lambda$draw$1(String str, View view) {
            if (!this.archived) {
                editGroup(str);
                return;
            }
            SettingsData.archiveGroup(SettingsScreen.this.db, str, false);
            draw();
            SettingsScreen.this.update();
        }

        /* JADX INFO: Access modifiers changed from: private */
        public /* synthetic */ void lambda$draw$2(String str, DialogInterface dialogInterface, int i) {
            try {
                SettingsData.archiveGroup(SettingsScreen.this.db, str, true);
                draw();
                SettingsScreen.this.update();
            } catch (IllegalArgumentException e) {
                failure(e.getMessage());
            }
        }

        /* JADX INFO: Access modifiers changed from: private */
        public /* synthetic */ void lambda$draw$3(final String str) {
            if (!this.archived) {
                new AlertDialog.Builder(this.activity).setMessage("그룹과 소속 자산을 목록에서 삭제할까요? 과거 내역은 유지됩니다.").setNegativeButton("취소", (DialogInterface.OnClickListener) null).setPositiveButton("삭제", new DialogInterface.OnClickListener() { // from class: kr.co.pocketledger.SettingsScreen$GroupScreen$$ExternalSyntheticLambda6
                    @Override // android.content.DialogInterface.OnClickListener
                    public final void onClick(DialogInterface dialogInterface, int i) {
                        SettingsScreen.GroupScreen.this.lambda$draw$2(str, dialogInterface, i);
                    }
                }).show();
                return;
            }
            SettingsData.archiveGroup(SettingsScreen.this.db, str, false);
            draw();
            SettingsScreen.this.update();
        }

        /* JADX INFO: Access modifiers changed from: private */
        public /* synthetic */ void lambda$editGroup$4(String str, EditText editText, Switch r4, AlertDialog alertDialog, View view) {
            try {
                SettingsData.group(SettingsScreen.this.db, str, editText.getText().toString(), r4.isChecked());
                alertDialog.dismiss();
                draw();
                SettingsScreen.this.update();
            } catch (RuntimeException unused) {
                editText.setError("그룹 이름을 확인해주세요. 중복 이름은 사용할 수 없습니다.");
            }
        }

        /* JADX INFO: Access modifiers changed from: private */
        public /* synthetic */ void lambda$editGroup$5(final AlertDialog alertDialog, final String str, final EditText editText, final Switch r10, DialogInterface dialogInterface) {
            alertDialog.getButton(-1).setOnClickListener(new View.OnClickListener() { // from class: kr.co.pocketledger.SettingsScreen$GroupScreen$$ExternalSyntheticLambda0
                @Override // android.view.View.OnClickListener
                public final void onClick(View view) {
                    SettingsScreen.GroupScreen.this.lambda$editGroup$4(str, editText, r10, alertDialog, view);
                }
            });
        }

        void draw() {
            this.root.removeAllViews();
            LinearLayout linearLayout = toolbar(this.archived ? "삭제된 자산그룹" : "자산그룹", new Runnable() { // from class: kr.co.pocketledger.SettingsScreen$GroupScreen$$ExternalSyntheticLambda1
                @Override // java.lang.Runnable
                public final void run() {
                    SettingsScreen.GroupScreen.this.dismiss();
                }
            });
            if (!this.archived) {
                linearLayout.addView(button("＋", new Runnable() { // from class: kr.co.pocketledger.SettingsScreen$GroupScreen$$ExternalSyntheticLambda2
                    @Override // java.lang.Runnable
                    public final void run() {
                        SettingsScreen.GroupScreen.this.lambda$draw$0();
                    }
                }), new LinearLayout.LayoutParams(dp(44), dp(42)));
            }
            ScrollView scrollView = new ScrollView(this.activity);
            LinearLayout col = col();
            scrollView.addView(col);
            this.root.addView(scrollView, new LinearLayout.LayoutParams(-1, 0, 1.0f));
            for (final String str : SettingsData.groups(SettingsScreen.this.db, this.archived)) {
                LinearLayout row = row();
                row.addView(text(str, 14, this.colors.ink), new LinearLayout.LayoutParams(0, -2, 1.0f));
                row.setPadding(dp(20), 0, dp(12), 0);
                row.setOnClickListener(new View.OnClickListener() { // from class: kr.co.pocketledger.SettingsScreen$GroupScreen$$ExternalSyntheticLambda3
                    @Override // android.view.View.OnClickListener
                    public final void onClick(View view) {
                        SettingsScreen.GroupScreen.this.lambda$draw$1(str, view);
                    }
                });
                row.addView(button(this.archived ? "복원" : "삭제", new Runnable() { // from class: kr.co.pocketledger.SettingsScreen$GroupScreen$$ExternalSyntheticLambda4
                    @Override // java.lang.Runnable
                    public final void run() {
                        SettingsScreen.GroupScreen.this.lambda$draw$3(str);
                    }
                }));
                col.addView(row, new LinearLayout.LayoutParams(-1, dp(46)));
                divider(col);
            }
            navigation();
        }

        void editGroup(final String str) {
            LinearLayout col = col();
            final EditText editText = new EditText(this.activity);
            editText.setHint("");
            editText.setText(str != null ? str : "");
            col.addView(editText);
            final Switch r6 = new Switch(this.activity);
            r6.setText("카드 그룹");
            r6.setChecked(str != null && SettingsData.isCard(SettingsScreen.this.db, str));
            col.addView(r6);
            final AlertDialog create = new AlertDialog.Builder(this.activity).setTitle(str == null ? "자산그룹 추가" : "자산그룹 수정").setView(col).setNegativeButton("취소", (DialogInterface.OnClickListener) null).setPositiveButton("저장", (DialogInterface.OnClickListener) null).create();
            create.setOnShowListener(new DialogInterface.OnShowListener() { // from class: kr.co.pocketledger.SettingsScreen$GroupScreen$$ExternalSyntheticLambda5
                @Override // android.content.DialogInterface.OnShowListener
                public final void onShow(DialogInterface dialogInterface) {
                    SettingsScreen.GroupScreen.this.lambda$editGroup$5(create, str, editText, r6, dialogInterface);
                }
            });
            create.show();
        }
    }

    SettingsScreen(Activity activity, LedgerDb ledgerDb) {
        super(activity);
        this.db = ledgerDb;
        render();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$cardPosting$30(int i) {
        AppSettings.prefs(this.activity).edit().putString("card_posting", "payment").putInt("payment_day", i + 1).apply();
        update();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$cardPosting$31(int i) {
        if (i == 0) {
            AppSettings.prefs(this.activity).edit().putString("card_posting", "use").apply();
            update();
            return;
        }
        String[] strArr = new String[31];
        int i2 = 0;
        while (i2 < 31) {
            int i3 = i2 + 1;
            strArr[i2] = i3 + "일";
            i2 = i3;
        }
        choose("다음 달 카드 결제일", strArr, AppSettings.number(this.activity, "payment_day", 25) - 1, new Choice() { // from class: kr.co.pocketledger.SettingsScreen$$ExternalSyntheticLambda56
            @Override // kr.co.pocketledger.SettingsScreen.Choice
            public final void picked(int i4) {
                SettingsScreen.this.lambda$cardPosting$30(i4);
            }
        });
    }

    static /* synthetic */ void lambda$choose$23(Choice choice, DialogInterface dialogInterface, int i) {
        dialogInterface.dismiss();
        choice.picked(i);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$deletedAssets$29(long j, LedgerScreen ledgerScreen) {
        SettingsData.restoreAsset(this.db, j);
        ledgerScreen.dismiss();
        deletedAssets();
        update();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$option$25(String str, String[] strArr, int i) {
        AppSettings.prefs(this.activity).edit().putString(str, strArr[i]).apply();
        if (str.equals("style")) {
            this.activity.recreate();
        } else {
            update();
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$option$26(String str, String[] strArr, int i, final String str2, final String[] strArr2) {
        choose(str, strArr, i, new Choice() { // from class: kr.co.pocketledger.SettingsScreen$$ExternalSyntheticLambda9
            @Override // kr.co.pocketledger.SettingsScreen.Choice
            public final void picked(int i2) {
                SettingsScreen.this.lambda$option$25(str2, strArr2, i2);
            }
        });
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$password$44(EditText editText, EditText editText2, EditText editText3, AlertDialog alertDialog, View view) {
        if (AppLock.enabled(this.activity) && !AppLock.matches(this.activity, editText.getText().toString())) {
            editText.setError("현재 비밀번호를 확인해주세요");
            return;
        }
        if (!editText2.getText().toString().equals(editText3.getText().toString())) {
            editText3.setError("비밀번호가 다릅니다");
            return;
        }
        try {
            AppLock.set(this.activity, editText2.getText().toString());
            alertDialog.dismiss();
            AppLock.enforce(this.activity);
            FinanceWidget.update(this.activity);
            update();
        } catch (IllegalArgumentException e) {
            editText2.setError(e.getMessage());
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$password$45(EditText editText, AlertDialog alertDialog, View view) {
        if (AppLock.enabled(this.activity) && !AppLock.matches(this.activity, editText.getText().toString())) {
            editText.setError("현재 비밀번호를 확인해주세요");
            return;
        }
        AppSettings.prefs(this.activity).edit().remove("lock_hash").remove("lock_salt").apply();
        alertDialog.dismiss();
        AppLock.enforce(this.activity);
        FinanceWidget.update(this.activity);
        update();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$password$46(final AlertDialog alertDialog, final EditText editText, final EditText editText2, final EditText editText3, DialogInterface dialogInterface) {
        alertDialog.getButton(-1).setOnClickListener(new View.OnClickListener() { // from class: kr.co.pocketledger.SettingsScreen$$ExternalSyntheticLambda53
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                SettingsScreen.this.lambda$password$44(editText, editText2, editText3, alertDialog, view);
            }
        });
        alertDialog.getButton(-3).setOnClickListener(new View.OnClickListener() { // from class: kr.co.pocketledger.SettingsScreen$$ExternalSyntheticLambda55
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                SettingsScreen.this.lambda$password$45(editText, alertDialog, view);
            }
        });
    }

    static /* synthetic */ void lambda$prompt$27(Consumer consumer, EditText editText, AlertDialog alertDialog, View view) {
        try {
            consumer.accept(editText.getText().toString().trim());
            alertDialog.dismiss();
        } catch (RuntimeException e) {
            editText.setError(e.getMessage());
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$reminder$47(TimePicker timePicker, int i, int i2) {
        AppSettings.prefs(this.activity).edit().putBoolean("reminder", true).putInt("reminder_hour", i).putInt("reminder_minute", i2).apply();
        DeviceFeatures.refresh(this.activity);
        update();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$reminder$48(int i) {
        if (i == 1) {
            AppSettings.prefs(this.activity).edit().putBoolean("reminder", false).apply();
            DeviceFeatures.refresh(this.activity);
            update();
        } else if (notificationAccess()) {
            new TimePickerDialog(this.activity, new TimePickerDialog.OnTimeSetListener() { // from class: kr.co.pocketledger.SettingsScreen$$ExternalSyntheticLambda52
                @Override // android.app.TimePickerDialog.OnTimeSetListener
                public final void onTimeSet(TimePicker timePicker, int i2, int i3) {
                    SettingsScreen.this.lambda$reminder$47(timePicker, i2, i3);
                }
            }, AppSettings.number(this.activity, "reminder_hour", 21), AppSettings.number(this.activity, "reminder_minute", 0), true).show();
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$render$0() {
        new GroupScreen(false).show();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$render$1(String str, String str2) {
        update();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$render$10() {
        this.activity.getPreferences(0).edit().putBoolean("subcategories", !this.activity.getPreferences(0).getBoolean("subcategories", true)).apply();
        update();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$render$11() {
        if (this.activity instanceof MainActivity) {
            ((MainActivity) this.activity).openBudgetSettings();
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$render$12() {
        info("주 화폐 설정", "거래는 원화 정수 금액으로 저장합니다. 보조 화폐를 설정하면 합계의 환산 금액을 함께 볼 수 있습니다.");
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$render$13(int i) {
        AppSettings.prefs(this.activity).edit().putInt("first_tab", i).apply();
        update();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$render$14() {
        choose("가계부탭 첫화면", new String[]{"일일", "달력"}, AppSettings.number(this.activity, "first_tab", 0), new Choice() { // from class: kr.co.pocketledger.SettingsScreen$$ExternalSyntheticLambda60
            @Override // kr.co.pocketledger.SettingsScreen.Choice
            public final void picked(int i) {
                SettingsScreen.this.lambda$render$13(i);
            }
        });
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$render$15(int i) {
        AppSettings.prefs(this.activity).edit().putInt("month_start", i + 1).apply();
        update();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$render$16() {
        String[] strArr = new String[31];
        int i = 0;
        while (i < 31) {
            int i2 = i + 1;
            strArr[i] = i2 + "일";
            i = i2;
        }
        choose("월 시작일", strArr, AppSettings.number(this.activity, "month_start", 1) - 1, new Choice() { // from class: kr.co.pocketledger.SettingsScreen$$ExternalSyntheticLambda14
            @Override // kr.co.pocketledger.SettingsScreen.Choice
            public final void picked(int i3) {
                SettingsScreen.this.lambda$render$15(i3);
            }
        });
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$render$17(int i) {
        AppSettings.prefs(this.activity).edit().putInt("week_start", i).apply();
        update();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$render$18(String[] strArr) {
        choose("주간 시작일 설정", strArr, AppSettings.number(this.activity, "week_start", 0), new Choice() { // from class: kr.co.pocketledger.SettingsScreen$$ExternalSyntheticLambda57
            @Override // kr.co.pocketledger.SettingsScreen.Choice
            public final void picked(int i) {
                SettingsScreen.this.lambda$render$17(i);
            }
        });
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$render$19() {
        boolean on = AppSettings.on(this.activity, "quick_input", false);
        if (on || notificationAccess()) {
            AppSettings.prefs(this.activity).edit().putBoolean("quick_input", !on).apply();
            DeviceFeatures.refresh(this.activity);
            update();
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$render$2() {
        AssetManager.show(this.activity, this.db, new AssetManager.Changed() { // from class: kr.co.pocketledger.SettingsScreen$$ExternalSyntheticLambda4
            @Override // kr.co.pocketledger.AssetManager.Changed
            public final void changed(String str, String str2) {
                SettingsScreen.this.lambda$render$1(str, str2);
            }
        });
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$render$20() {
        info("언어설정", "현재 지원하는 언어는 한국어입니다.");
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$render$21(int i) {
        this.scroll.scrollTo(0, i);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$render$3() {
        new GroupScreen(true).show();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$render$4(int i) {
        AppSettings.prefs(this.activity).edit().putBoolean("transfer_fee", i == 0).apply();
        update();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$render$5() {
        choose("이체지출 설정", new String[]{"수수료만 지출에 포함", "이체 수수료 제외"}, !AppSettings.on(this.activity, "transfer_fee", true) ? 1 : 0, new Choice() { // from class: kr.co.pocketledger.SettingsScreen$$ExternalSyntheticLambda59
            @Override // kr.co.pocketledger.SettingsScreen.Choice
            public final void picked(int i) {
                SettingsScreen.this.lambda$render$4(i);
            }
        });
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$render$6(boolean z, String str, String str2) {
        update();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$render$7() {
        CategoryManager.show(this.activity, this.db, true, new CategoryManager.Changed() { // from class: kr.co.pocketledger.SettingsScreen$$ExternalSyntheticLambda0
            @Override // kr.co.pocketledger.CategoryManager.Changed
            public final void changed(boolean z, String str, String str2) {
                SettingsScreen.this.lambda$render$6(z, str, str2);
            }
        });
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$render$8(boolean z, String str, String str2) {
        update();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$render$9() {
        CategoryManager.show(this.activity, this.db, false, new CategoryManager.Changed() { // from class: kr.co.pocketledger.SettingsScreen$$ExternalSyntheticLambda5
            @Override // kr.co.pocketledger.CategoryManager.Changed
            public final void changed(boolean z, String str, String str2) {
                SettingsScreen.this.lambda$render$8(z, str, str2);
            }
        });
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$repeats$38(List list, int i, int i2, LedgerScreen ledgerScreen, DatePicker datePicker, int i3, int i4, int i5) {
        SettingsData.recurring(this.db, (Entry) list.get(i), new String[]{"매일", "매주", "매월"}[i2], LocalDate.of(i3, i4 + 1, i5));
        ledgerScreen.dismiss();
        repeats();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$repeats$39(final List list, final int i, final LedgerScreen ledgerScreen, final int i2) {
        LocalDate now = LocalDate.now();
        new InstantDatePicker(this.activity, new DatePickerDialog.OnDateSetListener() { // from class: kr.co.pocketledger.SettingsScreen$$ExternalSyntheticLambda1
            @Override // android.app.DatePickerDialog.OnDateSetListener
            public final void onDateSet(DatePicker datePicker, int i3, int i4, int i5) {
                SettingsScreen.this.lambda$repeats$38(list, i, i2, ledgerScreen, datePicker, i3, i4, i5);
            }
        }, now.getYear(), now.getMonthValue() - 1, now.getDayOfMonth()).show();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$repeats$40(final List list, final LedgerScreen ledgerScreen, DialogInterface dialogInterface, final int i) {
        choose("반복 주기", new String[]{"매일", "매주", "매월"}, 2, new Choice() { // from class: kr.co.pocketledger.SettingsScreen$$ExternalSyntheticLambda12
            @Override // kr.co.pocketledger.SettingsScreen.Choice
            public final void picked(int i2) {
                SettingsScreen.this.lambda$repeats$39(list, i, ledgerScreen, i2);
            }
        });
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$repeats$41(final LedgerScreen ledgerScreen) {
        final List<Entry> all = this.db.all();
        if (all.isEmpty()) {
            ledgerScreen.failure("먼저 반복할 내역을 저장해주세요");
            return;
        }
        int size = all.size();
        String[] strArr = new String[size];
        for (int i = 0; i < size; i++) {
            strArr[i] = all.get(i).category + " · " + all.get(i).note + " · " + all.get(i).amount;
        }
        new AlertDialog.Builder(this.activity).setTitle("반복할 내역 선택").setItems(strArr, new DialogInterface.OnClickListener() { // from class: kr.co.pocketledger.SettingsScreen$$ExternalSyntheticLambda20
            @Override // android.content.DialogInterface.OnClickListener
            public final void onClick(DialogInterface dialogInterface, int i2) {
                SettingsScreen.this.lambda$repeats$40(all, ledgerScreen, dialogInterface, i2);
            }
        }).show();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$repeats$42(long j, boolean z, LedgerScreen ledgerScreen, DialogInterface dialogInterface, int i) {
        if (i == 1) {
            this.db.getWritableDatabase().delete("recurring", "id=?", new String[]{Long.toString(j)});
        } else {
            ContentValues contentValues = new ContentValues();
            contentValues.put("enabled", Integer.valueOf(!z ? 1 : 0));
            this.db.getWritableDatabase().update("recurring", contentValues, "id=?", new String[]{Long.toString(j)});
        }
        ledgerScreen.dismiss();
        repeats();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$repeats$43(final boolean z, final long j, final LedgerScreen ledgerScreen) {
        AlertDialog.Builder builder = new AlertDialog.Builder(this.activity);
        String[] strArr = new String[2];
        strArr[0] = z ? "중지" : "사용";
        strArr[1] = "삭제";
        builder.setItems(strArr, new DialogInterface.OnClickListener() { // from class: kr.co.pocketledger.SettingsScreen$$ExternalSyntheticLambda15
            @Override // android.content.DialogInterface.OnClickListener
            public final void onClick(DialogInterface dialogInterface, int i) {
                SettingsScreen.this.lambda$repeats$42(j, z, ledgerScreen, dialogInterface, i);
            }
        }).show();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$secondary$32(String str, String str2) {
        BigDecimal bigDecimal = new BigDecimal(str2);
        if (bigDecimal.signum() <= 0 || bigDecimal.compareTo(new BigDecimal("1000000000")) > 0) {
            throw new IllegalArgumentException("환율을 확인해주세요");
        }
        AppSettings.prefs(this.activity).edit().putString("secondary_currency", str).putString("exchange_rate", str2).apply();
        update();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$secondary$33(int i) {
        final String str = new String[]{"사용안함", "USD", "EUR", "JPY"}[i];
        if (i != 0) {
            prompt("1 " + str + "에 해당하는 원화 금액", AppSettings.value(this.activity, "exchange_rate", "1400"), new Consumer() { // from class: kr.co.pocketledger.SettingsScreen$$ExternalSyntheticLambda17
                @Override // java.util.function.Consumer
                public final void accept(Object obj) {
                    SettingsScreen.this.lambda$secondary$32(str, (String) obj);
                }
            });
        } else {
            AppSettings.prefs(this.activity).edit().putString("secondary_currency", str).apply();
            update();
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$tags$34(Set set, LedgerScreen ledgerScreen, String str) {
        if (str.isEmpty() || str.length() > 40) {
            throw new IllegalArgumentException("태그는 1~40자로 입력하세요");
        }
        set.add(str.replaceFirst("^#", ""));
        AppSettings.prefs(this.activity).edit().putStringSet("tags", set).apply();
        ledgerScreen.dismiss();
        tags();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$tags$35(final Set set, final LedgerScreen ledgerScreen) {
        prompt("태그 추가", "", new Consumer() { // from class: kr.co.pocketledger.SettingsScreen$$ExternalSyntheticLambda8
            @Override // java.util.function.Consumer
            public final void accept(Object obj) {
                SettingsScreen.this.lambda$tags$34(set, ledgerScreen, (String) obj);
            }
        });
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$tags$36(String str, Set set, LedgerScreen ledgerScreen, String str2) {
        if (str2.isEmpty() || str2.matches(".*[\\s,].*")) {
            throw new IllegalArgumentException("공백 없이 태그 이름을 입력하세요");
        }
        for (Entry entry : this.db.all()) {
            String str3 = "(?<![\\p{L}\\p{N}_])" + Pattern.quote("#" + str) + "(?![\\p{L}\\p{N}_])";
            ContentValues contentValues = new ContentValues();
            contentValues.put("tags", entry.tags.replaceAll(str3, Matcher.quoteReplacement("#" + str2)));
            contentValues.put("note", entry.note.replaceAll(str3, Matcher.quoteReplacement("#" + str2)));
            this.db.getWritableDatabase().update("entries", contentValues, "id=?", new String[]{Long.toString(entry.id)});
        }
        set.remove(str);
        set.add(str2);
        AppSettings.prefs(this.activity).edit().putStringSet("tags", set).apply();
        ledgerScreen.dismiss();
        tags();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$tags$37(final String str, final Set set, final LedgerScreen ledgerScreen) {
        prompt("태그 이름 수정", str, new Consumer() { // from class: kr.co.pocketledger.SettingsScreen$$ExternalSyntheticLambda19
            @Override // java.util.function.Consumer
            public final void accept(Object obj) {
                SettingsScreen.this.lambda$tags$36(str, set, ledgerScreen, (String) obj);
            }
        });
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$toggle$24(String str, boolean z) {
        AppSettings.prefs(this.activity).edit().putBoolean(str, !AppSettings.on(this.activity, str, z)).apply();
        update();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$widget$49(LedgerScreen ledgerScreen) {
        AppSettings.prefs(this.activity).edit().putBoolean("widget_balance", !AppSettings.on(this.activity, "widget_balance", true)).apply();
        FinanceWidget.update(this.activity);
        ledgerScreen.dismiss();
        widget();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$widget$50() {
        AppWidgetManager appWidgetManager = AppWidgetManager.getInstance(this.activity);
        if (appWidgetManager.isRequestPinAppWidgetSupported()) {
            appWidgetManager.requestPinAppWidget(new ComponentName(this.activity, (Class<?>) FinanceWidget.class), null, null);
        } else {
            info("위젯 추가", "홈 화면을 길게 누른 뒤 위젯에서 차곡 가계부를 선택하세요.");
        }
    }

    /* JADX INFO: Access modifiers changed from: package-private */
    public static void show(Activity activity, LedgerDb ledgerDb) {
        new SettingsScreen(activity, ledgerDb).show();
    }

    void cardPerformance() {
        LedgerScreen ledgerScreen = new LedgerScreen(this.activity);
        Objects.requireNonNull(ledgerScreen);
        ledgerScreen.toolbar("카드 이용실적", new LedgerScreen$$ExternalSyntheticLambda0(ledgerScreen));
        ledgerScreen.root.addView(ledgerScreen.text("이번 달에 입력한 카드 지출 합계", 14, this.colors.muted));
        NumberFormat integerInstance = NumberFormat.getIntegerInstance(Locale.KOREA);
        YearMonth period = AppSettings.period(this.activity, LocalDate.now());
        for (Asset asset : this.db.assets().list(true)) {
            if (SettingsData.isCard(this.db, asset.group)) {
                long j = 0;
                for (Entry entry : this.db.all()) {
                    if (!entry.transfer && !entry.income && entry.account.equals(asset.name) && AppSettings.period(this.activity, entry.date).equals(period)) {
                        j += entry.amount;
                    }
                }
                ledgerScreen.root.addView(ledgerScreen.text(asset.name + "  " + integerInstance.format(j) + "원", 16, this.colors.ink));
            }
        }
        ledgerScreen.show();
    }

    void cardPosting() {
        choose("카드지출 반영방법", new String[]{"A. 사용시점", "B. 다음 달 결제일"}, !AppSettings.value(this.activity, "card_posting", "use").equals("use") ? 1 : 0, new Choice() { // from class: kr.co.pocketledger.SettingsScreen$$ExternalSyntheticLambda54
            @Override // kr.co.pocketledger.SettingsScreen.Choice
            public final void picked(int i) {
                SettingsScreen.this.lambda$cardPosting$31(i);
            }
        });
    }

    void choose(String str, String[] strArr, int i, final Choice choice) {
        new AlertDialog.Builder(this.activity).setTitle(str).setSingleChoiceItems(strArr, i, new DialogInterface.OnClickListener() { // from class: kr.co.pocketledger.SettingsScreen$$ExternalSyntheticLambda11
            @Override // android.content.DialogInterface.OnClickListener
            public final void onClick(DialogInterface dialogInterface, int i2) {
                SettingsScreen.lambda$choose$23(choice, dialogInterface, i2);
            }
        }).setNegativeButton("취소", (DialogInterface.OnClickListener) null).show();
    }

    void deletedAssets() {
        final LedgerScreen ledgerScreen = new LedgerScreen(this.activity);
        Objects.requireNonNull(ledgerScreen);
        ledgerScreen.toolbar("삭제된 자산", new LedgerScreen$$ExternalSyntheticLambda0(ledgerScreen));
        ScrollView scrollView = new ScrollView(this.activity);
        LinearLayout col = ledgerScreen.col();
        scrollView.addView(col);
        ledgerScreen.root.addView(scrollView, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        Cursor query = this.db.getReadableDatabase().query("assets", new String[]{"id", "name"}, "archived=1", null, null, null, "name");
        while (query.moveToNext()) {
            try {
                final long j = query.getLong(0);
                col.addView(ledgerScreen.button(query.getString(1) + " · 복원", new Runnable() { // from class: kr.co.pocketledger.SettingsScreen$$ExternalSyntheticLambda49
                    @Override // java.lang.Runnable
                    public final void run() {
                        SettingsScreen.this.lambda$deletedAssets$29(j, ledgerScreen);
                    }
                }), new LinearLayout.LayoutParams(-1, dp(44)));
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
        if (col.getChildCount() == 0) {
            col.addView(ledgerScreen.text("삭제된 자산이 없습니다", 14, this.colors.muted));
        }
        if (query != null) {
            query.close();
        }
        ledgerScreen.show();
    }

    void info(String str, String str2) {
        new AlertDialog.Builder(this.activity).setTitle(str).setMessage(str2).setPositiveButton("확인", (DialogInterface.OnClickListener) null).show();
    }

    void item(String str, String str2, final Runnable runnable) {
        LinearLayout row = row();
        row.setPadding(dp(18), 0, dp(18), 0);
        row.addView(text(str, 14, this.colors.ink), new LinearLayout.LayoutParams(0, -2, 1.0f));
        TextView text = text(str2, 14, this.colors.accent);
        text.setGravity(8388613);
        row.addView(text);
        row.setContentDescription("설정 " + str);
        row.setOnClickListener(new View.OnClickListener() { // from class: kr.co.pocketledger.SettingsScreen$$ExternalSyntheticLambda18
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                runnable.run();
            }
        });
        this.list.addView(row, new LinearLayout.LayoutParams(-1, dp(43)));
    }

    boolean notificationAccess() {
        if (DeviceFeatures.allowed(this.activity)) {
            return true;
        }
        if (Build.VERSION.SDK_INT >= 33) {
            this.activity.requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 805);
        } else {
            this.activity.startActivity(new Intent("android.settings.APP_NOTIFICATION_SETTINGS").putExtra("android.provider.extra.APP_PACKAGE", this.activity.getPackageName()));
        }
        failure("알림 권한을 허용한 뒤 다시 켜주세요");
        return false;
    }

    void option(final String str, final String str2, final String[] strArr, final String[] strArr2, String str3) {
        final int max = Math.max(0, Arrays.asList(strArr2).indexOf(AppSettings.value(this.activity, str2, str3)));
        item(str, strArr[max], new Runnable() { // from class: kr.co.pocketledger.SettingsScreen$$ExternalSyntheticLambda7
            @Override // java.lang.Runnable
            public final void run() {
                SettingsScreen.this.lambda$option$26(str, strArr, max, str2, strArr2);
            }
        });
    }

    void password() {
        LinearLayout col = col();
        final EditText editText = new EditText(this.activity);
        final EditText editText2 = new EditText(this.activity);
        final EditText editText3 = new EditText(this.activity);
        EditText[] editTextArr = {editText, editText2, editText3};
        for (int i = 0; i < 3; i++) {
            EditText editText4 = editTextArr[i];
            editText4.setInputType(18);
            col.addView(editText4);
        }
        editText.setHint("현재 비밀번호");
        editText.setVisibility(AppLock.enabled(this.activity) ? 0 : 8);
        editText2.setHint("새 비밀번호 (숫자 4~12자리)");
        editText3.setHint("새 비밀번호 확인");
        final AlertDialog create = new AlertDialog.Builder(this.activity).setTitle("비밀번호 설정").setView(col).setNegativeButton("취소", (DialogInterface.OnClickListener) null).setNeutralButton("사용안함", (DialogInterface.OnClickListener) null).setPositiveButton("저장", (DialogInterface.OnClickListener) null).create();
        create.setOnShowListener(new DialogInterface.OnShowListener() { // from class: kr.co.pocketledger.SettingsScreen$$ExternalSyntheticLambda58
            @Override // android.content.DialogInterface.OnShowListener
            public final void onShow(DialogInterface dialogInterface) {
                SettingsScreen.this.lambda$password$46(create, editText, editText2, editText3, dialogInterface);
            }
        });
        create.show();
    }

    void prompt(String str, String str2, final Consumer<String> consumer) {
        final EditText editText = new EditText(this.activity);
        editText.setSingleLine();
        editText.setText(str2);
        editText.setContentDescription("설정 입력값");
        final AlertDialog create = new AlertDialog.Builder(this.activity).setTitle(str).setView(editText).setNegativeButton("취소", (DialogInterface.OnClickListener) null).setPositiveButton("저장", (DialogInterface.OnClickListener) null).create();
        create.setOnShowListener(new DialogInterface.OnShowListener() { // from class: kr.co.pocketledger.SettingsScreen$$ExternalSyntheticLambda43
            @Override // android.content.DialogInterface.OnShowListener
            public final void onShow(DialogInterface dialogInterface) {
                create.getButton(-1).setOnClickListener(new View.OnClickListener() { // from class: kr.co.pocketledger.SettingsScreen$$ExternalSyntheticLambda6
                    @Override // android.view.View.OnClickListener
                    public final void onClick(View view) {
                        SettingsScreen.lambda$prompt$27(consumer, editText, create, view);
                    }
                });
            }
        });
        create.show();
    }

    void reminder() {
        choose("알림 설정", new String[]{"매일 기록 알림", "사용안함"}, !AppSettings.on(this.activity, "reminder", false) ? 1 : 0, new Choice() { // from class: kr.co.pocketledger.SettingsScreen$$ExternalSyntheticLambda10
            @Override // kr.co.pocketledger.SettingsScreen.Choice
            public final void picked(int i) {
                SettingsScreen.this.lambda$reminder$48(i);
            }
        });
    }

    void render() {
        ScrollView scrollView = this.scroll;
        final int scrollY = scrollView == null ? 0 : scrollView.getScrollY();
        this.root.removeAllViews();
        toolbar("설정관리", new Runnable() { // from class: kr.co.pocketledger.SettingsScreen$$ExternalSyntheticLambda22
            @Override // java.lang.Runnable
            public final void run() {
                SettingsScreen.this.dismiss();
            }
        });
        this.scroll = new ScrollView(this.activity);
        LinearLayout col = col();
        this.list = col;
        this.scroll.addView(col);
        this.root.addView(this.scroll, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        section("자산관리");
        item("자산그룹", "", new Runnable() { // from class: kr.co.pocketledger.SettingsScreen$$ExternalSyntheticLambda34
            @Override // java.lang.Runnable
            public final void run() {
                SettingsScreen.this.lambda$render$0();
            }
        });
        item("자산설정", "", new Runnable() { // from class: kr.co.pocketledger.SettingsScreen$$ExternalSyntheticLambda40
            @Override // java.lang.Runnable
            public final void run() {
                SettingsScreen.this.lambda$render$2();
            }
        });
        item("삭제된 자산그룹", "", new Runnable() { // from class: kr.co.pocketledger.SettingsScreen$$ExternalSyntheticLambda41
            @Override // java.lang.Runnable
            public final void run() {
                SettingsScreen.this.lambda$render$3();
            }
        });
        item("삭제된 자산", "", new Runnable() { // from class: kr.co.pocketledger.SettingsScreen$$ExternalSyntheticLambda42
            @Override // java.lang.Runnable
            public final void run() {
                SettingsScreen.this.deletedAssets();
            }
        });
        item("이체지출 설정", AppSettings.on(this.activity, "transfer_fee", true) ? "수수료 포함" : "수수료 제외", new Runnable() { // from class: kr.co.pocketledger.SettingsScreen$$ExternalSyntheticLambda44
            @Override // java.lang.Runnable
            public final void run() {
                SettingsScreen.this.lambda$render$5();
            }
        });
        item("카드지출 반영방법", AppSettings.value(this.activity, "card_posting", "use").equals("use") ? "A. 사용시점" : "B. 결제시점", new Runnable() { // from class: kr.co.pocketledger.SettingsScreen$$ExternalSyntheticLambda45
            @Override // java.lang.Runnable
            public final void run() {
                SettingsScreen.this.cardPosting();
            }
        });
        item("카드 이용실적", "", new Runnable() { // from class: kr.co.pocketledger.SettingsScreen$$ExternalSyntheticLambda46
            @Override // java.lang.Runnable
            public final void run() {
                SettingsScreen.this.cardPerformance();
            }
        });
        section("분류/반복");
        item("수입분류 관리", "", new Runnable() { // from class: kr.co.pocketledger.SettingsScreen$$ExternalSyntheticLambda47
            @Override // java.lang.Runnable
            public final void run() {
                SettingsScreen.this.lambda$render$7();
            }
        });
        item("지출분류 관리", "", new Runnable() { // from class: kr.co.pocketledger.SettingsScreen$$ExternalSyntheticLambda48
            @Override // java.lang.Runnable
            public final void run() {
                SettingsScreen.this.lambda$render$9();
            }
        });
        item("소분류 기능", this.activity.getPreferences(0).getBoolean("subcategories", true) ? "ON" : "OFF", new Runnable() { // from class: kr.co.pocketledger.SettingsScreen$$ExternalSyntheticLambda23
            @Override // java.lang.Runnable
            public final void run() {
                SettingsScreen.this.lambda$render$10();
            }
        });
        item("예산설정", "", new Runnable() { // from class: kr.co.pocketledger.SettingsScreen$$ExternalSyntheticLambda24
            @Override // java.lang.Runnable
            public final void run() {
                SettingsScreen.this.lambda$render$11();
            }
        });
        item("태그관리", "", new Runnable() { // from class: kr.co.pocketledger.SettingsScreen$$ExternalSyntheticLambda25
            @Override // java.lang.Runnable
            public final void run() {
                SettingsScreen.this.tags();
            }
        });
        item("반복관리", "", new Runnable() { // from class: kr.co.pocketledger.SettingsScreen$$ExternalSyntheticLambda26
            @Override // java.lang.Runnable
            public final void run() {
                SettingsScreen.this.repeats();
            }
        });
        section("설정관리");
        item("주 화폐 설정", "KRW (원)", new Runnable() { // from class: kr.co.pocketledger.SettingsScreen$$ExternalSyntheticLambda27
            @Override // java.lang.Runnable
            public final void run() {
                SettingsScreen.this.lambda$render$12();
            }
        });
        item("보조 화폐 설정", AppSettings.value(this.activity, "secondary_currency", "사용안함"), new Runnable() { // from class: kr.co.pocketledger.SettingsScreen$$ExternalSyntheticLambda28
            @Override // java.lang.Runnable
            public final void run() {
                SettingsScreen.this.secondary();
            }
        });
        item("가계부탭 첫화면 (일일/달력)", AppSettings.number(this.activity, "first_tab", 0) == 0 ? "일일" : "달력", new Runnable() { // from class: kr.co.pocketledger.SettingsScreen$$ExternalSyntheticLambda29
            @Override // java.lang.Runnable
            public final void run() {
                SettingsScreen.this.lambda$render$14();
            }
        });
        item("월 시작일", AppSettings.number(this.activity, "month_start", 1) + "일", new Runnable() { // from class: kr.co.pocketledger.SettingsScreen$$ExternalSyntheticLambda30
            @Override // java.lang.Runnable
            public final void run() {
                SettingsScreen.this.lambda$render$16();
            }
        });
        final String[] strArr = {"일요일", "월요일", "화요일", "수요일", "목요일", "금요일", "토요일"};
        item("주간 시작일 설정", strArr[AppSettings.number(this.activity, "week_start", 0)], new Runnable() { // from class: kr.co.pocketledger.SettingsScreen$$ExternalSyntheticLambda31
            @Override // java.lang.Runnable
            public final void run() {
                SettingsScreen.this.lambda$render$18(strArr);
            }
        });
        toggle("이월 설정", "carry", false);
        option("스와이프", "swipe", new String[]{"날짜이동", "탭이동", "사용안함"}, new String[]{"date", "tabs", "none"}, "date");
        option("수입·지출 색상 설정", "color_set", new String[]{"Set. A", "Set. B"}, new String[]{"A", "B"}, "A");
        option("시간 입력", "time", new String[]{"사용안함 - 내림차순", "사용함 - 내림차순", "사용함 - 오름차순"}, new String[]{"off", "desc", "asc"}, "off");
        toggle("내역 > 메모 표시하기", "show_memo", true);
        toggle("내역 자동 완성", "autocomplete", true);
        option("입력순서", "input_order", new String[]{"금액부터", "날짜부터", "분류부터", "자동선택 안함"}, new String[]{"amount", "date", "category", "none"}, "amount");
        toggle("메모 버튼 설정", "memo_button", false);
        section("기타");
        item("비밀번호", AppLock.enabled(this.activity) ? "ON" : "OFF", new Runnable() { // from class: kr.co.pocketledger.SettingsScreen$$ExternalSyntheticLambda33
            @Override // java.lang.Runnable
            public final void run() {
                SettingsScreen.this.password();
            }
        });
        item("알림 설정", AppSettings.on(this.activity, "reminder", false) ? String.format(Locale.KOREA, "%02d:%02d", Integer.valueOf(AppSettings.number(this.activity, "reminder_hour", 21)), Integer.valueOf(AppSettings.number(this.activity, "reminder_minute", 0))) : "OFF", new Runnable() { // from class: kr.co.pocketledger.SettingsScreen$$ExternalSyntheticLambda35
            @Override // java.lang.Runnable
            public final void run() {
                SettingsScreen.this.reminder();
            }
        });
        item("빠른 입력", AppSettings.on(this.activity, "quick_input", false) ? "ON" : "OFF", new Runnable() { // from class: kr.co.pocketledger.SettingsScreen$$ExternalSyntheticLambda36
            @Override // java.lang.Runnable
            public final void run() {
                SettingsScreen.this.lambda$render$19();
            }
        });
        option("스타일", "style", new String[]{"기기 설정", "라이트모드", "다크모드"}, new String[]{"system", "light", "dark"}, "system");
        item("위젯 설정", "", new Runnable() { // from class: kr.co.pocketledger.SettingsScreen$$ExternalSyntheticLambda37
            @Override // java.lang.Runnable
            public final void run() {
                SettingsScreen.this.widget();
            }
        });
        item("언어설정", "한국어", new Runnable() { // from class: kr.co.pocketledger.SettingsScreen$$ExternalSyntheticLambda38
            @Override // java.lang.Runnable
            public final void run() {
                SettingsScreen.this.lambda$render$20();
            }
        });
        navigation();
        this.scroll.post(new Runnable() { // from class: kr.co.pocketledger.SettingsScreen$$ExternalSyntheticLambda39
            @Override // java.lang.Runnable
            public final void run() {
                SettingsScreen.this.lambda$render$21(scrollY);
            }
        });
    }

    void repeats() {
        final LedgerScreen ledgerScreen = new LedgerScreen(this.activity);
        Objects.requireNonNull(ledgerScreen);
        ledgerScreen.toolbar("반복관리", new LedgerScreen$$ExternalSyntheticLambda0(ledgerScreen)).addView(ledgerScreen.button("＋", new Runnable() { // from class: kr.co.pocketledger.SettingsScreen$$ExternalSyntheticLambda21
            @Override // java.lang.Runnable
            public final void run() {
                SettingsScreen.this.lambda$repeats$41(ledgerScreen);
            }
        }), new LinearLayout.LayoutParams(dp(44), dp(42)));
        ScrollView scrollView = new ScrollView(this.activity);
        LinearLayout col = ledgerScreen.col();
        scrollView.addView(col);
        ledgerScreen.root.addView(scrollView, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        Cursor query = this.db.getReadableDatabase().query("recurring", null, null, null, null, null, "id DESC");
        while (query.moveToNext()) {
            try {
                final long j = query.getLong(0);
                String str = query.getString(2) + " · 다음 " + query.getString(3) + (query.getInt(4) == 0 ? " · OFF" : " · ON");
                final boolean z = query.getInt(4) != 0;
                col.addView(ledgerScreen.button(str, new Runnable() { // from class: kr.co.pocketledger.SettingsScreen$$ExternalSyntheticLambda32
                    @Override // java.lang.Runnable
                    public final void run() {
                        SettingsScreen.this.lambda$repeats$43(z, j, ledgerScreen);
                    }
                }), new LinearLayout.LayoutParams(-1, dp(48)));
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
        ledgerScreen.show();
    }

    void secondary() {
        choose("보조 화폐 설정", new String[]{"사용안함", "USD", "EUR", "JPY"}, 0, new Choice() { // from class: kr.co.pocketledger.SettingsScreen$$ExternalSyntheticLambda16
            @Override // kr.co.pocketledger.SettingsScreen.Choice
            public final void picked(int i) {
                SettingsScreen.this.lambda$secondary$33(i);
            }
        });
    }

    void section(String str) {
        TextView text = text(str, 12, this.colors.muted);
        text.setGravity(16);
        text.setPadding(dp(22), 0, 0, 0);
        text.setBackgroundColor(this.colors.background);
        this.list.addView(text, new LinearLayout.LayoutParams(-1, dp(44)));
        divider(this.list);
    }

    void tags() {
        final LedgerScreen ledgerScreen = new LedgerScreen(this.activity);
        Objects.requireNonNull(ledgerScreen);
        LinearLayout linearLayout = ledgerScreen.toolbar("태그관리", new LedgerScreen$$ExternalSyntheticLambda0(ledgerScreen));
        final TreeSet<String> treeSet = new TreeSet(AppSettings.prefs(this.activity).getStringSet("tags", new HashSet()));
        Iterator<Entry> it = this.db.all().iterator();
        while (true) {
            if (!it.hasNext()) {
                break;
            }
            Entry next = it.next();
            for (String str : (next.tags + " " + next.note).split("[\\s,]+")) {
                if (str.startsWith("#") && str.length() > 1) {
                    treeSet.add(str.substring(1));
                }
            }
        }
        linearLayout.addView(ledgerScreen.button("＋", new Runnable() { // from class: kr.co.pocketledger.SettingsScreen$$ExternalSyntheticLambda2
            @Override // java.lang.Runnable
            public final void run() {
                SettingsScreen.this.lambda$tags$35(treeSet, ledgerScreen);
            }
        }), new LinearLayout.LayoutParams(dp(44), dp(42)));
        ScrollView scrollView = new ScrollView(this.activity);
        LinearLayout col = ledgerScreen.col();
        scrollView.addView(col);
        ledgerScreen.root.addView(scrollView, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        for (final String str2 : treeSet) {
            col.addView(ledgerScreen.button("#" + str2, new Runnable() { // from class: kr.co.pocketledger.SettingsScreen$$ExternalSyntheticLambda3
                @Override // java.lang.Runnable
                public final void run() {
                    SettingsScreen.this.lambda$tags$37(str2, treeSet, ledgerScreen);
                }
            }), new LinearLayout.LayoutParams(-1, dp(44)));
        }
        ledgerScreen.show();
    }

    void toggle(String str, final String str2, final boolean z) {
        item(str, AppSettings.on(this.activity, str2, z) ? "ON" : "OFF", new Runnable() { // from class: kr.co.pocketledger.SettingsScreen$$ExternalSyntheticLambda13
            @Override // java.lang.Runnable
            public final void run() {
                SettingsScreen.this.lambda$toggle$24(str2, z);
            }
        });
    }

    void update() {
        if (this.activity instanceof MainActivity) {
            ((MainActivity) this.activity).refreshSettings();
        }
        render();
    }

    void widget() {
        final LedgerScreen ledgerScreen = new LedgerScreen(this.activity);
        Objects.requireNonNull(ledgerScreen);
        ledgerScreen.toolbar("위젯 설정", new LedgerScreen$$ExternalSyntheticLambda0(ledgerScreen));
        ledgerScreen.root.addView(ledgerScreen.button("표시 전환: ".concat(AppSettings.on(this.activity, "widget_balance", true) ? "합계" : "수입·지출"), new Runnable() { // from class: kr.co.pocketledger.SettingsScreen$$ExternalSyntheticLambda50
            @Override // java.lang.Runnable
            public final void run() {
                SettingsScreen.this.lambda$widget$49(ledgerScreen);
            }
        }), new LinearLayout.LayoutParams(-1, dp(48)));
        ledgerScreen.root.addView(ledgerScreen.button("홈 화면에 위젯 추가", new Runnable() { // from class: kr.co.pocketledger.SettingsScreen$$ExternalSyntheticLambda51
            @Override // java.lang.Runnable
            public final void run() {
                SettingsScreen.this.lambda$widget$50();
            }
        }), new LinearLayout.LayoutParams(-1, dp(48)));
        ledgerScreen.show();
    }
}
