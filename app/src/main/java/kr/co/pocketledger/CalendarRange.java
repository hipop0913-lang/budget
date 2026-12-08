package kr.co.pocketledger;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/* loaded from: classes.dex */
final class CalendarRange {
    CalendarRange() {
    }

    static List<Entry> weekEntries(List<Entry> list, LocalDate localDate) {
        LocalDate weekStart = weekStart(localDate);
        LocalDate plusDays = weekStart.plusDays(7L);
        ArrayList arrayList = new ArrayList();
        for (Entry entry : list) {
            if (!entry.date.isBefore(weekStart) && entry.date.isBefore(plusDays)) {
                arrayList.add(entry);
            }
        }
        return arrayList;
    }

    static LocalDate weekStart(LocalDate localDate) {
        return localDate.minusDays(localDate.getDayOfWeek().getValue() % 7);
    }
}
