package kr.co.pocketledger;

import android.app.DatePickerDialog;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.DatePicker;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.ViewAnimator;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import kr.co.pocketledger.RefinedMonthView;

/* loaded from: classes.dex */
final class InstantDatePicker extends DatePickerDialog {
    private final int accent;
    private boolean browsing;
    private boolean committed;
    private TextView compactDate;
    private TextView compactYear;
    final DatePicker.OnDateChangedListener dayListener;
    private RefinedMonthView monthView;
    private boolean ready;

    private static final class RoundedPanel extends FrameLayout {
        private final RectF bounds;
        private final Path corners;
        private final float radius;

        RoundedPanel(Context context, float f, int i) {
            super(context);
            this.corners = new Path();
            this.bounds = new RectF();
            this.radius = f;
            GradientDrawable gradientDrawable = new GradientDrawable();
            gradientDrawable.setColor(i);
            gradientDrawable.setCornerRadius(f);
            setBackground(gradientDrawable);
            setClipToOutline(true);
        }

        @Override // android.view.ViewGroup, android.view.View
        protected void dispatchDraw(Canvas canvas) {
            int save = canvas.save();
            try {
                canvas.clipPath(this.corners);
                super.dispatchDraw(canvas);
            } finally {
                canvas.restoreToCount(save);
            }
        }

        @Override // android.view.View
        protected void onSizeChanged(int i, int i2, int i3, int i4) {
            super.onSizeChanged(i, i2, i3, i4);
            this.bounds.set(0.0f, 0.0f, i, i2);
            this.corners.reset();
            Path path = this.corners;
            RectF rectF = this.bounds;
            float f = this.radius;
            path.addRoundRect(rectF, f, f, Path.Direction.CW);
        }
    }

    InstantDatePicker(Context context, DatePickerDialog.OnDateSetListener onDateSetListener, int i, int i2, int i3) {
        this(context, onDateSetListener, i, i2, i3, new UiPalette(context).accent);
    }

    InstantDatePicker(Context context, final DatePickerDialog.OnDateSetListener onDateSetListener, int i, int i2, int i3, int i4) {
        super(TransactionColors.themed(context, i4), null, i, i2, i3);
        this.accent = i4;
        DatePicker.OnDateChangedListener onDateChangedListener = new DatePicker.OnDateChangedListener() { // from class: kr.co.pocketledger.InstantDatePicker$$ExternalSyntheticLambda0
            @Override // android.widget.DatePicker.OnDateChangedListener
            public final void onDateChanged(DatePicker datePicker, int i5, int i6, int i7) {
                InstantDatePicker.this.lambda$new$0(onDateSetListener, datePicker, i5, i6, i7);
            }
        };
        this.dayListener = onDateChangedListener;
        getDatePicker().init(i, i2, i3, onDateChangedListener);
    }

    private void alignCalendar() {
        DatePicker datePicker = getDatePicker();
        View platformView = platformView("date_picker_header");
        String[] strArr = {"date_picker_header", "date_picker_day_picker", "date_picker_year_picker"};
        for (int i = 0; i < 3; i++) {
            View platformView2 = platformView(strArr[i]);
            while (platformView2 != null) {
                ViewGroup.LayoutParams layoutParams = platformView2.getLayoutParams();
                if (layoutParams != null) {
                    layoutParams.width = -1;
                    if (layoutParams instanceof ViewGroup.MarginLayoutParams) {
                        ViewGroup.MarginLayoutParams marginLayoutParams = (ViewGroup.MarginLayoutParams) layoutParams;
                        marginLayoutParams.leftMargin = 0;
                        marginLayoutParams.rightMargin = 0;
                        marginLayoutParams.setMarginStart(0);
                        marginLayoutParams.setMarginEnd(0);
                    }
                    if (layoutParams instanceof FrameLayout.LayoutParams) {
                        ((FrameLayout.LayoutParams) layoutParams).gravity = 1;
                    }
                    platformView2.setLayoutParams(layoutParams);
                }
                if (platformView2 != platformView || this.compactYear == null) {
                    platformView2.setPadding(0, platformView2.getPaddingTop(), 0, platformView2.getPaddingBottom());
                } else {
                    platformView2.setPadding(dp(24), dp(12), dp(24), dp(12));
                }
                if (platformView2 == datePicker) {
                    break;
                }
                Object parent = platformView2.getParent();
                platformView2 = parent instanceof View ? (View) parent : null;
            }
        }
    }

    private int dp(int i) {
        return Math.round(i * getContext().getResources().getDisplayMetrics().density);
    }

