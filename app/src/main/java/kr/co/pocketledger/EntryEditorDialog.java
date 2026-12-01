package kr.co.pocketledger;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.DialogInterface;
import android.content.res.ColorStateList;
import android.database.SQLException;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputFilter;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.inputmethod.InputMethodManager;
import android.widget.AdapterView;
import android.widget.AutoCompleteTextView;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.DatePicker;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.TimePicker;
import android.widget.Toast;
import android.widget.ToggleButton;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import kr.co.pocketledger.AssetManager;
import kr.co.pocketledger.BulkEntryStore;
import kr.co.pocketledger.CategoryManager;
import kr.co.pocketledger.EntryEditorDialog;
import kr.co.pocketledger.EntryOriginalStore;
import kr.co.pocketledger.FavoriteStore;
import kr.co.pocketledger.InstallmentStore;
import kr.co.pocketledger.NotificationInboxStore;

/* loaded from: classes.dex */
final class EntryEditorDialog extends AlertDialog {
    private final int BG;
    private final int BLUE;
    private final int INK;
    private final int LINE;
    private final int MUTED;
    private final int RED;
    private String account;
    private final Button accountButton;
    private final TextView accountLabel;
    private final FrameLayout accountPair;
    private final View accountRow;
    private View activeField;
    private final Activity activity;
    private final EditText amount;
    private final ToggleButton autoDebit;
    private boolean automaticAccount;
    private boolean blankFavoriteAmount;
    private final Button cancelButton;
    private String category;
    private final Button categoryButton;
    private final View categoryRow;
    private final UiPalette colors;
    private final EditText content;
    private final ContentFields contentFields;
    private final TextView contentLabel;
    private final View contentRow;
    private final Button continueButton;
    private LocalDate date;
    private final Button dateButton;
    private final LedgerDb db;
    private String destination;
    private final LinearLayout detailActions;
    private final Button detailFavorite;
    private final LinearLayout entryActions;
    private long entryId;
    private String entryTime;
    private final ImageButton favoriteButton;
    private boolean favoriteDraft;
    private List<FavoriteStore.Item> favoriteItems;
    private final EditText fee;
    private final Button feeButton;
    private boolean feeExpanded;
    private final View feeRow;
    private final Map<View, View> fieldRules;
    private final LinearLayout form;
    private final Host host;
    private Button installmentButton;
    private InstallmentStore.Info installmentInfo;
    private int installmentMonths;
    private TextView installmentSummary;
    private View installmentSummaryRow;
    private String legacyTags;
    private final EditText memo;
    private final View memoRow;
    private String notificationFingerprint;
    private long notificationId;
    private final OriginalAttachmentView originalView;
    private final BottomPanel panel;
    private final EditText party;
    private final TextView partyLabel;
    private final View partyRow;
    private EditText pendingKeyboard;
    private EntryOriginalStore.Source pendingOriginal;
    private final Button photoButton;
    private String photoUri;
    private String previewUri;
    private final FrameLayout receiptContainer;
    private final ImageView receiptPreview;
    private final EditText remark;
    private final View remarkDivider;
    private final TextView remarkLabel;
    private RepeatingBackspace repeatingBackspace;
    private final FrameLayout root;
    private final Button saveButton;
    private final EditorScroll scroll;
    private final View separator;
    private final Button swapButton;
    private boolean switchingMoneyFocus;
    private boolean syncingAutoDebit;
    private Button timeButton;
    private final TextView title;
    private final Button toButton;
    private final View toRow;
    private final LinearLayout toolbar;
    private int type;
    private final LinearLayout types;
    private boolean viewing;

    private final class BottomPanel extends LinearLayout {
        boolean categoryMode;

        BottomPanel() {
            super(EntryEditorDialog.this.activity);
            setOrientation(1);
        }

        @Override // android.widget.LinearLayout, android.view.View
        protected void onMeasure(int i, int i2) {
            int round;
            int max = Math.max(0, View.MeasureSpec.getSize(i2) - EntryEditorDialog.this.toolbar.getMeasuredHeight());
            int size = View.MeasureSpec.getSize(i);
            if (this.categoryMode) {
                round = Math.round(max * 0.53f);
            } else {
                round = Math.round(size * 0.625f) + EntryEditorDialog.this.dp(40);
            }
            super.onMeasure(i, View.MeasureSpec.makeMeasureSpec(Math.min(round, Math.max(EntryEditorDialog.this.dp(80), max - EntryEditorDialog.this.dp(140))), 1073741824));
        }
    }

    private final class ContentFields extends LinearLayout {
        ContentFields() {
            super(EntryEditorDialog.this.activity);
            setGravity(16);
            setBaselineAligned(false);
        }

        @Override // android.widget.LinearLayout, android.view.View
        protected void onMeasure(int i, int i2) {
            if (EntryEditorDialog.this.remark.getVisibility() == 0) {
                ((LinearLayout.LayoutParams) EntryEditorDialog.this.remark.getLayoutParams()).width = EntryEditorDialog.this.targetInputWidth();
            }
            super.onMeasure(i, i2);
        }
    }

    private final class DetailButton extends Button {
        DetailButton() {
            super(EntryEditorDialog.this.activity);
        }

        @Override // android.widget.TextView, android.view.View
        protected void onMeasure(int i, int i2) {
            super.onMeasure(i, i2);
            Drawable drawable = getCompoundDrawables()[0];
            if (drawable == null) {
                return;
            }
            int max = Math.max(EntryEditorDialog.this.dp(8), (getMeasuredWidth() - ((Math.round(getPaint().measureText(getText().toString())) + drawable.getBounds().width()) + getCompoundDrawablePadding())) / 2);
            if (getPaddingLeft() == max && getPaddingRight() == max) {
                return;
            }
            setPadding(max, 0, max, 0);
            super.onMeasure(i, i2);
        }
    }

    private final class EditorScroll extends ScrollView {
        private int lastHeight;
        private int lastWidth;
        private View pendingReveal;
        private final Rect save;
        private final Rect target;

        EditorScroll() {
            super(EntryEditorDialog.this.activity);
            this.target = new Rect();
            this.save = new Rect();
            setContentDescription("내역 입력 폼");
        }

        @Override // android.widget.ScrollView, android.widget.FrameLayout, android.view.ViewGroup, android.view.View
        protected void onLayout(boolean z, int i, int i2, int i3, int i4) {
            super.onLayout(z, i, i2, i3, i4);
            boolean z2 = (this.lastWidth == getWidth() && this.lastHeight == getHeight()) ? false : true;
            this.lastWidth = getWidth();
            this.lastHeight = getHeight();
            View view = this.pendingReveal;
            if (view == null) {
                view = z2 ? EntryEditorDialog.this.activeField : null;
            }
            this.pendingReveal = null;
            if (view == null || !view.isShown() || getHeight() == 0) {
                return;
            }
            view.getDrawingRect(this.target);
            EntryEditorDialog.this.form.offsetDescendantRectToMyCoords(view, this.target);
            int height = getHeight();
            int scrollY = getScrollY();
            int max = Math.max(0, this.target.top - EntryEditorDialog.this.dp(8));
            int dp = this.target.bottom + EntryEditorDialog.this.dp(8);
            EntryEditorDialog.this.saveButton.getDrawingRect(this.save);
            EntryEditorDialog.this.form.offsetDescendantRectToMyCoords(EntryEditorDialog.this.saveButton, this.save);
            if (view != EntryEditorDialog.this.amount && view != EntryEditorDialog.this.fee && (this.save.bottom + EntryEditorDialog.this.dp(8)) - max <= height) {
                dp = EntryEditorDialog.this.dp(8) + this.save.bottom;
            }
            if (dp > scrollY + height) {
                scrollY = dp - height;
            }
            if (max >= scrollY) {
                max = scrollY;
            }
            scrollTo(0, Math.max(0, max));
        }

        void reveal(View view) {
            this.pendingReveal = view;
            requestLayout();
        }
    }

    interface Host {
        void photo();

        void saved(LocalDate localDate);

        default void saved(LocalDate localDate, long j) {
            saved(localDate);
        }

        void voice();
    }

