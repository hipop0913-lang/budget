package kr.co.pocketledger;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import java.text.Collator;
import java.text.NumberFormat;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import kr.co.pocketledger.EntryOriginalStore;
import kr.co.pocketledger.FinancialNotificationParser;
import kr.co.pocketledger.NotificationInboxStore;

/* loaded from: classes.dex */
final class NotificationInboxScreen extends LedgerScreen {
    private final LedgerDb db;
    private boolean history;
    private int limit;
    private boolean manual;
    private boolean registered;
    private boolean rendering;
    private final NotificationInboxStore store;
    private final Runnable updates;

    NotificationInboxScreen(Activity activity, LedgerDb ledgerDb) {
        super(activity);
        this.limit = 100;
        this.updates = new Runnable() { // from class: kr.co.pocketledger.NotificationInboxScreen$$ExternalSyntheticLambda16
            @Override // java.lang.Runnable
            public final void run() {
                NotificationInboxScreen.this.lambda$new$0();
            }
        };
        this.db = ledgerDb;
        this.store = new NotificationInboxStore(ledgerDb);
        render();
        setOnShowListener(new DialogInterface.OnShowListener() { // from class: kr.co.pocketledger.NotificationInboxScreen$$ExternalSyntheticLambda17
            @Override // android.content.DialogInterface.OnShowListener
            public final void onShow(DialogInterface dialogInterface) {
                NotificationInboxScreen.this.lambda$new$1(dialogInterface);
            }
        });
    }