    private TextView headerText(int i, int i2) {
        TextView textView = new TextView(getContext());
        textView.setTextSize(i);
        textView.setTextColor(i2);
        textView.setIncludeFontPadding(false);
        textView.setGravity(8388627);
        textView.setSingleLine(true);
        return textView;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$new$0(DatePickerDialog.OnDateSetListener onDateSetListener, DatePicker datePicker, int i, int i2, int i3) {
        RefinedMonthView refinedMonthView = this.monthView;
        if (refinedMonthView != null) {
            refinedMonthView.selected(LocalDate.of(i, i2 + 1, i3));
        }
        updateHeader(LocalDate.of(i, i2 + 1, i3));
        if (!this.ready || this.browsing || this.committed || !isShowing() || yearPickerVisible()) {
            return;
        }
        this.committed = true;
        dismiss();
        onDateSetListener.onDateSet(datePicker, i, i2, i3);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$refineCalendar$1(View view, View view2) {
        view.performClick();
        this.compactYear.setAlpha(1.0f);
        this.compactDate.setAlpha(0.85f);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$refineCalendar$2(View view, View view2) {
        view.performClick();
        this.compactYear.setAlpha(0.85f);
        this.compactDate.setAlpha(1.0f);
    }

    private View platformView(String str) {
        int identifier = getContext().getResources().getIdentifier(str, "id", "android");
        if (identifier == 0) {
            return null;
        }
        return getDatePicker().findViewById(identifier);
    }

    private void refineCalendar() {
        View platformView = platformView("date_picker_header");
        final View platformView2 = platformView("date_picker_header_year");
        final View platformView3 = platformView("date_picker_header_date");
        if (platformView != null && (platformView.getParent() instanceof ViewGroup)) {
            ViewGroup viewGroup = (ViewGroup) platformView.getParent();
            int indexOfChild = viewGroup.indexOfChild(platformView);
            ViewGroup.LayoutParams layoutParams = platformView.getLayoutParams();
            layoutParams.height = dp(88);
            LinearLayout linearLayout = new LinearLayout(getContext());
            linearLayout.setId(platformView.getId());
            linearLayout.setOrientation(1);
            linearLayout.setGravity(16);
            linearLayout.setPadding(dp(24), dp(12), dp(24), dp(12));
            linearLayout.setBackground(platformView.getBackground());
            this.compactYear = headerText(13, -570425345);
            this.compactDate = headerText(25, -1);
            if (platformView2 != null) {
                this.compactYear.setId(platformView2.getId());
                this.compactYear.setOnClickListener(new View.OnClickListener() { // from class: kr.co.pocketledger.InstantDatePicker$$ExternalSyntheticLambda1
                    @Override // android.view.View.OnClickListener
                    public final void onClick(View view) {
                        InstantDatePicker.this.lambda$refineCalendar$1(platformView2, view);
                    }
                });
            }
            if (platformView3 != null) {
                this.compactDate.setId(platformView3.getId());
                this.compactDate.setOnClickListener(new View.OnClickListener() { // from class: kr.co.pocketledger.InstantDatePicker$$ExternalSyntheticLambda2
                    @Override // android.view.View.OnClickListener
                    public final void onClick(View view) {
                        InstantDatePicker.this.lambda$refineCalendar$2(platformView3, view);
                    }
                });
            }
            linearLayout.addView(this.compactYear, new LinearLayout.LayoutParams(-1, -2));
            LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(-1, -2);
            layoutParams2.topMargin = dp(4);
            linearLayout.addView(this.compactDate, layoutParams2);
            viewGroup.removeView(platformView);
            viewGroup.addView(linearLayout, indexOfChild, layoutParams);
            DatePicker datePicker = getDatePicker();
            updateHeader(LocalDate.of(datePicker.getYear(), datePicker.getMonth() + 1, datePicker.getDayOfMonth()));
        }
        View platformView4 = platformView("date_picker_day_picker");
        if (platformView4 == null || !(platformView4.getParent() instanceof ViewGroup)) {
            return;
        }
        final ViewGroup viewGroup2 = (ViewGroup) platformView4.getParent();
        int indexOfChild2 = viewGroup2.indexOfChild(platformView4);
        ViewGroup.LayoutParams layoutParams3 = platformView4.getLayoutParams();
        int id = platformView4.getId();
        viewGroup2.removeView(platformView4);
        final DatePicker datePicker2 = getDatePicker();
        ZoneId systemDefault = ZoneId.systemDefault();
        RefinedMonthView refinedMonthView = new RefinedMonthView(getContext(), this.accent, datePicker2.getFirstDayOfWeek(), Instant.ofEpochMilli(datePicker2.getMinDate()).atZone(systemDefault).toLocalDate(), Instant.ofEpochMilli(datePicker2.getMaxDate()).atZone(systemDefault).toLocalDate(), LocalDate.of(datePicker2.getYear(), datePicker2.getMonth() + 1, datePicker2.getDayOfMonth()), new RefinedMonthView.Listener() { // from class: kr.co.pocketledger.InstantDatePicker.1
            @Override // kr.co.pocketledger.RefinedMonthView.Listener
            public void choose(LocalDate localDate) {
                datePicker2.updateDate(localDate.getYear(), localDate.getMonthValue() - 1, localDate.getDayOfMonth());
                if (InstantDatePicker.this.isShowing()) {
                    InstantDatePicker.this.dayListener.onDateChanged(datePicker2, localDate.getYear(), localDate.getMonthValue() - 1, localDate.getDayOfMonth());
                }
            }

            @Override // kr.co.pocketledger.RefinedMonthView.Listener
            public void resized(int i) {
                ViewGroup.LayoutParams layoutParams4 = viewGroup2.getLayoutParams();
                if (layoutParams4 != null) {
                    layoutParams4.height = i;
                    viewGroup2.setMinimumHeight(0);
                    viewGroup2.setLayoutParams(layoutParams4);
                }
            }
        });
        this.monthView = refinedMonthView;
        refinedMonthView.setId(id);
        viewGroup2.addView(this.monthView, indexOfChild2, layoutParams3);
        if (viewGroup2 instanceof ViewAnimator) {
            ((ViewAnimator) viewGroup2).setDisplayedChild(0);
        }
    }

    private void roundWindow() {
        int identifier = getContext().getResources().getIdentifier("parentPanel", "id", "android");
        View findViewById = identifier == 0 ? null : getWindow().getDecorView().findViewById(identifier);
        if (findViewById == null || !(findViewById.getParent() instanceof ViewGroup)) {
            return;
        }
        float f = getContext().getResources().getDisplayMetrics().density * 6.0f;
        TypedValue typedValue = new TypedValue();
        getContext().getTheme().resolveAttribute(android.R.attr.colorBackgroundFloating, typedValue, true);
        int i = (typedValue.type < 28 || typedValue.type > 31) ? new UiPalette(getContext()).surface : typedValue.data;
        Rect rect = new Rect();
        Drawable background = getWindow().getDecorView().getBackground();
        if (background != null) {
            background.getPadding(rect);
        }
        GradientDrawable gradientDrawable = new GradientDrawable();
        gradientDrawable.setColor(i);
        gradientDrawable.setCornerRadius(f);
        getWindow().setBackgroundDrawable(new InsetDrawable((Drawable) gradientDrawable, rect.left, rect.top, rect.right, rect.bottom));
        ViewGroup viewGroup = (ViewGroup) findViewById.getParent();
        int indexOfChild = viewGroup.indexOfChild(findViewById);
        ViewGroup.LayoutParams layoutParams = findViewById.getLayoutParams();
        viewGroup.removeView(findViewById);
        RoundedPanel roundedPanel = new RoundedPanel(getContext(), f, i);
        roundedPanel.setTag("date_picker_rounded_panel");
        roundedPanel.addView(findViewById, new FrameLayout.LayoutParams(-1, -2));
        viewGroup.addView(roundedPanel, indexOfChild, layoutParams);
    }

    private void updateHeader(LocalDate localDate) {
        TextView textView = this.compactYear;
        if (textView == null) {
            return;
        }
        textView.setText(localDate.format(DateTimeFormatter.ofPattern("yyyy년", Locale.KOREAN)));
        this.compactDate.setText(localDate.format(DateTimeFormatter.ofPattern("M월 d일 (EEE)", Locale.KOREAN)));
    }

    private boolean yearPickerVisible() {
        View platformView = platformView("date_picker_year_picker");
        return platformView != null && platformView.isShown();
    }

    void browse(YearMonth yearMonth) {
        this.browsing = true;
        try {
            DatePicker datePicker = getDatePicker();
            datePicker.updateDate(yearMonth.getYear(), yearMonth.getMonthValue() - 1, Math.min(datePicker.getDayOfMonth(), yearMonth.lengthOfMonth()));
        } finally {
            this.browsing = false;
        }
    }

    @Override // android.app.AlertDialog, android.app.Dialog
    protected void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        getButton(-1).setVisibility(8);
        getButton(-2).setText("취소");
        getDatePicker().setContentDescription("날짜 달력");
        ViewGroup.LayoutParams layoutParams = getDatePicker().getLayoutParams();
        layoutParams.width = -1;
        getDatePicker().setLayoutParams(layoutParams);
        refineCalendar();
        alignCalendar();
        roundWindow();
    }

    @Override // android.app.Dialog
    protected void onStart() {
        super.onStart();
        getWindow().setLayout(Math.min(getContext().getResources().getDisplayMetrics().widthPixels, Math.round(getContext().getResources().getDisplayMetrics().density * 384.0f)), -2);
        this.ready = true;
    }
}
