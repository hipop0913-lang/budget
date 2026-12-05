package kr.co.pocketledger;

import android.app.Activity;
import android.graphics.drawable.GradientDrawable;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import kr.co.pocketledger.NotificationInboxStore;

/* loaded from: classes.dex */
final class NotificationOriginalScreen extends LedgerScreen {
    private boolean advancing;

    NotificationOriginalScreen(Activity activity, NotificationInboxStore.Event event, final Runnable runnable, final Runnable runnable2) {
        super(activity);
        toolbar("문자·알림 원문", new Runnable() { // from class: kr.co.pocketledger.NotificationOriginalScreen$$ExternalSyntheticLambda0
            @Override // java.lang.Runnable
            public final void run() {
                NotificationOriginalScreen.this.dismiss();
            }
        }).getChildAt(0).setContentDescription("원문 닫기");
        ScrollView scrollView = new ScrollView(activity);
        scrollView.setFillViewport(true);
        scrollView.setContentDescription("알림 원문 스크롤");
        LinearLayout col = col();
        col.setPadding(dp(18), dp(20), dp(18), dp(24));
        scrollView.addView(col);
        this.root.addView(scrollView, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        col.addView(text(event.appName, 14, this.colors.muted));
        TextView text = text("받은 시간  " + Instant.ofEpochMilli(event.postedAt).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("yyyy. M. d. HH:mm", Locale.KOREA)), 12, this.colors.muted);
        text.setPadding(0, dp(8), 0, dp(20));
        col.addView(text);
        TextView text2 = text(event.title + (event.title.isEmpty() ? "" : "\n\n") + event.body, 15, this.colors.ink);
        text2.setContentDescription("문자·알림 원문 내용");
        text2.setTextIsSelectable(true);
        text2.setLineSpacing(dp(7), 1.0f);
        text2.setPadding(dp(14), dp(16), dp(14), dp(18));
        GradientDrawable shape = shape(this.colors.panel, 6);
        shape.setStroke(1, this.colors.line);
        text2.setBackground(shape);
        col.addView(text2, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout row = row();
        row.setPadding(dp(14), dp(12), dp(14), dp(16));
        divider(this.root);
        this.root.addView(row, new LinearLayout.LayoutParams(-1, -2));
        String str = event.kind.equals("cancel") ? "취소 내역 확인" : "확인 후 등록";
        this.positive = button(str, new Runnable() { // from class: kr.co.pocketledger.NotificationOriginalScreen$$ExternalSyntheticLambda1
            @Override // java.lang.Runnable
            public final void run() {
                NotificationOriginalScreen.this.lambda$new$0(runnable);
            }
        });
        this.positive.setContentDescription(str);
        this.positive.setTextColor(-1);
        this.positive.setTextSize(15.0f);
        this.positive.setBackground(shape(event.kind.equals("income") ? TransactionColors.color(activity, 1) : event.kind.equals("expense") ? TransactionColors.color(activity, 0) : this.colors.accent, 6));
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(0, dp(44), 3.0f);
        layoutParams.rightMargin = dp(8);
        row.addView(this.positive, layoutParams);
        if (event.status.equals("pending")) {
            Button button = button("삭제", new Runnable() { // from class: kr.co.pocketledger.NotificationOriginalScreen$$ExternalSyntheticLambda2
                @Override // java.lang.Runnable
                public final void run() {
                    NotificationOriginalScreen.this.lambda$new$1(runnable2);
                }
            });
            button.setContentDescription("알림 삭제");
            button.setTextColor(this.colors.red);
            GradientDrawable shape2 = shape(this.colors.surface, 6);
            shape2.setStroke(dp(1), this.colors.line);
            button.setBackground(shape2);
            row.addView(button, new LinearLayout.LayoutParams(0, dp(44), 1.0f));
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$new$0(Runnable runnable) {
        if (this.advancing || !isShowing()) {
            return;
        }
        this.advancing = true;
        dismiss();
        runnable.run();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$new$1(Runnable runnable) {
        if (this.advancing || !isShowing()) {
            return;
        }
        this.advancing = true;
        dismiss();
        runnable.run();
    }
}
