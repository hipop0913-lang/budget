package kr.co.pocketledger;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/* loaded from: classes.dex */
final class RefinedMonthView extends LinearLayout {
    private final int accent;
    private final UiPalette colors;
    private final int firstDay;
    private final Listener listener;
    private final LocalDate max;
    private final LocalDate min;
    private YearMonth month;
    private LocalDate selected;

    interface Listener {
        void choose(LocalDate localDate);

        void resized(int i);
    }

    RefinedMonthView(Context context, int i, int i2, LocalDate localDate, LocalDate localDate2, LocalDate localDate3, Listener listener) {
        super(context);
        setOrientation(1);
        this.accent = i;
        this.firstDay = i2 - 1;
        this.min = localDate;
        this.max = localDate2;
        this.selected = localDate3;
        this.month = YearMonth.from(localDate3);
        this.listener = listener;
        this.colors = new UiPalette(context);
        render();
    }

    private ImageButton arrow(final boolean z) {
        ImageButton imageButton = new ImageButton(getContext());
        imageButton.setImageResource(z ? R.drawable.ic_chevron_left : R.drawable.ic_chevron_right);
        imageButton.setImageTintList(ColorStateList.valueOf(this.colors.ink));
        imageButton.setBackgroundColor(0);
        imageButton.setPadding(dp(15), dp(14), dp(15), dp(14));
        imageButton.setContentDescription(z ? "날짜 이전 달" : "날짜 다음 달");
        YearMonth yearMonth = this.month;
        imageButton.setEnabled(z ? yearMonth.isAfter(YearMonth.from(this.min)) : yearMonth.isBefore(YearMonth.from(this.max)));
        imageButton.setAlpha(imageButton.isEnabled() ? 1.0f : 0.3f);
        imageButton.setOnClickListener(new View.OnClickListener() { // from class: kr.co.pocketledger.RefinedMonthView$$ExternalSyntheticLambda1
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                RefinedMonthView.this.lambda$arrow$0(z, view);
            }
        });
        return imageButton;
    }

    private int dayColor(int i) {
        return i == 0 ? getContext().getColor(R.color.calendar_sunday) : i == 6 ? getContext().getColor(R.color.calendar_saturday) : this.colors.ink;
    }

    private int dp(int i) {
        return Math.round(i * getResources().getDisplayMetrics().density);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$arrow$0(boolean z, View view) {
        browse(this.month.plusMonths(z ? -1L : 1L));
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$render$1(LocalDate localDate, View view) {
        this.listener.choose(localDate);
    }

    /* JADX WARN: Multi-variable type inference failed */
    /* JADX WARN: Type inference failed for: r13v1, types: [android.view.View, android.widget.LinearLayout] */
    /* JADX WARN: Type inference failed for: r1v7, types: [android.view.View, android.widget.FrameLayout] */
    /* JADX WARN: Type inference failed for: r22v0, types: [kr.co.pocketledger.RefinedMonthView] */
    /* JADX WARN: Type inference failed for: r4v23, types: [android.graphics.drawable.InsetDrawable] */
    /* JADX WARN: Type inference failed for: r5v17 */
    /* JADX WARN: Type inference failed for: r5v2, types: [boolean, int] */
    /* JADX WARN: Type inference failed for: r5v4 */
    /* JADX WARN: Type inference failed for: r7v4, types: [android.view.View, android.widget.Button] */
    private void render() {
        int i;
        String str;
        int i2;
        int i3;
        char c;
        removeAllViews();
        LinearLayout row = row();
        int i4 = 20;
        boolean z = false;
        row.setPadding(dp(20), 0, dp(20), 0);
        int i5 = 1;
        int i6 = 40;
        row.addView(arrow(true), new LinearLayout.LayoutParams(dp(40), dp(50)));
        TextView text = text(this.month.format(DateTimeFormatter.ofPattern("yyyy년 M월", Locale.KOREAN)), 15, this.colors.ink);
        String str2 = "sans-serif-medium";
        text.setTypeface(Typeface.create("sans-serif-medium", 0));
        float f = 1.0f;
        row.addView(text, new LinearLayout.LayoutParams(0, dp(50), 1.0f));
        row.addView(arrow(false), new LinearLayout.LayoutParams(dp(40), dp(50)));
        addView(row);
        int i7 = 7;
        char c2 = 2;
        String[] strArr = {"일", "월", "화", "수", "목", "금", "토"};
        LinearLayout row2 = row();
        row2.setPadding(dp(20), 0, dp(20), 0);
        for (int i8 = 0; i8 < 7; i8++) {
            int i9 = (this.firstDay + i8) % 7;
            row2.addView(text(strArr[i9], 12, (i9 == 0 || i9 == 6) ? dayColor(i9) : this.colors.muted), new LinearLayout.LayoutParams(0, dp(36), 1.0f));
        }
        addView(row2);
        int value = (((this.month.atDay(1).getDayOfWeek().getValue() % 7) - this.firstDay) + 7) % 7;
        int lengthOfMonth = ((this.month.lengthOfMonth() + value) + 6) / 7;
        LocalDate now = LocalDate.now();
        int i10 = 0;
        while (i10 < lengthOfMonth) {
            LinearLayout row3 = row();
            row3.setPadding(dp(i4), z ? 1 : 0, dp(i4), z ? 1 : 0);
            int i11 = z ? 1 : 0;
            int r5 = 0;
            while (i11 < i7) {
                int i12 = (((i10 * 7) + i11) - value) + i5;
                int i13 = i7;
                FrameLayout frameLayout = new FrameLayout(getContext());
                row3.addView(frameLayout, new LinearLayout.LayoutParams(r5, dp(i6), f));
                if (i12 < i5 || i12 > this.month.lengthOfMonth()) {
                    i = value;
                    str = str2;
                    i2 = i6;
                    i3 = lengthOfMonth;
                    c = 2;
                } else {
                    final LocalDate atDay = this.month.atDay(i12);
                    boolean equals = atDay.equals(this.selected);
                    boolean equals2 = atDay.equals(now);
                    i2 = i6;
                    Button button = new Button(getContext());
                    button.setText(String.format(Locale.KOREA, "%d", Integer.valueOf(i12)));
                    button.setTextSize(13.0f);
                    button.setIncludeFontPadding(false);
                    button.setAllCaps(false);
                    button.setPadding(r5, r5, r5, r5);
                    button.setMinimumHeight(r5);
                    button.setMinHeight(r5);
                    button.setMinimumWidth(r5);
                    button.setMinWidth(r5);
                    button.setGravity(17);
                    button.setSelected(equals);
                    button.setTextColor(equals ? -1 : dayColor((this.firstDay + i11) % 7));
                    if (equals || equals2) {
                        button.setTypeface(Typeface.create(str2, (int) r5));
                    }
                    GradientDrawable gradientDrawable = new GradientDrawable();
                    gradientDrawable.setShape(1);
                    gradientDrawable.setColor(equals ? this.accent : 0);
                    if (equals2 && !equals) {
                        gradientDrawable.setStroke(dp(1), this.accent);
                    }
                    GradientDrawable gradientDrawable2 = new GradientDrawable();
                    gradientDrawable2.setShape(1);
                    gradientDrawable2.setColor(-1);
                    ColorStateList valueOf = ColorStateList.valueOf((this.accent & 16777215) | 570425344);
                    Drawable insetBackground = gradientDrawable;
                    if (!equals2 || equals) {
                        i = value;
                        str = str2;
                        i3 = lengthOfMonth;
                        c = 2;
                    } else {
                        i = value;
                        str = str2;
                        i3 = lengthOfMonth;
                        c = 2;
                        insetBackground = new InsetDrawable((Drawable) gradientDrawable, dp(2));
                    }
                    button.setBackground(new RippleDrawable(valueOf, insetBackground, gradientDrawable2));
                    button.setContentDescription("날짜 " + atDay + (equals2 ? " 오늘" : "") + (equals ? " 선택됨" : ""));
                    button.setEnabled((atDay.isBefore(this.min) || atDay.isAfter(this.max)) ? false : true);
                    if (!button.isEnabled()) {
                        button.setAlpha(0.3f);
                    }
                    button.setOnClickListener(new View.OnClickListener() { // from class: kr.co.pocketledger.RefinedMonthView$$ExternalSyntheticLambda0
                        @Override // android.view.View.OnClickListener
                        public final void onClick(View view) {
                            RefinedMonthView.this.lambda$render$1(atDay, view);
                        }
                    });
                    frameLayout.addView(button, new FrameLayout.LayoutParams(dp(38), dp(38), 17));
                }
                i11++;
                c2 = c;
                i7 = i13;
                lengthOfMonth = i3;
                i6 = i2;
                value = i;
                str2 = str;
                i5 = 1;
                r5 = 0;
                f = 1.0f;
            }
            addView(row3);
            i10++;
            str2 = str2;
            i4 = 20;
            i5 = 1;
            z = false;
            f = 1.0f;
        }
        setPadding(0, 0, 0, dp(i4));
        this.listener.resized(dp((lengthOfMonth * 40) + 106));
    }

    private LinearLayout row() {
        LinearLayout linearLayout = new LinearLayout(getContext());
        linearLayout.setGravity(16);
        return linearLayout;
    }

    private TextView text(String str, int i, int i2) {
        TextView textView = new TextView(getContext());
        textView.setText(str);
        textView.setTextSize(i);
        textView.setTextColor(i2);
        textView.setGravity(17);
        textView.setIncludeFontPadding(false);
        return textView;
    }

    void browse(YearMonth yearMonth) {
        YearMonth from = YearMonth.from(this.min);
        YearMonth from2 = YearMonth.from(this.max);
        if (yearMonth.isBefore(from)) {
            yearMonth = from;
        } else if (yearMonth.isAfter(from2)) {
            yearMonth = from2;
        }
        this.month = yearMonth;
        render();
    }

    YearMonth month() {
        return this.month;
    }

    void selected(LocalDate localDate) {
        this.selected = localDate;
        this.month = YearMonth.from(localDate);
        render();
    }
}
