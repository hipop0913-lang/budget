package kr.co.chagok.collect

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.service.notification.NotificationListenerService
import kotlinx.coroutines.flow.MutableStateFlow
import kr.co.chagok.data.InboxEntity
import kr.co.chagok.data.LedgerDao
import kr.co.chagok.data.NotificationParser
import java.security.MessageDigest

/**
 * 은행·카드 알림 모으기 설정과 받기.
 *
 * 기존 앱에서 알림이 안 모이던 세 가지 원인을 처음부터 막음
 *  1. 시작 시각이 없으면 모든 알림을 버리던 문제 → 시작 시각 기본값 0, 켤 때 항상 기록
 *  2. 백업을 복원하면 모으기가 꺼지던 문제 → 이 설정은 별도 파일(collect)이라 백업·복원이 건드리지 않음
 *  3. 연결이 끊긴 채 남던 문제 → 앱을 열 때마다 ensureBound()로 다시 연결 요청
 * 처음 켤 때 지난 알림은 가져오지 않음(켠 시각 이후 알림만).
 */
object Collector {
    private const val PREFS = "collect"
    private const val ENABLED = "enabled"
    private const val SINCE = "since"
    private const val APPS = "apps"
    private const val ERROR = "error"
    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** 화면 갱신용 (켜짐·앱·마지막 수신이 바뀌면 숫자가 오름) */
    val changes = MutableStateFlow(0)
    private fun changed() { changes.value = changes.value + 1 }

    fun component(c: Context) = ComponentName(c, ChagokNotificationListener::class.java)

    /** 알림 접근 권한 */
    fun access(c: Context): Boolean {
        val comp = component(c)
        if (Build.VERSION.SDK_INT >= 27) {
            val nm = c.getSystemService(NotificationManager::class.java)
            if (nm != null && nm.isNotificationListenerAccessGranted(comp)) return true
        }
        val flat = Settings.Secure.getString(c.contentResolver, "enabled_notification_listeners") ?: return false
        return flat.split(":").any { ComponentName.unflattenFromString(it) == comp }
    }

    fun accessIntent(): Intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun enabled(c: Context) = prefs(c).getBoolean(ENABLED, false)
    fun apps(c: Context): Set<String> = prefs(c).getStringSet(APPS, emptySet())!!.toSet()
    fun lastReceived(c: Context): Long = prefs(c).getLong("last", 0)
    fun error(c: Context): String = prefs(c).getString(ERROR, "") ?: ""

    /** 앱별로 넣을 자산 이름 */
    fun assetFor(c: Context, pkg: String): String = prefs(c).getString("asset_$pkg", "") ?: ""
    fun setAssetFor(c: Context, pkg: String, asset: String) { prefs(c).edit().putString("asset_$pkg", asset).apply(); changed() }

    /** 켜기: 권한과 앱이 있어야 함. 켠 시각 이후 알림만 모음 */
    fun setEnabled(c: Context, on: Boolean): String? {
        if (on && !access(c)) return "알림 접근 권한을 먼저 허용해주세요"
        if (on && apps(c).isEmpty()) return "모을 은행·카드 앱을 먼저 골라주세요"
        prefs(c).edit().putBoolean(ENABLED, on).putLong(SINCE, System.currentTimeMillis()).remove(ERROR).apply()
        if (on) rebind(c)
        changed()
        return null
    }

    /** 앱 고르기. 새로 고른 앱은 고른 시각 이후 알림만 */
    fun setApps(c: Context, pkgs: Set<String>) {
        val next = pkgs - c.packageName
        val old = apps(c)
        val e = prefs(c).edit().putStringSet(APPS, next)
        next.filter { it !in old }.forEach { e.putLong("since_$it", System.currentTimeMillis()) }
        old.filter { it !in next }.forEach { e.remove("since_$it") }
        if (next.isEmpty()) e.putBoolean(ENABLED, false)
        e.apply()
        changed()
    }

    fun rebind(c: Context) {
        if (!access(c)) return
        runCatching { NotificationListenerService.requestRebind(component(c)) }
    }

    /** 앱을 열 때마다: 켜져 있으면 다시 연결 요청 (끊긴 채 "모으는 중"으로 보이는 것 방지) */
    fun ensureBound(c: Context) {
        if (enabled(c) && apps(c).isNotEmpty()) rebind(c)
    }

