package kr.co.pocketledger;

import android.content.Context;
import android.graphics.Insets;
import android.os.Build;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;

/* loaded from: classes.dex */
final class UiPalette {
    final int accent;
    final int background;
    final int blue;
    final int info;
    final int infoText;
    final int ink;
    final int line;
    final int listInk;
    final int listMuted;
    final int muted;
    final int navMuted;
    final int navSelected;
    final int panel;
    final int red;
    final int saturday;
    final int save;
    final int sunday;
    final int surface;
    final int tabMuted;
    final int totalLabel;
    final int weekday;

    UiPalette(Context context) {
        this.surface = context.getColor(R.color.ledger_surface);
        this.background = context.getColor(R.color.ledger_background);
        this.ink = context.getColor(R.color.ledger_ink);
        this.muted = context.getColor(R.color.ledger_muted);
        this.line = context.getColor(R.color.ledger_line);
        this.panel = context.getColor(R.color.ledger_panel);
        this.info = context.getColor(R.color.ledger_info);
        this.red = context.getColor(AppSettings.value(context, "color_set", "A").equals("B") ? R.color.ledger_blue : R.color.ledger_red);
        this.blue = context.getColor(AppSettings.value(context, "color_set", "A").equals("B") ? R.color.ledger_red : R.color.ledger_blue);
        this.accent = context.getColor(R.color.ledger_accent);
        this.save = context.getColor(R.color.ledger_save);
        this.listInk = context.getColor(R.color.ledger_list_ink);
        this.listMuted = context.getColor(R.color.ledger_list_muted);
        this.tabMuted = context.getColor(R.color.ledger_tab_muted);
        this.navMuted = context.getColor(R.color.ledger_nav_muted);
        this.totalLabel = context.getColor(R.color.ledger_total_label);
        this.navSelected = context.getColor(R.color.ledger_nav_selected);
        this.infoText = context.getColor(R.color.ledger_info_text);
        this.saturday = context.getColor(R.color.ledger_saturday);
        this.sunday = context.getColor(R.color.ledger_sunday);
        this.weekday = context.getColor(R.color.ledger_weekday_badge);
    }

    static WindowInsets applyInsets(View view, WindowInsets windowInsets) {
        if (Build.VERSION.SDK_INT < 30) {
            view.setPadding(windowInsets.getSystemWindowInsetLeft(), windowInsets.getSystemWindowInsetTop(), windowInsets.getSystemWindowInsetRight(), Math.min(windowInsets.getSystemWindowInsetBottom(), windowInsets.getStableInsetBottom()));
            return windowInsets;
        }
        Insets insets = windowInsets.getInsets(WindowInsets.Type.systemBars());
        view.setPadding(insets.left, insets.top, insets.right, insets.bottom);
        return windowInsets;
    }

    void configureWindow(Window window) {
        window.setNavigationBarColor(Build.VERSION.SDK_INT < 27 ? -13618117 : this.surface);
        if (Build.VERSION.SDK_INT >= 27) {
            int systemUiVisibility = window.getDecorView().getSystemUiVisibility();
            window.getDecorView().setSystemUiVisibility((window.getContext().getResources().getConfiguration().uiMode & 48) == 32 ? systemUiVisibility & (-17) : systemUiVisibility | 16);
        }
    }
}
