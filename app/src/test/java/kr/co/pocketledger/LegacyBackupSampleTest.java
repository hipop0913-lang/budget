package kr.co.pocketledger;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

/**
 * 기존 앱의 실제 백업 기능으로 예시 백업 파일을 만든다.
 * 새 앱(newapp) 테스트가 이 파일을 불러와 건수·합계가 같은지 확인한다.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class LegacyBackupSampleTest {
    @Test
    public void writeSample() throws Exception {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        LedgerDb db = new LedgerDb(a);
        LocalDate base = LocalDate.of(2026, 11, 3);
        db.save(new Entry(0L, 9500L, false, "식비 › 점심식대", "점심", base, "미지정", "회사 앞 식당"));
        db.save(new Entry(0L, 4800L, false, "식비 › 간식,음료", "카페", base.plusDays(1), "미지정", ""));
        db.save(new Entry(0L, 3200000L, true, "급여", "11월 급여", base.plusDays(22), "미지정", ""));
        db.save(new Entry(0L, 54320L, false, "생활비 › 식료품", "장보기", base.plusDays(5), "미지정", "", false, "", 0L, "", "메모 예시", "", "12:30"));
        // 이체 + 수수료
        db.save(new Entry(0L, 300000L, false, "이체", "적금 이체", base.plusDays(7), "미지정", "", true, "저축통장", 500L, "", "", "", ""));
        db.setBudget(YearMonth.of(2026, 11).toString(), "", 2000000L);
        db.setBudget(YearMonth.of(2026, 11).toString(), "식비", 500000L);
        List<Entry> all = db.all();
        long exp = 0, inc = 0;
        for (Entry e : all) { exp += e.expenseAmount(); if (e.income && !e.transfer) inc += e.amount; }
        String json = BackupStore.export(a, db);
        File out = new File(System.getProperty("shot.dir", "build/shots")).getParentFile();
        File f = new File(out, "legacy-sample.json");
        try (FileOutputStream o = new FileOutputStream(f)) { o.write(json.getBytes(StandardCharsets.UTF_8)); }
        File totals = new File(out, "legacy-sample-totals.txt");
        try (FileOutputStream o = new FileOutputStream(totals)) { o.write((all.size() + "," + exp + "," + inc).getBytes(StandardCharsets.UTF_8)); }
    }
}