    EntryEditorDialog(final Activity activity, LedgerDb ledgerDb, final Entry entry, LocalDate localDate, final Host host) {
        super(activity, TransactionColors.entryTheme(activity, entry == null ? 0 : entry.transfer ? 2 : entry.income ? 1 : 0));
        this.notificationFingerprint = "";
        this.category = "";
        this.account = "";
        this.destination = "";
        this.photoUri = "";
        this.fieldRules = new IdentityHashMap();
        this.favoriteItems = Collections.emptyList();
        this.entryTime = "";
        this.legacyTags = "";
        this.previewUri = "";
        this.installmentMonths = 1;
        this.activity = activity;
        this.db = ledgerDb;
        this.host = host;
        UiPalette uiPalette2 = new UiPalette(activity);
        this.colors = uiPalette2;
        int i52 = uiPalette2.surface;
        this.BG = i52;
        int i62 = uiPalette2.ink;
        this.INK = i62;
        int i72 = uiPalette2.muted;
        this.MUTED = i72;
        int i82 = uiPalette2.line;
        this.LINE = i82;
        this.RED = uiPalette2.red;
        this.BLUE = uiPalette2.blue;
        this.entryId = entry == null ? 0L : entry.id;
        this.viewing = entry != null;
        this.type = entry == null ? 0 : entry.transfer ? 2 : entry.income ? 1 : 0;
        this.date = entry == null ? localDate : entry.date;
        this.installmentInfo = entry == null ? null : new InstallmentStore(ledgerDb).info(entry.id);
        this.automaticAccount = entry == null;
        if (entry != null) {
            this.entryTime = entry.time;
            this.category = entry.category;
            this.account = entry.account;
            this.destination = entry.toAccount;
            this.photoUri = entry.photoUri;
            this.legacyTags = entry.tags;
        }
        FrameLayout frameLayout42 = new FrameLayout(activity);
        this.root = frameLayout42;
        frameLayout42.setBackgroundColor(uiPalette2.background);
        frameLayout42.setFocusableInTouchMode(true);
        frameLayout42.setOnApplyWindowInsetsListener(new BulkEntrySelection$$ExternalSyntheticLambda18());
        LinearLayout col42 = col();
        frameLayout42.addView(col42, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout row82 = row();
        this.toolbar = row82;
        row82.setPadding(dp(8), 0, dp(8), 0);
        row82.addView(icon(R.drawable.ic_key_close, "입력 닫기", new Runnable() { // from class: kr.co.pocketledger.EntryEditorDialog$$ExternalSyntheticLambda12
            @Override // java.lang.Runnable
            public final void run() {
                EntryEditorDialog.this.dismiss();
            }
        }), new LinearLayout.LayoutParams(dp(40), dp(44)));
        String str222 = "";
        TextView text72 = text(str222, 17, i62);
        text72.setTypeface(null, 1);
        text72.setPadding(dp(4), 0, 0, 0);
        this.title = text72;
        weighted(row82, text72);
        row82.addView(icon(R.drawable.ic_favorite, "즐겨찾기 목록", new Runnable() { // from class: kr.co.pocketledger.EntryEditorDialog$$ExternalSyntheticLambda20
            @Override // java.lang.Runnable
            public final void run() {
                EntryEditorDialog.this.showFavorites();
            }
        }), new LinearLayout.LayoutParams(dp(48), dp(44)));
        int i922 = R.drawable.ic_mic;
        Objects.requireNonNull(host);
        row82.addView(icon(i922, "음성 입력", new Runnable() { // from class: kr.co.pocketledger.EntryEditorDialog$$ExternalSyntheticLambda22
            @Override // java.lang.Runnable
            public final void run() {
                host.voice();
            }
        }), new LinearLayout.LayoutParams(dp(40), dp(44)));
        col42.addView(row82);
        LinearLayout row222 = row();
        this.types = row222;
        row222.setPadding(dp(4), dp(4), dp(4), dp(4));
        row222.setBackground(cardBackground(i52, 18, 18));
        EditorScroll editorScroll22 = new EditorScroll();
        this.scroll = editorScroll22;
        editorScroll22.setFillViewport(false);
        LinearLayout col222 = col();
        this.form = col222;
        col222.setPadding(dp(16), 0, dp(16), dp(16));
        col222.setClipChildren(false);
        col222.setClipToPadding(false);
        editorScroll22.setClipChildren(true);
        editorScroll22.setClipToPadding(true);
        editorScroll22.setSmoothScrollingEnabled(false);
        editorScroll22.addView(col222);
        col42.addView(editorScroll22, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        LinearLayout.LayoutParams layoutParams112 = new LinearLayout.LayoutParams(-1, dp(46));
        layoutParams112.setMargins(0, dp(4), 0, dp(10));
        col222.addView(row222, layoutParams112);
        Button button112 = button(str222, new Runnable() { // from class: kr.co.pocketledger.EntryEditorDialog$$ExternalSyntheticLambda23
            @Override // java.lang.Runnable
            public final void run() {
                EntryEditorDialog.this.pickDate();
            }
        });
        this.dateButton = button112;
        refreshDate();
        LinearLayout row322 = row();
        row322.setBaselineAligned(false);
        button112.setPadding(dp(10), 0, dp(4), 0);
        row322.addView(button112, new LinearLayout.LayoutParams(-2, -1));
        Button button222 = button(str222, new Runnable() { // from class: kr.co.pocketledger.EntryEditorDialog$$ExternalSyntheticLambda24
            @Override // java.lang.Runnable
            public final void run() {
                EntryEditorDialog.this.pickTime();
            }
        });
        this.timeButton = button222;
        button222.setContentDescription("시간 선택");
        this.timeButton.setGravity(8388627);
        this.timeButton.setPadding(dp(4), 0, dp(4), 0);
        this.timeButton.setTextSize(14.0f);
        this.timeButton.setSingleLine(true);
        this.timeButton.setAutoSizeTextTypeUniformWithConfiguration(11, 14, 1, 2);
        row322.addView(this.timeButton, new LinearLayout.LayoutParams(dp(70), -1));
        field("일시", row322);
        Button button322 = button("할부", new Runnable() { // from class: kr.co.pocketledger.EntryEditorDialog$$ExternalSyntheticLambda25
            @Override // java.lang.Runnable
            public final void run() {
                EntryEditorDialog.this.installments();
            }
        });
        this.installmentButton = button322;
        button322.setContentDescription("할부 설정");
        compactPaymentButton(this.installmentButton);
        EditText edit72 = edit("금액 (원)", 12, true);
        this.amount = edit72;
        edit72.setHint("0원");
        edit72.setInputType(2);
        MoneyInput.attach(edit72, false, true);
        edit72.setShowSoftInputOnFocus(false);
        edit72.setCursorVisible(false);
        edit72.setOnClickListener(new View.OnClickListener() { // from class: kr.co.pocketledger.EntryEditorDialog$$ExternalSyntheticLambda26
            @Override // android.view.View.OnClickListener
            public final void onClick(View view42) {
                EntryEditorDialog.this.lambda$new$0(view42);
            }
        });
        edit72.setOnFocusChangeListener(new View.OnFocusChangeListener() { // from class: kr.co.pocketledger.EntryEditorDialog$$ExternalSyntheticLambda27
            @Override // android.view.View.OnFocusChangeListener
            public final void onFocusChange(View view42, boolean z) {
                EntryEditorDialog.this.lambda$new$1(view42, z);
            }
        });
        LinearLayout row422 = row();
        row422.addView(edit72, new LinearLayout.LayoutParams(0, -1, 1.0f));
        row422.addView(this.installmentButton, paymentButtonLayout(false));
        ToggleButton toggleButton22 = new ToggleButton(getContext());
        this.autoDebit = toggleButton22;
        compactPaymentButton(toggleButton22);
        toggleButton22.setFocusable(false);
        row422.addView(toggleButton22, paymentButtonLayout(true));
        Button button422 = button("수수료", new Runnable() { // from class: kr.co.pocketledger.EntryEditorDialog$$ExternalSyntheticLambda28
            @Override // java.lang.Runnable
            public final void run() {
                EntryEditorDialog.this.openFee();
            }
        });
        this.feeButton = button422;
        button422.setContentDescription("수수료 입력");
        compactPaymentButton(button422);
        row422.addView(button422, paymentButtonLayout(true));
        View amountField = field("금액", row422);
        edit72.setTextSize(20.0f);
        edit72.setTypeface(null, 1);
        for (int k = 0; k < ((LinearLayout) amountField).getChildCount(); k++) {
            ((LinearLayout) amountField).getChildAt(k).getLayoutParams().height = dp(58);
        }
        TextView text222 = text(str222, 11, i72);
        this.installmentSummary = text222;
        text222.setGravity(8388629);
        this.installmentSummary.setMaxLines(2);
        this.installmentSummary.setPadding(dp(68), 0, dp(8), 0);
        this.installmentSummary.setContentDescription("할부 금액 안내");
        View view42 = this.installmentSummary;
        this.installmentSummaryRow = view42;
        col222.addView(view42, new LinearLayout.LayoutParams(-1, dp(32)));
        Button button522 = button(str222, new Runnable() { // from class: kr.co.pocketledger.EntryEditorDialog$$ExternalSyntheticLambda1
            @Override // java.lang.Runnable
            public final void run() {
                EntryEditorDialog.this.categoryPanel();
            }
        });
        this.categoryButton = button522;
        button522.setContentDescription("분류 선택");
        button522.setGravity(8388627);
        this.categoryRow = field("분류", button522);
        Button button622 = button(str222, new Runnable() { // from class: kr.co.pocketledger.EntryEditorDialog$$ExternalSyntheticLambda2
            @Override // java.lang.Runnable
            public final void run() {
                EntryEditorDialog.this.lambda$new$2();
            }
        });
        this.accountButton = button622;
        button622.setContentDescription("자산 선택");
        button622.setGravity(8388627);
        TextView text322 = text("자산", 14, i72);
        this.accountLabel = text322;
        View field32 = field(text322, button622);
        this.accountRow = field32;
        Button button722 = button(str222, new Runnable() { // from class: kr.co.pocketledger.EntryEditorDialog$$ExternalSyntheticLambda3
            @Override // java.lang.Runnable
            public final void run() {
                EntryEditorDialog.this.lambda$new$3();
            }
        });
        this.toButton = button722;
        button722.setContentDescription("입금 자산 선택");
        button722.setGravity(8388627);
        View field222 = field("입금", button722);
        this.toRow = field222;
        int indexOfChild22 = col222.indexOfChild(field32);
        col222.removeView(field32);
        col222.removeView(field222);
        FrameLayout frameLayout222 = new FrameLayout(activity);
        this.accountPair = frameLayout222;
        LinearLayout col322 = col();
        col322.addView(field32);
        col322.addView(field222);
        frameLayout222.addView(col322, new FrameLayout.LayoutParams(-1, -2));
        Button icon32 = icon(R.drawable.ic_swap_accounts, "출금 입금 자산 교환", new Runnable() { // from class: kr.co.pocketledger.EntryEditorDialog$$ExternalSyntheticLambda4
            @Override // java.lang.Runnable
            public final void run() {
                EntryEditorDialog.this.swapAccounts();
            }
        });
        this.swapButton = icon32;
        icon32.setPadding(dp(3), 0, dp(3), 0);
        icon32.setMinHeight(0);
        icon32.setMinimumHeight(0);
        icon32.setBackgroundColor(i52);
        frameLayout222.addView(icon32, new FrameLayout.LayoutParams(dp(28), dp(32), 8388629));
        col222.addView(frameLayout222, indexOfChild22, new LinearLayout.LayoutParams(-1, -2));
        EditText edit222 = edit("이체 수수료", 12, true);
        this.fee = edit222;
        edit222.setInputType(2);
        MoneyInput.attach(edit222, false, true);
        edit222.setShowSoftInputOnFocus(false);
        edit222.setCursorVisible(false);
        edit222.setOnClickListener(new View.OnClickListener() { // from class: kr.co.pocketledger.EntryEditorDialog$$ExternalSyntheticLambda5
            @Override // android.view.View.OnClickListener
            public final void onClick(View view222) {
                EntryEditorDialog.this.lambda$new$4(view222);
            }
        });
        edit222.setOnFocusChangeListener(new View.OnFocusChangeListener() { // from class: kr.co.pocketledger.EntryEditorDialog$$ExternalSyntheticLambda6
            @Override // android.view.View.OnFocusChangeListener
            public final void onFocusChange(View view222, boolean z) {
                EntryEditorDialog.this.lambda$new$5(view222, z);
            }
        });
        this.feeRow = field("수수료", edit222);
        EditText edit322 = edit("지출처", 80, true);
        this.party = edit322;
        TextView text422 = text("지출처", 14, i72);
        this.partyLabel = text422;
        this.partyRow = field(text422, edit322);
        EditText edit422 = edit("내용·메모 (선택)", 200, true);
        this.content = edit422;
        TextView text522 = text("내용", 14, i72);
        this.contentLabel = text522;
        EditText edit522 = edit("대상", 80, true);
        this.remark = edit522;
        TextView text622 = text("대상", 14, i72);
        this.remarkLabel = text622;
        text622.setIncludeFontPadding(false);
        text622.setGravity(16);
        text622.setPadding(0, 0, dp(6), 0);
        ContentFields contentFields22 = new ContentFields();
        this.contentFields = contentFields22;
        contentFields22.addView(edit422, new LinearLayout.LayoutParams(0, -1, 1.0f));
        View view222 = new View(activity);
        this.remarkDivider = view222;
        view222.setBackgroundColor(i82);
        LinearLayout.LayoutParams layoutParams222 = new LinearLayout.LayoutParams(dp(1), dp(20));
        layoutParams222.setMargins(dp(6), 0, dp(6), 0);
        contentFields22.addView(view222, layoutParams222);
        contentFields22.addView(text622, new LinearLayout.LayoutParams(-2, -1));
        contentFields22.addView(edit522, new LinearLayout.LayoutParams(targetInputWidth(), -1));
        this.contentRow = field(text522, contentFields22);
        View view322 = new View(activity);
        this.separator = view322;
        view322.setBackgroundColor(0);
        LinearLayout.LayoutParams layoutParams322 = new LinearLayout.LayoutParams(-1, dp(10));
        layoutParams322.setMargins(0, 0, 0, 0);
        col222.addView(view322, layoutParams322);
        EditText edit622 = edit("상세 메모", 2000, true);
        this.memo = edit622;
        LinearLayout row522 = row();
        row522.addView(edit622, new LinearLayout.LayoutParams(0, dp(44), 1.0f));
        Button icon222 = icon(R.drawable.ic_camera, "영수증 첨부", new Runnable() { // from class: kr.co.pocketledger.EntryEditorDialog$$ExternalSyntheticLambda7
            @Override // java.lang.Runnable
            public final void run() {
                EntryEditorDialog.this.photoOptions();
            }
        });
        this.photoButton = icon222;
        row522.addView(icon222, new LinearLayout.LayoutParams(dp(44), dp(44)));
        this.memoRow = field("메모", row522);
        ImageView imageView22 = new ImageView(activity);
        this.receiptPreview = imageView22;
        imageView22.setContentDescription("영수증 미리보기");
        imageView22.setScaleType(ImageView.ScaleType.CENTER_CROP);
        imageView22.setCropToPadding(true);
        imageView22.setBackgroundColor(uiPalette2.panel);
        imageView22.setClipToOutline(true);
        imageView22.setBackground(outline(uiPalette2.panel, i82));
        imageView22.setFocusable(true);
        imageView22.setOnClickListener(new View.OnClickListener() { // from class: kr.co.pocketledger.EntryEditorDialog$$ExternalSyntheticLambda8
            @Override // android.view.View.OnClickListener
            public final void onClick(View view422) {
                EntryEditorDialog.this.lambda$new$6(view422);
            }
        });
        LinearLayout.LayoutParams layoutParams422 = new LinearLayout.LayoutParams(-1, dp(144));
        layoutParams422.topMargin = dp(12);
        FrameLayout frameLayout322 = new FrameLayout(activity);
        this.receiptContainer = frameLayout322;
        frameLayout322.setClipChildren(true);
        frameLayout322.setBackground(outline(uiPalette2.panel, i82));
        frameLayout322.setClipToOutline(true);
        frameLayout322.addView(imageView22, new FrameLayout.LayoutParams(-1, -1));
        col222.addView(frameLayout322, layoutParams422);
        OriginalAttachmentView originalAttachmentView22 = new OriginalAttachmentView(activity, new Runnable() { // from class: kr.co.pocketledger.EntryEditorDialog$$ExternalSyntheticLambda9
            @Override // java.lang.Runnable
            public final void run() {
                EntryEditorDialog.this.lambda$new$7();
            }
        });
        this.originalView = originalAttachmentView22;
        LinearLayout.LayoutParams layoutParams522 = new LinearLayout.LayoutParams(-1, -2);
        layoutParams522.topMargin = dp(16);
        col222.addView(originalAttachmentView22, layoutParams522);
        LinearLayout row622 = row();
        this.entryActions = row622;
        Button button822 = button("저장하기", new Runnable() { // from class: kr.co.pocketledger.EntryEditorDialog$$ExternalSyntheticLambda11
            @Override // java.lang.Runnable
            public final void run() {
                EntryEditorDialog.this.lambda$new$8();
            }
        });
        this.saveButton = button822;
        button822.setTextColor(-1);
        button822.setTextSize(15.0f);
        Button button922 = button("계속", new Runnable() { // from class: kr.co.pocketledger.EntryEditorDialog$$ExternalSyntheticLambda13
            @Override // java.lang.Runnable
            public final void run() {
                EntryEditorDialog.this.lambda$new$9();
            }
        });
        this.continueButton = button922;
        button922.setTextSize(15.0f);
        LinearLayout.LayoutParams layoutParams622 = new LinearLayout.LayoutParams(0, dp(52), 3.0f);
        layoutParams622.setMargins(0, 0, dp(8), 0);
        button822.setTypeface(null, 1);
        row622.addView(button822, layoutParams622);
        row622.addView(button922, new LinearLayout.LayoutParams(0, dp(52), 1.0f));
        ImageButton imageButton22 = new ImageButton(activity);
        this.favoriteButton = imageButton22;
        imageButton22.setStateListAnimator(null);
        imageButton22.setBackground(cardBackground(i52, 16, 16));
        imageButton22.setPadding(dp(13), dp(13), dp(13), dp(13));
        imageButton22.setOnClickListener(new View.OnClickListener() { // from class: kr.co.pocketledger.EntryEditorDialog$$ExternalSyntheticLambda14
            @Override // android.view.View.OnClickListener
            public final void onClick(View view422) {
                EntryEditorDialog.this.lambda$new$10(view422);
            }
        });
        LinearLayout.LayoutParams layoutParams722 = new LinearLayout.LayoutParams(dp(52), dp(52));
        layoutParams722.leftMargin = dp(8);
        row622.addView(imageButton22, layoutParams722);
        this.favoriteItems = new FavoriteStore(ledgerDb).all();
        TextWatcher textWatcher22 = new TextWatcher() { // from class: kr.co.pocketledger.EntryEditorDialog.1
            @Override // android.text.TextWatcher
            public void afterTextChanged(Editable editable) {
                EntryEditorDialog.this.updateFavoriteStar();
                EntryEditorDialog.this.refreshInstallment();
                EntryEditorDialog.this.updateFeeRow();
            }

            @Override // android.text.TextWatcher
            public void beforeTextChanged(CharSequence charSequence, int i10, int i11, int i12) {
            }

            @Override // android.text.TextWatcher
            public void onTextChanged(CharSequence charSequence, int i10, int i11, int i12) {
            }
        };
        EditText[] editTextArr22 = {edit72, edit322, edit422, edit622, edit222, edit522};
        for (EditText editText : editTextArr22) {
            editText.addTextChangedListener(textWatcher22);
        }
        LinearLayout.LayoutParams layoutParams822 = new LinearLayout.LayoutParams(-1, dp(44));
        layoutParams822.setMargins(0, dp(32), 0, 0);
        this.form.addView(row622, layoutParams822);
        LinearLayout row722 = row();
        this.detailActions = row722;
        row722.setContentDescription("기존 내역 작업");
        Button detailAction42 = detailAction("삭제", R.drawable.ic_delete, new Runnable() { // from class: kr.co.pocketledger.EntryEditorDialog$$ExternalSyntheticLambda15
            @Override // java.lang.Runnable
            public final void run() {
                EntryEditorDialog.this.deleteEntry();
            }
        });
        Button detailAction222 = detailAction("복사", R.drawable.ic_copy, new Runnable() { // from class: kr.co.pocketledger.EntryEditorDialog$$ExternalSyntheticLambda16
            @Override // java.lang.Runnable
            public final void run() {
                EntryEditorDialog.this.copyEntry();
            }
        });
        Button detailAction322 = detailAction("자주사용", R.drawable.ic_star_outline, new Runnable() { // from class: kr.co.pocketledger.EntryEditorDialog$$ExternalSyntheticLambda17
            @Override // java.lang.Runnable
            public final void run() {
                EntryEditorDialog.this.toggleFavorite();
            }
        });
        this.detailFavorite = detailAction322;
        Button[] buttonArr22 = {detailAction42, detailAction222, detailAction322};
        for (Button button : buttonArr22) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(44), 1.0f);
            if (this.detailActions.getChildCount() > 0) {
                lp.leftMargin = dp(8);
            }
            this.detailActions.addView(button, lp);
        }
        LinearLayout.LayoutParams layoutParams1022 = new LinearLayout.LayoutParams(-1, dp(44));
        layoutParams1022.topMargin = dp(32);
        this.form.addView(this.detailActions, layoutParams1022);
        this.cancelButton = button("취소", new Runnable() { // from class: kr.co.pocketledger.EntryEditorDialog$$ExternalSyntheticLambda12
            @Override // java.lang.Runnable
            public final void run() {
                EntryEditorDialog.this.dismiss();
            }
        });
        if (entry != null) {
            setAutoDebit(entry.autoDebit);
            this.remark.setText(entry.remark);
            this.amount.setText(String.format(Locale.US, "%d", Long.valueOf(entry.amount)));
            this.party.setText(entry.counterparty);
            this.content.setText(entry.note);
            this.memo.setText(entry.memo);
            this.fee.setText(entry.fee == 0 ? "" : Long.toString(entry.fee));
        } else {
            this.account = defaultAccount();
        }
        BottomPanel bottomPanel22 = new BottomPanel();
        this.panel = bottomPanel22;
        bottomPanel22.setContentDescription("입력 하단 패널");
        bottomPanel22.setClickable(true);
        bottomPanel22.setVisibility(8);
        col42.addView(bottomPanel22, new LinearLayout.LayoutParams(-1, -2));
        bindEditorActions();
        this.autoDebit.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() { // from class: kr.co.pocketledger.EntryEditorDialog$$ExternalSyntheticLambda18
            @Override // android.widget.CompoundButton.OnCheckedChangeListener
            public final void onCheckedChanged(CompoundButton compoundButton, boolean z) {
                EntryEditorDialog.this.lambda$new$11(compoundButton, z);
            }
        });
        setOnShowListener(new DialogInterface.OnShowListener() { // from class: kr.co.pocketledger.EntryEditorDialog$$ExternalSyntheticLambda19
            @Override // android.content.DialogInterface.OnShowListener
            public final void onShow(DialogInterface dialogInterface) {
                EntryEditorDialog.this.lambda$new$12(entry, activity, dialogInterface);
            }
        });
        refresh();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public int accent() {
        return TransactionColors.color(this.activity, this.type);
    }

