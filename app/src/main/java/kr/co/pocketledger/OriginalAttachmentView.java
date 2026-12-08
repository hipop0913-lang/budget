package kr.co.pocketledger;

import android.app.Activity;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import kr.co.pocketledger.EntryOriginalStore;

/* loaded from: classes.dex */
final class OriginalAttachmentView extends LinearLayout {
    private final Activity activity;
    private final TextView body;
    private boolean expanded;
    private EntryOriginalStore.Source original;
    private final TextView source;
    private final Button toggle;

    OriginalAttachmentView(Activity activity, final Runnable runnable) {
        super(activity);
        this.activity = activity;
        UiPalette uiPalette = new UiPalette(activity);
        setOrientation(1);
        setPadding(dp(12), dp(10), dp(12), dp(10));
        GradientDrawable gradientDrawable = new GradientDrawable();
        gradientDrawable.setColor(uiPalette.panel);
        gradientDrawable.setCornerRadius(dp(6));
        gradientDrawable.setStroke(1, uiPalette.line);
        setBackground(gradientDrawable);
        setContentDescription("내역 문자 원문 보관");
        LinearLayout linearLayout = new LinearLayout(activity);
        linearLayout.setGravity(16);
        TextView textView = new TextView(activity);
        textView.setText("문자 원문");
        textView.setTextSize(14.0f);
        textView.setTextColor(uiPalette.ink);
        linearLayout.addView(textView, new LinearLayout.LayoutParams(0, -2, 1.0f));
        Button button = new Button(activity);
        this.toggle = button;
        button.setAllCaps(false);
        button.setTextSize(12.0f);
        button.setTextColor(uiPalette.accent);
        button.setStateListAnimator(null);
        button.setBackgroundColor(0);
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setMinHeight(0);
        button.setMinimumHeight(0);
        button.setPadding(dp(8), 0, 0, 0);
        linearLayout.addView(button, new LinearLayout.LayoutParams(-2, dp(28)));
        addView(linearLayout);
        TextView textView2 = new TextView(activity);
        this.source = textView2;
        textView2.setTextSize(11.0f);
        textView2.setTextColor(uiPalette.muted);
        textView2.setPadding(0, dp(4), 0, 0);
        addView(textView2);
        TextView textView3 = new TextView(activity);
        this.body = textView3;
        textView3.setTextSize(13.0f);
        textView3.setTextColor(uiPalette.ink);
        textView3.setTextIsSelectable(true);
        textView3.setContentDescription("내역에 연결된 문자 원문");
        textView3.setPadding(0, dp(14), 0, dp(4));
        textView3.setLineSpacing(dp(5), 1.0f);
        addView(textView3, new LinearLayout.LayoutParams(-1, -2));
        View.OnClickListener onClickListener = new View.OnClickListener() { // from class: kr.co.pocketledger.OriginalAttachmentView$$ExternalSyntheticLambda0
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                OriginalAttachmentView.this.lambda$new$0(runnable, view);
            }
        };
        linearLayout.setOnClickListener(onClickListener);
        textView2.setOnClickListener(onClickListener);
        button.setOnClickListener(onClickListener);
        setExpanded(false);
        setVisibility(8);
    }

    private int dp(int i) {
        return Math.round(i * this.activity.getResources().getDisplayMetrics().density);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$new$0(Runnable runnable, View view) {
        if (this.original == null) {
            return;
        }
        runnable.run();
        setExpanded(!this.expanded);
    }

    void bind(EntryOriginalStore.Source source) {
        this.original = source;
        setVisibility(source == null ? 8 : 0);
        if (source == null) {
            return;
        }
        this.source.setText(this.activity.getString(R.string.original_source_metadata, new Object[]{source.appName.isEmpty() ? "문자" : source.appName, source.receivedAt == 0 ? "수신 시간 없음" : Instant.ofEpochMilli(source.receivedAt).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("M. d. HH:mm", Locale.KOREA))}));
        String str = source.title + (source.title.isEmpty() ? "" : "\n\n") + source.body;
        if (!str.contentEquals(this.body.getText())) {
            this.body.setText(str);
        }
        setExpanded(this.expanded);
    }

    boolean expanded() {
        return this.expanded;
    }

    void setExpanded(boolean z) {
        this.expanded = z;
        this.body.setVisibility(z ? 0 : 8);
        this.toggle.setText(z ? "접기  ⌃" : "펼치기  ⌄");
        this.toggle.setContentDescription(z ? "문자 원문 접기" : "문자 원문 펼치기");
    }
}
