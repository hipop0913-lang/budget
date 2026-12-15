package kr.co.chagok.family

import android.app.Activity
import kr.co.chagok.data.Freq
import kr.co.chagok.data.Kind
import kr.co.chagok.data.Recur
import kr.co.chagok.data.ScheduleEntity
import kr.co.chagok.data.ScheduleMode
import java.time.LocalDate
import java.time.ZoneId

/** 로그인한 사람 */
data class FamilyUser(val uid: String, val name: String, val email: String)

data class Member(val uid: String, val name: String, val role: String, val joinedAt: Long = 0) {
    val owner: Boolean get() = role == ROLE_OWNER
}

data class Household(val id: String, val name: String, val ownerUid: String, val members: List<Member>, val createdAt: Long = 0)

/** 초대 코드 (가족이 아닌 사람도 코드로 한 건 읽음 → 미리 보기에 쓸 이름을 함께 적어 둠) */
data class Invite(val code: String, val hid: String, val householdName: String, val inviterName: String, val memberCount: Int, val expiresAt: Long) {
    fun valid(now: Long = System.currentTimeMillis()) = expiresAt > now
}

/** 받은 문서. updatedAt 은 서버 시각(ms) */
data class RemoteDoc(val id: String, val data: Map<String, Any?>, val updatedAt: Long)

/** 권한 없음 (가족에서 빠졌거나 가족이 없어짐) */
class RemoteDenied(message: String = "denied") : Exception(message)

/** 인터넷 연결 없음 · 서버 응답 없음 */
class RemoteOffline(message: String = "offline") : Exception(message)

const val ROLE_OWNER = "owner"
const val ROLE_MEMBER = "member"

/**
 * Firestore 와 주고받는 일 (docs/family-sync.md). 시험에서는 가짜로 바꿔 끼움.
 * 모든 함수는 실패하면 RemoteDenied · RemoteOffline 또는 다른 예외를 던진다.
 */
interface Remote {
    suspend fun createHousehold(user: FamilyUser, name: String, myName: String): Household
    suspend fun household(hid: String): Household
    suspend fun findInvite(code: String): Invite?
    suspend fun join(user: FamilyUser, invite: Invite, myName: String): Household
    suspend fun createInvite(user: FamilyUser, h: Household, inviterName: String, validMs: Long = INVITE_VALID_MS): Invite
    suspend fun deleteInvite(code: String)
    suspend fun renameHousehold(hid: String, name: String)
    suspend fun renameMember(hid: String, uid: String, name: String)
    suspend fun removeMember(hid: String, uid: String)
    /** 가족 없애기: 하위 자료를 지운 뒤 가족 문서 (owner 만) */
    suspend fun deleteHousehold(hid: String, collections: List<String>)
    /** users/{uid}/meta/chagok (cal. 이 hid 를 찾는 곳). hid null 이면 지움 */
    suspend fun setMeta(uid: String, hid: String?)
    /** users/{uid}/meta/chagok 의 가족 id (없으면 null). 앱을 다시 깔았을 때 예전 가족을 찾는 데 씀 */
    suspend fun meta(uid: String): String?
    /** 문서들 올리기. updatedAt(서버 시각) · updatedBy 는 여기서 붙임. deleted 문서는 다른 칸을 남겨 둔 채 deleted: true */
    suspend fun push(hid: String, uid: String, collection: String, docs: List<Pair<String, Map<String, Any?>>>)
    /** updatedAt > sinceMs 인 문서 (오래된 것부터) */
    suspend fun pull(hid: String, collection: String, sinceMs: Long): List<RemoteDoc>

    companion object {
        const val INVITE_VALID_MS = 24L * 3600_000
        /** 0·O·1·I 를 뺀 영문 대문자 + 숫자 (규칙의 ^[A-HJ-NP-Z2-9]{8}$ 와 같음) */
        const val CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        fun newCode(random: java.util.Random = java.security.SecureRandom()) = (1..8).map { CODE_CHARS[random.nextInt(CODE_CHARS.length)] }.joinToString("")
        /** 입력한 코드 정리: 소문자·띄어쓰기·하이픈 허용 */
        fun normalizeCode(raw: String) = raw.uppercase().filter { it in CODE_CHARS }.take(8)
        fun showCode(code: String) = if (code.length == 8) code.take(4) + "-" + code.drop(4) else code
    }
}

