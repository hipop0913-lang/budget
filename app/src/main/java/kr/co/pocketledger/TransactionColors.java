package kr.co.pocketledger;

import android.content.Context;
import android.view.ContextThemeWrapper;

/* loaded from: classes.dex */
final class TransactionColors {
    TransactionColors() {
    }

    static int color(Context context, int i) {
        UiPalette uiPalette = new UiPalette(context);
        return i == 1 ? uiPalette.blue : i == 0 ? uiPalette.red : context.getColor(R.color.ledger_transfer);
    }

    static int entryTheme(Context context, int i) {
        int color = color(context, i);
        return color == context.getColor(R.color.ledger_blue) ? R.style.TransactionBlueEntryTheme : color == context.getColor(R.color.ledger_red) ? R.style.TransactionOrangeEntryTheme : R.style.TransactionGrayEntryTheme;
    }

    static int theme(Context context, int i) {
        return i == context.getColor(R.color.ledger_blue) ? R.style.TransactionBlueTheme : i == context.getColor(R.color.ledger_red) ? R.style.TransactionOrangeTheme : i == context.getColor(R.color.ledger_transfer) ? R.style.TransactionGrayTheme : R.style.AppTheme;
    }

    static Context themed(Context context, int i) {
        return new ContextThemeWrapper(context, theme(context, i));
    }
}
