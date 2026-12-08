package kr.co.pocketledger;

import android.content.Context;
import android.text.SpannableString;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.util.DisplayMetrics;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AbsListView;
import android.widget.AutoCompleteTextView;
import android.widget.BaseAdapter;
import android.widget.Filter;
import android.widget.Filterable;
import android.widget.TextView;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.function.IntSupplier;

/* loaded from: classes.dex */
final class InputHistory extends BaseAdapter implements Filterable {
    private final IntSupplier color;
    private final String column;
    private final Context context;
    private Filter filter;
    private volatile List<String> values = Collections.emptyList();
    private List<String> matches = Collections.emptyList();
    private String query = "";
    private WeakReference<AutoCompleteTextView> owner = new WeakReference<>(null);

    private static final class Result {
        final List<String> matches;
        final String query;

        Result(String str, List<String> list) {
            this.query = str;
            this.matches = list;
        }
    }

    InputHistory(Context context, LedgerDb ledgerDb, String str, IntSupplier intSupplier) {
        this.context = context;
        this.column = str;
        this.color = intSupplier;
        reload(ledgerDb);
    }

    static List<String> matching(List<String> list, String str) {
        String lowerCase = str.trim().toLowerCase(Locale.ROOT);
        ArrayList arrayList = new ArrayList();
        if (!lowerCase.isEmpty()) {
            for (String str2 : list) {
                if (str2.toLowerCase(Locale.ROOT).contains(lowerCase)) {
                    arrayList.add(str2);
                    if (arrayList.size() == 8) {
                        break;
                    }
                }
            }
        }
        return arrayList;
    }

    void bind(AutoCompleteTextView autoCompleteTextView) {
        this.owner = new WeakReference<>(autoCompleteTextView);
    }

    @Override // android.widget.Adapter
    public int getCount() {
        return this.matches.size();
    }

    @Override // android.widget.Filterable
    public Filter getFilter() {
        if (this.filter == null) {
            this.filter = new Filter() { // from class: kr.co.pocketledger.InputHistory.1
                @Override // android.widget.Filter
                public CharSequence convertResultToString(Object obj) {
                    return obj.toString();
                }

                @Override // android.widget.Filter
                protected Filter.FilterResults performFiltering(CharSequence charSequence) {
                    String lowerCase = charSequence == null ? "" : charSequence.toString().trim().toLowerCase(Locale.ROOT);
                    List<String> matching = InputHistory.matching(InputHistory.this.values, lowerCase);
                    Filter.FilterResults filterResults = new Filter.FilterResults();
                    filterResults.values = new Result(lowerCase, matching);
                    filterResults.count = matching.size();
                    return filterResults;
                }

                @Override // android.widget.Filter
                protected void publishResults(CharSequence charSequence, Filter.FilterResults filterResults) {
                    Result result = (Result) filterResults.values;
                    InputHistory.this.query = result.query;
                    InputHistory.this.matches = result.matches;
                    AutoCompleteTextView autoCompleteTextView = (AutoCompleteTextView) InputHistory.this.owner.get();
                    if (autoCompleteTextView != null) {
                        autoCompleteTextView.setDropDownHeight((Math.min(3, InputHistory.this.matches.size()) * InputHistory.this.rowHeight()) + Math.round(InputHistory.this.context.getResources().getDisplayMetrics().density * 2.0f));
                    }
                    InputHistory.this.notifyDataSetChanged();
                }
            };
        }
        return this.filter;
    }

    @Override // android.widget.Adapter
    public String getItem(int i) {
        return this.matches.get(i);
    }

    @Override // android.widget.Adapter
    public long getItemId(int i) {
        return i;
    }

    @Override // android.widget.Adapter
    public View getView(int i, View view, ViewGroup viewGroup) {
        TextView textView = view instanceof TextView ? (TextView) view : new TextView(this.context);
        UiPalette uiPalette = new UiPalette(this.context);
        textView.setTextSize(14.0f);
        textView.setTextColor(uiPalette.ink);
        textView.setGravity(16);
        textView.setSingleLine(true);
        textView.setIncludeFontPadding(false);
        textView.setEllipsize(TextUtils.TruncateAt.END);
        int round = Math.round(this.context.getResources().getDisplayMetrics().density * 12.0f);
        textView.setPadding(round, 0, round, 0);
        textView.setMinHeight(rowHeight());
        textView.setLayoutParams(new AbsListView.LayoutParams(-1, rowHeight()));
        textView.setBackgroundColor(uiPalette.surface);
        String item = getItem(i);
        SpannableString spannableString = new SpannableString(item);
        int indexOf = item.toLowerCase(Locale.ROOT).indexOf(this.query);
        if (!this.query.isEmpty() && indexOf >= 0 && indexOf < item.length()) {
            int min = Math.min(item.length(), this.query.length() + indexOf);
            spannableString.setSpan(new ForegroundColorSpan(this.color.getAsInt()), indexOf, min, 33);
            spannableString.setSpan(new StyleSpan(1), indexOf, min, 33);
        }
        textView.setText(spannableString);
        return textView;
    }

    void reload(LedgerDb ledgerDb) {
        LinkedHashSet linkedHashSet = new LinkedHashSet();
        for (Entry entry : ledgerDb.all()) {
            String trim = (this.column.equals("party") ? entry.counterparty : this.column.equals("memo") ? entry.memo : entry.note).trim();
            if (!trim.isEmpty()) {
                linkedHashSet.add(trim);
            }
        }
        this.values = new ArrayList(linkedHashSet);
    }

    int rowHeight() {
        DisplayMetrics displayMetrics = this.context.getResources().getDisplayMetrics();
        return Math.max(Math.round(displayMetrics.density * 32.0f), Math.round((displayMetrics.scaledDensity * 14.0f * 1.4f) + (displayMetrics.density * 8.0f)));
    }

    List<String> suggestions(String str) {
        return matching(this.values, str);
    }
}
