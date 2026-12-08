package kr.co.pocketledger;

import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/* loaded from: classes.dex */
public final class Summary {
    public final Map<String, Long> categories = new TreeMap();
    public long expense;
    public long income;

    public static Summary of(List<Entry> list, YearMonth yearMonth) {
        Summary summary = new Summary();
        for (Entry entry : list) {
            if (YearMonth.from(entry.date).equals(yearMonth)) {
                if (!entry.transfer && entry.income) {
                    summary.income += entry.amount;
                } else if (entry.expenseAmount() > 0) {
                    summary.expense += entry.expenseAmount();
                    summary.categories.merge(entry.expenseCategory(), Long.valueOf(entry.expenseAmount()), new Summary$$ExternalSyntheticLambda0());
                }
            }
        }
        return summary;
    }

    public static Summary total(List<Entry> list) {
        Summary summary = new Summary();
        for (Entry entry : list) {
            if (!entry.transfer && entry.income) {
                summary.income += entry.amount;
            } else if (entry.expenseAmount() > 0) {
                summary.expense += entry.expenseAmount();
                summary.categories.merge(entry.expenseCategory(), Long.valueOf(entry.expenseAmount()), new Summary$$ExternalSyntheticLambda0());
            }
        }
        return summary;
    }

    public long balance() {
        return this.income - this.expense;
    }
}
