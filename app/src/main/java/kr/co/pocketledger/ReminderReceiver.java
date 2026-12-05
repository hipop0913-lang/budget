package kr.co.pocketledger;

import android.app.Notification;
import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/* loaded from: classes.dex */
public final class ReminderReceiver extends BroadcastReceiver {
    @Override // android.content.BroadcastReceiver
    public void onReceive(Context context, Intent intent) {
        if ("android.intent.action.BOOT_COMPLETED".equals(intent.getAction())) {
            DeviceFeatures.refresh(context);
        } else if (AppSettings.on(context, "reminder", false) && DeviceFeatures.allowed(context)) {
            DeviceFeatures.refresh(context);
            ((NotificationManager) context.getSystemService("notification")).notify(323, new Notification.Builder(context, "ledger_reminders").setSmallIcon(R.drawable.ic_ledger).setContentTitle("오늘의 가계부를 기록해보세요").setContentText("눌러서 수입·지출을 입력하세요").setAutoCancel(true).setContentIntent(DeviceFeatures.launch(context)).build());
        }
    }
}