    /** 알림 하나 받기. 보관함에 넣었으면 true */
    suspend fun receive(c: Context, dao: LedgerDao, pkg: String, appName: String, title: String, body: String, postedAt: Long, groupSummary: Boolean): Boolean {
        if (groupSummary || pkg == c.packageName || !enabled(c) || pkg !in apps(c)) return false
        val since = maxOf(prefs(c).getLong(SINCE, 0L), prefs(c).getLong("since_$pkg", 0L)) // 기본 0: 비어 있어도 버리지 않음
        if (postedAt < since) return false
        val r = NotificationParser.parse(title, body, postedAt) ?: return false
        val ok = dao.offerInbox(item(pkg, appName, title, body, postedAt, r)) > 0
        prefs(c).edit().putLong("last", System.currentTimeMillis()).remove(ERROR).apply()
        changed()
        return ok
    }

    /** 지출처가 빈 채 기다리는 알림을 지금 규칙으로 다시 읽어 채움 (받을 때 못 읽은 것도 고친 뒤엔 보이게). 채운 개수 */
    suspend fun refillParties(dao: LedgerDao): Int {
        var n = 0
        for (it in dao.pendingWithoutParty()) {
            val r = (if (it.pkg == "paste") NotificationParser.parsePasted(it.body, it.postedAt) else NotificationParser.parse(it.title, it.body, it.postedAt)) ?: continue
            if (r.party.isBlank() || r.amount != it.amount) continue
            dao.fillInboxParty(it.id, r.party); n++
        }
        return n
    }

    /** 붙여넣은 문자 → 보관함 */
    suspend fun paste(dao: LedgerDao, text: String): String? {
        val now = System.currentTimeMillis()
        val r = NotificationParser.parsePasted(text.take(32_000), now) ?: return "거래 내용을 찾지 못했어요"
        if (r.amount == 0L) return "원 단위 금액을 찾지 못했어요"
        dao.offerInbox(item("paste", "붙여넣은 문자", "", text.take(32_000), now, r))
        changed()
        return null
    }

    fun failed(c: Context) { prefs(c).edit().putString(ERROR, "알림을 저장하지 못했어요. 저장 공간을 확인해주세요.").apply(); changed() }

    fun item(pkg: String, appName: String, title: String, body: String, postedAt: Long, r: NotificationParser.Result) = InboxEntity(
        fingerprint = fingerprint(pkg, title, body, postedAt), pkg = pkg, appName = appName.take(60), title = title.take(500), body = body.take(32_000),
        postedAt = postedAt, kind = r.kind, amount = r.amount, party = r.party, date = r.date, time = r.time, dateFromText = r.dateFromText,
    )

    fun fingerprint(vararg parts: Any): String {
        val md = MessageDigest.getInstance("SHA-256")
        parts.forEach { val b = it.toString().toByteArray(); md.update(byteArrayOf((b.size shr 24).toByte(), (b.size shr 16).toByte(), (b.size shr 8).toByte(), b.size.toByte())); md.update(b) }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    /** 휴대폰에 설치된 앱 (은행·카드로 보이는 앱 먼저) */
    data class App(val pkg: String, val label: String, val financial: Boolean)

    private val FIN = Regex("은행|뱅크|뱅킹|카드|페이|증권|금융|저축|농협|신협|새마을|우체국|수협|KB|NH|IBK|SC|BNK|DGB|신한|우리|하나|국민|기업|현대|삼성|롯데|BC|토스|카카오뱅크|케이뱅크|Bank|Card|Pay|Toss", RegexOption.IGNORE_CASE)

    fun installedApps(c: Context): List<App> {
        val pm = c.packageManager
        val list = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .mapNotNull { it.activityInfo }.filter { it.packageName != c.packageName }
            .associate { it.packageName to it.loadLabel(pm).toString() }.toMutableMap()
        for (p in apps(c)) if (p !in list) runCatching { list[p] = pm.getApplicationLabel(pm.getApplicationInfo(p, 0)).toString() }
        val collator = java.text.Collator.getInstance(java.util.Locale.KOREA)
        return list.map { (p, l) -> App(p, l, FIN.containsMatchIn(l) || FIN.containsMatchIn(p)) }
            .sortedWith(compareByDescending<App> { it.financial }.thenBy(collator) { it.label })
    }

    fun label(c: Context, pkg: String): String = runCatching { c.packageManager.getApplicationLabel(c.packageManager.getApplicationInfo(pkg, 0)).toString() }.getOrDefault(pkg)

}
