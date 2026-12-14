package kr.co.chagok.family

import android.app.Activity
import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kr.co.chagok.data.AppDatabase
import kr.co.chagok.data.Backup
import kr.co.chagok.data.EntryEntity
import kr.co.chagok.data.Settings
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** 가족 가계부 때문에 이 폰에 저장해 둔 백업 파일 */
data class FamilyBackup(val file: File, val kind: String, val at: LocalDateTime) {
    /** 화면에 보일 이름 */
    val label: String get() = when (kind) {
        Family.TAG_JOIN -> "가족에 들어가기 전"
        Family.TAG_UPDATE -> "가족 가계부 업데이트 전"
        Family.TAG_FRESH -> "빈 가계부로 시작하기 전"
        else -> "백업"
    }
}

/** 가족 가계부 화면이 보는 상태 */
data class FamilyUi(
    /** 이 빌드에 Firebase 설정이 있는지 */
    val available: Boolean = false,
    val user: FamilyUser? = null,
    val hid: String = "",
    val name: String = "",
    val ownerUid: String = "",
    val members: List<Member> = emptyList(),
    val invite: Invite? = null,
    val lastSyncAt: Long = 0,
    val pending: Int = 0,
    /** 문제 있을 때 한 줄 (없으면 "") */
    val problem: String = "",
    /** 마지막 맞추기가 인터넷 없음으로 실패했는지 (아니면 다른 실패) */
    val offline: Boolean = false,
    /** 다른 가족이 지운 내역을 이 폰에서 고쳤던 건수 (지운 게 이겨서 반영 안 됨, 되살리기 가능) */
    val dropped: Int = 0,
    val busy: Boolean = false,
    /** 지금 맞추는 중 (뒤에서 저절로 맞출 때도) · 올린 건수 / 올릴 건수 */
    val syncing: Boolean = false,
    val sent: Int = 0,
    val total: Int = 0,
    /** 가족에서 빠졌거나 가족이 없어짐 */
    val removed: Boolean = false,
) {
    val inFamily: Boolean get() = hid.isNotEmpty()
    val me: Member? get() = members.firstOrNull { it.uid == user?.uid }
    val isOwner: Boolean get() = user != null && user.uid == ownerUid
}

/**
 * 가족 가계부: 로그인 · 만들기 · 참여 · 초대 코드 · 나가기 · 동기화 (docs/family-sync.md).
 * remote / auth 가 null 이면(설정 파일 없는 빌드) 아무것도 하지 않고 지금처럼 기기 안에서만.
 * 로그에는 건수 · 오류 종류만 남기고 금액 · 내용 · 이메일은 남기지 않는다.
 */
