package kr.co.pocketledger;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;

/* loaded from: classes.dex */
final class DeviceFeatures {
    static final String CHANNEL = "ledger_reminders";

    DeviceFeatures() {
    }

    static boolean allowed(Context context) {
        return ((NotificationManager) context.getSystemService("notification")).areNotificationsEnabled();
    }

    static PendingIntent launch(Context context) {
        return PendingIntent.getActivity(context, 320, new Intent(context, (Class<?>) MainActivity.class).putExtra("quick_entry", true).addFlags(603979776), 201326592);
    }

    /* JADX WARN: Type inference failed for: r10v4, types: [java.time.ZonedDateTime] */
    static void refresh(Context context) {
        NotificationManager notificationManager = (NotificationManager) context.getSystemService("notification");
        notificationManager.createNotificationChannel(new NotificationChannel(CHANNEL, "가계부 기록 알림", 3));
        if (AppSettings.on(context, "quick_input", false) && allowed(context)) {
            notificationManager.notify(321, new Notification.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_ledger).setContentTitle("차곡 가계부 빠른 입력").setContentText("눌러서 수입·지출을 기록하세요").setOngoing(true).setContentIntent(launch(context)).build());
        } else {
            notificationManager.cancel(321);
        }
        AlarmManager alarmManager = (AlarmManager) context.getSystemService("alarm");
        PendingIntent broadcast = PendingIntent.getBroadcast(context, 322, new Intent(context, (Class<?>) ReminderReceiver.class), 201326592);
        alarmManager.cancel(broadcast);
        if (AppSettings.on(context, "reminder", false)) {
            ZonedDateTime atZone = LocalDate.now().atTime(LocalTime.of(AppSettings.number(context, "reminder_hour", 21), AppSettings.number(context, "reminder_minute", 0))).atZone(ZoneId.systemDefault());
            boolean isBefore = atZone.isBefore(ZonedDateTime.now());
            ZonedDateTime zonedDateTime = atZone;
            if (isBefore) {
                zonedDateTime = atZone.plusDays(1L);
            }
            alarmManager.setInexactRepeating(0, zonedDateTime.toInstant().toEpochMilli(), 86400000L, broadcast);
        }
    }
}
