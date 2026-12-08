package kr.co.pocketledger;

import android.app.NotificationManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;
import java.lang.ref.WeakReference;
import java.time.ZoneId;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import kr.co.pocketledger.FinancialNotificationParser;

/* loaded from: classes.dex */
final class NotificationCollection {
    static final String APPS = "notification_apps";
    static final String ENABLED = "notification_collection";
    static final String SINCE = "notification_enabled_at";
    private static final CopyOnWriteArrayList<WeakReference<Runnable>> observers = new CopyOnWriteArrayList<>();

    NotificationCollection() {
    }

    static boolean access(Context context) {
        NotificationManager notificationManager;
        ComponentName component = component(context);
        if (Build.VERSION.SDK_INT >= 27 && (notificationManager = (NotificationManager) context.getSystemService("notification")) != null && notificationManager.isNotificationListenerAccessGranted(component)) {
            return true;
        }
        String string = Settings.Secure.getString(context.getContentResolver(), "enabled_notification_listeners");
        if (string != null) {
            for (String str : string.split(":")) {
                if (component.equals(ComponentName.unflattenFromString(str))) {
                    return true;
                }
            }
        }
        return false;
    }

    static Set<String> apps(Context context) {
        return new HashSet(AppSettings.prefs(context).getStringSet(APPS, Collections.emptySet()));
    }

    static void changed(Context context) {
        if (observers.isEmpty()) {
            return;
        }
        new Handler(Looper.getMainLooper()).post(new Runnable() { // from class: kr.co.pocketledger.NotificationCollection$$ExternalSyntheticLambda0
            @Override // java.lang.Runnable
            public final void run() {
                NotificationCollection.lambda$changed$0();
            }
        });
    }

    static ComponentName component(Context context) {
        return new ComponentName(context, (Class<?>) FinancialNotificationListener.class);
    }

    static boolean enabled(Context context) {
        return AppSettings.prefs(context).getBoolean(ENABLED, false);
    }

    static void failed(Context context) {
        AppSettings.prefs(context).edit().putString("notification_error", "알림 저장을 완료하지 못했습니다. 저장 공간과 수집 설정을 확인해주세요.").apply();
        changed(context);
    }

    static /* synthetic */ void lambda$changed$0() {
        Iterator<WeakReference<Runnable>> it = observers.iterator();
        while (it.hasNext()) {
            WeakReference<Runnable> next = it.next();
            Runnable runnable = next.get();
            if (runnable == null) {
                observers.remove(next);
            } else {
                runnable.run();
            }
        }
    }

    static void observe(Runnable runnable) {
        observers.add(new WeakReference<>(runnable));
    }

    static void rebind(Context context) {
        if (access(context)) {
            try {
                NotificationListenerService.requestRebind(component(context));
            } catch (RuntimeException unused) {
            }
        }
    }

    /**
     * 수집이 켜져 있는데 수집 시작 시각이 없으면 지금 시각으로 채운다.
     * 시작 시각 검사가 생기기 전 버전에서 수집을 켜 둔 채 업데이트하면 이 값이 비어 있어,
     * 예전에는 모든 알림이 조용히 버려졌다.
     */
    static void repair(Context context) {
        if (enabled(context) && !AppSettings.prefs(context).contains(SINCE)) {
            AppSettings.prefs(context).edit().putLong(SINCE, System.currentTimeMillis()).apply();
        }
    }

    /**
     * 수집이 켜져 있고 권한도 있으면 알림 리스너 재연결을 요청한다.
     * 앱 업데이트나 절전 기능으로 프로세스가 종료되면 onListenerDisconnected 없이
     * 연결이 끊겨, 화면에는 "수집 중"인데 알림을 못 받는 상태가 될 수 있다.
     */
    static void ensureBound(Context context) {
        repair(context);
        if (enabled(context) && !apps(context).isEmpty()) {
            rebind(context);
        }
    }

    static boolean receive(Context context, LedgerDb ledgerDb, String str, String str2, String str3, long j, String str4, String str5, boolean z) {
        FinancialNotificationParser.Result parse;
        if (z || str.equals(context.getPackageName()) || !enabled(context) || !access(context) || !apps(context).contains(str) || j < Math.max(AppSettings.prefs(context).getLong(SINCE, 0L), AppSettings.prefs(context).getLong("notification_app_since_" + str, 0L)) || (parse = FinancialNotificationParser.parse(str4, str5, j, ZoneId.systemDefault())) == null) {
            return false;
        }
        new NotificationInboxStore(ledgerDb).offer(str, str2, str3, j, str4, str5, parse);
        AppSettings.prefs(context).edit().remove("notification_error").apply();
        changed(context);
        return true;
    }

    static void setApps(Context context, Set<String> set) {
        Set<String> hashSet = new HashSet<>(set);
        hashSet.remove(context.getPackageName());
        SharedPreferences.Editor putStringSet = AppSettings.prefs(context).edit().putStringSet(APPS, hashSet);
        Set<String> apps = apps(context);
        for (String str : hashSet) {
            if (!apps.contains(str)) {
                putStringSet.putLong("notification_app_since_" + str, System.currentTimeMillis());
            }
        }
        for (String str2 : apps) {
            if (!hashSet.contains(str2)) {
                putStringSet.remove("notification_app_since_" + str2);
            }
        }
        if (hashSet.isEmpty()) {
            putStringSet.putBoolean(ENABLED, false);
        }
        putStringSet.apply();
        changed(context);
    }

    static void setEnabled(Context context, boolean z) {
        if (z && (!access(context) || apps(context).isEmpty())) {
            throw new IllegalArgumentException("알림 접근을 허용하고 수집할 앱을 선택해주세요");
        }
        AppSettings.prefs(context).edit().putBoolean(ENABLED, z).putLong(SINCE, System.currentTimeMillis()).remove("notification_error").apply();
        if (z) {
            rebind(context);
        }
        changed(context);
    }

    static void unobserve(Runnable runnable) {
        Iterator<WeakReference<Runnable>> it = observers.iterator();
        while (it.hasNext()) {
            WeakReference<Runnable> next = it.next();
            if (next.get() == null || next.get() == runnable) {
                observers.remove(next);
            }
        }
    }
}