class Family(
    private val context: Context,
    private val db: AppDatabase,
    private val settings: Settings,
    private val backup: Backup,
    val remote: Remote?,
    val auth: Auth?,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    private val scheduler: SyncScheduler = SyncScheduler.None,
) {
    private val store = context.getSharedPreferences("family", Context.MODE_PRIVATE)
    private val sync: FamilySync? = remote?.let {
        FamilySync(db, it, config = object : LedgerConfig {
            override var monthStart: Int get() = settings.monthStart; set(v) { settings.monthStart = v }
            override var weekStart: Int get() = settings.weekStart; set(v) { settings.weekStart = v }
        })
    }

    /** 가족이 달 시작일 · 주 시작 요일을 바꿔서 이 폰 설정이 바뀌었을 때 (화면 기간 다시 계산) */
    @Volatile var onConfigChanged: () -> Unit = {}
    private val lock = Mutex()
    private val _ui = MutableStateFlow(load())
    val ui: StateFlow<FamilyUi> = _ui
    private var watcher: Job? = null

    val available: Boolean get() = remote != null && auth != null

    private fun load(): FamilyUi = FamilyUi(
        available = remote != null && auth != null,
        user = auth?.user,
        hid = store.getString("hid", "") ?: "",
        name = store.getString("name", "") ?: "",
        ownerUid = store.getString("owner", "") ?: "",
        members = membersFrom(store.getString("members", "[]") ?: "[]"),
        invite = store.getString("invite", null)?.let { inviteFrom(it) }?.takeIf { it.valid() },
        lastSyncAt = store.getLong("lastSync", 0),
        removed = store.getBoolean("removed", false),
        dropped = runCatching { JSONArray(store.getString("dropped", "[]")).length() }.getOrDefault(0),
    )

    /** 지운 게 이겨 반영되지 않은 이 폰의 수정 내용 보관 (이 폰 안에만, 로그에 안 남김) */
    private fun keepDropped(list: List<EntryEntity>) {
        if (list.isEmpty()) return
        val arr = runCatching { JSONArray(store.getString("dropped", "[]")) }.getOrDefault(JSONArray())
        list.forEach { e ->
            arr.put(JSONObject().put("kind", e.kind).put("amount", e.amount).put("category", e.category).put("note", e.note).put("date", e.date)
                .put("account", e.account).put("toAccount", e.toAccount).put("counterparty", e.counterparty).put("fee", e.fee).put("memo", e.memo)
                .put("remark", e.remark).put("photoUri", e.photoUri).put("time", e.time).put("tags", e.tags))
        }
        store.edit().putString("dropped", arr.toString()).apply()
        _ui.value = _ui.value.copy(dropped = arr.length())
    }

    /** 보관한 수정 내용을 새 내역으로 되살림 (새 id 로 올라감). 되살린 건수 */
    suspend fun restoreDropped(): Int {
        val arr = runCatching { JSONArray(store.getString("dropped", "[]")) }.getOrDefault(JSONArray())
        val list = (0 until arr.length()).map { i -> arr.getJSONObject(i) }.map { o ->
            EntryEntity(kind = o.optInt("kind"), amount = o.optLong("amount"), category = o.optString("category"), note = o.optString("note"),
                date = o.optString("date"), account = o.optString("account", "미지정"), toAccount = o.optString("toAccount"),
                counterparty = o.optString("counterparty"), fee = o.optLong("fee"), memo = o.optString("memo"), remark = o.optString("remark"),
                photoUri = o.optString("photoUri"), time = o.optString("time"), tags = o.optString("tags"))
        }
        if (list.isNotEmpty()) db.dao().insertEntries(list)
        dismissDropped()
        return list.size
    }

    fun dismissDropped() { store.edit().remove("dropped").apply(); _ui.value = _ui.value.copy(dropped = 0) }

    private fun save(h: Household) {
        store.edit().putString("hid", h.id).putString("name", h.name).putString("owner", h.ownerUid)
            .putString("members", JSONArray(h.members.map { JSONObject().put("uid", it.uid).put("name", it.name).put("role", it.role).put("joinedAt", it.joinedAt) }).toString())
            .putBoolean("removed", false).apply()
        _ui.value = _ui.value.copy(hid = h.id, name = h.name, ownerUid = h.ownerUid, members = h.members, removed = false)
    }

    private fun clearHousehold(removed: Boolean) {
        store.edit().remove("hid").remove("name").remove("owner").remove("members").remove("invite").putBoolean("removed", removed).apply()
        _ui.value = _ui.value.copy(hid = "", name = "", ownerUid = "", members = emptyList(), invite = null, removed = removed, pending = 0, problem = "")
    }

    /** 앱을 열 때: 가족이면 오늘 기준 nextDate 다시 올리고 맞추기 */
    fun start() {
        if (!available || !_ui.value.inFamily) return
        watch()
        scheduler.daily(true)
        syncSoon()
    }

    /** 올릴 것이 생기면 잠깐 뒤 올림 */
    @OptIn(FlowPreview::class)
    private fun watch() {
        if (watcher != null) return
        watcher = scope.launch {
            // 못 올린 건수는 바로 보여 줌 (저장만 되고 아직 안 올라간 것을 "최신 상태"로 보이지 않게)
            launch { db.dao().outboxCount().collect { n -> if (_ui.value.inFamily && !_ui.value.syncing) _ui.value = _ui.value.copy(pending = n) } }
            db.dao().outboxCount().debounce(1500).filter { it > 0 }.collect { if (_ui.value.inFamily) syncNow() }
        }
    }

    fun syncSoon() { scope.launch { syncNow() } }

    /** 지금 맞추기. 실패해도 가계부 사용은 막지 않고 상태 한 줄만 바꿈 */
    suspend fun syncNow(): Boolean = lock.withLock {
        val s = sync ?: return false
        val u = auth?.user ?: return false
        val hid = _ui.value.hid.ifEmpty { return false }
        _ui.value = _ui.value.copy(syncing = true, sent = 0, total = 0)
        return try {
            if (!s.active()) s.activate(queueAll = false)
            upgrade(s)
            s.refreshDaily()
            val r = s.sync(hid, u.uid) { sent, total -> _ui.value = _ui.value.copy(sent = sent, total = total) }
            runCatching { save(remote!!.household(hid)) }.onFailure { if (it is RemoteDenied) throw it }
            val at = System.currentTimeMillis()
            store.edit().putLong("lastSync", at).apply()
            keepDropped(r.dropped)
            _ui.value = _ui.value.copy(lastSyncAt = at, pending = s.pendingCount(), problem = "", offline = false, user = u)
            Log.i(TAG, "sync ok up=${r.pushed} down=${r.pulled}")
            if (r.configChanged) onConfigChanged()
            true
        } catch (e: RemoteDenied) {
            Log.w(TAG, "sync denied")
            s.deactivate(); clearHousehold(removed = true)
            runCatching { remote!!.setMeta(u.uid, null) }
            scheduler.daily(false)
            false
        } catch (e: Exception) {
            Log.w(TAG, "sync failed: ${e.javaClass.simpleName}")
            val n = s.pendingCount()
            _ui.value = _ui.value.copy(pending = n, offline = e is RemoteOffline,
                problem = if (e is RemoteOffline) "인터넷이 연결되면 올라가요" else "잠시 뒤 저절로 다시 해 볼게요")
            scheduler.retry()
            false
        } finally {
            _ui.value = _ui.value.copy(syncing = false)
        }
    }

    /**
     * 0.13.0(정기지출만 맞추던 때)에 만든 가족: 관리자 폰은 나머지 가계부를 올리고,
     * 구성원 폰은 이 폰 자료를 백업 파일로 저장한 뒤 가족 것으로 바꿈
     */
    private suspend fun upgrade(s: FamilySync) {
        if (!s.upgradeNeeded()) return
        if (_ui.value.isOwner) s.upgradeAsOwner()
        else { saveBackup(TAG_UPDATE); s.replaceWithFamily() }
        Log.i(TAG, "tables upgraded owner=${_ui.value.isOwner}")
    }

    suspend fun signIn(activity: Activity): Result<FamilyUser> = runCatching {
        val u = auth!!.signIn(activity)
        _ui.value = _ui.value.copy(user = u)
        u
    }.onFailure { Log.w(TAG, "sign in failed: ${it.javaClass.simpleName}") }

    suspend fun signOut(activity: Activity?) {
        if (_ui.value.inFamily) return // 가족 가계부 중에는 먼저 나가기
        runCatching { auth?.signOut(activity) }
        _ui.value = _ui.value.copy(user = null)
    }

    private suspend fun <T> busy(block: suspend () -> T): Result<T> {
        _ui.value = _ui.value.copy(busy = true)
        return try { Result.success(block()) } catch (e: Exception) {
            Log.w(TAG, "family op failed: ${e.javaClass.simpleName}"); Result.failure(e)
        } finally { _ui.value = _ui.value.copy(busy = false) }
    }

    /** 이 폰의 내역 수 (가족 만들 때 '그대로 올리기'에 보여 줌) */
    suspend fun entryCount(): Int = db.syncDao().entryCount()

    /**
     * 가족 만들기: 내가 관리자. fresh = false 면 이 폰의 가계부를 모두 올림,
     * true 면 백업 파일로 저장한 뒤 내역 · 정기지출 · 할부 · 예산 · 즐겨찾기 · 메모를 비우고 분류 · 자산 목록만 올림
     */
    suspend fun create(name: String, myName: String, fresh: Boolean = false): Result<Household> = busy {
        val u = auth!!.user ?: error("로그인 필요")
        if (fresh) saveBackup(TAG_FRESH)
        val h = remote!!.createHousehold(u, name.trim().take(20), myName.trim().take(20))
        remote.setMeta(u.uid, h.id)
        save(h)
        if (fresh) sync!!.startFresh()
        sync!!.activate(queueAll = true)
        watch(); scheduler.daily(true)
        h
    }.also { if (it.isSuccess) syncSoon() }

    suspend fun previewInvite(rawCode: String): Result<Invite?> = busy {
        val code = Remote.normalizeCode(rawCode)
        if (code.length != 8) null else remote!!.findInvite(code)
    }

    /** 초대 코드로 들어가기: 묻지 않고 바로. 이 폰 자료는 먼저 백업 파일로 저장하고, 가계부는 가족 것으로 바뀜 */
    suspend fun join(invite: Invite, myName: String): Result<Household> = busy {
        val u = auth!!.user ?: error("로그인 필요")
        require(invite.valid()) { "만료된 코드" }
        saveBackup(TAG_JOIN)
        val h = remote!!.join(u, invite, myName.trim().take(20))
        remote.setMeta(u.uid, h.id)
        save(h)
        sync!!.replaceWithFamily()
        watch(); scheduler.daily(true)
        h
    }.also { if (it.isSuccess) syncSoon() }

    /**
     * 앱을 지우고 다시 깔았을 때: 로그인한 계정이 들어 있던 가족 (users/{uid}/meta/chagok → 가족 문서, 내가 구성원일 때만).
     * 없거나 못 읽으면 null
     */
    suspend fun findPrevious(): Household? {
        if (!available || _ui.value.inFamily) return null
        val u = auth?.user ?: return null
        return runCatching {
            val hid = remote!!.meta(u.uid) ?: return null
            remote.household(hid).takeIf { h -> h.members.any { it.uid == u.uid } }
        }.onFailure { Log.w(TAG, "find previous failed: ${it.javaClass.simpleName}") }.getOrNull()
    }

    /** 예전 가족에 다시 연결: 이 폰 자료는 백업 파일로 남기고 가족 것을 전부 받음 (초대 코드 없이, 관리자도 그대로) */
    suspend fun reconnect(h: Household): Result<Household> = busy {
        val u = auth!!.user ?: error("로그인 필요")
        val fresh = remote!!.household(h.id)
        require(fresh.members.any { it.uid == u.uid }) { "구성원 아님" }
        saveBackup(TAG_JOIN)
        save(fresh)
        sync!!.replaceWithFamily()
        watch(); scheduler.daily(true)
        fresh
    }.also { if (it.isSuccess) syncSoon() }

    suspend fun makeInvite(): Result<Invite> = busy {
        val u = auth!!.user ?: error("로그인 필요")
        val h = Household(_ui.value.hid, _ui.value.name, _ui.value.ownerUid, _ui.value.members)
        _ui.value.invite?.let { old -> runCatching { remote!!.deleteInvite(old.code) } }
        val inv = remote!!.createInvite(u, h, _ui.value.me?.name ?: u.name)
        store.edit().putString("invite", inviteJson(inv)).apply()
        _ui.value = _ui.value.copy(invite = inv)
        inv
    }

    suspend fun deleteInvite(): Result<Unit> = busy {
        _ui.value.invite?.let { remote!!.deleteInvite(it.code) }
        store.edit().remove("invite").apply()
        _ui.value = _ui.value.copy(invite = null)
    }

    suspend fun rename(familyName: String?, myName: String?): Result<Unit> = busy {
        val st = _ui.value; val u = auth!!.user ?: error("로그인 필요")
        if (familyName != null && st.isOwner && familyName.trim() != st.name) remote!!.renameHousehold(st.hid, familyName.trim().take(20))
        if (myName != null && myName.trim() != st.me?.name) remote!!.renameMember(st.hid, u.uid, myName.trim().take(20))
        save(remote!!.household(st.hid))
    }

    suspend fun removeMember(uid: String): Result<Unit> = busy {
        val st = _ui.value
        remote!!.removeMember(st.hid, uid)
        save(remote.household(st.hid))
    }

    /** 나가기 (관리자가 아닌 구성원). 가족 자료 사본은 이 폰에 남고 더는 맞추지 않음 */
    suspend fun leave(): Result<Unit> = busy {
        val st = _ui.value; val u = auth!!.user ?: error("로그인 필요")
        runCatching { syncNow() }
        remote!!.removeMember(st.hid, u.uid)
        runCatching { remote!!.setMeta(u.uid, null) }
        stop()
    }

    /** 가족 가계부 삭제 (관리자). 모두의 동기화가 끊기고 각자 폰의 자료는 남음 */
    suspend fun deleteFamily(): Result<Unit> = busy {
        val st = _ui.value; val u = auth!!.user ?: error("로그인 필요")
        st.invite?.let { runCatching { remote!!.deleteInvite(it.code) } }
        remote!!.deleteHousehold(st.hid, FamilySync.COLLECTIONS)
        runCatching { remote!!.setMeta(u.uid, null) }
        stop()
    }

    private suspend fun stop() {
        sync?.deactivate()
        watcher?.cancel(); watcher = null
        scheduler.daily(false)
        clearHousehold(removed = false)
    }

    fun dismissRemoved() { store.edit().putBoolean("removed", false).apply(); _ui.value = _ui.value.copy(removed = false) }

    /** 가족에 들어가기 전 등에 저장해 둔 백업 (새것 먼저) */
    fun backups(): List<FamilyBackup> = backupDir().listFiles().orEmpty().mapNotNull { f ->
        val m = Regex("^(.+)-(\\d{8}-\\d{6})\\.json$").find(f.name) ?: return@mapNotNull null
        val at = runCatching { LocalDateTime.parse(m.groupValues[2], STAMP) }.getOrNull() ?: return@mapNotNull null
        FamilyBackup(f, m.groupValues[1], at)
    }.sortedByDescending { it.at }

    /** 백업으로 되돌리기는 가족 가계부 밖에서만 (가족 모두의 가계부가 바뀌지 않게) */
    fun canRestore(): Boolean = !_ui.value.inFamily

    fun deleteBackup(b: FamilyBackup) { if (b.file.parentFile == backupDir()) b.file.delete() }

    private fun backupDir() = File(context.filesDir, "family-backups")

    /** 앱 안 family-backups 폴더에 백업 파일 (가족에 들어가기 전 자료) */
    private suspend fun saveBackup(tag: String): File {
        val dir = backupDir().also { it.mkdirs() }
        val f = File(dir, "$tag-${LocalDateTime.now().format(STAMP)}.json")
        f.writeText(backup.export(settings))
        return f
    }

    companion object {
        const val TAG = "ChagokFamily"
        const val TAG_JOIN = "before-family"
        const val TAG_UPDATE = "before-family-update"
        const val TAG_FRESH = "before-new-start"
        private val STAMP: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")
        val COLORS = listOf(0xFFF25B50, 0xFF2F6FE4, 0xFF1E9E5A, 0xFF8E5BD9, 0xFFE58A1F, 0xFF1AA3A3)

        fun membersFrom(json: String): List<Member> = runCatching {
            val a = JSONArray(json)
            (0 until a.length()).map { a.getJSONObject(it).let { o -> Member(o.getString("uid"), o.optString("name"), o.optString("role", ROLE_MEMBER), o.optLong("joinedAt")) } }
        }.getOrDefault(emptyList())

        fun inviteJson(i: Invite) = JSONObject().put("code", i.code).put("hid", i.hid).put("hn", i.householdName).put("in", i.inviterName).put("n", i.memberCount).put("exp", i.expiresAt).toString()
        fun inviteFrom(json: String): Invite? = runCatching {
            JSONObject(json).let { Invite(it.getString("code"), it.getString("hid"), it.optString("hn"), it.optString("in"), it.optInt("n"), it.getLong("exp")) }
        }.getOrNull()
    }
}

/** 뒤에서 맞추기 (WorkManager). 시험에서는 None */
interface SyncScheduler {
    /** 하루 한 번 nextDate 갱신 + 맞추기 켜고 끄기 */
    fun daily(on: Boolean)
    /** 인터넷이 연결되면 다시 */
    fun retry()

    object None : SyncScheduler { override fun daily(on: Boolean) {} ; override fun retry() {} }
}
