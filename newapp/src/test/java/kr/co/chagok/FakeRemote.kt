package kr.co.chagok

import android.app.Activity
import kr.co.chagok.family.Auth
import kr.co.chagok.family.FamilyUser
import kr.co.chagok.family.Household
import kr.co.chagok.family.Invite
import kr.co.chagok.family.Member
import kr.co.chagok.family.ROLE_MEMBER
import kr.co.chagok.family.ROLE_OWNER
import kr.co.chagok.family.Remote
import kr.co.chagok.family.RemoteDenied
import kr.co.chagok.family.RemoteDoc
import kr.co.chagok.family.RemoteOffline

/** 시험용 가짜 Firestore: 서버 시각은 1씩 오르는 시계, 구성원이 아니면 RemoteDenied (firestore.rules 와 같은 뜻) */
class FakeRemote : Remote {
    var clock = 1_000_000L
    var offline = false
    val households = linkedMapOf<String, Household>()
    val invites = linkedMapOf<String, Invite>()
    val docs = linkedMapOf<String, MutableMap<String, Pair<Map<String, Any?>, Long>>>() // "hid/col" → id → (data, updatedAt)
    val meta = linkedMapOf<String, String>()
    private var seq = 0

    private fun tick() = ++clock
    private fun check() { if (offline) throw RemoteOffline() }
    private fun member(hid: String, uid: String) { check(); val h = households[hid] ?: throw RemoteDenied(); if (h.members.none { it.uid == uid }) throw RemoteDenied() }
    /** 지금 요청하는 사람 (push 의 uid 로 알 수 있는 경우 외에는 시험이 정해 줌) */
    var caller = ""

    override suspend fun createHousehold(user: FamilyUser, name: String, myName: String): Household {
        check()
        val h = Household("h${++seq}", name, user.uid, listOf(Member(user.uid, myName, ROLE_OWNER, tick())), clock)
        households[h.id] = h; return h
    }
    override suspend fun household(hid: String): Household { member(hid, caller); return households.getValue(hid) }
    override suspend fun findInvite(code: String): Invite? { check(); return invites[code] }
    override suspend fun join(user: FamilyUser, invite: Invite, myName: String): Household {
        check()
        val inv = invites[invite.code] ?: throw RemoteDenied()
        if (inv.expiresAt <= System.currentTimeMillis()) throw RemoteDenied()
        val h = households[inv.hid] ?: throw RemoteDenied()
        val n = h.copy(members = h.members + Member(user.uid, myName, ROLE_MEMBER, tick()))
        households[h.id] = n; return n
    }
    override suspend fun createInvite(user: FamilyUser, h: Household, inviterName: String, validMs: Long): Invite {
        check()
        if (households[h.id]?.ownerUid != user.uid) throw RemoteDenied()
        val inv = Invite(Remote.newCode(), h.id, h.name, inviterName, h.members.size, System.currentTimeMillis() + validMs)
        invites[inv.code] = inv; return inv
    }
    override suspend fun deleteInvite(code: String) { check(); invites.remove(code) }
    override suspend fun renameHousehold(hid: String, name: String) { member(hid, caller); households[hid] = households.getValue(hid).copy(name = name) }
    override suspend fun renameMember(hid: String, uid: String, name: String) {
        member(hid, uid); val h = households.getValue(hid)
        households[hid] = h.copy(members = h.members.map { if (it.uid == uid) it.copy(name = name) else it })
    }
    override suspend fun removeMember(hid: String, uid: String) { check(); val h = households.getValue(hid); households[hid] = h.copy(members = h.members.filter { it.uid != uid }) }
    override suspend fun deleteHousehold(hid: String, collections: List<String>) { check(); households.remove(hid); docs.keys.filter { it.startsWith("$hid/") }.forEach { docs.remove(it) } }
    override suspend fun setMeta(uid: String, hid: String?) { check(); if (hid == null) meta.remove(uid) else meta[uid] = hid }
    override suspend fun meta(uid: String): String? { check(); return meta[uid] }

    /** 서버에는 적혔는데 폰이 응답을 못 받은 경우 (한 번) */
    var failAfterWrite = false
    /** 올리기 직전에 끼워 넣을 일 (올리는 도중 화면에서 고친 경우 등) */
    var beforePush: (suspend (collection: String) -> Unit)? = null

    override suspend fun push(hid: String, uid: String, collection: String, docs: List<Pair<String, Map<String, Any?>>>) {
        beforePush?.invoke(collection)
        member(hid, uid)
        val col = this.docs.getOrPut("$hid/$collection") { linkedMapOf() }
        for ((id, data) in docs) {
            val t = tick()
            val base = if (data["deleted"] == true) (col[id]?.first ?: emptyMap()) else emptyMap()
            col[id] = (base + data + mapOf("updatedAt" to t, "updatedBy" to uid)) to t
        }
        if (failAfterWrite) { failAfterWrite = false; throw RemoteOffline() }
    }
    override suspend fun pull(hid: String, collection: String, sinceMs: Long): List<RemoteDoc> {
        member(hid, caller)
        return (docs["$hid/$collection"] ?: emptyMap<String, Pair<Map<String, Any?>, Long>>()).filter { it.value.second > sinceMs }
            .map { RemoteDoc(it.key, it.value.first, it.value.second) }.sortedBy { it.updatedAt }
    }
    fun doc(hid: String, collection: String, id: String) = docs["$hid/$collection"]?.get(id)?.first

    /** 한 사람(폰)으로 부르는 창구: household · pull · renameHousehold 의 권한 확인에 그 사람 uid 를 씀 */
    fun as_(uid: String): Remote = object : Remote by this@FakeRemote {
        override suspend fun household(hid: String): Household { caller = uid; return this@FakeRemote.household(hid) }
        override suspend fun pull(hid: String, collection: String, sinceMs: Long): List<RemoteDoc> { caller = uid; return this@FakeRemote.pull(hid, collection, sinceMs) }
        override suspend fun renameHousehold(hid: String, name: String) { caller = uid; this@FakeRemote.renameHousehold(hid, name) }
    }
}

class FakeAuth(var current: FamilyUser?) : Auth {
    override val user: FamilyUser? get() = current
    override suspend fun signIn(activity: Activity): FamilyUser = current ?: FamilyUser("u-test", "김차곡", "test@example.com").also { current = it }
    override suspend fun signOut(activity: Activity?) { current = null }
}