/** Google 로그인 */
interface Auth {
    val user: FamilyUser?
    suspend fun signIn(activity: Activity): FamilyUser
    suspend fun signOut(activity: Activity?)
}

/**
 * 정기지출 ↔ Firestore 문서. cal. 이 읽는 규격(docs/family-sync.md 3절)을 지킴:
 * name · kind · amount · category · account · freq · anchor · nextDate · mode · enabled · deleted (+ updatedAt 은 Remote 가)
 */
object ScheduleDocs {
    const val COLLECTION = "schedules"
    val SEOUL: ZoneId = ZoneId.of("Asia/Seoul")
    fun today(): LocalDate = LocalDate.now(SEOUL)

    /** cal. 에 올리는 다음 날: 시작일과 오늘 중 늦은 날부터 따져 오늘 또는 그 뒤 첫 날 */
    fun cloudNext(s: ScheduleEntity, today: LocalDate): LocalDate {
        val start = runCatching { LocalDate.parse(s.startDate) }.getOrDefault(today)
        return Recur.firstOnOrAfter(maxOf(start, today), s.freq, s.anchor)
    }

    fun toDoc(s: ScheduleEntity, today: LocalDate): Map<String, Any?> = mapOf(
        "name" to s.name, "kind" to s.kind.toLong(), "amount" to s.amount, "category" to s.category, "account" to s.account,
        "freq" to s.freq, "anchor" to s.anchor.toLong(), "nextDate" to cloudNext(s, today).toString(), "mode" to s.mode,
        "enabled" to s.enabled, "deleted" to false,
        // 규격 밖 (cal. 은 무시)
        "toAccount" to s.toAccount, "note" to s.note, "counterparty" to s.counterparty, "fee" to s.fee,
        "startDate" to s.startDate, "position" to s.position.toLong(), "owner" to s.owner,
    )

    fun deleted(): Map<String, Any?> = mapOf("deleted" to true)

    /** 받은 문서 → 이 폰의 정기지출. 기기 안 nextDate(아직 처리 안 한 날)는 반복이 그대로면 유지 */
    fun fromDoc(id: String, d: Map<String, Any?>, existing: ScheduleEntity?, today: LocalDate): ScheduleEntity {
        val freq = d.str("freq").takeIf { it in listOf(Freq.DAILY, Freq.WEEKLY, Freq.MONTHLY, Freq.YEARLY) } ?: Freq.MONTHLY
        val anchor = d.long("anchor").toInt()
        val start = d.str("startDate").ifBlank { d.str("nextDate") }.ifBlank { today.toString() }
        val s = ScheduleEntity(
            id = existing?.id ?: 0, uid = id, name = d.str("name"), kind = d.long("kind").toInt().coerceIn(Kind.EXPENSE, Kind.TRANSFER),
            amount = d.long("amount"), category = d.str("category"), account = d.str("account").ifBlank { "미지정" },
            toAccount = d.str("toAccount"), note = d.str("note"), counterparty = d.str("counterparty"), fee = d.long("fee"),
            freq = freq, anchor = anchor, startDate = start, nextDate = "", mode = if (d.str("mode") == ScheduleMode.CONFIRM) ScheduleMode.CONFIRM else ScheduleMode.AUTO,
            enabled = d["enabled"] as? Boolean ?: true, position = d.long("position").toInt(), owner = d.str("owner"),
        )
        val keep = existing != null && existing.freq == s.freq && existing.anchor == s.anchor && existing.startDate == s.startDate
        val next = if (keep) existing!!.nextDate else Recur.firstOnOrAfter(maxOf(runCatching { LocalDate.parse(start) }.getOrDefault(today), today), freq, anchor).toString()
        return s.copy(nextDate = next)
    }
}

internal fun Map<String, Any?>.str(k: String): String = this[k] as? String ?: ""
internal fun Map<String, Any?>.long(k: String): Long = when (val v = this[k]) { is Long -> v; is Int -> v.toLong(); is Double -> v.toLong(); is Number -> v.toLong(); else -> 0L }
