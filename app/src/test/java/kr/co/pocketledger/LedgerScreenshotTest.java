package kr.co.pocketledger;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;

import java.io.File;
import java.io.FileOutputStream;
import java.time.LocalDate;
import java.time.ZoneId;

/** 새 가계부 메인 화면을 실제 Activity로 띄워 PNG로 저장한다 (기기 없이 화면 확인용). */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34)
public class LedgerScreenshotTest {

    private static void seed() {
        LedgerDb db = new LedgerDb(RuntimeEnvironment.getApplication());
        LocalDate today = LocalDate.now();
        LocalDate y = today.minusDays(1);
        db.save(new Entry(0L, 9500L, false, "식비 › 점심식대", "점심식대", today, "체크카드", ""));
        db.save(new Entry(0L, 4800L, false, "식비 › 간식,음료", "카페", today, "신용카드", ""));
        db.save(new Entry(0L, 120000L, true, "부수입", "중고거래 판매", y, "생활비통장", ""));
        db.save(new Entry(0L, 54320L, false, "생활비 › 식료품", "장보기", y, "신용카드", ""));
        db.save(new Entry(0L, 1450L, false, "교통/차량 › 대중교통", "지하철", y, "교통카드", ""));
        db.save(new Entry(0L, 3200000L, true, "급여", "11월 급여", today.withDayOfMonth(25).isAfter(today) ? today.withDayOfMonth(1) : today.withDayOfMonth(25), "생활비통장", ""));
        db.setBudget(java.time.YearMonth.from(today).toString(), "", 2000000L);
        long now = System.currentTimeMillis();
        String title = "신용카드 승인";
        String body = "카드 승인 12,800원 일시불 편의점";
        FinancialNotificationParser.Result r = FinancialNotificationParser.parse(title, body, now, ZoneId.systemDefault());
        new NotificationInboxStore(db).offer("com.example.card", "신용카드 앱", "k1", now, title, body, r);
        db.close();
    }

    private static void idle() {
        for (int i = 0; i < 20; i++) {
            ShadowLooper.idleMainLooper(200, java.util.concurrent.TimeUnit.MILLISECONDS);
        }
    }

    private static void shot(String name) throws Exception {
        seed();
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        idle();
        capture(a, name);
        String[] modes = {"list", "calendar", "monthly", "budget"};
        for (int m = 1; m < 4; m++) {
            java.lang.reflect.Field f = MainActivity.class.getDeclaredField("mode");
            f.setAccessible(true);
            f.setInt(a, m);
            a.render();
            idle();
            capture(a, name + "-" + modes[m]);
        }
    }

    private static void capture(MainActivity a, String name) throws Exception {
        View root = a.getWindow().getDecorView();
        int w = root.getResources().getDisplayMetrics().widthPixels;
        int h = root.getResources().getDisplayMetrics().heightPixels;
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, w, h);
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        root.draw(new Canvas(bmp));
        File dir = new File(System.getProperty("shot.dir", "build/shots"));
        dir.mkdirs();
        try (FileOutputStream out = new FileOutputStream(new File(dir, name + ".png"))) {
            bmp.compress(Bitmap.CompressFormat.PNG, 100, out);
        }
    }

    private static void editorShots(String prefix) throws Exception {
        seed();
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        idle();
        java.lang.reflect.Method m = MainActivity.class.getDeclaredMethod("editor", Entry.class);
        m.setAccessible(true);
        m.invoke(a, (Entry) null);
        idle();
        android.app.Dialog d = org.robolectric.shadows.ShadowDialog.getLatestDialog();
        captureView(d.getWindow().getDecorView(), prefix + "-expense");
        java.lang.reflect.Field type = EntryEditorDialog.class.getDeclaredField("type");
        type.setAccessible(true);
        type.setInt(d, 2);
        java.lang.reflect.Method refresh = EntryEditorDialog.class.getDeclaredMethod("refresh");
        refresh.setAccessible(true);
        refresh.invoke(d);
        idle();
        captureView(d.getWindow().getDecorView(), prefix + "-transfer");
    }

    private static void captureView(View root, String name) throws Exception {
        int w = root.getResources().getDisplayMetrics().widthPixels;
        int h = root.getResources().getDisplayMetrics().heightPixels;
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, w, h);
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        root.draw(new Canvas(bmp));
        File dir = new File(System.getProperty("shot.dir", "build/shots"));
        dir.mkdirs();
        try (FileOutputStream out = new FileOutputStream(new File(dir, name + ".png"))) {
            bmp.compress(Bitmap.CompressFormat.PNG, 100, out);
        }
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-notnight-xxhdpi")
    public void editor() throws Exception {
        editorShots("editor-light");
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-night-xxhdpi")
    public void editorDark() throws Exception {
        editorShots("editor-dark");
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-notnight-xxhdpi")
    public void light() throws Exception {
        shot("ledger-light");
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-night-xxhdpi")
    public void dark() throws Exception {
        shot("ledger-dark");
    }
}
