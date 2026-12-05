package kr.co.pocketledger;

import android.app.Activity;
import android.app.DatePickerDialog;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.WindowInsets;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.DatePicker;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.SpinnerAdapter;
import android.widget.TextView;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;

/* loaded from: classes.dex */
public class SearchActivity extends Activity {
    private Spinner account;
    private Spinner category;
    private UiPalette colors;
    private LedgerDb db;
    private LinearLayout details;
    private TextView error;
    private EditText from;
    private EditText max;
    private EditText min;
    private EditText query;
    private LinearLayout results;
    private EditText tag;
    private EditText to;
    private final List<String> names = new ArrayList();
    private final List<Boolean> types = new ArrayList();

    private LinearLayout col() {
        LinearLayout linearLayout = new LinearLayout(this);
        linearLayout.setOrientation(1);
        return linearLayout;
    }

    private void date(final EditText editText) {
        editText.setFocusable(false);
        editText.setOnClickListener(new View.OnClickListener() { // from class: kr.co.pocketledger.SearchActivity$$ExternalSyntheticLambda6
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                SearchActivity.this.lambda$date$2(editText, view);
            }
        });
        editText.setOnLongClickListener(new View.OnLongClickListener() { // from class: kr.co.pocketledger.SearchActivity$$ExternalSyntheticLambda7
            @Override // android.view.View.OnLongClickListener
            public final boolean onLongClick(View view) {
                return SearchActivity.lambda$date$3(editText, view);
            }
        });
    }

    private int dp(int i) {
        return Math.round(i * getResources().getDisplayMetrics().density);
    }

    private void field(String str, View view) {
        LinearLayout row = row();
        TextView text = text(str, 14, this.colors.muted);
        text.setGravity(16);
        text.setIncludeFontPadding(false);
        row.addView(text, new LinearLayout.LayoutParams(dp(52), dp(56)));
        FrameLayout frameLayout = new FrameLayout(this);
        frameLayout.addView(view, new FrameLayout.LayoutParams(-1, dp(48), 16));
        View view2 = new View(this);
        view2.setBackgroundColor(this.colors.line);
        FrameLayout.LayoutParams layoutParams = new FrameLayout.LayoutParams(-1, dp(1), 80);
        layoutParams.bottomMargin = dp(4);
        frameLayout.addView(view2, layoutParams);
        row.addView(frameLayout, new LinearLayout.LayoutParams(0, dp(56), 1.0f));
        this.details.addView(row);
    }

    private Button icon(int i, String str, final Runnable runnable) {
        Button button = new Button(this);
        button.setContentDescription(str);
        button.setBackgroundColor(0);
        Drawable drawable = getDrawable(i);
        drawable.setTint(this.colors.ink);
        drawable.setBounds(0, 0, dp(24), dp(24));
        button.setCompoundDrawables(drawable, null, null, null);
        button.setPadding(dp(12), dp(12), dp(12), dp(12));
        button.setOnClickListener(new View.OnClickListener() { // from class: kr.co.pocketledger.SearchActivity$$ExternalSyntheticLambda5
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                runnable.run();
            }
        });
        return button;
    }

    private EditText input(String str, String str2) {
        EditText editText = new EditText(this);
        editText.setSingleLine();
        editText.setTextColor(this.colors.ink);
        editText.setHintTextColor(this.colors.muted);
        editText.setTextSize(14.0f);
        editText.setHint(str);
        editText.setContentDescription(str2);
        editText.setPadding(dp(4), 0, dp(4), 0);
        editText.setMinimumHeight(dp(48));
        editText.setGravity(16);
        editText.setIncludeFontPadding(false);
        editText.setBackgroundColor(0);
        return editText;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$date$2(final EditText editText, View view) {
        LocalDate now = editText.length() == 0 ? LocalDate.now() : LocalDate.parse(editText.getText());
        new InstantDatePicker(this, new DatePickerDialog.OnDateSetListener() { // from class: kr.co.pocketledger.SearchActivity$$ExternalSyntheticLambda4
            @Override // android.app.DatePickerDialog.OnDateSetListener
            public final void onDateSet(DatePicker datePicker, int i, int i2, int i3) {
                editText.setText(LocalDate.of(i, i2 + 1, i3).toString());
            }
        }, now.getYear(), now.getMonthValue() - 1, now.getDayOfMonth()).show();
    }

    static /* synthetic */ boolean lambda$date$3(EditText editText, View view) {
        editText.setText("");
        return true;
    }

    static /* synthetic */ WindowInsets lambda$onCreate$4(View view, WindowInsets windowInsets) {
        view.setPadding(windowInsets.getSystemWindowInsetLeft(), windowInsets.getSystemWindowInsetTop(), windowInsets.getSystemWindowInsetRight(), windowInsets.getSystemWindowInsetBottom());
        return windowInsets;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreate$5() {
        LinearLayout linearLayout = this.details;
        linearLayout.setVisibility(linearLayout.getVisibility() == 8 ? 0 : 8);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreate$6(View view) {
        EditText[] editTextArr = {this.from, this.to, this.min, this.max, this.tag};
        for (int i = 0; i < 5; i++) {
            editTextArr[i].setText("");
        }
        this.account.setSelection(0);
        this.category.setSelection(0);
        update();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$update$7(Entry entry, View view) {
        setResult(-1, new Intent().putExtra("entryId", entry.id));
        finish();
    }

    private LinearLayout row() {
        LinearLayout linearLayout = new LinearLayout(this);
        linearLayout.setGravity(16);
        linearLayout.setBaselineAligned(false);
        return linearLayout;
    }

    private TextView text(String str, int i, int i2) {
        TextView textView = new TextView(this);
        textView.setText(str);
        textView.setTextSize(i);
        textView.setTextColor(i2);
        return textView;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void update() {
        String str;
        String str2;
        String str3;
        Iterator<Entry> it;
        int i;
        this.results.removeAllViews();
        this.error.setVisibility(8);
        String lowerCase = value(this.query).toLowerCase(Locale.ROOT);
        String value = value(this.from);
        String value2 = value(this.to);
        String value3 = value(this.min);
        String value4 = value(this.max);
        String value5 = value(this.tag);
        try {
            long number = !value3.isEmpty() ? MoneyInput.number(value3) : 0L;
            long number2 = !value4.isEmpty() ? MoneyInput.number(value4) : Long.MAX_VALUE;
            if (number < 0 || ((!value3.isEmpty() && number > 999999999999L) || ((!value4.isEmpty() && number2 > 999999999999L) || number > number2))) {
                throw new IllegalArgumentException();
            }
            if (!value.isEmpty() && !value2.isEmpty() && value.compareTo(value2) > 0) {
                throw new IllegalStateException();
            }
            if (lowerCase.isEmpty() && value.isEmpty() && value2.isEmpty() && value3.isEmpty() && value4.isEmpty() && value5.isEmpty() && this.account.getSelectedItemPosition() == 0 && this.category.getSelectedItemPosition() == 0) {
                return;
            }
            Iterator<Entry> it2 = this.db.all().iterator();
            int i2 = 0;
            while (it2.hasNext()) {
                final Entry next = it2.next();
                String localDate = next.date.toString();
                int selectedItemPosition = this.category.getSelectedItemPosition();
                if ((value.isEmpty() || localDate.compareTo(value) >= 0) && (value2.isEmpty() || localDate.compareTo(value2) <= 0)) {
                    str = value;
                    str2 = value2;
                    if (next.amount >= number && next.amount <= number2 && (this.account.getSelectedItemPosition() <= 0 || next.account.equals(this.account.getSelectedItem().toString()) || next.toAccount.equals(this.account.getSelectedItem().toString()))) {
                        if (selectedItemPosition > 0) {
                            int i3 = selectedItemPosition - 1;
                            if (next.category.equals(this.names.get(i3))) {
                                if (next.income != this.types.get(i3).booleanValue()) {
                                }
                            }
                        }
                        if ((next.searchable() + " " + this.db.displayCategory(next.income, next.category)).toLowerCase(Locale.ROOT).contains(lowerCase)) {
                            HashSet hashSet = new HashSet();
                            String[] split = next.note.toLowerCase(Locale.ROOT).split("[\\s,]+");
                            int length = split.length;
                            str3 = lowerCase;
                            int i4 = 0;
                            while (true) {
                                it = it2;
                                if (i4 >= length) {
                                    break;
                                }
                                int i5 = i4;
                                String str4 = split[i5];
                                int i6 = i2;
                                if (str4.startsWith("#")) {
                                    hashSet.add(str4.replaceFirst("^#+", ""));
                                }
                                i4 = i5 + 1;
                                it2 = it;
                                i2 = i6;
                            }
                            i = i2;
                            String[] split2 = next.tags.toLowerCase(Locale.ROOT).split("[\\s,]+");
                            int length2 = split2.length;
                            int i7 = 0;
                            while (i7 < length2) {
                                String[] strArr = split2;
                                String str5 = strArr[i7];
                                if (!str5.isEmpty()) {
                                    hashSet.add(str5.replaceFirst("^#+", ""));
                                }
                                i7++;
                                split2 = strArr;
                            }
                            boolean z = true;
                            for (String str6 : value5.toLowerCase(Locale.ROOT).split("[\\s,]+")) {
                                if (!str6.isEmpty() && !hashSet.contains(str6.replaceFirst("^#+", ""))) {
                                    z = false;
                                }
                            }
                            if (z) {
                                i2 = i + 1;
                                LinearLayout col = col();
                                col.setBackgroundColor(this.colors.surface);
                                col.setPadding(dp(16), dp(12), dp(16), dp(12));
                                col.addView(text(localDate + " · " + this.db.displayCategory(next.income, next.category) + " · " + next.account + (next.transfer ? " → " + next.toAccount : ""), 12, this.colors.muted));
                                col.addView(text(!next.remark.isEmpty() ? next.contentDisplay() : next.note.isEmpty() ? next.counterparty.isEmpty() ? next.category : next.counterparty : next.note, 16, this.colors.ink));
                                if (!next.counterparty.isEmpty() && (!next.note.isEmpty() || !next.remark.isEmpty())) {
                                    col.addView(text((next.income ? "수입처 · " : "지출처 · ") + next.counterparty, 12, this.colors.muted));
                                }
                                col.addView(text((next.transfer ? "↔ " : next.income ? "+" : "−") + NumberFormat.getIntegerInstance(Locale.KOREA).format(next.amount) + "원", 15, next.transfer ? getColor(R.color.ledger_transfer) : next.income ? -13140528 : this.colors.red));
                                col.setContentDescription("내역 수정 " + next.id);
                                col.setFocusable(true);
                                col.setOnClickListener(new View.OnClickListener() { // from class: kr.co.pocketledger.SearchActivity$$ExternalSyntheticLambda8
                                    @Override // android.view.View.OnClickListener
                                    public final void onClick(View view) {
                                        SearchActivity.this.lambda$update$7(next, view);
                                    }
                                });
                                this.results.addView(col);
                                View view = new View(this);
                                view.setBackgroundColor(this.colors.line);
                                this.results.addView(view, new LinearLayout.LayoutParams(-1, dp(1)));
                                value = str;
                                value2 = str2;
                                lowerCase = str3;
                                it2 = it;
                            } else {
                                value = str;
                                value2 = str2;
                                lowerCase = str3;
                                it2 = it;
                                i2 = i;
                            }
                        }
                    }
                    str3 = lowerCase;
                } else {
                    str3 = lowerCase;
                    str = value;
                    str2 = value2;
                }
                it = it2;
                i = i2;
                value = str;
                value2 = str2;
                lowerCase = str3;
                it2 = it;
                i2 = i;
            }
            if (i2 == 0) {
                TextView text = text("조건에 맞는 내역이 없습니다.", 14, this.colors.muted);
                text.setPadding(dp(20), dp(32), dp(20), dp(32));
                this.results.addView(text);
            }
        } catch (Exception e) {
            this.error.setText(e instanceof IllegalStateException ? "시작일은 종료일보다 늦을 수 없습니다." : "최소·최대 금액 범위를 확인해주세요.");
            this.error.setVisibility(0);
        }
    }

    private String value(EditText editText) {
        return editText.getText().toString().trim();
    }

    private void weighted(LinearLayout linearLayout, View view) {
        linearLayout.addView(view, new LinearLayout.LayoutParams(0, -2, 1.0f));
    }

    @Override // android.app.Activity, android.view.ContextThemeWrapper, android.content.ContextWrapper
    protected void attachBaseContext(Context context) {
        super.attachBaseContext(AppSettings.wrap(context));
    }

    @Override // android.app.Activity
    public void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        UiPalette uiPalette = new UiPalette(this);
        this.colors = uiPalette;
        uiPalette.configureWindow(getWindow());
        this.db = new LedgerDb(this);
        LinearLayout col = col();
        col.setBackgroundColor(this.colors.background);
        col.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() { // from class: kr.co.pocketledger.SearchActivity$$ExternalSyntheticLambda0
            @Override // android.view.View.OnApplyWindowInsetsListener
            public final WindowInsets onApplyWindowInsets(View view, WindowInsets windowInsets) {
                return SearchActivity.lambda$onCreate$4(view, windowInsets);
            }
        });
        setContentView(col);
        LinearLayout row = row();
        row.setBackgroundColor(this.colors.surface);
        row.addView(icon(R.drawable.ic_back, "검색 닫기", new Runnable() { // from class: kr.co.pocketledger.SearchActivity$$ExternalSyntheticLambda1
            @Override // java.lang.Runnable
            public final void run() {
                SearchActivity.this.finish();
            }
        }), new LinearLayout.LayoutParams(dp(48), dp(56)));
        weighted(row, text("검색", 19, this.colors.ink));
        row.addView(icon(R.drawable.ic_settings, "상세 설정", new Runnable() { // from class: kr.co.pocketledger.SearchActivity$$ExternalSyntheticLambda2
            @Override // java.lang.Runnable
            public final void run() {
                SearchActivity.this.lambda$onCreate$5();
            }
        }), new LinearLayout.LayoutParams(dp(48), dp(56)));
        col.addView(row);
        LinearLayout row2 = row();
        row2.setPadding(dp(12), dp(12), dp(12), dp(12));
        row2.setBackgroundColor(this.colors.surface);
        LinearLayout row3 = row();
        row3.setPadding(dp(10), 0, dp(8), 0);
        GradientDrawable gradientDrawable = new GradientDrawable();
        gradientDrawable.setColor(this.colors.background);
        gradientDrawable.setCornerRadius(dp(12));
        boolean z = true;
        gradientDrawable.setStroke(dp(1), this.colors.line);
        row3.setBackground(gradientDrawable);
        ImageView imageView = new ImageView(this);
        imageView.setImageResource(R.drawable.ic_search);
        imageView.setImageTintList(ColorStateList.valueOf(this.colors.ink));
        row3.addView(imageView, new LinearLayout.LayoutParams(dp(24), dp(24)));
        EditText input = input("", "검색어");
        this.query = input;
        input.setBackgroundColor(0);
        weighted(row3, this.query);
        row2.addView(row3, new LinearLayout.LayoutParams(-1, dp(48)));
        col.addView(row2);
        ScrollView scrollView = new ScrollView(this);
        LinearLayout col2 = col();
        scrollView.addView(col2);
        col.addView(scrollView, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        LinearLayout col3 = col();
        this.details = col3;
        col3.setBackgroundColor(this.colors.surface);
        this.details.setPadding(dp(24), dp(8), dp(20), dp(8));
        this.details.setVisibility(8);
        col2.addView(this.details);
        this.from = input("시작일", "시작일");
        this.to = input("종료일", "종료일");
        date(this.from);
        date(this.to);
        LinearLayout row4 = row();
        weighted(row4, this.from);
        row4.addView(text("~", 14, this.colors.muted));
        weighted(row4, this.to);
        field("기간", row4);
        this.account = new Spinner(this);
        ArrayList arrayList = new ArrayList();
        arrayList.add("전체");
        Iterator<Asset> it = this.db.assets().list(true).iterator();
        while (it.hasNext()) {
            arrayList.add(it.next().name);
        }
        for (Entry entry : this.db.all()) {
            if (!arrayList.contains(entry.account)) {
                arrayList.add(entry.account);
            }
            if (entry.transfer && !arrayList.contains(entry.toAccount)) {
                arrayList.add(entry.toAccount);
            }
        }
        this.account.setAdapter((SpinnerAdapter) new ArrayAdapter(this, R.layout.search_spinner_item, arrayList));
        this.account.setContentDescription("검색 자산");
        field("자산", this.account);
        this.category = new Spinner(this);
        ArrayList arrayList2 = new ArrayList();
        arrayList2.add("전체");
        boolean[] zArr = {false, true};
        for (int i = 0; i < 2; i++) {
            boolean z2 = zArr[i];
            for (String str : this.db.categories(z2)) {
                boolean z3 = z;
                arrayList2.add((z2 ? "수입 · " : "지출 · ") + this.db.displayCategory(z2, str));
                this.names.add(str);
                this.types.add(Boolean.valueOf(z2));
                z = z3;
            }
        }
        boolean z4 = z;
        this.category.setAdapter((SpinnerAdapter) new ArrayAdapter(this, R.layout.search_spinner_item, arrayList2));
        this.category.setContentDescription("검색 분류");
        field("분류", this.category);
        this.min = input("최소", "최소 금액");
        this.max = input("최대", "최대 금액");
        this.min.setInputType(2);
        this.max.setInputType(2);
        MoneyInput.attach(this.min, false);
        MoneyInput.attach(this.max, false);
        LinearLayout row5 = row();
        weighted(row5, this.min);
        row5.addView(text("~", 14, this.colors.muted));
        weighted(row5, this.max);
        field("금액", row5);
        EditText input2 = input("#태그", "태그 검색");
        this.tag = input2;
        field("태그", input2);
        Button button = new Button(this);
        button.setText("조건 초기화");
        button.setTextSize(12.0f);
        button.setBackgroundColor(0);
        button.setOnClickListener(new View.OnClickListener() { // from class: kr.co.pocketledger.SearchActivity$$ExternalSyntheticLambda3
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                SearchActivity.this.lambda$onCreate$6(view);
            }
        });
        this.details.addView(button);
        TextView text = text("", 13, -5162186);
        this.error = text;
        text.setPadding(dp(16), dp(8), dp(16), dp(8));
        this.error.setVisibility(8);
        col2.addView(this.error);
        LinearLayout col4 = col();
        this.results = col4;
        col2.addView(col4);
        if (bundle != null) {
            EditText[] editTextArr = new EditText[6];
            editTextArr[0] = this.query;
            editTextArr[z4 ? 1 : 0] = this.from;
            editTextArr[2] = this.to;
            editTextArr[3] = this.min;
            editTextArr[4] = this.max;
            editTextArr[5] = this.tag;
            for (int i2 = 0; i2 < 6; i2++) {
                editTextArr[i2].setText(bundle.getString("field" + i2, ""));
            }
            this.account.setSelection(bundle.getInt("account"));
            this.category.setSelection(bundle.getInt("category"));
            this.details.setVisibility(bundle.getBoolean("details") ? 0 : 8);
        }
        TextWatcher textWatcher = new TextWatcher() { // from class: kr.co.pocketledger.SearchActivity.1
            @Override // android.text.TextWatcher
            public void afterTextChanged(Editable editable) {
            }

            @Override // android.text.TextWatcher
            public void beforeTextChanged(CharSequence charSequence, int i3, int i4, int i5) {
            }

            @Override // android.text.TextWatcher
            public void onTextChanged(CharSequence charSequence, int i3, int i4, int i5) {
                SearchActivity.this.update();
            }
        };
        EditText[] editTextArr2 = new EditText[6];
        editTextArr2[0] = this.query;
        editTextArr2[z4 ? 1 : 0] = this.from;
        editTextArr2[2] = this.to;
        editTextArr2[3] = this.min;
        editTextArr2[4] = this.max;
        editTextArr2[5] = this.tag;
        for (int i3 = 0; i3 < 6; i3++) {
            editTextArr2[i3].addTextChangedListener(textWatcher);
        }
        AdapterView.OnItemSelectedListener onItemSelectedListener = new AdapterView.OnItemSelectedListener() { // from class: kr.co.pocketledger.SearchActivity.2
            @Override // android.widget.AdapterView.OnItemSelectedListener
            public void onItemSelected(AdapterView<?> adapterView, View view, int i4, long j) {
                SearchActivity.this.update();
            }

            @Override // android.widget.AdapterView.OnItemSelectedListener
            public void onNothingSelected(AdapterView<?> adapterView) {
            }
        };
        this.account.setOnItemSelectedListener(onItemSelectedListener);
        this.category.setOnItemSelectedListener(onItemSelectedListener);
        update();
        this.query.requestFocus();
    }

    @Override // android.app.Activity
    public void onDestroy() {
        this.db.close();
        super.onDestroy();
    }

    @Override // android.app.Activity
    protected void onResume() {
        super.onResume();
        AppLock.enforce(this);
    }

    @Override // android.app.Activity
    public void onSaveInstanceState(Bundle bundle) {
        super.onSaveInstanceState(bundle);
        EditText[] editTextArr = {this.query, this.from, this.to, this.min, this.max, this.tag};
        for (int i = 0; i < 6; i++) {
            bundle.putString("field" + i, value(editTextArr[i]));
        }
        bundle.putInt("account", this.account.getSelectedItemPosition());
        bundle.putInt("category", this.category.getSelectedItemPosition());
        bundle.putBoolean("details", this.details.getVisibility() == 0);
    }
}
