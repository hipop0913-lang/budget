package kr.co.pocketledger;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.Objects;

/* loaded from: classes.dex */
final class MoreHome extends LedgerScreen {
    final LedgerDb db;

    MoreHome(final Activity activity, final LedgerDb ledgerDb) {
        super(activity);
        this.db = ledgerDb;
        LinearLayout row = row();
        row.setPadding(dp(14), 0, dp(14), 0);
        int i = 16;
        char c = 0;
        row.addView(text("설정", 16, this.colors.ink), new LinearLayout.LayoutParams(0, -2, 1.0f));
        Button button = button(AppSettings.version(activity), new Runnable() { // from class: kr.co.pocketledger.MoreHome$$ExternalSyntheticLambda7
            @Override // java.lang.Runnable
            public final void run() {
                ReleaseNotes.show(activity);
            }
        });
        button.setContentDescription("버전 및 패치 내역");
        button.setTextColor(this.colors.muted);
        row.addView(button, new LinearLayout.LayoutParams(-2, dp(44)));
        this.root.addView(row);
        ScrollView scrollView = new ScrollView(activity);
        LinearLayout col = col();
        col.setPadding(dp(14), dp(10), dp(14), dp(24));
        scrollView.addView(col);
        int i2 = -1;
        this.root.addView(scrollView, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        LinearLayout col2 = col();
        col2.setPadding(dp(20), dp(14), dp(14), dp(14));
        GradientDrawable shape = shape(this.colors.surface, 6);
        shape.setStroke(dp(1), this.colors.line);
        col2.setBackground(shape);
        TextView text = text(AppSettings.value(activity, "nickname", "내 가계부"), 18, this.colors.ink);
        text.setTypeface(null, 1);
        col2.addView(text);
        TextView text2 = text("기기에 저장", 13, this.colors.muted);
        text2.setPadding(0, dp(8), 0, dp(16));
        col2.addView(text2);
        text.setContentDescription("가계부 이름 수정");
        text.setOnClickListener(new View.OnClickListener() { // from class: kr.co.pocketledger.MoreHome$$ExternalSyntheticLambda9
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                MoreHome.this.lambda$new$1(view);
            }
        });
        divider(col2);
        LinearLayout row2 = row();
        row2.setPadding(0, dp(12), 0, 0);
        TextView text3 = text("실시간 동기화  미사용", 13, this.colors.muted);
        row2.addView(text3, new LinearLayout.LayoutParams(0, -2, 1.0f));
        row2.addView(button("백업", new Runnable() { // from class: kr.co.pocketledger.MoreHome$$ExternalSyntheticLambda10
            @Override // java.lang.Runnable
            public final void run() {
                MoreHome.this.backup();
            }
        }));
        col2.addView(row2);
        String value = AppSettings.value(activity, "backup_at", "");
        col2.addView(text(value.isEmpty() ? "백업 기록 없음" : "마지막 백업 " + value, 11, this.colors.muted));
        text3.setOnClickListener(new View.OnClickListener() { // from class: kr.co.pocketledger.MoreHome$$ExternalSyntheticLambda11
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                MoreHome.this.lambda$new$2(view);
            }
        });
        col.addView(col2, new LinearLayout.LayoutParams(-1, -2));
        int i3 = 3;
        int i4 = 3;
        String[] strArr = {"설정관리", "문자·알림", "메모", "도움말", "백업/복원", "문의하기", "공지사항"};
        int[] iArr = {R.drawable.ic_gear, R.drawable.ic_mail, R.drawable.ic_memo, R.drawable.ic_help, R.drawable.ic_backup, R.drawable.ic_mail, R.drawable.ic_notice};
        Runnable[] runnableArr = {new Runnable() { // from class: kr.co.pocketledger.MoreHome$$ExternalSyntheticLambda12
            @Override // java.lang.Runnable
            public final void run() {
                SettingsScreen.show(activity, ledgerDb);
            }
        }, new Runnable() { // from class: kr.co.pocketledger.MoreHome$$ExternalSyntheticLambda13
            @Override // java.lang.Runnable
            public final void run() {
                MoreHome.this.sms();
            }
        }, new Runnable() {
            @Override
            public final void run() {
                // 가계부 탭에서 빠진 '메모'는 더보기에서 연다
                if (activity instanceof MainActivity) {
                    ((MainActivity) activity).openMemo();
                }
            }
        }, new Runnable() { // from class: kr.co.pocketledger.MoreHome$$ExternalSyntheticLambda14
            @Override // java.lang.Runnable
            public final void run() {
                MoreHome.this.help();
            }
        }, new Runnable() { // from class: kr.co.pocketledger.MoreHome$$ExternalSyntheticLambda10
            @Override // java.lang.Runnable
            public final void run() {
                MoreHome.this.backup();
            }
        }, new Runnable() { // from class: kr.co.pocketledger.MoreHome$$ExternalSyntheticLambda1
            @Override // java.lang.Runnable
            public final void run() {
                MoreHome.this.feedback();
            }
        }, new Runnable() { // from class: kr.co.pocketledger.MoreHome$$ExternalSyntheticLambda2
            @Override // java.lang.Runnable
            public final void run() {
                ReleaseNotes.show(activity);
            }
        }};
        int i5 = 0;
        while (i5 < i3) {
            LinearLayout row3 = row();
            LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(i2, dp(104));
            layoutParams.topMargin = dp(i5 == 0 ? 24 : 12);
            int i6 = 0;
            while (i6 < i4) {
                int i7 = (i5 * 3) + i6;
                if (i7 >= strArr.length) {
                    row3.addView(new View(activity), new LinearLayout.LayoutParams(0, -1, 1.0f));
                    i6++;
                    continue;
                }
                Button button2 = button(strArr[i7], runnableArr[i7]);
                button2.setContentDescription("더보기 " + strArr[i7]);
                button2.setTextSize(13.0f);
                Drawable drawable = activity.getDrawable(iArr[i7]);
                drawable.setTint(this.colors.ink);
                drawable.setBounds(0, 0, dp(26), dp(26));
                button2.setCompoundDrawables(null, drawable, null, null);
                button2.setCompoundDrawablePadding(dp(i));
                row3.addView(button2, new LinearLayout.LayoutParams(0, -1, 1.0f));
                i6++;
                c = 0;
                i = 16;
                i4 = 3;
            }
            col.addView(row3, layoutParams);
            i5++;
            i = 16;
            i3 = 3;
            i2 = -1;
            i4 = 3;
        }
        col.addView(button("편한가계부 내역 가져오기", new Runnable() { // from class: kr.co.pocketledger.MoreHome$$ExternalSyntheticLambda8
            @Override // java.lang.Runnable
            public final void run() {
                MoreHome.lambda$new$5(activity);
            }
        }), new LinearLayout.LayoutParams(-1, dp(48)));
        navigation();
    }

    static void attach(Activity activity, LedgerDb ledgerDb, LinearLayout linearLayout) {
        MoreHome moreHome = new MoreHome(activity, ledgerDb);
        moreHome.root.setOnApplyWindowInsetsListener(null);
        linearLayout.addView(moreHome.root, new LinearLayout.LayoutParams(-1, -1));
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$backup$7(DialogInterface dialogInterface, int i) {
        if (this.activity instanceof MainActivity) {
            ((MainActivity) this.activity).backupFile(false);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$backup$8(DialogInterface dialogInterface, int i) {
        if (this.activity instanceof MainActivity) {
            ((MainActivity) this.activity).backupFile(true);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$backup$9(DialogInterface dialogInterface, int i) {
        new AlertDialog.Builder(this.activity).setTitle("백업으로 복원").setMessage("현재 내역을 백업 파일의 내용으로 교체합니다. 계속할까요?").setNegativeButton("취소", (DialogInterface.OnClickListener) null).setPositiveButton("파일 선택", new DialogInterface.OnClickListener() { // from class: kr.co.pocketledger.MoreHome$$ExternalSyntheticLambda0
            @Override // android.content.DialogInterface.OnClickListener
            public final void onClick(DialogInterface dialogInterface2, int i2) {
                MoreHome.this.lambda$backup$8(dialogInterface2, i2);
            }
        }).show();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$feedback$10(EditText editText, LedgerScreen ledgerScreen) {
        try {
            this.activity.startActivity(Intent.createChooser(new Intent("android.intent.action.SEND").setType("text/plain").putExtra("android.intent.extra.TEXT", "차곡 가계부 v" + AppSettings.version(this.activity) + "\nAndroid " + Build.VERSION.RELEASE + "\n\n" + ((Object) editText.getText())), "문의 내용 공유"));
        } catch (ActivityNotFoundException unused) {
            ledgerScreen.failure("공유할 앱을 찾을 수 없습니다");
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$new$1(View view) {
        profile();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$new$2(View view) {
        info("실시간 동기화", "현재는 이 기기에 저장합니다. 백업/복원에서 파일을 저장하거나 불러올 수 있습니다.");
    }

    static /* synthetic */ void lambda$new$5(Activity activity) {
        if (activity instanceof MainActivity) {
            ((MainActivity) activity).importEntriesFile();
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$profile$6(EditText editText, DialogInterface dialogInterface, int i) {
        String trim = editText.getText().toString().trim();
        if (!trim.isEmpty()) {
            AppSettings.prefs(this.activity).edit().putString("nickname", trim).apply();
        }
        if (this.activity instanceof MainActivity) {
            ((MainActivity) this.activity).refreshSettings();
        }
    }

    void backup() {
        new AlertDialog.Builder(this.activity).setTitle("백업/복원").setMessage("백업 파일에는 내역·자산·분류·예산·반복설정이 포함됩니다. 사진 원본과 앱 잠금 비밀번호, 알림 대기·원문·수집 설정은 포함하지 않습니다.").setPositiveButton("백업 저장", new DialogInterface.OnClickListener() { // from class: kr.co.pocketledger.MoreHome$$ExternalSyntheticLambda4
            @Override // android.content.DialogInterface.OnClickListener
            public final void onClick(DialogInterface dialogInterface, int i) {
                MoreHome.this.lambda$backup$7(dialogInterface, i);
            }
        }).setNeutralButton("복원", new DialogInterface.OnClickListener() { // from class: kr.co.pocketledger.MoreHome$$ExternalSyntheticLambda5
            @Override // android.content.DialogInterface.OnClickListener
            public final void onClick(DialogInterface dialogInterface, int i) {
                MoreHome.this.lambda$backup$9(dialogInterface, i);
            }
        }).setNegativeButton("닫기", (DialogInterface.OnClickListener) null).show();
    }

    void feedback() {
        final LedgerScreen ledgerScreen = new LedgerScreen(this.activity);
        Objects.requireNonNull(ledgerScreen);
        ledgerScreen.toolbar("문의하기", new LedgerScreen$$ExternalSyntheticLambda0(ledgerScreen));
        final EditText editText = new EditText(this.activity);
        editText.setHint("문의 내용을 입력해주세요");
        editText.setMinLines(5);
        ledgerScreen.root.addView(editText);
        ledgerScreen.root.addView(ledgerScreen.button("문의 내용 공유", new Runnable() { // from class: kr.co.pocketledger.MoreHome$$ExternalSyntheticLambda3
            @Override // java.lang.Runnable
            public final void run() {
                MoreHome.this.lambda$feedback$10(editText, ledgerScreen);
            }
        }), new LinearLayout.LayoutParams(-1, dp(48)));
        ledgerScreen.show();
    }

    void help() {
        info("도움말", "＋로 수입·지출·이체를 기록합니다. 분류·자산을 직접 선택한 뒤 저장하세요.\n\n탭은 눌러 선택하고 좌우 스와이프로 기간을 옮깁니다. 동작은 설정관리에서 변경할 수 있습니다.\n\n백업/복원으로 JSON 파일을 저장하고 불러옵니다. 앱을 삭제하면 기기 내 데이터가 삭제되므로 먼저 백업하세요.\n\n공유·서버 실시간 동기화는 현재 지원하지 않습니다.");
    }

    void info(String str, String str2) {
        new AlertDialog.Builder(this.activity).setTitle(str).setMessage(str2).setPositiveButton("확인", (DialogInterface.OnClickListener) null).show();
    }

    void profile() {
        final EditText editText = new EditText(this.activity);
        editText.setSingleLine();
        editText.setText(AppSettings.value(this.activity, "nickname", "내 가계부"));
        new AlertDialog.Builder(this.activity).setTitle("가계부 이름").setView(editText).setNegativeButton("취소", (DialogInterface.OnClickListener) null).setPositiveButton("저장", new DialogInterface.OnClickListener() { // from class: kr.co.pocketledger.MoreHome$$ExternalSyntheticLambda6
            @Override // android.content.DialogInterface.OnClickListener
            public final void onClick(DialogInterface dialogInterface, int i) {
                MoreHome.this.lambda$profile$6(editText, dialogInterface, i);
            }
        }).show();
    }

    void sms() {
        NotificationInboxScreen.show(this.activity, this.db);
    }
}