    private void accessCard(LinearLayout linearLayout) {
        boolean access = NotificationCollection.access(this.activity);
        LinearLayout col = col();
        col.setPadding(dp(16), dp(16), dp(16), dp(16));
        GradientDrawable shape = shape(this.colors.surface, 6);
        shape.setStroke(dp(1), this.colors.line);
        col.setBackground(shape);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.setMargins(dp(14), dp(16), dp(14), dp(12));
        linearLayout.addView(col, layoutParams);
        LinearLayout row = row();
        row.addView(text(access ? "알림 접근 허용됨" : "알림 접근이 필요해요", 15, this.colors.ink), new LinearLayout.LayoutParams(0, -2, 1.0f));
        if (access) {
            Switch r2 = new Switch(this.activity);
            r2.setText(NotificationCollection.enabled(this.activity) ? "수집 중  " : "수집 꺼짐  ");
            r2.setTextSize(12.0f);
            r2.setTextColor(this.colors.muted);
            r2.setChecked(NotificationCollection.enabled(this.activity));
            r2.setContentDescription("은행 카드 알림 수집");
            r2.setThumbTintList(new ColorStateList(new int[][]{new int[]{android.R.attr.state_checked}, new int[0]}, new int[]{this.colors.accent, this.colors.muted}));
            row.addView(r2);
            r2.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() { // from class: kr.co.pocketledger.NotificationInboxScreen$$ExternalSyntheticLambda19
                @Override // android.widget.CompoundButton.OnCheckedChangeListener
                public final void onCheckedChanged(CompoundButton compoundButton, boolean z) {
                    NotificationInboxScreen.this.lambda$accessCard$6(compoundButton, z);
                }
            });
        }
        col.addView(row);
        TextView text = text(access ? "선택한 은행·카드 앱의 알림만 이 기기에 모읍니다." : "Android 설정에서 차곡 가계부의\n알림 접근을 허용해주세요.", 13, this.colors.muted);
        text.setPadding(0, dp(10), 0, access ? 0 : dp(14));
        text.setLineSpacing(dp(3), 1.0f);
        col.addView(text);
        String value = AppSettings.value(this.activity, "notification_error", "");
        if (!value.isEmpty()) {
            TextView text2 = text(value, 12, this.colors.red);
            text2.setPadding(0, dp(10), 0, 0);
            col.addView(text2);
        }
        if (access) {
            return;
        }
        Button button = button("알림 접근 허용하기", new Runnable() { // from class: kr.co.pocketledger.NotificationInboxScreen$$ExternalSyntheticLambda20
            @Override // java.lang.Runnable
            public final void run() {
                NotificationInboxScreen.this.openAccess();
            }
        });
        button.setTextColor(-1);
        button.setBackground(shape(this.colors.accent, 5));
        col.addView(button, new LinearLayout.LayoutParams(-1, dp(42)));
    }

    /* JADX INFO: Access modifiers changed from: private */
    /* renamed from: afterOriginal, reason: merged with bridge method [inline-methods] */
    public void lambda$review$14(NotificationInboxStore.Event event) {
        if (AppLock.enabled(this.activity) && !AppLock.unlocked) {
            LedgerScreen.closeAll(this.activity);
            AppLock.enforce(this.activity);
            return;
        }
        final NotificationInboxStore.Event event2 = this.store.get(event.id);
        if (event2 == null || !event2.status.equals("pending")) {
            failure("이미 처리되었거나 없는 알림입니다");
            NotificationCollection.changed(this.activity);
            render();
            return;
        }
        if (!event2.fingerprint.equals(event.fingerprint)) {
            failure("알림 내용이 변경되었습니다. 원문을 다시 확인해주세요");
            review(event2);
            return;
        }
        if (event2.kind.equals("cancel")) {
            dialogs().setTitle("취소 알림 확인").setMessage("새 지출로 등록하지 않습니다. 관련 내역을 확인한 뒤 필요하면 직접 수정·삭제해주세요.\n\n" + event2.body).setPositiveButton("관련 내역", new DialogInterface.OnClickListener() { // from class: kr.co.pocketledger.NotificationInboxScreen$$ExternalSyntheticLambda27
                @Override // android.content.DialogInterface.OnClickListener
                public final void onClick(DialogInterface dialogInterface, int i) {
                    NotificationInboxScreen.this.lambda$afterOriginal$16(event2, dialogInterface, i);
                }
            }).setNeutralButton("확인 완료", new DialogInterface.OnClickListener() { // from class: kr.co.pocketledger.NotificationInboxScreen$$ExternalSyntheticLambda28
                @Override // android.content.DialogInterface.OnClickListener
                public final void onClick(DialogInterface dialogInterface, int i) {
                    NotificationInboxScreen.this.lambda$afterOriginal$17(event2, dialogInterface, i);
                }
            }).setNegativeButton("닫기", (DialogInterface.OnClickListener) null).show();
            return;
        }
        if (event2.kind.equals("income") || event2.kind.equals("expense")) {
            begin(event2, event2.kind.equals("income") ? 1 : 0);
            return;
        }
        String str = event2.kind.equals("card_bill") ? "카드대금 출금은 개별 카드 사용 내역과 중복 집계될 수 있습니다. 이체 등 등록 유형을 확인해주세요." : event2.kind.equals("transfer") ? "본인 계좌 간 이체인지, 다른 사람에게 보낸 지출인지 확인해주세요." : "알림 정보를 확인하고 등록 유형을 선택해주세요.";
        LinearLayout col = col();
        TextView text = text(str, 14, this.colors.ink);
        text.setPadding(dp(18), dp(10), dp(18), dp(14));
        col.addView(text);
        final AlertDialog create = dialogs().setTitle("등록 유형 확인").setView(col).setNegativeButton("닫기", (DialogInterface.OnClickListener) null).create();
        String[] strArr = {"이체로 확인", "지출로 확인", "수입으로 확인", "원문 보기"};
        final int[] iArr = {2, 0, 1};
        for (int i_ = 0; i_ < 4; i_++) {
            final int i = i_;
            col.addView(button(strArr[i], new Runnable() { // from class: kr.co.pocketledger.NotificationInboxScreen$$ExternalSyntheticLambda1
                @Override // java.lang.Runnable
                public final void run() {
                    NotificationInboxScreen.this.lambda$afterOriginal$18(create, i, event2, iArr);
                }
            }), new LinearLayout.LayoutParams(-1, dp(48)));
        }
        create.show();
    }

    private void appSelector(LinearLayout linearLayout) {
        Set<String> apps = NotificationCollection.apps(this.activity);
        LinearLayout row = row();
        row.setPadding(dp(16), 0, dp(16), 0);
        row.setBackgroundColor(this.colors.surface);
        row.addView(text("수집할 앱", 14, this.colors.ink), new LinearLayout.LayoutParams(0, -2, 1.0f));
        row.addView(text(apps.isEmpty() ? "앱 선택  ›" : "은행·카드 앱 " + apps.size() + "개  ›", 13, apps.isEmpty() ? this.colors.muted : this.colors.accent));
        row.setContentDescription("수집할 은행 카드 앱 선택");
        row.setOnClickListener(new View.OnClickListener() { // from class: kr.co.pocketledger.NotificationInboxScreen$$ExternalSyntheticLambda8
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                NotificationInboxScreen.this.lambda$appSelector$7(view);
            }
        });
        linearLayout.addView(row, new LinearLayout.LayoutParams(-1, dp(54)));
        divider(linearLayout);
    }

    private void begin(final NotificationInboxStore.Event event, final int i) {
        AlertDialog.Builder positiveButton;
        if (this.store.possibleDuplicate(event)) {
            positiveButton = dialogs().setTitle("비슷한 내역이 있습니다").setMessage("같은 날짜·금액·거래처의 내역이 있습니다. 중복인지 확인해주세요.").setPositiveButton("새로 입력", new DialogInterface.OnClickListener() { // from class: kr.co.pocketledger.NotificationInboxScreen$$ExternalSyntheticLambda21
                @Override // android.content.DialogInterface.OnClickListener
                public final void onClick(DialogInterface dialogInterface, int i2) {
                    NotificationInboxScreen.this.lambda$begin$19(event, i, dialogInterface, i2);
                }
            }).setNeutralButton("관련 내역", new DialogInterface.OnClickListener() { // from class: kr.co.pocketledger.NotificationInboxScreen$$ExternalSyntheticLambda22
                @Override // android.content.DialogInterface.OnClickListener
                public final void onClick(DialogInterface dialogInterface, int i2) {
                    NotificationInboxScreen.this.lambda$begin$20(event, dialogInterface, i2);
                }
            });
        } else {
            if (event.dateFromText) {
                launch(event, i);
                return;
            }
            positiveButton = dialogs().setTitle("날짜 확인").setMessage("알림에서 거래일을 확인하지 못해 수신일 " + event.date + "을 입력합니다. 등록 화면에서 날짜를 확인해주세요.").setPositiveButton("등록 화면으로", new DialogInterface.OnClickListener() { // from class: kr.co.pocketledger.NotificationInboxScreen$$ExternalSyntheticLambda23
                @Override // android.content.DialogInterface.OnClickListener
                public final void onClick(DialogInterface dialogInterface, int i2) {
                    NotificationInboxScreen.this.lambda$begin$21(event, i, dialogInterface, i2);
                }
            });
        }
        positiveButton.setNegativeButton("취소", (DialogInterface.OnClickListener) null).show();
    }

    private void chooseApps(final boolean z) {
        PackageManager packageManager = this.activity.getPackageManager();
        final HashMap hashMap = new HashMap();
        for (ResolveInfo resolveInfo : packageManager.queryIntentActivities(new Intent("android.intent.action.MAIN").addCategory("android.intent.category.LAUNCHER"), 0)) {
            if (resolveInfo.activityInfo != null && !resolveInfo.activityInfo.packageName.equals(this.activity.getPackageName())) {
                hashMap.put(resolveInfo.activityInfo.packageName, resolveInfo.loadLabel(packageManager).toString());
            }
        }
        final Set<String> apps = NotificationCollection.apps(this.activity);
        for (String str : apps) {
            if (!hashMap.containsKey(str)) {
                try {
                    hashMap.put(str, packageManager.getApplicationLabel(packageManager.getApplicationInfo(str, 0)).toString());
                } catch (PackageManager.NameNotFoundException unused) {
                }
            }
        }
        final ArrayList arrayList = new ArrayList(hashMap.keySet());
        final Collator collator = Collator.getInstance(Locale.KOREA);
        arrayList.sort(new Comparator() { // from class: kr.co.pocketledger.NotificationInboxScreen$$ExternalSyntheticLambda9
            @Override // java.util.Comparator
            public final int compare(Object obj, Object obj2) {
                int compare;
                compare = collator.compare((String) hashMap.get((String) obj), (String) hashMap.get((String) obj2));
                return compare;
            }
        });
        if (arrayList.isEmpty()) {
            failure("선택할 앱을 찾지 못했습니다. 은행·카드 앱이 설치되어 있는지 확인해주세요");
            return;
        }
        int size = arrayList.size();
        String[] strArr = new String[size];
        boolean[] zArr = new boolean[arrayList.size()];
        for (int i = 0; i < size; i++) {
            strArr[i] = (String) hashMap.get(arrayList.get(i));
            zArr[i] = apps.contains(arrayList.get(i));
        }
        dialogs().setTitle("은행·카드 앱 선택").setMultiChoiceItems(strArr, zArr, new DialogInterface.OnMultiChoiceClickListener() { // from class: kr.co.pocketledger.NotificationInboxScreen$$ExternalSyntheticLambda10
            @Override // android.content.DialogInterface.OnMultiChoiceClickListener
            public final void onClick(DialogInterface dialogInterface, int i2, boolean z2) {
                NotificationInboxScreen.lambda$chooseApps$9(apps, arrayList, dialogInterface, i2, z2);
            }
        }).setNegativeButton("취소", (DialogInterface.OnClickListener) null).setPositiveButton("선택 완료", new DialogInterface.OnClickListener() { // from class: kr.co.pocketledger.NotificationInboxScreen$$ExternalSyntheticLambda12
            @Override // android.content.DialogInterface.OnClickListener
            public final void onClick(DialogInterface dialogInterface, int i2) {
                NotificationInboxScreen.this.lambda$chooseApps$10(apps, z, dialogInterface, i2);
            }
        }).show();
    }

    private AlertDialog.Builder dialogs() {
        return new AlertDialog.Builder(this.activity) { // from class: kr.co.pocketledger.NotificationInboxScreen.1
            @Override // android.app.AlertDialog.Builder
            public AlertDialog create() {
                AlertDialog create = super.create();
                if (AppLock.enabled(NotificationInboxScreen.this.activity)) {
                    create.getWindow().addFlags(8192);
                }
                return create;
            }
        };
    }

    private void empty(LinearLayout linearLayout) {
        LinearLayout col = col();
        col.setGravity(17);
        col.setPadding(dp(24), dp(40), dp(24), dp(28));
        ImageView imageView = new ImageView(this.activity);
        imageView.setImageResource(R.drawable.ic_mail);
        imageView.setImageTintList(ColorStateList.valueOf(this.colors.muted));
        col.addView(imageView, new LinearLayout.LayoutParams(dp(34), dp(34)));
        TextView text = text(this.history ? "처리한 알림이 없어요" : "아직 수집된 알림이 없어요", 16, this.colors.ink);
        text.setPadding(0, dp(18), 0, dp(10));
        col.addView(text);
        TextView text2 = text(this.history ? "저장하거나 무시한 알림을 여기서 확인합니다." : "접근 허용 후 앱을 선택하고 수집을 켜주세요.\n새로 도착하는 거래 알림이 여기에 모입니다.", 13, this.colors.muted);
        text2.setGravity(17);
        text2.setLineSpacing(dp(4), 1.0f);
        col.addView(text2);
        linearLayout.addView(col);
    }

    private int eventColor(NotificationInboxStore.Event event) {
        return event.kind.equals("income") ? TransactionColors.color(this.activity, 1) : event.kind.equals("expense") ? TransactionColors.color(this.activity, 0) : this.colors.muted;
    }

    /* JADX INFO: Access modifiers changed from: private */
    /* renamed from: eventMenu, reason: merged with bridge method [inline-methods] */
    public void lambda$item$11(final NotificationInboxStore.Event event) {
        dialogs().setTitle(event.appName).setItems(event.status.equals("pending") ? new String[]{"원문 보기", "무시"} : new String[]{"원문 보기"}, new DialogInterface.OnClickListener() { // from class: kr.co.pocketledger.NotificationInboxScreen$$ExternalSyntheticLambda24
            @Override // android.content.DialogInterface.OnClickListener
            public final void onClick(DialogInterface dialogInterface, int i) {
                NotificationInboxScreen.this.lambda$eventMenu$13(event, dialogInterface, i);
            }
        }).show();
    }

    private void item(LinearLayout linearLayout, final NotificationInboxStore.Event event) {
        int eventColor = eventColor(event);
        LinearLayout col = col();
        col.setPadding(dp(16), dp(14), dp(12), dp(14));
        col.setBackgroundColor(this.colors.surface);
        LinearLayout row = row();
        TextView text = text(event.party.isEmpty() ? event.kind.equals("income") ? "입금 내역" : event.kind.equals("expense") ? "출금·결제 내역" : event.kind.equals("card_bill") ? "카드대금 출금" : "내역을 확인해주세요" : event.party, 15, this.colors.ink);
        text.setSingleLine();
        text.setEllipsize(TextUtils.TruncateAt.END);
        row.addView(text, new LinearLayout.LayoutParams(0, -2, 1.0f));
        row.addView(text(event.amount > 0 ? NumberFormat.getIntegerInstance(Locale.KOREA).format(event.amount) + "원" : "금액 확인 필요", 15, eventColor));
        Button button = button("⋮", new Runnable() { // from class: kr.co.pocketledger.NotificationInboxScreen$$ExternalSyntheticLambda0
            @Override // java.lang.Runnable
            public final void run() {
                NotificationInboxScreen.this.lambda$item$11(event);
            }
        });
        button.setTextSize(20.0f);
        button.setTextColor(this.colors.muted);
        button.setContentDescription("알림 관리 " + event.id);
        row.addView(button, new LinearLayout.LayoutParams(dp(26), dp(26)));
        col.addView(row);
        LinearLayout row2 = row();
        row2.setPadding(0, dp(8), 0, dp(12));
        TextView text2 = text(event.label(), 11, eventColor);
        text2.setPadding(dp(5), dp(3), dp(5), dp(3));
        text2.setBackground(shape((16777215 & eventColor) | 402653184, 3));
        row2.addView(text2);
        TextView text3 = text("  " + event.appName + " · " + Instant.ofEpochMilli(event.postedAt).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("M. d. HH:mm", Locale.KOREAN)), 12, this.colors.muted);
        text3.setSingleLine();
        text3.setEllipsize(TextUtils.TruncateAt.END);
        row2.addView(text3, new LinearLayout.LayoutParams(0, -2, 1.0f));
        col.addView(row2);
        String concat = (this.history ? event.status.equals("saved") ? "등록됨" : "확인 완료" : "원문 확인").concat("  ›");
        if (this.history) {
            eventColor = this.colors.muted;
        }
        col.addView(text(concat, 13, eventColor));
        col.setContentDescription("알림 확인 " + event.id);
        col.setOnClickListener(new View.OnClickListener() { // from class: kr.co.pocketledger.NotificationInboxScreen$$ExternalSyntheticLambda11
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                NotificationInboxScreen.this.lambda$item$12(event, view);
            }
        });
        linearLayout.addView(col);
        divider(linearLayout);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$accessCard$6(CompoundButton compoundButton, boolean z) {
        if (z && NotificationCollection.apps(this.activity).isEmpty()) {
            chooseApps(true);
            render();
        } else {
            try {
                NotificationCollection.setEnabled(this.activity, z);
            } catch (IllegalArgumentException e) {
                failure(e.getMessage());
            }
            render();
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$afterOriginal$16(NotificationInboxStore.Event event, DialogInterface dialogInterface, int i) {
        related(event);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$afterOriginal$17(NotificationInboxStore.Event event, DialogInterface dialogInterface, int i) {
        this.store.mark(event.id, "checked");
        NotificationCollection.changed(this.activity);
        render();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$afterOriginal$18(AlertDialog alertDialog, int i, NotificationInboxStore.Event event, int[] iArr) {
        alertDialog.dismiss();
        if (i == 3) {
            raw(event);
        } else {
            begin(event, iArr[i]);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$appSelector$7(View view) {
        chooseApps(false);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$begin$19(NotificationInboxStore.Event event, int i, DialogInterface dialogInterface, int i2) {
        launch(event, i);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$begin$20(NotificationInboxStore.Event event, DialogInterface dialogInterface, int i) {
        related(event);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$begin$21(NotificationInboxStore.Event event, int i, DialogInterface dialogInterface, int i2) {
        launch(event, i);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$chooseApps$10(Set set, boolean z, DialogInterface dialogInterface, int i) {
        NotificationCollection.setApps(this.activity, set);
        if (z && !set.isEmpty()) {
            try {
                NotificationCollection.setEnabled(this.activity, true);
            } catch (IllegalArgumentException e) {
                failure(e.getMessage());
            }
        }
        render();
    }

    static /* synthetic */ void lambda$chooseApps$9(Set set, List list, DialogInterface dialogInterface, int i, boolean z) {
        Object obj = list.get(i);
        if (z) {
            set.add((String) obj);
        } else {
            set.remove(obj);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$eventMenu$13(NotificationInboxStore.Event event, DialogInterface dialogInterface, int i) {
        if (i == 0) {
            raw(event);
            return;
        }
        this.store.mark(event.id, "ignored");
        NotificationCollection.changed(this.activity);
        render();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$item$12(NotificationInboxStore.Event event, View view) {
        review(event);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$management$23(DialogInterface dialogInterface, int i) {
        this.store.clearHistory();
        render();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$management$24(DialogInterface dialogInterface, int i) {
        (i == 1 ? dialogs().setTitle("알림 수집 안내").setMessage("선택한 은행·카드 앱에서 새로 도착한 거래 알림을 이 기기에 보관합니다. 과거 전체 거래를 조회하지 않습니다. 알림 형식·표시 설정에 따라 확인이 필요할 수 있습니다.\n\n알림 대기·처리 목록과 수집 설정은 백업에 포함되지 않습니다. 가계부 내역에 연결해 보관한 문자 원문은 내역과 함께 백업됩니다.").setPositiveButton("확인", (DialogInterface.OnClickListener) null) : dialogs().setTitle("처리 내역을 비울까요?").setMessage("처리한 알림 원문과 목록을 비웁니다. 가계부 거래에 보관한 원문과 확인 대기 알림은 유지합니다.").setPositiveButton("비우기", new DialogInterface.OnClickListener() { // from class: kr.co.pocketledger.NotificationInboxScreen$$ExternalSyntheticLambda2
            @Override // android.content.DialogInterface.OnClickListener
            public final void onClick(DialogInterface dialogInterface2, int i2) {
                NotificationInboxScreen.this.lambda$management$23(dialogInterface2, i2);
            }
        }).setNegativeButton("취소", (DialogInterface.OnClickListener) null)).show();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$new$0() {
        if (!isShowing() || this.manual) {
            return;
        }
        render();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$new$1(DialogInterface dialogInterface) {
        NotificationCollection.observe(this.updates);
        this.registered = true;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$paste$25(EditText editText) {
        String str;
        String obj = editText.getText().toString();
        if (obj.length() > 32000) {
            str = "문자 원문은 최대 32,000자까지 보관할 수 있습니다";
        } else {
            Matcher matcher = Pattern.compile("([0-9][0-9,]*)\\s*원").matcher(obj);
            if (matcher.find()) {
                int i = 1;
                try {
                    long number = MoneyInput.number(matcher.group(1));
                    if (number <= 0 || number > 999999999999L) {
                        throw new IllegalArgumentException();
                    }
                    Bundle bundle = new Bundle();
                    if (!obj.contains("입금") || obj.contains("출금")) {
                        i = 0;
                    }
                    bundle.putInt("type", i);
                    FinancialNotificationParser.Result parsePasted = FinancialNotificationParser.parsePasted(obj, System.currentTimeMillis(), ZoneId.systemDefault());
                    bundle.putString("date", parsePasted == null ? LocalDate.now().toString() : parsePasted.date);
                    String str2 = "";
                    bundle.putString("time", parsePasted == null ? "" : parsePasted.time);
                    if (parsePasted != null) {
                        str2 = parsePasted.party;
                    }
                    bundle.putString("field1", str2);
                    bundle.putString("account", ImportedAsset.match(this.db.assets().list(false), obj));
                    bundle.putBoolean("automatic_account", false);
                    bundle.putString("field0", Long.toString(number));
                    String replace = obj.replace('\n', ' ');
                    bundle.putString("field2", replace.substring(0, Math.min(200, replace.length())));
                    bundle.putString("original_preview", new EntryOriginalStore.Source("paste", "", "문자 붙여넣기", "붙여넣은 문자", obj, System.currentTimeMillis()).json());
                    LedgerScreen.closeAll(this.activity);
                    if (this.activity instanceof MainActivity) {
                        ((MainActivity) this.activity).importDraft(bundle);
                        return;
                    }
                    return;
                } catch (IllegalArgumentException unused) {
                    editText.setError("금액을 확인해주세요");
                    return;
                }
            }
            str = "원 단위 금액을 찾을 수 없습니다";
        }
        editText.setError(str);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$related$22(List list, DialogInterface dialogInterface, int i) {
        openRelated((Entry) list.get(i));
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$render$2(View view) {
        this.history = false;
        this.limit = 100;
        render();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$render$3() {
        this.history = !this.history;
        this.limit = 100;
        render();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$render$4() {
        this.limit += 100;
        render();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$review$15(NotificationInboxStore.Event event) {
        if (!this.store.deletePending(event.id, event.fingerprint)) {
            Toast.makeText(this.activity, "변경되었거나 이미 처리된 알림입니다", 0).show();
        }
        NotificationCollection.changed(this.activity);
        render();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$tabs$5(boolean z, View view) {
        this.manual = z;
        hideKeyboard();
        render();
    }

    private void launch(NotificationInboxStore.Event event, int i) {
        if (this.activity instanceof MainActivity) {
            dismiss();
            ((MainActivity) this.activity).importNotification(event.id, i);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void management() {
        dialogs().setTitle("알림 관리").setItems(new String[]{"처리 내역 비우기", "수집 안내"}, new DialogInterface.OnClickListener() { // from class: kr.co.pocketledger.NotificationInboxScreen$$ExternalSyntheticLambda13
            @Override // android.content.DialogInterface.OnClickListener
            public final void onClick(DialogInterface dialogInterface, int i) {
                NotificationInboxScreen.this.lambda$management$24(dialogInterface, i);
            }
        }).show();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void openAccess() {
        try {
            this.activity.startActivity(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"));
        } catch (ActivityNotFoundException unused) {
            failure("기기 설정에서 차곡 가계부의 알림 접근을 허용해주세요");
        }
    }

    private void openRelated(Entry entry) {
        if (this.activity instanceof MainActivity) {
            dismiss();
            ((MainActivity) this.activity).reviewNotificationEntry(entry);
        }
    }

    private void paste() {
        TextView text = text("문자 내용을 붙여넣고 확인한 뒤 내역을 저장합니다. 문자함을 자동으로 읽지 않습니다.", 14, this.colors.muted);
        text.setPadding(dp(18), dp(16), dp(18), dp(16));
        this.root.addView(text);
        final EditText editText = new EditText(this.activity);
        editText.setContentDescription("문자 내용 붙여넣기");
        editText.setHint("문자 내용 붙여넣기");
        editText.setMinLines(5);
        this.root.addView(editText);
        this.root.addView(button("내역으로 입력", new Runnable() { // from class: kr.co.pocketledger.NotificationInboxScreen$$ExternalSyntheticLambda14
            @Override // java.lang.Runnable
            public final void run() {
                NotificationInboxScreen.this.lambda$paste$25(editText);
            }
        }), new LinearLayout.LayoutParams(-1, dp(48)));
    }

    private void raw(NotificationInboxStore.Event event) {
        ScrollView scrollView = new ScrollView(this.activity);
        TextView text = text(event.title + "\n\n" + event.body, 14, this.colors.ink);
        text.setTextIsSelectable(true);
        text.setPadding(dp(18), dp(12), dp(18), dp(12));
        scrollView.addView(text);
        dialogs().setTitle(event.appName + " 알림 원문").setView(scrollView).setPositiveButton("닫기", (DialogInterface.OnClickListener) null).show();
    }

    private void related(NotificationInboxStore.Event event) {
        AlertDialog.Builder negativeButton;
        final List<Entry> related = this.store.related(event);
        if (related.isEmpty()) {
            negativeButton = dialogs().setTitle("관련 내역").setMessage("같은 금액의 가까운 날짜 내역을 찾지 못했습니다. 가계부 목록에서 직접 확인해주세요.").setPositiveButton("확인", (DialogInterface.OnClickListener) null);
        } else {
            int size = related.size();
            String[] strArr = new String[size];
            for (int i = 0; i < size; i++) {
                Entry entry = related.get(i);
                strArr[i] = entry.date + "  " + entry.amount + "원  " + (entry.remark.isEmpty() ? entry.note : entry.contentDisplay()) + " " + entry.partyDisplay();
            }
            negativeButton = dialogs().setTitle("관련 내역 확인").setItems(strArr, new DialogInterface.OnClickListener() { // from class: kr.co.pocketledger.NotificationInboxScreen$$ExternalSyntheticLambda18
                @Override // android.content.DialogInterface.OnClickListener
                public final void onClick(DialogInterface dialogInterface, int i2) {
                    NotificationInboxScreen.this.lambda$related$22(related, dialogInterface, i2);
                }
            }).setNegativeButton("닫기", (DialogInterface.OnClickListener) null);
        }
        negativeButton.show();
    }

    private void render() {
        if (this.rendering) {
            return;
        }
        this.rendering = true;
        try {
            this.root.removeAllViews();
            this.root.setBackgroundColor(this.colors.background);
            LinearLayout linearLayout = toolbar("문자·알림", new Runnable() { // from class: kr.co.pocketledger.NotificationInboxScreen$$ExternalSyntheticLambda3
                @Override // java.lang.Runnable
                public final void run() {
                    NotificationInboxScreen.this.dismiss();
                }
            });
            Button button = button("⋮", new Runnable() { // from class: kr.co.pocketledger.NotificationInboxScreen$$ExternalSyntheticLambda4
                @Override // java.lang.Runnable
                public final void run() {
                    NotificationInboxScreen.this.management();
                }
            });
            button.setTextSize(22.0f);
            button.setContentDescription("알림 관리");
            linearLayout.addView(button, new LinearLayout.LayoutParams(dp(40), dp(42)));
            tabs();
            if (this.manual) {
                paste();
                return;
            }
            ScrollView scrollView = new ScrollView(this.activity);
            LinearLayout col = col();
            scrollView.addView(col);
            this.root.addView(scrollView, new LinearLayout.LayoutParams(-1, 0, 1.0f));
            accessCard(col);
            appSelector(col);
            LinearLayout row = row();
            row.setPadding(dp(16), dp(14), dp(16), dp(12));
            TextView text = text("확인 대기 " + this.store.count(false), 14, this.history ? this.colors.muted : this.colors.ink);
            text.setPadding(0, dp(4), 0, dp(4));
            text.setOnClickListener(new View.OnClickListener() { // from class: kr.co.pocketledger.NotificationInboxScreen$$ExternalSyntheticLambda5
                @Override // android.view.View.OnClickListener
                public final void onClick(View view) {
                    NotificationInboxScreen.this.lambda$render$2(view);
                }
            });
            row.addView(text, new LinearLayout.LayoutParams(0, -2, 1.0f));
            Button button2 = button(this.history ? "처리 내역" : "처리 내역  ›", new Runnable() { // from class: kr.co.pocketledger.NotificationInboxScreen$$ExternalSyntheticLambda6
                @Override // java.lang.Runnable
                public final void run() {
                    NotificationInboxScreen.this.lambda$render$3();
                }
            });
            button2.setTextSize(13.0f);
            button2.setTextColor(this.history ? this.colors.ink : this.colors.muted);
            row.addView(button2);
            col.addView(row);
            List<NotificationInboxStore.Event> all = this.store.all(this.history, this.limit);
            if (all.isEmpty()) {
                empty(col);
            } else {
                Iterator<NotificationInboxStore.Event> it = all.iterator();
                while (it.hasNext()) {
                    item(col, it.next());
                }
            }
            if (this.store.count(this.history) > all.size()) {
                col.addView(button("더 보기", new Runnable() { // from class: kr.co.pocketledger.NotificationInboxScreen$$ExternalSyntheticLambda7
                    @Override // java.lang.Runnable
                    public final void run() {
                        NotificationInboxScreen.this.lambda$render$4();
                    }
                }), new LinearLayout.LayoutParams(-1, dp(48)));
            }
            TextView text2 = text("확인하고 저장한 내역만 가계부에 반영됩니다.", 12, this.colors.muted);
            text2.setPadding(dp(16), dp(18), dp(16), dp(20));
            col.addView(text2);
        } finally {
            this.rendering = false;
        }
    }

    private void review(NotificationInboxStore.Event event) {
        final NotificationInboxStore.Event event2 = this.store.get(event.id);
        if (event2 == null) {
            return;
        }
        if (event2.status.equals("pending")) {
            new NotificationOriginalScreen(this.activity, event2, new Runnable() { // from class: kr.co.pocketledger.NotificationInboxScreen$$ExternalSyntheticLambda25
                @Override // java.lang.Runnable
                public final void run() {
                    NotificationInboxScreen.this.lambda$review$14(event2);
                }
            }, new Runnable() { // from class: kr.co.pocketledger.NotificationInboxScreen$$ExternalSyntheticLambda26
                @Override // java.lang.Runnable
                public final void run() {
                    NotificationInboxScreen.this.lambda$review$15(event2);
                }
            }).show();
            return;
        }
        if (event2.entryId > 0) {
            for (Entry entry : this.db.all()) {
                if (entry.id == event2.entryId) {
                    openRelated(entry);
                    return;
                }
            }
        }
        raw(event2);
    }

    static void show(Activity activity, LedgerDb ledgerDb) {
        if (!AppLock.enabled(activity) || AppLock.unlocked) {
            new NotificationInboxScreen(activity, ledgerDb).show();
        } else {
            AppLock.enforce(activity);
        }
    }

    private void tabs() {
        LinearLayout row = row();
        row.setBackgroundColor(this.colors.surface);
        String[] strArr = {"알림 불러오기", "문자 붙여넣기"};
        int i = 0;
        while (i < 2) {
            final boolean z = i == 1;
            LinearLayout col = col();
            TextView text = text(strArr[i], 14, this.manual == z ? this.colors.ink : this.colors.muted);
            text.setGravity(17);
            col.addView(text, new LinearLayout.LayoutParams(-1, dp(40)));
            View view = new View(this.activity);
            view.setBackgroundColor(this.manual == z ? this.colors.accent : 0);
            col.addView(view, new LinearLayout.LayoutParams(-1, dp(2)));
            col.setContentDescription(strArr[i] + " 탭");
            col.setOnClickListener(new View.OnClickListener() { // from class: kr.co.pocketledger.NotificationInboxScreen$$ExternalSyntheticLambda15
                @Override // android.view.View.OnClickListener
                public final void onClick(View view2) {
                    NotificationInboxScreen.this.lambda$tabs$5(z, view2);
                }
            });
            row.addView(col, new LinearLayout.LayoutParams(0, -2, 1.0f));
            i++;
        }
        this.root.addView(row);
    }

    @Override // kr.co.pocketledger.LedgerScreen, android.app.Dialog, android.content.DialogInterface
    public void dismiss() {
        if (this.registered) {
            NotificationCollection.unobserve(this.updates);
            this.registered = false;
        }
        super.dismiss();
    }

    @Override // kr.co.pocketledger.LedgerScreen, android.app.Dialog, android.view.Window.Callback
    public void onWindowFocusChanged(boolean z) {
        super.onWindowFocusChanged(z);
        if (z && isShowing() && !this.manual) {
            render();
        }
    }
}
