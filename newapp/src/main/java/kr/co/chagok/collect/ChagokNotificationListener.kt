package kr.co.chagok.collect

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kr.co.chagok.ChagokApp

/** 고른 은행·카드 앱의 새 알림을 받아 보관함에 넣음 */
class ChagokNotificationListener : NotificationListenerService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onListenerConnected() { Collector.changes.value++ }

    override fun onListenerDisconnected() {
        // 끊기면 바로 다시 연결 요청
        if (Collector.enabled(this) && Collector.apps(this).isNotEmpty()) Collector.rebind(this)
        Collector.changes.value++
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val n = sbn?.notification ?: return
        val pkg = sbn.packageName
        if (!Collector.enabled(this) || pkg !in Collector.apps(this)) return
        val ex = n.extras
        val title = ex?.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: ""
        var body = ex?.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty()
        if (body.isEmpty()) body = ex?.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        if (body.isEmpty()) body = ex?.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.filterNotNull()?.joinToString("\n").orEmpty()
        val summary = (n.flags and Notification.FLAG_GROUP_SUMMARY) != 0
        val posted = sbn.postTime
        val app = applicationContext
        scope.launch {
            try {
                Collector.receive(app, (app as ChagokApp).db.dao(), pkg, Collector.label(app, pkg), title, body, posted, summary)
            } catch (e: RuntimeException) {
                Collector.failed(app)
            }
        }
    }

    override fun onDestroy() { scope.cancel(); super.onDestroy() }
}