    private void accountPanel(final boolean z) {
        View view;
        LinearLayout.LayoutParams layoutParams;
        beginEditing();
        setActive(z ? this.toButton : this.accountButton);
        LinearLayout panelBody = panelBody("자산", new Runnable() { // from class: kr.co.pocketledger.EntryEditorDialog$$ExternalSyntheticLambda48
            @Override // java.lang.Runnable
            public final void run() {
                EntryEditorDialog.this.lambda$accountPanel$41(z);
            }
        }, true);
        final boolean z2 = this.activity.getPreferences(0).getBoolean("assetGroups", false);
        LinearLayout linearLayout = (LinearLayout) this.panel.getChildAt(0);
        Button icon = icon(z2 ? R.drawable.ic_layout_grid : R.drawable.ic_layout_groups, "자산 보기 전환", new Runnable() { // from class: kr.co.pocketledger.EntryEditorDialog$$ExternalSyntheticLambda49
            @Override // java.lang.Runnable
            public final void run() {
                EntryEditorDialog.this.lambda$accountPanel$42(z2, z);
            }
        });
        icon.getCompoundDrawables()[0].setTint(-1);
        linearLayout.addView(icon, 1, new LinearLayout.LayoutParams(dp(44), dp(40)));
        final List<Asset> list = this.db.assets().list(false);
        final Consumer<Asset> consumer = new Consumer() { // from class: kr.co.pocketledger.EntryEditorDialog$$ExternalSyntheticLambda50
            @Override // java.util.function.Consumer
            public final void accept(Object obj) {
                EntryEditorDialog.this.lambda$accountPanel$43(z, (Asset) obj);
            }
        };
        float f = 1.0f;
        if (z2) {
            LinearLayout row = row();
            panelBody.addView(row, new LinearLayout.LayoutParams(-1, -1));
            LinearLayout col = col();
            final LinearLayout col2 = col();
            ScrollView scrollView = new ScrollView(this.activity);
            ScrollView scrollView2 = new ScrollView(this.activity);
            scrollView2.setContentDescription("자산 그룹 목록");
            scrollView.addView(col);
            scrollView2.addView(col2);
            row.addView(scrollView, new LinearLayout.LayoutParams(0, -1, 1.0f));
            View view2 = new View(this.activity);
            view2.setBackgroundColor(this.LINE);
            row.addView(view2, new LinearLayout.LayoutParams(dp(1), -1));
            row.addView(scrollView2, new LinearLayout.LayoutParams(0, -1, 1.0f));
            for (final String str : this.db.assets().groups()) {
                final LinearLayout col3 = col();
                LinearLayout row2 = row();
                TextView text = text(str, 14, this.INK);
                text.setPadding(dp(22), 0, 0, 0);
                row2.addView(text, new LinearLayout.LayoutParams(0, -2, f));
                ImageView imageView = new ImageView(this.activity);
                imageView.setImageResource(R.drawable.ic_chevron_right);
                imageView.setImageTintList(ColorStateList.valueOf(this.INK));
                LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(dp(13), dp(18));
                layoutParams2.setMargins(0, 0, dp(16), 0);
                row2.addView(imageView, layoutParams2);
                col3.addView(row2, new LinearLayout.LayoutParams(-1, dp(48)));
                View view3 = new View(this.activity);
                view3.setBackgroundColor(this.LINE);
                col3.addView(view3, new LinearLayout.LayoutParams(-1, dp(1)));
                col3.setContentDescription("자산 그룹 " + str);
                final LinearLayout linearLayout2 = col;
                col3.setOnClickListener(new View.OnClickListener() { // from class: kr.co.pocketledger.EntryEditorDialog$$ExternalSyntheticLambda51
                    @Override // android.view.View.OnClickListener
                    public final void onClick(View view4) {
                        EntryEditorDialog.this.lambda$accountPanel$44(linearLayout2, col3, col2, list, str, z, consumer, view4);
                    }
                });
                linearLayout2.addView(col3);
                col = linearLayout2;
                f = 1.0f;
            }
        } else {
            panelBody.setBackgroundColor(this.colors.background);
            ScrollView scrollView3 = new ScrollView(this.activity);
            LinearLayout col4 = col();
            scrollView3.addView(col4);
            panelBody.addView(scrollView3, new LinearLayout.LayoutParams(-1, -1));
            for (int i = 0; i < list.size(); i += 4) {
                LinearLayout row3 = row();
                for (int i2 = 0; i2 < 4; i2++) {
                    int i3 = i + i2;
                    if (i3 < list.size()) {
                        view = assetChoice(list.get(i3), z, consumer);
                        layoutParams = new LinearLayout.LayoutParams(0, dp(56), 1.0f);
                    } else {
                        view = new View(this.activity);
                        layoutParams = new LinearLayout.LayoutParams(0, dp(56), 1.0f);
                    }
                    row3.addView(view, layoutParams);
                }
                col4.addView(row3);
            }
        }
        this.scroll.reveal(z ? this.toButton : this.accountButton);
    }

    private void advanceInput(EditText editText) {
        if (editText == this.amount) {
            closePanel();
            if (this.type == 2) {
                accountPanel(false);
                return;
            } else {
                categoryPanel();
                return;
            }
        }
        if (editText == this.fee) {
            closePanel();
            refresh();
            textKeyboard(this.content);
            return;
        }
        EditText editText2 = this.party;
        if (editText == editText2) {
            textKeyboard(this.memo);
            return;
        }
        if (editText == this.remark) {
            textKeyboard(editText2);
            return;
        }
        if (editText == this.content) {
            if (this.type == 2) {
                editText2 = this.memo;
            }
            textKeyboard(editText2);
        } else if (editText == this.memo) {
            hideKeyboard();
            setActive(null);
            this.saveButton.requestFocus();
        }
    }

    private void afterDate() {
        if (AppSettings.value(this.activity, "time", "off").equals("off")) {
            numericPad(this.amount);
        } else {
            this.timeButton.performClick();
        }
    }

    private Button assetChoice(final Asset asset, boolean z, final Consumer<Asset> consumer) {
        Button button = button(asset.name, new Runnable() { // from class: kr.co.pocketledger.EntryEditorDialog$$ExternalSyntheticLambda44
            @Override // java.lang.Runnable
            public final void run() {
                consumer.accept(asset);
            }
        });
        button.setTextSize(14.0f);
        boolean equals = asset.name.equals(z ? this.destination : this.account);
        button.setSelected(equals);
        button.setTextColor(equals ? accent() : this.INK);
        button.setContentDescription((z ? "입금 자산 " : "출금 자산 ") + asset.name);
        GradientDrawable gradientDrawable = new GradientDrawable();
        gradientDrawable.setColor(equals ? selectionColor() : this.BG);
        gradientDrawable.setStroke(1, this.LINE);
        button.setBackground(gradientDrawable);
        return button;
    }

    private void beginEditing() {
        if (this.viewing) {
            this.viewing = false;
            this.root.requestFocus();
            refresh();
        }
    }

    private void bindEditorActions() {
        EditText[] editTextArr = {this.amount, this.fee, this.party, this.content, this.memo, this.remark};
        for (int i = 0; i < 6; i++) {
            final EditText editText = editTextArr[i];
            editText.setImeOptions((editText == this.amount || editText == this.fee) ? 5 : 6);
            editText.setOnEditorActionListener(new TextView.OnEditorActionListener() { // from class: kr.co.pocketledger.EntryEditorDialog$$ExternalSyntheticLambda37
                @Override // android.widget.TextView.OnEditorActionListener
                public final boolean onEditorAction(TextView textView, int i2, KeyEvent keyEvent) {
                    boolean lambda$bindEditorActions$27;
                    lambda$bindEditorActions$27 = EntryEditorDialog.this.lambda$bindEditorActions$27(editText, textView, i2, keyEvent);
                    return lambda$bindEditorActions$27;
                }
            });
            editText.setOnKeyListener(new View.OnKeyListener() { // from class: kr.co.pocketledger.EntryEditorDialog$$ExternalSyntheticLambda38
                @Override // android.view.View.OnKeyListener
                public final boolean onKey(View view, int i2, KeyEvent keyEvent) {
                    boolean lambda$bindEditorActions$28;
                    lambda$bindEditorActions$28 = EntryEditorDialog.this.lambda$bindEditorActions$28(editText, view, i2, keyEvent);
                    return lambda$bindEditorActions$28;
                }
            });
        }
    }

    private Button button(String str, Runnable runnable) {
        return configureButton(new Button(this.activity), str, runnable);
    }

    private void calculator(final EditText editText, boolean z) {
        int i = 0;
        LinearLayout panelBody = panelBody("계산기", null, false);
        final EditText edit = edit("계산식", 120, true);
        edit.setShowSoftInputOnFocus(false);
        edit.setFocusable(false);
        edit.setCursorVisible(false);
        edit.setOnClickListener(null);
        edit.setOnFocusChangeListener(null);
        edit.setText(String.format(Locale.US, "%s%s", MoneyInput.raw(editText.getText()), z ? "−" : ""));
        edit.setSelection(edit.length());
        int i2 = -1;
        panelBody.addView(edit, new LinearLayout.LayoutParams(-1, dp(40)));
        String[][] strArr = {new String[]{"7", "8", "9", "÷"}, new String[]{"4", "5", "6", "×"}, new String[]{"1", "2", "3", "−"}, new String[]{"0", "⌫", "=", "+"}};
        int i3 = 0;
        for (int i4 = 4; i3 < i4; i4 = 4) {
            String[] strArr2 = strArr[i3];
            LinearLayout row = row();
            int length = strArr2.length;
            int i5 = i;
            while (i5 < length) {
                final String str = strArr2[i5];
                Button button = button(str, new Runnable() { // from class: kr.co.pocketledger.EntryEditorDialog$$ExternalSyntheticLambda30
                    @Override // java.lang.Runnable
                    public final void run() {
                        EntryEditorDialog.this.lambda$calculator$36(str, edit, editText);
                    }
                });
                keyFeel(button);
                button.setContentDescription("계산기 키 " + str);
                button.setTextSize(18.0f);
                button.setMinimumHeight(0);
                button.setMinHeight(0);
                GradientDrawable gradientDrawable = new GradientDrawable();
                gradientDrawable.setColor(str.equals("=") ? accent() : this.BG);
                String[][] strArr3 = strArr;
                gradientDrawable.setStroke(1, this.LINE);
                button.setBackground(gradientDrawable);
                if (str.equals("=")) {
                    button.setTextColor(-1);
                }
                int operatorIcon = operatorIcon(str);
                if (operatorIcon != 0) {
                    keyIcon(button, operatorIcon, str.equals("=") ? -1 : this.INK);
                }
                i = 0;
                if (str.equals("⌫")) {
                    repeatBackspace(button, edit, false);
                }
                row.addView(button, new LinearLayout.LayoutParams(0, -1, 1.0f));
                i5++;
                i2 = -1;
                strArr = strArr3;
            }
            String[][] strArr4 = strArr;
            int i6 = i2;
            panelBody.addView(row, new LinearLayout.LayoutParams(i6, i, 1.0f));
            i3++;
            i2 = i6;
            strArr = strArr4;
        }
    }

