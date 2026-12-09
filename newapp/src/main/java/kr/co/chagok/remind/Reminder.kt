package kr.co.chagok.remind

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kr.co.chagok.ChagokApp
import kr.co.chagok.R
import kr.co.chagok.widget.Widgets
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** 알림 내용 (시험할 수 있게 따로) */
data class ReminderText(val title: String, val body: String)

/**
 * 매일 기록 알림 (시안 ③).
 * 정확한 알람 권한 없이 쓰는 알람이라 휴대폰 절전 상태에 따라 몇 분 늦을 수 있다.
 * 자정 직후에도 한 번 깨어나 위젯의 "오늘"을 새로 그린다.
 */
object Reminder {
    const val CHANNEL = "daily_reminder"
    const val NOTIFICATION_ID = 3201
    const val ACTION_FIRE = "kr.co.chagok.REMINDER"
    const val ACTION_MIDNIGHT = "kr.co.chagok.MIDNIGHT"
    const val ACTION_DISMISS = "kr.co.chagok.REMINDER_DISMISS"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** 다음 알림 시각: 오늘 그 시각이 안 지났고 요일이 맞으면 오늘, 아니면 그다음 맞는 날 */
    fun nextTime(now: LocalDateTime, minutes: Int, days: Int): LocalDateTime? {
        if (days and 0b1111111 == 0) return null
        for (i in 0..7) {
            val d = now.toLocalDate().plusDays(i.toLong())
            val t = d.atStartOfDay().plusMinutes(minutes.toLong())
            if (t.isAfter(now) && dayOn(days, d)) return t
        }
        return null
    }

    fun dayOn(days: Int, d: LocalDate): Boolean = days and (1 shl (d.dayOfWeek.value % 7)) != 0

    fun text(recordedToday: Int, pendingInbox: Int): ReminderText {
        val title = if (recordedToday == 0) "오늘 기록 아직 없어요" else "오늘 ${recordedToday}건 남겼어요 · 더 있나요?"
        val body = if (pendingInbox > 0) "확인할 거래 알림 ${pendingInbox}건 · 눌러서 입력" else "눌러서 오늘 쓴 돈을 남겨요"
        return ReminderText(title, body)
    }

    fun timeLabel(minutes: Int): String {
        val h = minutes / 60; val m = minutes % 60
        val ampm = if (h < 12) "오전" else "오후"
        val h12 = if (h % 12 == 0) 12 else h % 12
        return "$ampm $h12:" + m.toString().padStart(2, '0')
    }

    fun daysLabel(days: Int): String {
        val names = listOf("일", "월", "화", "수", "목", "금", "토")
        val on = (0..6).filter { days and (1 shl it) != 0 }
        return when {
            on.size == 7 -> "매일"
            on == listOf(1, 2, 3, 4, 5) -> "평일"
            on == listOf(0, 6) -> "주말"
            on.isEmpty() -> "요일 없음"
            else -> on.joinToString(" · ") { names[it] }
        }
    }

    private fun alarmIntent(context: Context, action: String, code: Int): PendingIntent =
        PendingIntent.getBroadcast(context, code, Intent(context, TickReceiver::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    private fun millis(t: LocalDateTime) = t.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    /** 알림 · 자정 알람을 다시 맞춤 (앱 열 때, 설정 바꿀 때, 휴대폰 켤 때) */
    fun schedule(context: Context) {
        val app = context.applicationContext
        val s = (app as ChagokApp).settings
        val am = app.getSystemService(AlarmManager::class.java) ?: return
        val fire = alarmIntent(app, ACTION_FIRE, 11)
        am.cancel(fire)
        val now = LocalDateTime.now()
        if (s.reminderOn) nextTime(now, s.reminderMinutes, s.reminderDays)?.let { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis(it), fire) }
        // 위젯의 "오늘"은 자정에 바뀌어야 함
        am.setAndAllowWhileIdle(AlarmManager.RTC, millis(now.toLocalDate().plusDays(1).atStartOfDay().plusMinutes(1)), alarmIntent(app, ACTION_MIDNIGHT, 12))
    }

    fun ensureChannel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL) == null)
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "매일 기록 알림", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "정한 시간에 오늘 기록을 남겼는지 알려줘요"
            })
    }

    fun canPost(context: Context): Boolean = NotificationManagerCompat.from(context).areNotificationsEnabled()

    /** 알림 띄우기 */
    fun post(context: Context, t: ReminderText) {
        val app = context.applicationContext
        ensureChannel(app)
        if (!canPost(app)) return
        val dismiss = PendingIntent.getBroadcast(app, 13, Intent(app, TickReceiver::class.java).setAction(ACTION_DISMISS), PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(app, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_chagok)
            .setColor(0xFFF25B50.toInt())
            .setContentTitle(t.title)
            .setContentText(t.body)
            .setContentIntent(Widgets.newEntry(app))
            .addAction(0, "입력하기", Widgets.newEntry(app))
            .addAction(0, "오늘은 안 씀", dismiss)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .build()
        try { NotificationManagerCompat.from(app).notify(NOTIFICATION_ID, n) } catch (_: SecurityException) { }
    }

    /** 알림 시각이 됐을 때: 조건 확인 후 띄우고 다음 날로 다시 맞춤. test 는 "지금 한 번 보내 보기" */
    fun fire(context: Context, test: Boolean = false, done: () -> Unit = {}) {
        val app = context.applicationContext as ChagokApp
        scope.launch {
            try {
                val s = app.settings
                val today = LocalDate.now()
                if (test || (s.reminderOn && dayOn(s.reminderDays, today))) {
                    val dao = app.db.dao()
                    val count = dao.countOn(today.toString())
                    if (test || !(s.reminderSkipRecorded && count > 0)) post(app, text(count, dao.pendingInboxCount()))
                }
            } finally {
                if (!test) schedule(app)
                done()
            }
        }
    }
}

/** 앱 안에서만 보내는 알람 (알림 시각 · 자정 · 알림 닫기) */
class TickReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Reminder.ACTION_FIRE -> { val p = goAsync(); Reminder.fire(context) { p.finish() } }
            Reminder.ACTION_MIDNIGHT -> { val p = goAsync(); Reminder.schedule(context); Widgets.refresh(context) { p.finish() } }
            Reminder.ACTION_DISMISS -> NotificationManagerCompat.from(context).cancel(Reminder.NOTIFICATION_ID)
        }
    }
}

/** 휴대폰을 켜거나 시간을 바꾸거나 앱이 업데이트되면 알람을 다시 맞춤 (시스템만 보낼 수 있는 방송) */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_DATE_CHANGED -> {
                Reminder.schedule(context)
                Widgets.refresh(context)
            }
        }
    }
}

/** 알림 권한이 필요한 판 (13 이상) */
val NEEDS_NOTIFICATION_PERMISSION = Build.VERSION.SDK_INT >= 33
