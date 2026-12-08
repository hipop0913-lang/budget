package kr.co.pocketledger;

import android.app.Notification;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;

/* loaded from: classes.dex */
public final class FinancialNotificationListener extends NotificationListenerService {
    private final ExecutorService worker = Executors.newSingleThreadExecutor();

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onNotificationPosted$0(String str, String str2, long j, String str3, String str4, boolean z) {
        String str5;
        try {
            str5 = getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(str, 0)).toString();
        } catch (PackageManager.NameNotFoundException unused) {
            str5 = str;
        }
        try {
            LedgerDb ledgerDb = new LedgerDb(getApplicationContext());
            try {
                NotificationCollection.receive(getApplicationContext(), ledgerDb, str, str5, str2, j, str3, str4, z);
                ledgerDb.close();
            } finally {
            }
        } catch (RuntimeException unused2) {
            NotificationCollection.failed(getApplicationContext());
        }
    }

    private static String value(CharSequence charSequence) {
        return charSequence == null ? "" : charSequence.toString();
    }

    @Override // android.service.notification.NotificationListenerService, android.app.Service
    public void onDestroy() {
        this.worker.shutdown();
        super.onDestroy();
    }

    @Override // android.service.notification.NotificationListenerService
    public void onListenerConnected() {
        NotificationCollection.repair(this);
        NotificationCollection.changed(this);
    }

    @Override // android.service.notification.NotificationListenerService
    public void onListenerDisconnected() {
        if (NotificationCollection.enabled(this) && !NotificationCollection.apps(this).isEmpty()) {
            NotificationCollection.rebind(this);
        }
        NotificationCollection.changed(this);
    }

    @Override // android.service.notification.NotificationListenerService
    public void onNotificationPosted(StatusBarNotification statusBarNotification) {
        CharSequence[] charSequenceArray;
        if (statusBarNotification == null || statusBarNotification.getNotification() == null || !NotificationCollection.enabled(this) || !NotificationCollection.apps(this).contains(statusBarNotification.getPackageName())) {
            return;
        }
        Notification notification = statusBarNotification.getNotification();
        Bundle bundle = notification.extras == null ? Bundle.EMPTY : notification.extras;
        final String value = value(bundle.getCharSequence("android.title"));
        String value2 = value(bundle.getCharSequence("android.bigText"));
        if (value2.isEmpty()) {
            value2 = value(bundle.getCharSequence("android.text"));
        }
        if (value2.isEmpty() && (charSequenceArray = bundle.getCharSequenceArray("android.textLines")) != null) {
            StringBuilder sb = new StringBuilder();
            for (CharSequence charSequence : charSequenceArray) {
                if (charSequence != null) {
                    if (sb.length() > 0) {
                        sb.append('\n');
                    }
                    sb.append(charSequence);
                }
            }
            value2 = sb.toString();
        }
        final String str = value2;
        final String packageName = statusBarNotification.getPackageName();
        final String key = statusBarNotification.getKey();
        final long postTime = statusBarNotification.getPostTime();
        final boolean z = (notification.flags & 512) != 0;
        try {
            this.worker.execute(new Runnable() { // from class: kr.co.pocketledger.FinancialNotificationListener$$ExternalSyntheticLambda0
                @Override // java.lang.Runnable
                public final void run() {
                    FinancialNotificationListener.this.lambda$onNotificationPosted$0(packageName, key, postTime, value, str, z);
                }
            });
        } catch (RejectedExecutionException unused) {
        }
    }
}