    private String categoryDisplay() {
        String displayCategory = this.db.displayCategory(this.type == 1, this.category);
        if (!this.viewing) {
            return displayCategory;
        }
        if (this.type != 1 || !this.category.contains(" › ")) {
            return displayCategory.replace(" › ", "/");
        }
        String str = this.category;
        String substring = str.substring(0, str.indexOf(" › "));
        String categoryIcon = this.db.categoryIcon(true, this.category);
        StringBuilder sb = new StringBuilder();
        if (categoryIcon.isEmpty()) {
            categoryIcon = this.db.categoryIcon(true, substring);
        }
        StringBuilder append = sb.append(categoryIcon);
        String str2 = this.category;
        return append.append(str2.substring(str2.lastIndexOf(" › ") + 3)).toString();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void categoryPanel() {
        final EntryEditorDialog entryEditorDialog = this;
        if (entryEditorDialog.type == 2) {
            return;
        }
        entryEditorDialog.beginEditing();
        entryEditorDialog.setActive(entryEditorDialog.categoryButton);
        boolean z = true;
        LinearLayout panelBody = entryEditorDialog.panelBody("분류", new Runnable() { // from class: kr.co.pocketledger.EntryEditorDialog$$ExternalSyntheticLambda60
            @Override // java.lang.Runnable
            public final void run() {
                EntryEditorDialog.this.manageCategories();
            }
        }, true);
        final boolean z2 = entryEditorDialog.type == 1;
        List<String> roots = entryEditorDialog.db.roots(z2);
        if (roots.isEmpty()) {
            panelBody.addView(entryEditorDialog.button("＋ 분류 추가", new Runnable() { // from class: kr.co.pocketledger.EntryEditorDialog$$ExternalSyntheticLambda60
                @Override // java.lang.Runnable
                public final void run() {
                    EntryEditorDialog.this.manageCategories();
                }
            }));
            return;
        }
        LinearLayout row = entryEditorDialog.row();
        int i = -1;
        panelBody.addView(row, new LinearLayout.LayoutParams(-1, -1));
        ScrollView scrollView = new ScrollView(entryEditorDialog.activity);
        ScrollView scrollView2 = new ScrollView(entryEditorDialog.activity);
        scrollView.setVerticalScrollBarEnabled(false);
        scrollView2.setVerticalScrollBarEnabled(false);
        final LinearLayout col = entryEditorDialog.col();
        final LinearLayout col2 = entryEditorDialog.col();
        scrollView2.setContentDescription("소분류 목록");
        scrollView.addView(col);
        scrollView2.addView(col2);
        float f = 1.0f;
        row.addView(scrollView, new LinearLayout.LayoutParams(0, -1, 1.0f));
        View view = new View(entryEditorDialog.activity);
        view.setBackgroundColor(entryEditorDialog.LINE);
        row.addView(view, new LinearLayout.LayoutParams(entryEditorDialog.dp(1), -1));
        row.addView(scrollView2, new LinearLayout.LayoutParams(0, -1, 1.0f));
        final Consumer consumer = new Consumer() { // from class: kr.co.pocketledger.EntryEditorDialog$$ExternalSyntheticLambda61
            @Override // java.util.function.Consumer
            public final void accept(Object obj) {
                EntryEditorDialog.this.lambda$categoryPanel$37((String) obj);
            }
        };
        for (final String str : roots) {
            final LinearLayout col3 = entryEditorDialog.col();
            LinearLayout row2 = entryEditorDialog.row();
            TextView text = entryEditorDialog.text(entryEditorDialog.db.displayCategory(z2, str), 14, entryEditorDialog.INK);
            text.setSingleLine();
            text.setEllipsize(TextUtils.TruncateAt.END);
            text.setPadding(entryEditorDialog.dp(22), 0, 0, 0);
            row2.addView(text, new LinearLayout.LayoutParams(0, i, f));
            text.setGravity(16);
            final boolean z3 = (!entryEditorDialog.activity.getPreferences(0).getBoolean("subcategories", z) || entryEditorDialog.db.children(z2, str).isEmpty()) ? false : z;
            if (z3) {
                ImageView imageView = new ImageView(entryEditorDialog.activity);
                imageView.setImageResource(R.drawable.ic_chevron_right);
                imageView.setImageTintList(ColorStateList.valueOf(entryEditorDialog.INK));
                LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(entryEditorDialog.dp(13), entryEditorDialog.dp(18));
                layoutParams.setMargins(entryEditorDialog.dp(4), 0, entryEditorDialog.dp(16), 0);
                row2.addView(imageView, layoutParams);
            }
            col3.addView(row2, new LinearLayout.LayoutParams(-1, entryEditorDialog.dp(48)));
            View view2 = new View(entryEditorDialog.activity);
            view2.setBackgroundColor(entryEditorDialog.LINE);
            col3.addView(view2, new LinearLayout.LayoutParams(-1, entryEditorDialog.dp(1)));
            col3.setContentDescription("분류 " + str);
            col3.setOnClickListener(new View.OnClickListener() { // from class: kr.co.pocketledger.EntryEditorDialog$$ExternalSyntheticLambda62
                @Override // android.view.View.OnClickListener
                public final void onClick(View view3) {
                    EntryEditorDialog.this.lambda$categoryPanel$39(z3, consumer, str, col, col3, col2, z2, view3);
                }
            });
            col3.setOnLongClickListener(new View.OnLongClickListener() { // from class: kr.co.pocketledger.EntryEditorDialog$$ExternalSyntheticLambda63
                @Override // android.view.View.OnLongClickListener
                public final boolean onLongClick(View view3) {
                    return EntryEditorDialog.lambda$categoryPanel$40(consumer, str, view3);
                }
            });
            col.addView(col3);
            z = true;
            i = -1;
            f = 1.0f;
        }
    }

    private void changeType(int i) {
        if (this.installmentInfo != null && i != 0) {
            toast("할부 내역은 지출로만 사용할 수 있습니다");
            return;
        }
        this.installmentMonths = 1;
        beginEditing();
        this.type = i;
        if (this.automaticAccount) {
            this.account = defaultAccount();
        }
        this.category = "";
        this.feeExpanded = false;
        closePanel();
        refresh();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void closePanel() {
        stopBackspace();
        this.feeExpanded = false;
        updateFeeRow();
        this.form.setPadding(dp(14), 0, dp(14), dp(16));
        this.panel.setVisibility(8);
        setActive(null);
        this.root.requestFocus();
    }

    private LinearLayout col() {
        LinearLayout linearLayout = new LinearLayout(this.activity);
        linearLayout.setOrientation(1);
        return linearLayout;
    }

    private void compactPaymentButton(Button button) {
        button.setAllCaps(false);
        button.setGravity(17);
        button.setSingleLine(true);
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setMinHeight(0);
        button.setMinimumHeight(0);
        button.setPadding(dp(4), 0, dp(4), 0);
        button.setTextSize(12.0f);
        button.setAutoSizeTextTypeUniformWithConfiguration(10, 12, 1, 2);
        button.setBackgroundTintList(null);
        button.setStateListAnimator(null);
    }

    private Button configureButton(Button button, String str, final Runnable runnable) {
        button.setText(str);
        button.setTextColor(this.INK);
        button.setTextSize(14.0f);
        button.setAllCaps(false);
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setMinHeight(dp(44));
        button.setMinimumHeight(dp(44));
        button.setPadding(dp(10), 0, dp(8), 0);
        button.setBackgroundColor(0);
        button.setOnClickListener(new View.OnClickListener() { // from class: kr.co.pocketledger.EntryEditorDialog$$ExternalSyntheticLambda21
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                runnable.run();
            }
        });
        return button;
    }

    private void confirmDelete(final List<Entry> list, String str) {
        new AlertDialog.Builder(this.activity).setTitle(str).setMessage("삭제한 기록은 복원할 수 없습니다.").setNegativeButton("취소", (DialogInterface.OnClickListener) null).setPositiveButton("삭제", new DialogInterface.OnClickListener() { // from class: kr.co.pocketledger.EntryEditorDialog$$ExternalSyntheticLambda52
            @Override // android.content.DialogInterface.OnClickListener
            public final void onClick(DialogInterface dialogInterface, int i) {
                EntryEditorDialog.this.lambda$confirmDelete$16(list, dialogInterface, i);
            }
        }).show();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void copyEntry() {
        this.favoriteDraft = false;
        this.pendingOriginal = null;
        this.originalView.setExpanded(false);
        this.notificationId = 0L;
        this.notificationFingerprint = "";
        hideKeyboard();
        closePanel();
        this.entryId = 0L;
        this.installmentInfo = null;
        this.installmentMonths = 1;
        this.viewing = false;
        refresh();
        this.scroll.scrollTo(0, 0);
        this.root.requestFocus();
        toast("복사한 내역입니다. 저장하기를 누르면 새 내역으로 등록됩니다.");
    }

    private Entry currentEntry() {
        long number = MoneyInput.number(this.amount.getText());
        long number2 = (this.type != 2 || this.fee.getText().toString().trim().isEmpty()) ? 0L : MoneyInput.number(this.fee.getText());
        if (this.type != 2 && this.category.isEmpty()) {
            throw new IllegalArgumentException("분류를 선택해주세요");
        }
        if (this.account.isEmpty() || (this.type == 2 && this.destination.isEmpty())) {
            throw new IllegalArgumentException("자산을 선택해주세요");
        }
        long j = this.entryId;
        int i = this.type;
        boolean z = i == 1;
        String str = i == 2 ? "이체" : this.category;
        String trim = this.content.getText().toString().trim();
        String str2 = str;
        boolean z2 = z;
        LocalDate localDate = this.date;
        boolean z3 = true;
        String str3 = this.account;
        String trim2 = this.type == 2 ? "" : this.party.getText().toString().trim();
        int i2 = this.type;
        if (i2 != 2) {
            z3 = false;
        }
        return new Entry(j, number, z2, str2, trim, localDate, str3, trim2, z3, i2 == 2 ? this.destination : "", number2, this.legacyTags, this.memo.getText().toString().trim(), this.photoUri, this.entryTime, this.autoDebit.isChecked(), this.remark.getText().toString());
    }

    private FavoriteStore.Item currentFavorite() {
        try {
            return FavoriteStore.match(this.favoriteItems, currentEntry());
        } catch (IllegalArgumentException unused) {
            return null;
        }
    }

    private Entry currentStored() {
        for (Entry entry : this.db.all()) {
            if (entry.id == this.entryId) {
                return entry;
            }
        }
        throw new IllegalArgumentException("내역을 찾을 수 없습니다");
    }

    private String defaultAccount() {
        Asset find;
        return (this.type == 2 || (find = this.db.assets().find("미지정")) == null || find.hidden || find.archived) ? "" : find.name;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void deleteEntry() {
        final InstallmentStore.Info info = this.installmentInfo;
        if (info == null) {
            new AlertDialog.Builder(this.activity).setTitle("기록을 삭제할까요?").setMessage("삭제한 기록은 복원할 수 없습니다.").setNegativeButton("취소", (DialogInterface.OnClickListener) null).setPositiveButton("삭제", new DialogInterface.OnClickListener() { // from class: kr.co.pocketledger.EntryEditorDialog$$ExternalSyntheticLambda46
                @Override // android.content.DialogInterface.OnClickListener
                public final void onClick(DialogInterface dialogInterface, int i) {
                    EntryEditorDialog.this.lambda$deleteEntry$14(dialogInterface, i);
                }
            }).show();
        } else {
            new AlertDialog.Builder(this.activity).setTitle("할부 삭제 범위").setItems(new String[]{"이 회차만 삭제", "이 회차부터 남은 할부 삭제", "할부 전체 삭제"}, new DialogInterface.OnClickListener() { // from class: kr.co.pocketledger.EntryEditorDialog$$ExternalSyntheticLambda47
                @Override // android.content.DialogInterface.OnClickListener
                public final void onClick(DialogInterface dialogInterface, int i) {
                    EntryEditorDialog.this.lambda$deleteEntry$15(info, dialogInterface, i);
                }
            }).setNegativeButton("취소", (DialogInterface.OnClickListener) null).show();
        }
    }

    private Button detailAction(String str, int i, Runnable runnable) {
        Button configureButton = configureButton(new DetailButton(), str, runnable);
        configureButton.setTextSize(14.0f);
        configureButton.setBackground(outline(this.BG, isNight() ? -8947329 : this.MUTED));
        configureButton.setPadding(dp(8), 0, dp(8), 0);
        configureButton.setCompoundDrawablePadding(dp(5));
        detailIcon(configureButton, i, this.INK);
        return configureButton;
    }

    private void detailIcon(Button button, int i, int i2) {
        Drawable mutate = this.activity.getDrawable(i).mutate();
        mutate.setTint(i2);
        mutate.setBounds(0, 0, dp(17), dp(17));
        button.setCompoundDrawables(mutate, null, null, null);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public int dp(int i) {
        return Math.round(i * this.activity.getResources().getDisplayMetrics().density);
    }

    private EditText edit(String str, int i, boolean z) {
        boolean z2 = AppSettings.on(this.activity, "autocomplete", true) && (str.equals("지출처") || str.equals("내용·메모 (선택)") || str.equals("상세 메모"));
        final EditText autoCompleteTextView = z2 ? new AutoCompleteTextView(getContext()) : new EditText(getContext());
        if (z2) {
            final AutoCompleteTextView autoCompleteTextView2 = (AutoCompleteTextView) autoCompleteTextView;
            String str2 = str.equals("지출처") ? "party" : str.equals("상세 메모") ? "memo" : "note";
            autoCompleteTextView2.setThreshold(1);
            InputHistory inputHistory = new InputHistory(getContext(), this.db, str2, new IntSupplier() { // from class: kr.co.pocketledger.EntryEditorDialog$$ExternalSyntheticLambda33
                @Override // java.util.function.IntSupplier
                public final int getAsInt() {
                    int accent;
                    accent = EntryEditorDialog.this.accent();
                    return accent;
                }
            });
            inputHistory.bind(autoCompleteTextView2);
            autoCompleteTextView2.setAdapter(inputHistory);
            autoCompleteTextView2.setDropDownBackgroundDrawable(outline(this.BG, this.LINE));
            autoCompleteTextView2.setDropDownVerticalOffset(dp(1));
            autoCompleteTextView2.setOnItemClickListener(new AdapterView.OnItemClickListener() { // from class: kr.co.pocketledger.EntryEditorDialog$$ExternalSyntheticLambda34
                @Override // android.widget.AdapterView.OnItemClickListener
                public final void onItemClick(AdapterView adapterView, View view, int i2, long j) {
                    EntryEditorDialog.this.lambda$edit$22(autoCompleteTextView2, adapterView, view, i2, j);
                }
            });
        }
        autoCompleteTextView.setContentDescription(str);
        autoCompleteTextView.setHint("");
        autoCompleteTextView.setTextColor(this.INK);
        autoCompleteTextView.setHintTextColor(this.INK);
        autoCompleteTextView.setTextSize(14.0f);
        autoCompleteTextView.setBackgroundColor(0);
        autoCompleteTextView.setSingleLine(z);
        autoCompleteTextView.setInputType((z ? 0 : 131072) | 16385);
        autoCompleteTextView.setShowSoftInputOnFocus(true);
        autoCompleteTextView.setPadding(dp(10), 0, dp(4), 0);
        autoCompleteTextView.setFilters(new InputFilter[]{new InputFilter.LengthFilter(i)});
        autoCompleteTextView.setOnClickListener(new View.OnClickListener() { // from class: kr.co.pocketledger.EntryEditorDialog$$ExternalSyntheticLambda35
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                EntryEditorDialog.this.lambda$edit$23(autoCompleteTextView, view);
            }
        });
        autoCompleteTextView.setOnFocusChangeListener(new View.OnFocusChangeListener() { // from class: kr.co.pocketledger.EntryEditorDialog$$ExternalSyntheticLambda36
            @Override // android.view.View.OnFocusChangeListener
            public final void onFocusChange(View view, boolean z3) {
                EntryEditorDialog.this.lambda$edit$24(autoCompleteTextView, view, z3);
            }
        });
        return autoCompleteTextView;
    }

    private View field(TextView textView, View view) {
        LinearLayout row = row();
        textView.setGravity(16);
        textView.setTextSize(13.0f);
        row.setPadding(dp(16), 0, dp(12), 0);
        row.addView(textView, new LinearLayout.LayoutParams(dp(58), dp(48)));
        FrameLayout frameLayout = new FrameLayout(this.activity);
        frameLayout.addView(view, new FrameLayout.LayoutParams(-1, -1));
        View view2 = new View(this.activity);
        view2.setBackgroundColor(this.LINE);
        frameLayout.addView(view2, new FrameLayout.LayoutParams(-1, dp(1), 80));
        row.addView(frameLayout, new LinearLayout.LayoutParams(0, dp(48), 1.0f));
        this.form.addView(row);
        registerRule(view, view2);
        return row;
    }

    private View field(String str, View view) {
        return field(text(str, 14, this.MUTED), view);
    }

    private void finishKeyboardInput(EditText editText) {
        if (editText == this.amount || editText == this.fee) {
            advanceInput(editText);
            return;
        }
        hideKeyboard();
        closePanel();
        setActive(null);
        this.root.requestFocus();
    }

    private void hideKeyboard() {
        EditText[] editTextArr = {this.party, this.content, this.memo, this.remark};
        for (int i = 0; i < 4; i++) {
            EditText editText = editTextArr[i];
            if (editText instanceof AutoCompleteTextView) {
                ((AutoCompleteTextView) editText).dismissDropDown();
            }
        }
        this.pendingKeyboard = null;
        InputMethodManager inputMethodManager = (InputMethodManager) this.activity.getSystemService("input_method");
        if (inputMethodManager != null) {
            inputMethodManager.hideSoftInputFromWindow(this.root.getWindowToken(), 0);
        }
    }

    private Button icon(int i, String str, Runnable runnable) {
        Button button = button("", runnable);
        button.setContentDescription(str);
        Drawable drawable = this.activity.getDrawable(i);
        drawable.setTint(this.INK);
        drawable.setBounds(0, 0, dp(23), dp(23));
        button.setCompoundDrawables(drawable, null, null, null);
        return button;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void installments() {
        hideKeyboard();
        closePanel();
        InstallmentStore.Info info = this.installmentInfo;
        if (info != null) {
            InstallmentScreen.details(this.activity, this.db, info);
        } else {
            InstallmentScreen.months(this.activity, this.installmentMonths, new IntConsumer() { // from class: kr.co.pocketledger.EntryEditorDialog$$ExternalSyntheticLambda32
                @Override // java.util.function.IntConsumer
                public final void accept(int i) {
                    EntryEditorDialog.this.lambda$installments$17(i);
                }
            });
        }
    }

    private boolean isNight() {
        return (this.activity.getResources().getConfiguration().uiMode & 48) == 32;
    }

    private void keyIcon(Button button, int i, int i2) {
        Drawable mutate = this.activity.getDrawable(i).mutate();
        mutate.setTint(i2);
        button.setText("");
        button.setCompoundDrawables(null, null, null, null);
        button.setPadding(0, 0, 0, 0);
        button.setIncludeFontPadding(false);
        button.setGravity(17);
        button.setForeground(mutate);
        button.setForegroundGravity(17);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$accountPanel$42(boolean z, boolean z2) {
        this.activity.getPreferences(0).edit().putBoolean("assetGroups", !z).apply();
        accountPanel(z2);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$accountPanel$43(boolean z, Asset asset) {
        String str = asset.name;
        if (z) {
            this.destination = str;
        } else {
            this.account = str;
            this.automaticAccount = false;
        }
        refresh();
        closePanel();
        if (this.type != 2) {
            textKeyboard(this.content);
        } else if (z) {
            textKeyboard(this.content);
        } else {
            accountPanel(true);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$accountPanel$44(LinearLayout linearLayout, LinearLayout linearLayout2, LinearLayout linearLayout3, List list, String str, boolean z, Consumer consumer, View view) {
        for (int i = 0; i < linearLayout.getChildCount(); i++) {
            View childAt = linearLayout.getChildAt(i);
            childAt.setSelected(childAt == linearLayout2);
            childAt.setBackgroundColor(childAt == linearLayout2 ? selectionColor() : this.BG);
            ((TextView) ((LinearLayout) ((LinearLayout) childAt).getChildAt(0)).getChildAt(0)).setTextColor(childAt == linearLayout2 ? accent() : this.INK);
        }
        linearLayout3.removeAllViews();
        Iterator it = list.iterator();
        while (it.hasNext()) {
            Asset asset = (Asset) it.next();
            if (asset.group.equals(str)) {
                Button assetChoice = assetChoice(asset, z, consumer);
                assetChoice.setGravity(8388627);
                assetChoice.setPadding(dp(22), 0, dp(8), 0);
                linearLayout3.addView(assetChoice, new LinearLayout.LayoutParams(-1, dp(49)));
            }
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ boolean lambda$bindEditorActions$27(EditText editText, TextView textView, int i, KeyEvent keyEvent) {
        if (i == 5) {
            finishKeyboardInput(editText);
            return true;
        }
        if (i == 6) {
            finishKeyboardInput(editText);
            return true;
        }
        if (keyEvent == null || keyEvent.getKeyCode() != 66) {
            return false;
        }
        if (keyEvent.getAction() == 0 && keyEvent.getRepeatCount() == 0) {
            finishKeyboardInput(editText);
        }
        return true;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ boolean lambda$bindEditorActions$28(EditText editText, View view, int i, KeyEvent keyEvent) {
        if (i != 66) {
            return false;
        }
        if (keyEvent.getAction() != 0 || keyEvent.getRepeatCount() != 0) {
            return true;
        }
        finishKeyboardInput(editText);
        return true;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$calculator$36(String str, EditText editText, EditText editText2) {
        if (!str.equals("=")) {
            if (!str.equals("⌫")) {
                editText.append(str);
                return;
            } else {
                if (editText.length() > 0) {
                    editText.getText().delete(editText.length() - 1, editText.length());
                    return;
                }
                return;
            }
        }
        try {
            editText2.setText(String.format(Locale.US, "%d", Long.valueOf(MoneyCalculator.evaluate(editText.getText().toString()))));
            editText2.setSelection(editText2.length());
            numericPad(editText2);
        } catch (IllegalArgumentException e) {
            editText.setError(e.getMessage());
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$categoryPanel$37(String str) {
        this.category = str;
        refresh();
        closePanel();
        accountPanel(false);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$categoryPanel$39(boolean z, final Consumer consumer, String str, LinearLayout linearLayout, LinearLayout linearLayout2, LinearLayout linearLayout3, boolean z2, View view) {
        if (!z) {
            consumer.accept(str);
            return;
        }
        int i = 0;
        while (true) {
            if (i >= linearLayout.getChildCount()) {
                break;
            }
            View childAt = linearLayout.getChildAt(i);
            childAt.setSelected(childAt == linearLayout2);
            childAt.setBackgroundColor(childAt == linearLayout2 ? selectionColor() : this.BG);
            ((TextView) ((LinearLayout) ((LinearLayout) childAt).getChildAt(0)).getChildAt(0)).setTextColor(childAt == linearLayout2 ? accent() : this.INK);
            i++;
        }
        linearLayout3.removeAllViews();
        for (final String str2 : this.db.children(z2, str)) {
            Button button = button(this.db.editableCategory(z2, str2), new Runnable() { // from class: kr.co.pocketledger.EntryEditorDialog$$ExternalSyntheticLambda29
                @Override // java.lang.Runnable
                public final void run() {
                    consumer.accept(str2);
                }
            });
            button.setGravity(8388627);
            button.setPadding(dp(22), 0, dp(8), 0);
            button.setContentDescription("분류 " + str2);
            LinearLayout col = col();
            col.addView(button, new LinearLayout.LayoutParams(-1, dp(48)));
            View view2 = new View(this.activity);
            view2.setBackgroundColor(this.LINE);
            col.addView(view2, new LinearLayout.LayoutParams(-1, dp(1)));
            linearLayout3.addView(col);
        }
    }

    static /* synthetic */ boolean lambda$categoryPanel$40(Consumer consumer, String str, View view) {
        consumer.accept(str);
        return true;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$confirmDelete$16(List list, DialogInterface dialogInterface, int i) {
        try {
            new BulkEntryStore(this.db).apply(list, BulkEntryStore.Field.DELETE, "");
            dismiss();
            this.host.saved(this.date);
        } catch (RuntimeException unused) {
            toast("삭제하지 못했습니다. 내역을 다시 확인해주세요");
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$deleteEntry$14(DialogInterface dialogInterface, int i) {
        try {
            this.db.delete(this.entryId);
            dismiss();
            this.host.saved(this.date);
        } catch (SQLException unused) {
            toast("삭제하지 못했습니다");
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$deleteEntry$15(InstallmentStore.Info info, DialogInterface dialogInterface, int i) {
        List<Entry> parts;
        try {
            if (i == 0) {
                parts = Collections.singletonList(currentStored());
            } else {
                parts = new InstallmentStore(this.db).parts(info.groupId, i == 1 ? info.number : 1);
            }
            confirmDelete(parts, "선택한 할부 " + parts.size() + "건을 삭제할까요?");
        } catch (IllegalArgumentException e) {
            toast(e.getMessage());
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$edit$22(AutoCompleteTextView autoCompleteTextView, AdapterView adapterView, View view, int i, long j) {
        autoCompleteTextView.setSelection(autoCompleteTextView.length());
        autoCompleteTextView.dismissDropDown();
        advanceInput(autoCompleteTextView);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$edit$23(EditText editText, View view) {
        textKeyboard(editText);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$edit$24(EditText editText, View view, boolean z) {
        if (z && this.panel != null) {
            textKeyboard(editText);
        } else {
            if (z || !(editText instanceof AutoCompleteTextView)) {
                return;
            }
            ((AutoCompleteTextView) editText).dismissDropDown();
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$installments$17(int i) {
        this.installmentMonths = i;
        beginEditing();
        refreshInstallment();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$manageAssets$46(boolean z, String str, String str2) {
        if (str != null) {
            if (this.account.equals(str)) {
                this.account = str2;
            }
            if (this.destination.equals(str)) {
                this.destination = str2;
            }
        }
        refresh();
        if (this.panel.getVisibility() == 0) {
            accountPanel(z);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$manageCategories$47(boolean z, String str, String str2) {
        if (z != (this.type == 1)) {
            return;
        }
        if (str != null && this.category.equals(str)) {
            this.category = str2;
        } else if (str != null && this.category.startsWith(str + " › ")) {
            this.category = str2.isEmpty() ? "" : str2 + this.category.substring(str.length());
        }
        refresh();
        if (this.panel.getVisibility() == 0) {
            categoryPanel();
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$new$0(View view) {
        numericPad(this.amount);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$new$1(View view, boolean z) {
        if (!z || this.switchingMoneyFocus) {
            return;
        }
        numericPad(this.amount);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$new$10(View view) {
        toggleFavorite();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$new$11(CompoundButton compoundButton, boolean z) {
        stylePaymentButton(this.autoDebit, z);
        if (this.syncingAutoDebit) {
            return;
        }
        beginEditing();
        updateFavoriteStar();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$new$12(Entry entry, Activity activity, DialogInterface dialogInterface) {
        if (entry == null) {
            String value = AppSettings.value(activity, "input_order", "amount");
            if (value.equals("amount")) {
                numericPad(this.amount);
            } else if (value.equals("date")) {
                pickDate();
            } else if (value.equals("category")) {
                categoryPanel();
            }
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$new$2() {
        accountPanel(false);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$new$3() {
        accountPanel(true);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$new$4(View view) {
        numericPad(this.fee);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$new$5(View view, boolean z) {
        if (!z || this.switchingMoneyFocus) {
            return;
        }
        numericPad(this.fee);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$new$6(View view) {
        viewPhoto();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$new$7() {
        hideKeyboard();
        closePanel();
        setActive(null);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$new$8() {
        save(false);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$new$9() {
        save(true);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$numericPad$34(String str, EditText editText) {
        if (str.equals("완료")) {
            advanceInput(editText);
        } else if (str.equals("계산기") || str.equals("−")) {
            calculator(editText, str.equals("−"));
        } else {
            MoneyInput.key(editText, str);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$photoOptions$13(DialogInterface dialogInterface, int i) {
        if (i == 0) {
            viewPhoto();
        } else if (i == 1) {
            this.host.photo();
        } else {
            this.photoUri = "";
            refreshPhoto();
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$pickDate$31() {
        if (isShowing()) {
            afterDate();
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$pickDate$32(DatePicker datePicker, int i, int i2, int i3) {
        this.date = LocalDate.of(i, i2 + 1, i3);
        refreshDate();
        this.root.post(new Runnable() { // from class: kr.co.pocketledger.EntryEditorDialog$$ExternalSyntheticLambda41
            @Override // java.lang.Runnable
            public final void run() {
                EntryEditorDialog.this.lambda$pickDate$31();
            }
        });
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$pickDate$33(DialogInterface dialogInterface) {
        setActive(null);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$pickTime$29() {
        if (isShowing()) {
            numericPad(this.amount);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$pickTime$30(TimePicker timePicker, int i, int i2) {
        this.entryTime = String.format(Locale.US, "%02d:%02d", Integer.valueOf(i), Integer.valueOf(i2));
        refreshTime();
        updateFavoriteStar();
        this.root.post(new Runnable() { // from class: kr.co.pocketledger.EntryEditorDialog$$ExternalSyntheticLambda31
            @Override // java.lang.Runnable
            public final void run() {
                EntryEditorDialog.this.lambda$pickTime$29();
            }
        });
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$refresh$26(int i) {
        if (this.type != i) {
            changeType(i);
        }
    }

    static /* synthetic */ boolean lambda$repeatBackspace$35(EditText editText, boolean z) {
        String obj = editText.getText().toString();
        if (z) {
            MoneyInput.key(editText, "⌫");
        } else if (editText.length() > 0) {
            editText.getText().delete(editText.length() - 1, editText.length());
        }
        if (obj.contentEquals(editText.getText()) || editText.length() <= 0) {
            return false;
        }
        return !z || Math.max(editText.getSelectionStart(), editText.getSelectionEnd()) > 0;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$showFavorites$19() {
        toast("입력한 뒤 하단 별을 눌러 즐겨찾기에 추가하세요.");
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$showFavorites$20() {
        this.favoriteItems = new FavoriteStore(this.db).all();
        updateFavoriteStar();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$textKeyboard$25(EditText editText) {
        if (isShowing() && editText.hasFocus()) {
            InputMethodManager inputMethodManager = (InputMethodManager) this.activity.getSystemService("input_method");
            if (inputMethodManager != null) {
                inputMethodManager.showSoftInput(editText, 1);
            }
            this.scroll.reveal(editText);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    /* renamed from: manageAssets, reason: merged with bridge method [inline-methods] */
    public void lambda$accountPanel$41(final boolean z) {
        AssetManager.show(this.activity, this.db, new AssetManager.Changed() { // from class: kr.co.pocketledger.EntryEditorDialog$$ExternalSyntheticLambda40
            @Override // kr.co.pocketledger.AssetManager.Changed
            public final void changed(String str, String str2) {
                EntryEditorDialog.this.lambda$manageAssets$46(z, str, str2);
            }
        });
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void manageCategories() {
        CategoryManager.show(this.activity, this.db, this.type == 1, new CategoryManager.Changed() { // from class: kr.co.pocketledger.EntryEditorDialog$$ExternalSyntheticLambda54
            @Override // kr.co.pocketledger.CategoryManager.Changed
            public final void changed(boolean z, String str, String str2) {
                EntryEditorDialog.this.lambda$manageCategories$47(z, str, str2);
            }
        });
    }

    private void numericPad(final EditText editText) {
        beginEditing();
        if (editText == this.fee) {
            this.feeExpanded = true;
            updateFeeRow();
        }
        setActive(editText);
        int i = 0;
        LinearLayout panelBody = panelBody(editText == this.fee ? "수수료" : "금액", null, false);
        panelBody.setPadding(dp(9), 0, dp(9), dp(10));
        String[][] strArr = {new String[]{"1", "2", "3", "⌫"}, new String[]{"4", "5", "6", "−"}, new String[]{"7", "8", "9", "계산기"}, new String[]{"00", "0", "", "완료"}};
        int i2 = 0;
        for (int i3 = 4; i2 < i3; i3 = 4) {
            String[] strArr2 = strArr[i2];
            LinearLayout row = row();
            int length = strArr2.length;
            int i4 = i;
            while (i4 < length) {
                final String str = strArr2[i4];
                Button button = button(str, new Runnable() { // from class: kr.co.pocketledger.EntryEditorDialog$$ExternalSyntheticLambda45
                    @Override // java.lang.Runnable
                    public final void run() {
                        EntryEditorDialog.this.lambda$numericPad$34(str, editText);
                    }
                });
                int i5 = i4;
                button.setTextSize(str.equals("완료") ? 16.0f : 22.0f);
                button.setMinHeight(i);
                button.setMinimumHeight(i);
                button.setContentDescription("숫자 키 " + str);
                keyFeel(button);
                boolean op = str.equals("계산기") || str.equals("⌫") || str.equals("−");
                GradientDrawable gradientDrawable = new GradientDrawable();
                gradientDrawable.setColor(str.equals("완료") ? accent() : str.isEmpty() ? 0 : op ? this.colors.panel : this.BG);
                gradientDrawable.setCornerRadius(dp(14));
                int i6 = length;
                button.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf((this.INK & 16777215) | 335544320), gradientDrawable, null));
                if (str.isEmpty()) {
                    button.setEnabled(false);
                    button.setImportantForAccessibility(2);
                }
                if (str.equals("완료")) {
                    button.setTextColor(-1);
                    button.setTypeface(null, 1);
                }
                if (str.equals("계산기") || str.equals("⌫") || str.equals("−")) {
                    keyIcon(button, str.equals("계산기") ? R.drawable.ic_calculator : str.equals("⌫") ? R.drawable.ic_backspace : R.drawable.ic_key_minus, this.INK);
                }
                if (str.equals("⌫")) {
                    repeatBackspace(button, editText, true);
                }
                LinearLayout.LayoutParams keyParams = new LinearLayout.LayoutParams(0, -1, 1.0f);
                keyParams.setMargins(dp(3), dp(3), dp(3), dp(3));
                row.addView(button, keyParams);
                i4 = i5 + 1;
                i = 0;
                length = i6;
            }
            int i7 = i;
            panelBody.addView(row, new LinearLayout.LayoutParams(-1, i7, 1.0f));
            i2++;
            i = i7;
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void openFee() {
        numericPad(this.fee);
    }

    private int operatorIcon(String str) {
        str.hashCode();
        switch (str) {
            case "+":
                return R.drawable.ic_key_plus;
            case "=":
                return R.drawable.ic_key_equals;
            case "×":
                return R.drawable.ic_key_times;
            case "÷":
                return R.drawable.ic_key_divide;
            case "−":
                return R.drawable.ic_key_minus;
            case "⌫":
                return R.drawable.ic_backspace;
            default:
                return 0;
        }
    }

    private GradientDrawable outline(int i, int i2) {
        GradientDrawable gradientDrawable = new GradientDrawable();
        gradientDrawable.setColor(i);
        gradientDrawable.setCornerRadius(dp(6));
        gradientDrawable.setStroke(dp(1), i2);
        return gradientDrawable;
    }

    private LinearLayout panelBody(String str, Runnable runnable, boolean z) {
        stopBackspace();
        hideKeyboard();
        if (!str.equals("자산")) {
            this.form.setPadding(dp(14), 0, dp(14), dp(16));
        }
        this.panel.categoryMode = z;
        this.panel.removeAllViews();
        this.panel.setVisibility(0);
        this.panel.setBackground(cardBackground(this.BG, 24, 0));
        this.panel.setElevation(dp(8));
        LinearLayout row = row();
        row.setPadding(dp(18), dp(4), dp(8), 0);
        TextView panelTitle = text(str, 15, this.INK);
        panelTitle.setTypeface(null, 1);
        weighted(row, panelTitle);
        if (runnable != null) {
            Button icon = icon(R.drawable.ic_edit, str.equals("자산") ? "자산 설정" : "분류 편집", runnable);
            icon.getCompoundDrawables()[0].setTint(this.INK);
            row.addView(icon, new LinearLayout.LayoutParams(dp(44), dp(40)));
        }
        Button button = button("×", new Runnable() { // from class: kr.co.pocketledger.EntryEditorDialog$$ExternalSyntheticLambda43
            @Override // java.lang.Runnable
            public final void run() {
                EntryEditorDialog.this.closePanel();
            }
        });
        button.setTextColor(this.MUTED);
        button.setContentDescription("패널 닫기");
        keyIcon(button, R.drawable.ic_key_close, this.MUTED);
        row.addView(button, new LinearLayout.LayoutParams(dp(44), dp(44)));
        this.panel.addView(row, new LinearLayout.LayoutParams(-1, dp(48)));
        LinearLayout col = col();
        this.panel.addView(col, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        this.panel.requestLayout();
        return col;
    }

    private LinearLayout.LayoutParams paymentButtonLayout(boolean z) {
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(dp(56), dp(30));
        layoutParams.gravity = 16;
        if (z) {
            layoutParams.leftMargin = dp(4);
        }
        return layoutParams;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void photoOptions() {
        beginEditing();
        if (this.photoUri.isEmpty()) {
            this.host.photo();
        } else {
            new AlertDialog.Builder(this.activity).setItems(new String[]{"영수증 보기", "영수증 변경", "첨부 해제"}, new DialogInterface.OnClickListener() { // from class: kr.co.pocketledger.EntryEditorDialog$$ExternalSyntheticLambda59
                @Override // android.content.DialogInterface.OnClickListener
                public final void onClick(DialogInterface dialogInterface, int i) {
                    EntryEditorDialog.this.lambda$photoOptions$13(dialogInterface, i);
                }
            }).show();
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void pickDate() {
        beginEditing();
        hideKeyboard();
        closePanel();
        setActive(this.dateButton);
        InstantDatePicker instantDatePicker = new InstantDatePicker(this.activity, new DatePickerDialog.OnDateSetListener() { // from class: kr.co.pocketledger.EntryEditorDialog$$ExternalSyntheticLambda0
            @Override // android.app.DatePickerDialog.OnDateSetListener
            public final void onDateSet(DatePicker datePicker, int i, int i2, int i3) {
                EntryEditorDialog.this.lambda$pickDate$32(datePicker, i, i2, i3);
            }
        }, this.date.getYear(), this.date.getMonthValue() - 1, this.date.getDayOfMonth(), accent());
        instantDatePicker.setOnDismissListener(new DialogInterface.OnDismissListener() { // from class: kr.co.pocketledger.EntryEditorDialog$$ExternalSyntheticLambda10
            @Override // android.content.DialogInterface.OnDismissListener
            public final void onDismiss(DialogInterface dialogInterface) {
                EntryEditorDialog.this.lambda$pickDate$33(dialogInterface);
            }
        });
        instantDatePicker.show();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void pickTime() {
        beginEditing();
        hideKeyboard();
        closePanel();
        LocalTime now = this.entryTime.isEmpty() ? LocalTime.now() : LocalTime.parse(this.entryTime);
        new TimePickerDialog(TransactionColors.themed(this.activity, accent()), new TimePickerDialog.OnTimeSetListener() { // from class: kr.co.pocketledger.EntryEditorDialog$$ExternalSyntheticLambda57
            @Override // android.app.TimePickerDialog.OnTimeSetListener
            public final void onTimeSet(TimePicker timePicker, int i, int i2) {
                EntryEditorDialog.this.lambda$pickTime$30(timePicker, i, i2);
            }
        }, now.getHour(), now.getMinute(), true).show();
    }

    private void refresh() {
        this.favoriteItems = new FavoriteStore(this.db).all();
        this.types.removeAllViews();
        String str = "수입";
        String[] strArr = {"지출", "수입", "이체"};
        int[] iArr = {0, 1, 2};
        int i = 0;
        for (int i2 = 3; i < i2; i2 = 3) {
            final int i3 = iArr[i];
            Button button = button(strArr[i], new Runnable() { // from class: kr.co.pocketledger.EntryEditorDialog$$ExternalSyntheticLambda39
                @Override // java.lang.Runnable
                public final void run() {
                    EntryEditorDialog.this.lambda$refresh$26(i3);
                }
            });
            boolean on = this.type == i3;
            GradientDrawable gradientDrawable = new GradientDrawable();
            gradientDrawable.setColor(on ? TransactionColors.color(this.activity, i3) : 0);
            gradientDrawable.setCornerRadius(dp(14));
            button.setBackground(gradientDrawable);
            button.setTextColor(on ? -1 : this.MUTED);
            button.setTypeface(null, on ? 1 : 0);
            button.setContentDescription(strArr[i] + (on ? ", 선택됨" : ""));
            LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(0, -1, 1.0f);
            this.types.addView(button, layoutParams);
            i++;
        }
        this.categoryRow.setVisibility(this.type == 2 ? 8 : 0);
        this.partyRow.setVisibility(this.type == 2 ? 8 : 0);
        this.toRow.setVisibility(this.type == 2 ? 0 : 8);
        this.swapButton.setVisibility(this.type == 2 ? 0 : 8);
        this.feeButton.setVisibility(this.type == 2 ? 0 : 8);
        updateFeeRow();
        this.accountLabel.setText(this.type == 2 ? "출금" : "자산");
        this.accountButton.setPadding(dp(10), 0, dp(this.type == 2 ? 32 : 8), 0);
        this.toButton.setPadding(dp(10), 0, dp(32), 0);
        this.remark.setVisibility(8);
        this.remarkLabel.setVisibility(8);
        this.remarkDivider.setVisibility(8);
        int i4 = this.type != 2 ? 1 : 0;
        if ((this.form.indexOfChild(this.partyRow) > this.form.indexOfChild(this.contentRow) ? 1 : 0) != i4) {
            this.form.removeView(this.partyRow);
            LinearLayout linearLayout = this.form;
            linearLayout.addView(this.partyRow, linearLayout.indexOfChild(this.contentRow) + i4);
        }
        String str2 = this.type == 0 ? "정기지출" : "자동이체";
        this.autoDebit.setTextOn(str2);
        this.autoDebit.setTextOff(str2);
        this.autoDebit.setText(str2);
        this.autoDebit.setContentDescription(this.type == 0 ? "정기지출 여부" : "자동이체 여부");
        ToggleButton toggleButton = this.autoDebit;
        stylePaymentButton(toggleButton, toggleButton.isChecked());
        tintInputs(this.form);
        this.partyLabel.setText(this.type == 1 ? "수입처" : "지출처");
        this.party.setContentDescription(this.type != 1 ? "지출처" : "수입처");
        String str3 = "";
        this.party.setHint("");
        this.amount.setTextColor(this.INK);
        this.categoryButton.setText(categoryDisplay());
        this.accountButton.setText(this.account);
        this.toButton.setText(this.destination);
        refreshPhoto();
        refreshTime();
        TextView textView = this.title;
        int i5 = this.type;
        if (i5 == 0) {
            str = "지출";
        } else if (i5 != 1) {
            str = "이체";
        }
        textView.setText(str);
        EditText editText = this.amount;
        if (this.activeField != editText && !this.blankFavoriteAmount) {
            str3 = "0원";
        }
        editText.setHint(str3);
        Button button2 = this.saveButton;
        if (button2 != null) {
            button2.setBackground(cardBackground(accent(), 16, 16));
            this.continueButton.setBackground(cardBackground(this.BG, 16, 16));
            this.continueButton.setTextColor(this.INK);
        }
        this.title.setText(this.entryId > 0 ? "내역 수정" : "내역 추가");
        styleFormCards();
        updateFavoriteStar();
        updatePresentation();
        refreshInstallment();
        refreshOriginal();
    }


    /** 둥근 카드 배경. top/bottom = 위·아래 모서리 반지름(dp). */
    private GradientDrawable cardBackground(int color, int top, int bottom) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        float t = dp(top);
        float b = dp(bottom);
        d.setCornerRadii(new float[]{t, t, t, t, b, b, b, b});
        return d;
    }

    /** 고른 색을 바탕색에 옅게 섞은 색 (선택된 칸 배경). */
    private int tint(int accent) {
        float f = (this.activity.getResources().getConfiguration().uiMode & 48) == 32 ? 0.2f : 0.12f;
        float f2 = 1.0f - f;
        return Color.rgb(Math.round((Color.red(this.BG) * f2) + (Color.red(accent) * f)), Math.round((Color.green(this.BG) * f2) + (Color.green(accent) * f)), Math.round((Color.blue(this.BG) * f2) + (Color.blue(accent) * f)));
    }

    /**
     * 항목 줄(일시~지출처)을 하나의 흰 카드처럼, 메모 줄은 따로 카드로 보이게 한다.
     * 이체로 바뀌면 보이는 줄이 달라지므로 그릴 때마다 다시 계산한다.
     */
    private void styleFormCards() {
        if (this.form == null || this.separator == null) {
            return;
        }
        int start = this.form.indexOfChild(this.types) + 1;
        int end = this.form.indexOfChild(this.separator);
        java.util.List<View> visible = new java.util.ArrayList<>();
        for (int k = start; k < end; k++) {
            View v = this.form.getChildAt(k);
            if (v.getVisibility() == View.VISIBLE) {
                visible.add(v);
            }
        }
        for (int k = 0; k < visible.size(); k++) {
            View v = visible.get(k);
            v.setBackground(cardBackground(this.BG, k == 0 ? 22 : 0, k == visible.size() - 1 ? 22 : 0));
            if (v == this.installmentSummaryRow) {
                v.setPadding(dp(74), 0, dp(16), 0);
            }
        }
        if (this.memoRow != null) {
            this.memoRow.setBackground(cardBackground(this.BG, 18, 18));
        }
        if (this.entryActions != null) {
            ((LinearLayout.LayoutParams) this.entryActions.getLayoutParams()).topMargin = dp(16);
        }
    }


    /** 앱 숫자 키패드를 기본 키보드처럼: 눌림 그림자 애니메이션 없애고, 누르는 순간 짧은 진동(휴대폰 설정을 따름). */
    private void keyFeel(Button button) {
        button.setStateListAnimator(null);
        button.setElevation(0.0f);
        button.setHapticFeedbackEnabled(true);
        button.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent e) {
                if (e.getActionMasked() == MotionEvent.ACTION_DOWN && v.isEnabled()) {
                    v.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP);
                }
                return false;
            }
        });
    }

    private void refreshDate() {
        this.dateButton.setGravity(8388627);
        this.dateButton.setText(this.date.format(DateTimeFormatter.ofPattern(this.date.getYear() == LocalDate.now().getYear() ? "M월 d일 (EEE)" : "yyyy년 M월 d일 (EEE)", Locale.KOREAN)));
        this.dateButton.setContentDescription("날짜 선택 " + this.date);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void refreshInstallment() {
        String str2;
        Button button = this.installmentButton;
        if (button == null || this.installmentSummary == null) {
            return;
        }
        button.setVisibility(this.type == 0 ? 0 : 8);
        String str;
        if (this.installmentInfo != null) {
            str = this.installmentInfo.number + "/" + this.installmentInfo.months;
        } else if (this.installmentMonths > 1) {
            str = this.installmentMonths + "개월";
        } else {
            str = "할부";
        }
        stylePaymentButton(this.installmentButton, this.installmentInfo != null || this.installmentMonths > 1);
        if (!str.contentEquals(this.installmentButton.getText())) {
            this.installmentButton.setText(str);
        }
        boolean show = this.type == 0 && (this.installmentInfo != null || this.installmentMonths > 1);
        this.installmentSummaryRow.setVisibility(show ? 0 : 8);
        if (!show) {
            return;
        }
        if (this.installmentInfo != null) {
            str2 = "잔액 " + InstallmentScreen.won(this.installmentInfo.remaining) + "   총액 " + InstallmentScreen.won(this.installmentInfo.total);
        } else {
            try {
                long number = MoneyInput.number(this.amount.getText());
                int i = this.installmentMonths;
                if (number < i) {
                    str2 = "금액은 할부 개월 수 이상으로 입력해주세요";
                } else {
                    long j = number / i;
                    str2 = "월 " + InstallmentScreen.won(j) + (number % ((long) this.installmentMonths) == 0 ? "" : "~" + InstallmentScreen.won(j + 1)) + " · 총액 " + InstallmentScreen.won(number);
                }
            } catch (NumberFormatException unused) {
                str2 = "총금액을 입력하면 월별 금액을 확인할 수 있습니다";
            }
        }
        if (!str2.contentEquals(this.installmentSummary.getText())) {
            this.installmentSummary.setText(str2);
        }
    }

    private void refreshOriginal() {
        NotificationInboxStore.Event event;
        EntryOriginalStore.Source source = this.entryId > 0 ? new EntryOriginalStore(this.db).get(this.entryId) : this.pendingOriginal;
        if (source == null && this.entryId == 0 && this.notificationId > 0 && (event = new NotificationInboxStore(this.db).get(this.notificationId)) != null && event.fingerprint.equals(this.notificationFingerprint)) {
            source = EntryOriginalStore.Source.event(event);
            this.pendingOriginal = source;
        }
        this.originalView.bind(source);
    }

    private void refreshPhoto() {
        this.photoButton.setAlpha(this.photoUri.isEmpty() ? 0.65f : 1.0f);
        this.photoButton.setContentDescription(this.photoUri.isEmpty() ? "영수증 첨부" : "첨부 영수증");
        this.receiptContainer.setVisibility(this.photoUri.isEmpty() ? 8 : 0);
        this.receiptPreview.setVisibility(this.photoUri.isEmpty() ? 8 : 0);
        if (!this.previewUri.equals(this.photoUri)) {
            this.previewUri = this.photoUri;
            this.receiptPreview.setImageDrawable(null);
            if (!this.photoUri.isEmpty()) {
                try {
                    this.receiptPreview.setImageBitmap(ReceiptImages.load(this.activity, Uri.parse(this.photoUri), 1200));
                } catch (Exception unused) {
                    this.receiptPreview.setImageResource(R.drawable.ic_camera);
                }
            }
        }
        updateFavoriteStar();
    }

    private void refreshTime() {
        this.timeButton.setText(this.entryTime.isEmpty() ? "시간" : this.entryTime);
        this.timeButton.setTextColor(this.entryTime.isEmpty() ? this.MUTED : this.INK);
        // 시간은 화면에서 뺌 (저장된 값은 그대로 유지)
        this.timeButton.setVisibility(8);
    }

    private void registerRule(View view, View view2) {
        this.fieldRules.put(view, view2);
        if (!(view instanceof ViewGroup)) {
            return;
        }
        int i = 0;
        while (true) {
            ViewGroup viewGroup = (ViewGroup) view;
            if (i >= viewGroup.getChildCount()) {
                return;
            }
            registerRule(viewGroup.getChildAt(i), view2);
            i++;
        }
    }

    private void repeatBackspace(Button button, final EditText editText, final boolean z) {
        stopBackspace();
        this.repeatingBackspace = new RepeatingBackspace(button, new BooleanSupplier() { // from class: kr.co.pocketledger.EntryEditorDialog$$ExternalSyntheticLambda58
            @Override // java.util.function.BooleanSupplier
            public final boolean getAsBoolean() {
                return EntryEditorDialog.lambda$repeatBackspace$35(editText, z);
            }
        });
    }

    private LinearLayout row() {
        LinearLayout linearLayout = new LinearLayout(this.activity);
        linearLayout.setGravity(16);
        linearLayout.setBaselineAligned(false);
        return linearLayout;
    }

    private void save(boolean z) {
        long save;
        try {
            Entry currentEntry = currentEntry();
            if (this.notificationId > 0) {
                save = new NotificationInboxStore(this.db).save(this.notificationId, this.notificationFingerprint, currentEntry, this.installmentMonths);
            } else {
                save = new EntryOriginalStore(this.db).save(currentEntry, this.installmentMonths, this.entryId == 0 ? this.pendingOriginal : null);
            }
            NotificationCollection.changed(this.activity);
            this.host.saved(this.date, save);
            if (!z) {
                dismiss();
                return;
            }
            this.favoriteDraft = false;
            this.pendingOriginal = null;
            this.originalView.setExpanded(false);
            this.installmentInfo = null;
            this.installmentMonths = 1;
            this.blankFavoriteAmount = false;
            this.notificationId = 0L;
            this.notificationFingerprint = "";
            this.entryTime = "";
            Button button = this.timeButton;
            if (button != null) {
                button.setText("");
            }
            this.entryId = 0L;
            this.category = "";
            this.automaticAccount = true;
            this.account = defaultAccount();
            this.feeExpanded = false;
            this.destination = "";
            this.viewing = false;
            setAutoDebit(false);
            this.amount.setText("");
            this.party.setText("");
            this.remark.setText("");
            this.content.setText("");
            this.legacyTags = "";
            this.memo.setText("");
            this.fee.setText("");
            this.photoUri = "";
            refresh();
            numericPad(this.amount);
            toast("저장했습니다. 다음 내역을 입력하세요.");
        } catch (SQLException unused) {
            toast("저장하지 못했습니다. 저장 공간을 확인해주세요.");
        } catch (NumberFormatException unused2) {
            this.amount.setError("금액을 입력해주세요");
        } catch (IllegalArgumentException e) {
            toast(e.getMessage());
            this.amount.setError(e.getMessage());
        }
    }

    private int selectionColor() {
        float f = (this.activity.getResources().getConfiguration().uiMode & 48) == 32 ? 0.22f : 0.09f;
        int accent = accent();
        float f2 = 1.0f - f;
        return Color.rgb(Math.round((Color.red(this.BG) * f2) + (Color.red(accent) * f)), Math.round((Color.green(this.BG) * f2) + (Color.green(accent) * f)), Math.round((Color.blue(this.BG) * f2) + (Color.blue(accent) * f)));
    }

    private void setActive(View view) {
        this.activeField = view;
        this.scroll.reveal(view);
        if (this.root.findFocus() != view) {
            this.root.requestFocus();
        }
        if (!(view instanceof EditText)) {
            hideKeyboard();
        }
        EditText[] editTextArr = {this.amount, this.fee, this.party, this.content, this.memo, this.remark};
        for (int i = 0; i < 6; i++) {
            EditText editText = editTextArr[i];
            boolean z = editText == view;
            editText.setCursorVisible(z);
            if (!z) {
                editText.clearFocus();
                if (editText instanceof AutoCompleteTextView) {
                    ((AutoCompleteTextView) editText).dismissDropDown();
                }
            }
        }
        if (view == this.amount || view == this.fee) {
            EditText editText2 = (EditText) view;
            if (!editText2.hasFocus()) {
                this.switchingMoneyFocus = true;
                try {
                    editText2.requestFocus();
                } finally {
                    this.switchingMoneyFocus = false;
                }
            }
            if (editText2.getSelectionStart() < 0) {
                editText2.setSelection(editText2.length());
            }
        }
        Iterator<Map.Entry<View, View>> it = this.fieldRules.entrySet().iterator();
        while (it.hasNext()) {
            View value = it.next().getValue();
            value.setBackgroundColor((view == null || value != this.fieldRules.get(view)) ? this.LINE : accent());
        }
        EditText editText3 = this.amount;
        editText3.setHint((view == editText3 || this.blankFavoriteAmount) ? "" : "0원");
    }

    private void setAutoDebit(boolean z) {
        this.syncingAutoDebit = true;
        try {
            this.autoDebit.setChecked(z);
        } finally {
            this.syncingAutoDebit = false;
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void showFavorites() {
        hideKeyboard();
        closePanel();
        FavoritesScreen.show(this.activity, this.db, new Consumer() { // from class: kr.co.pocketledger.EntryEditorDialog$$ExternalSyntheticLambda53
            @Override // java.util.function.Consumer
            public final void accept(Object obj) {
                EntryEditorDialog.this.lambda$showFavorites$18((FavoriteStore.Item) obj);
            }
        }, new Runnable() { // from class: kr.co.pocketledger.EntryEditorDialog$$ExternalSyntheticLambda55
            @Override // java.lang.Runnable
            public final void run() {
                EntryEditorDialog.this.lambda$showFavorites$19();
            }
        }, new Runnable() { // from class: kr.co.pocketledger.EntryEditorDialog$$ExternalSyntheticLambda56
            @Override // java.lang.Runnable
            public final void run() {
                EntryEditorDialog.this.lambda$showFavorites$20();
            }
        });
    }

    private void stopBackspace() {
        RepeatingBackspace repeatingBackspace = this.repeatingBackspace;
        if (repeatingBackspace != null) {
            repeatingBackspace.cancel();
        }
    }

    private void stylePaymentButton(Button button, boolean z) {
        button.setSelected(z);
        button.setTextColor(accent());
        button.setBackground(outline(z ? selectionColor() : this.colors.panel, z ? accent() : this.LINE));
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void swapAccounts() {
        beginEditing();
        hideKeyboard();
        closePanel();
        String str = this.account;
        this.account = this.destination;
        this.destination = str;
        this.automaticAccount = false;
        refresh();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public int targetInputWidth() {
        return ((int) Math.ceil(this.remark.getPaint().measureText("가나다라마"))) + this.remark.getPaddingLeft() + this.remark.getPaddingRight() + dp(2);
    }

    private TextView text(String str, int i, int i2) {
        TextView textView = new TextView(this.activity);
        textView.setText(str);
        textView.setTextSize(i);
        textView.setTextColor(i2);
        return textView;
    }

    private void textKeyboard(final EditText editText) {
        beginEditing();
        this.feeExpanded = false;
        updateFeeRow();
        BottomPanel bottomPanel = this.panel;
        if (bottomPanel != null) {
            bottomPanel.setVisibility(8);
        }
        if (editText instanceof AutoCompleteTextView) {
            ((InputHistory) ((AutoCompleteTextView) editText).getAdapter()).reload(this.db);
        }
        this.form.setPadding(dp(14), 0, dp(14), dp(16));
        this.pendingKeyboard = editText;
        setActive(editText);
        editText.setShowSoftInputOnFocus(true);
        if (!editText.hasFocus()) {
            editText.requestFocus();
        }
        getWindow().setSoftInputMode(20);
        editText.post(new Runnable() { // from class: kr.co.pocketledger.EntryEditorDialog$$ExternalSyntheticLambda42
            @Override // java.lang.Runnable
            public final void run() {
                EntryEditorDialog.this.lambda$textKeyboard$25(editText);
            }
        });
    }

    private void tintInputs(View view) {
        if (view instanceof EditText) {
            EditText editText = (EditText) view;
            editText.setHighlightColor((accent() & 16777215) | 1140850688);
            if (Build.VERSION.SDK_INT >= 29) {
                GradientDrawable gradientDrawable = new GradientDrawable();
                gradientDrawable.setColor(accent());
                gradientDrawable.setSize(dp(2), dp(22));
                editText.setTextCursorDrawable(gradientDrawable);
                Drawable textSelectHandle = editText.getTextSelectHandle();
                Drawable textSelectHandleLeft = editText.getTextSelectHandleLeft();
                Drawable textSelectHandleRight = editText.getTextSelectHandleRight();
                if (textSelectHandle != null) {
                    Drawable mutate = textSelectHandle.mutate();
                    mutate.setTint(accent());
                    editText.setTextSelectHandle(mutate);
                }
                if (textSelectHandleLeft != null) {
                    Drawable mutate2 = textSelectHandleLeft.mutate();
                    mutate2.setTint(accent());
                    editText.setTextSelectHandleLeft(mutate2);
                }
                if (textSelectHandleRight != null) {
                    Drawable mutate3 = textSelectHandleRight.mutate();
                    mutate3.setTint(accent());
                    editText.setTextSelectHandleRight(mutate3);
                }
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup viewGroup = (ViewGroup) view;
            for (int i = 0; i < viewGroup.getChildCount(); i++) {
                tintInputs(viewGroup.getChildAt(i));
            }
        }
    }

    private void toast(String str) {
        Toast.makeText(this.activity, str, 1).show();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void toggleFavorite() {
        hideKeyboard();
        try {
            Entry currentEntry = currentEntry();
            FavoriteStore favoriteStore = new FavoriteStore(this.db);
            FavoriteStore.Item currentFavorite = currentFavorite();
            if (currentFavorite != null) {
                favoriteStore.delete(currentFavorite.id);
                this.favoriteItems = favoriteStore.all();
                updateFavoriteStar();
                toast("즐겨찾기에서 해제했습니다.");
                return;
            }
            String contentDisplay = !currentEntry.remark.isEmpty() ? currentEntry.contentDisplay() : !currentEntry.note.isEmpty() ? currentEntry.note : !currentEntry.counterparty.isEmpty() ? currentEntry.counterparty : currentEntry.category;
            if (contentDisplay.codePointCount(0, contentDisplay.length()) > 40) {
                contentDisplay = contentDisplay.substring(0, contentDisplay.offsetByCodePoints(0, 40));
            }
            favoriteStore.save(contentDisplay, currentEntry);
            this.favoriteItems = favoriteStore.all();
            updateFavoriteStar();
            new AlertDialog.Builder(this.activity).setMessage("자주 사용하는 내역에 등록되었습니다.").setPositiveButton("확인", (DialogInterface.OnClickListener) null).show();
        } catch (NumberFormatException unused) {
            this.amount.setError("금액을 입력해주세요");
        } catch (IllegalArgumentException e) {
            toast(e.getMessage());
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void updateFavoriteStar() {
        if (this.favoriteButton == null) {
            return;
        }
        boolean z = currentFavorite() != null;
        this.favoriteButton.setSelected(z);
        Drawable mutate = this.activity.getDrawable(z ? R.drawable.ic_star_filled : R.drawable.ic_star_outline).mutate();
        mutate.setTint(z ? accent() : this.MUTED);
        this.favoriteButton.setImageDrawable(mutate);
        this.favoriteButton.setContentDescription(z ? "즐겨찾기 해제" : "즐겨찾기 추가");
        Button button = this.detailFavorite;
        if (button != null) {
            button.setSelected(z);
            this.detailFavorite.setContentDescription(z ? "자주사용 해제" : "자주사용 추가");
            this.detailFavorite.setTextColor(z ? accent() : this.INK);
            detailIcon(this.detailFavorite, z ? R.drawable.ic_star_filled : R.drawable.ic_star_outline, z ? accent() : this.INK);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void updateFeeRow() {
        EditText editText = this.fee;
        int i = 0;
        boolean z = (editText == null || editText.getText().toString().isEmpty() || MoneyInput.number(this.fee.getText()) <= 0) ? false : true;
        View view = this.feeRow;
        if (view != null) {
            if (this.type != 2 || (!this.feeExpanded && !z)) {
                i = 8;
            }
            view.setVisibility(i);
        }
        Button button = this.feeButton;
        if (button != null) {
            stylePaymentButton(button, z);
            this.feeButton.setContentDescription("수수료 입력" + (z ? " " + ((Object) this.fee.getText()) : ""));
        }
    }

    private void updatePresentation() {
        this.continueButton.setVisibility(this.favoriteDraft ? 8 : 0);
        this.favoriteButton.setVisibility(this.favoriteDraft ? 8 : 0);
        LinearLayout.LayoutParams layoutParams = (LinearLayout.LayoutParams) this.saveButton.getLayoutParams();
        layoutParams.rightMargin = this.favoriteDraft ? 0 : dp(8);
        this.saveButton.setLayoutParams(layoutParams);
        this.entryActions.setVisibility(this.viewing ? 8 : 0);
        this.detailActions.setVisibility(this.viewing ? 0 : 8);
        LinearLayout.LayoutParams layoutParams2 = (LinearLayout.LayoutParams) this.separator.getLayoutParams();
        layoutParams2.bottomMargin = dp(this.viewing ? 14 : 28);
        this.separator.setLayoutParams(layoutParams2);
        for (int i = 2; i < this.toolbar.getChildCount(); i++) {
            this.toolbar.getChildAt(i).setVisibility(this.entryId != 0 ? 8 : 0);
        }
        ((LinearLayout) this.memoRow).getChildAt(0).setVisibility(this.viewing ? 8 : 0);
        this.memo.setHint(this.viewing ? "메모" : "");
        this.memo.setHintTextColor(this.viewing ? this.MUTED : this.INK);
        EditText[] editTextArr = {this.amount, this.fee, this.party, this.content, this.memo, this.remark};
        for (int i2 = 0; i2 < 6; i2++) {
            EditText editText = editTextArr[i2];
            editText.setFocusable(!this.viewing);
            editText.setFocusableInTouchMode(!this.viewing);
            if (this.viewing) {
                editText.setCursorVisible(false);
            }
        }
    }

    private void viewPhoto() {
        if (this.photoUri.isEmpty()) {
            return;
        }
        hideKeyboard();
        closePanel();
        new ReceiptViewer(this.activity, this.photoUri).show();
    }

    private void weighted(LinearLayout linearLayout, View view) {
        linearLayout.addView(view, new LinearLayout.LayoutParams(0, -2, 1.0f));
    }

    @Override // android.app.Dialog, android.content.DialogInterface
    public void dismiss() {
        stopBackspace();
        hideKeyboard();
        super.dismiss();
    }

    Bundle draft() {
        EntryOriginalStore.Source source;
        Bundle bundle = new Bundle();
        bundle.putBoolean("favorite_draft", this.favoriteDraft);
        bundle.putBoolean("original_expanded", this.originalView.expanded());
        if (this.entryId == 0 && (source = this.pendingOriginal) != null) {
            bundle.putString("original_preview", source.json());
        }
        bundle.putInt("installment_months", this.installmentMonths);
        bundle.putLong("notification_id", this.notificationId);
        bundle.putString("notification_fingerprint", this.notificationFingerprint);
        bundle.putLong("id", this.entryId);
        bundle.putBoolean("viewing", this.viewing);
        bundle.putBoolean("blank_favorite_amount", this.blankFavoriteAmount);
        bundle.putBoolean("auto_debit", this.autoDebit.isChecked());
        bundle.putString("remark", this.remark.getText().toString());
        bundle.putBoolean("automatic_account", this.automaticAccount);
        bundle.putInt("type", this.type);
        bundle.putString("date", this.date.toString());
        bundle.putString("category", this.category);
        bundle.putString("account", this.account);
        bundle.putString("destination", this.destination);
        bundle.putString("photo", this.photoUri);
        bundle.putString("time", this.entryTime);
        String[] strArr = {MoneyInput.raw(this.amount.getText()), this.party.getText().toString(), this.content.getText().toString(), this.legacyTags, this.memo.getText().toString(), MoneyInput.raw(this.fee.getText())};
        for (int i = 0; i < 6; i++) {
            bundle.putString("field" + i, strArr[i]);
        }
        return bundle;
    }

    void focusMemo() {
        textKeyboard(this.memo);
    }

    @Override // android.app.AlertDialog
    public Button getButton(int i) {
        return i == -1 ? this.saveButton : i == -3 ? this.continueButton : this.cancelButton;
    }

    @Override // android.app.Dialog
    public void onBackPressed() {
        if (this.panel.getVisibility() == 0) {
            closePanel();
        } else {
            super.onBackPressed();
        }
    }

    @Override // android.app.AlertDialog, android.app.Dialog
    protected void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        setContentView(this.root, new ViewGroup.LayoutParams(-1, -1));
        Window window = getWindow();
        window.clearFlags(131080);
        this.colors.configureWindow(window);
        window.setBackgroundDrawable(new ColorDrawable(this.BG));
        window.setLayout(-1, -1);
        window.getDecorView().setPadding(0, 0, 0, 0);
        window.setSoftInputMode(18);
        this.root.requestFocus();
    }

    @Override // android.app.Dialog
    protected void onStop() {
        stopBackspace();
        super.onStop();
    }

    @Override // android.app.Dialog, android.view.Window.Callback
    public void onWindowFocusChanged(boolean z) {
        EditText editText;
        super.onWindowFocusChanged(z);
        if (!z) {
            stopBackspace();
        }
        if (z && (editText = this.pendingKeyboard) != null && editText.hasFocus()) {
            textKeyboard(this.pendingKeyboard);
        }
    }

    void photo(Uri uri) {
        this.photoUri = uri.toString();
        refreshPhoto();
    }

    void restore(Bundle bundle) {
        boolean z = false;
        this.favoriteDraft = bundle.getBoolean("favorite_draft", false);
        this.pendingOriginal = bundle.containsKey("original_preview") ? EntryOriginalStore.Source.json(bundle.getString("original_preview")) : null;
        this.originalView.setExpanded(bundle.getBoolean("original_expanded", false));
        int i = bundle.getInt("installment_months", 1);
        this.installmentMonths = i;
        if (i < 1 || i > 120) {
            this.installmentMonths = 1;
        }
        this.blankFavoriteAmount = bundle.getBoolean("blank_favorite_amount", false);
        this.notificationId = bundle.getLong("notification_id", 0L);
        this.notificationFingerprint = bundle.getString("notification_fingerprint", "");
        this.automaticAccount = bundle.getBoolean("automatic_account", false);
        this.remark.setText(bundle.getString("remark", ""));
        setAutoDebit(bundle.getBoolean("auto_debit", false));
        if (this.entryId != 0 && bundle.getBoolean("viewing", false)) {
            z = true;
        }
        this.viewing = z;
        String string = bundle.getString("time", "");
        this.entryTime = string;
        Button button = this.timeButton;
        if (button != null) {
            button.setText(string);
        }
        int i2 = bundle.getInt("type");
        this.type = i2;
        if (i2 != 0 || this.installmentInfo != null) {
            this.installmentMonths = 1;
        }
        this.date = LocalDate.parse(bundle.getString("date"));
        this.category = bundle.getString("category", "");
        this.account = bundle.getString("account", "");
        this.destination = bundle.getString("destination", "");
        this.photoUri = bundle.getString("photo", "");
        this.amount.setText(bundle.getString("field0", ""));
        this.party.setText(bundle.getString("field1", ""));
        this.content.setText(bundle.getString("field2", ""));
        this.legacyTags = bundle.getString("field3", "");
        this.memo.setText(bundle.getString("field4", ""));
        this.fee.setText(bundle.getString("field5", ""));
        refreshDate();
        refresh();
    }

    void useFavorite(Entry entry) {
        boolean z = true;
        this.installmentMonths = 1;
        boolean z2 = false;
        this.blankFavoriteAmount = false;
        beginEditing();
        Bundle draft = draft();
        draft.putInt("installment_months", 1);
        draft.putBoolean("auto_debit", entry.autoDebit);
        draft.putString("remark", entry.remark);
        draft.putBoolean("automatic_account", false);
        draft.putInt("type", entry.transfer ? 2 : entry.income ? 1 : 0);
        draft.putString("category", entry.category);
        draft.putString("account", entry.account);
        draft.putString("destination", entry.toAccount);
        draft.putString("field0", Long.toString(entry.amount));
        draft.putString("field1", entry.counterparty);
        draft.putString("field2", entry.note);
        draft.putString("field3", entry.tags);
        draft.putString("field4", entry.memo);
        draft.putString("field5", entry.fee == 0 ? "" : Long.toString(entry.fee));
        draft.putString("time", (this.notificationId == 0 && this.pendingOriginal == null) ? entry.time : this.entryTime);
        Asset find = this.db.assets().find(entry.account);
        if (find == null || find.archived || find.hidden) {
            draft.putString("account", "");
            z2 = true;
        }
        if (entry.transfer) {
            Asset find2 = this.db.assets().find(entry.toAccount);
            if (find2 == null || find2.archived || find2.hidden) {
                draft.putString("destination", "");
            }
            z = z2;
        } else {
            if (!this.db.categories(entry.income).contains(entry.category)) {
                draft.putString("category", "");
            }
            z = z2;
        }
        restore(draft);
        closePanel();
        if (z) {
            toast("사용할 자산·분류를 다시 선택해주세요.");
        }
    }

    /* JADX INFO: Access modifiers changed from: package-private */
    /* renamed from: useFavorite, reason: merged with bridge method [inline-methods] */
    public void lambda$showFavorites$18(FavoriteStore.Item item) {
        useFavorite(item.entry);
        this.favoriteDraft = true;
        if (item.id > 0) {
            this.blankFavoriteAmount = true;
            this.amount.setText("");
            this.amount.setHint("");
        }
        updatePresentation();
    }

    void voice(String str) {
        this.content.setText(String.format(Locale.KOREA, "%s %s", this.content.getText(), str).trim());
        EditText editText = this.content;
        editText.setSelection(editText.length());
    }
}
