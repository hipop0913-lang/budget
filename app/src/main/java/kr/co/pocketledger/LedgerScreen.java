package kr.co.pocketledger;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Function;

/* loaded from: classes.dex */
class LedgerScreen extends AlertDialog {
    private static final Map<Activity, List<LedgerScreen>> OPEN = new WeakHashMap();
    final Activity activity;
    final UiPalette colors;
    Button negative;
    EditText pendingKeyboard;
    Button positive;
    final LinearLayout root;

    LedgerScreen(Activity activity) {
        super(activity, R.style.EntryTheme);
        this.activity = activity;
        UiPalette uiPalette = new UiPalette(activity);
        this.colors = uiPalette;
        LinearLayout col = col();
        this.root = col;
        col.setBackgroundColor(uiPalette.surface);
        col.setFocusableInTouchMode(true);
        col.setOnApplyWindowInsetsListener(new BulkEntrySelection$$ExternalSyntheticLambda18());
        this.negative = button("닫기", new LedgerScreen$$ExternalSyntheticLambda0(this));
    }

    static void closeAll(Activity activity) {
        List<LedgerScreen> list = OPEN.get(activity);
        if (list != null) {
            ArrayList arrayList = new ArrayList(list);
            Collections.reverse(arrayList);
            Iterator it = arrayList.iterator();
            while (it.hasNext()) {
                ((LedgerScreen) it.next()).dismiss();
            }
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$keyboard$2(EditText editText) {
        InputMethodManager inputMethodManager;
        if (isShowing() && editText.hasFocus() && (inputMethodManager = (InputMethodManager) this.activity.getSystemService("input_method")) != null) {
            inputMethodManager.showSoftInput(editText, 1);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$navigation$3(int i) {
        closeAll(this.activity);
        Activity activity = this.activity;
        if (activity instanceof MainActivity) {
            ((MainActivity) activity).lambda$render$17(i);
        }
    }

    static /* synthetic */ List lambda$onCreate$0(Activity activity) {
        return new ArrayList();
    }

    Button button(String str, final Runnable runnable) {
        Button button = new Button(this.activity);
        button.setText(str);
        button.setTextSize(14.0f);
        button.setTextColor(this.colors.ink);
        button.setAllCaps(false);
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setMinHeight(0);
        button.setMinimumHeight(0);
        button.setPadding(dp(8), 0, dp(8), 0);
        button.setBackgroundColor(0);
        button.setOnClickListener(new View.OnClickListener() { // from class: kr.co.pocketledger.LedgerScreen$$ExternalSyntheticLambda4
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                runnable.run();
            }
        });
        return button;
    }

    LinearLayout col() {
        LinearLayout linearLayout = new LinearLayout(this.activity);
        linearLayout.setOrientation(1);
        return linearLayout;
    }

    @Override // android.app.Dialog, android.content.DialogInterface
    public void dismiss() {
        hideKeyboard();
        super.dismiss();
        Map<Activity, List<LedgerScreen>> map = OPEN;
        List<LedgerScreen> list = map.get(this.activity);
        if (list != null) {
            list.remove(this);
            if (list.isEmpty()) {
                map.remove(this.activity);
            }
        }
    }

    void divider(LinearLayout linearLayout) {
        View view = new View(this.activity);
        view.setBackgroundColor(this.colors.line);
        linearLayout.addView(view, new LinearLayout.LayoutParams(-1, dp(1)));
    }

    int dp(int i) {
        return Math.round(i * this.activity.getResources().getDisplayMetrics().density);
    }

    void failure(String str) {
        Toast.makeText(this.activity, str, 1).show();
    }

    @Override // android.app.AlertDialog
    public Button getButton(int i) {
        return i == -1 ? this.positive : this.negative;
    }

    void hideKeyboard() {
        this.pendingKeyboard = null;
        InputMethodManager inputMethodManager = (InputMethodManager) this.activity.getSystemService("input_method");
        if (inputMethodManager != null) {
            inputMethodManager.hideSoftInputFromWindow(this.root.getWindowToken(), 0);
        }
    }

    Button icon(int i, String str, Runnable runnable) {
        Button button = button("", runnable);
        button.setContentDescription(str);
        Drawable drawable = this.activity.getDrawable(i);
        drawable.setTint(this.colors.ink);
        drawable.setBounds(0, 0, dp(22), dp(22));
        button.setCompoundDrawables(drawable, null, null, null);
        button.setPadding(dp(12), 0, dp(10), 0);
        return button;
    }

    void keyboard(final EditText editText) {
        this.pendingKeyboard = editText;
        editText.requestFocus();
        getWindow().setSoftInputMode(20);
        editText.post(new Runnable() { // from class: kr.co.pocketledger.LedgerScreen$$ExternalSyntheticLambda2
            @Override // java.lang.Runnable
            public final void run() {
                LedgerScreen.this.lambda$keyboard$2(editText);
            }
        });
    }

    void navigation() {
        LinearLayout row = row();
        String[] strArr = {"가계부", "통계", "자산", "더보기"};
        int[] iArr = {R.drawable.ic_records, R.drawable.ic_statistics, R.drawable.ic_coins, R.drawable.ic_more};
        for (int i_ = 0; i_ < 4; i_++) {
            final int i = i_;
            Button button = button(strArr[i], new Runnable() { // from class: kr.co.pocketledger.LedgerScreen$$ExternalSyntheticLambda3
                @Override // java.lang.Runnable
                public final void run() {
                    LedgerScreen.this.lambda$navigation$3(i);
                }
            });
            button.setTextSize(11.0f);
            UiPalette uiPalette = this.colors;
            button.setTextColor(i == 3 ? uiPalette.accent : uiPalette.muted);
            Drawable drawable = this.activity.getDrawable(iArr[i]);
            UiPalette uiPalette2 = this.colors;
            drawable.setTint(i == 3 ? uiPalette2.accent : uiPalette2.muted);
            drawable.setBounds(0, 0, dp(21), dp(21));
            button.setCompoundDrawables(null, drawable, null, null);
            button.setCompoundDrawablePadding(dp(4));
            row.addView(button, new LinearLayout.LayoutParams(0, dp(51), 1.0f));
        }
        divider(this.root);
        this.root.addView(row);
    }

    @Override // android.app.AlertDialog, android.app.Dialog
    protected void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        OPEN.computeIfAbsent(this.activity, new Function() { // from class: kr.co.pocketledger.LedgerScreen$$ExternalSyntheticLambda1
            @Override // java.util.function.Function
            public final Object apply(Object obj) {
                return LedgerScreen.lambda$onCreate$0((Activity) obj);
            }
        }).add(this);
        setContentView(this.root, new ViewGroup.LayoutParams(-1, -1));
        Window window = getWindow();
        window.clearFlags(131080);
        this.colors.configureWindow(window);
        if (AppLock.enabled(this.activity)) {
            window.addFlags(8192);
        }
        window.setLayout(-1, -1);
        window.setBackgroundDrawable(new ColorDrawable(this.colors.surface));
        window.getDecorView().setPadding(0, 0, 0, 0);
        window.setSoftInputMode(18);
        this.root.requestFocus();
    }

    @Override // android.app.Dialog, android.view.Window.Callback
    public void onWindowFocusChanged(boolean z) {
        EditText editText;
        super.onWindowFocusChanged(z);
        if (z && (editText = this.pendingKeyboard) != null && editText.hasFocus()) {
            keyboard(this.pendingKeyboard);
        }
    }

    LinearLayout row() {
        LinearLayout linearLayout = new LinearLayout(this.activity);
        linearLayout.setGravity(16);
        linearLayout.setBaselineAligned(false);
        return linearLayout;
    }

    GradientDrawable shape(int i, int i2) {
        GradientDrawable gradientDrawable = new GradientDrawable();
        gradientDrawable.setColor(i);
        gradientDrawable.setCornerRadius(dp(i2));
        return gradientDrawable;
    }

    TextView text(String str, int i, int i2) {
        TextView textView = new TextView(this.activity);
        textView.setText(str);
        textView.setTextSize(i);
        textView.setTextColor(i2);
        textView.setIncludeFontPadding(false);
        return textView;
    }

    LinearLayout toolbar(String str, Runnable runnable) {
        LinearLayout row = row();
        row.addView(icon(R.drawable.ic_back, "분류 뒤로", runnable), new LinearLayout.LayoutParams(dp(44), dp(42)));
        row.addView(text(str, 16, this.colors.ink), new LinearLayout.LayoutParams(0, -2, 1.0f));
        this.root.addView(row, new LinearLayout.LayoutParams(-1, dp(42)));
        divider(this.root);
        return row;
    }
}
