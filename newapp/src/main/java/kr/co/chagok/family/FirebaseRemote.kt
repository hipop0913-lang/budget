package kr.co.chagok.family

import android.app.Activity
import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.google.android.gms.tasks.Task
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseApp
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout
import java.util.Date
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** google-services.json 으로 만든 빌드인지 (없으면 Firebase 가 초기화되지 않음) */
object FirebaseCheck {
    fun available(context: Context): Boolean = runCatching { FirebaseApp.getApps(context).isNotEmpty() }.getOrDefault(false)
    /** google-services 플러그인이 만드는 웹 클라이언트 id (코드에 적지 않음) */
    fun webClientId(context: Context): String? {
        val id = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
        return if (id == 0) null else context.getString(id)
    }
}

internal suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { c ->
    addOnCompleteListener { t ->
        val e = t.exception
        if (e == null) c.resume(t.result) else c.resumeWithException(e)
    }
}

class FirebaseRemote : Remote {
    private val fs get() = FirebaseFirestore.getInstance()
    private fun house(hid: String) = fs.collection("households").document(hid)
    private val ts get() = FieldValue.serverTimestamp()

    /** Firestore 오류 → RemoteDenied / RemoteOffline. 쓰기는 오프라인이면 끝나지 않으므로 시간 제한 */
    private suspend fun <T> call(block: suspend () -> T): T = try {
        withTimeout(20_000) { block() }
    } catch (e: FirebaseFirestoreException) {
        throw when (e.code) {
            FirebaseFirestoreException.Code.PERMISSION_DENIED, FirebaseFirestoreException.Code.NOT_FOUND -> RemoteDenied(e.code.name)
            FirebaseFirestoreException.Code.UNAVAILABLE, FirebaseFirestoreException.Code.DEADLINE_EXCEEDED -> RemoteOffline(e.code.name)
            else -> e
        }
    } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
        throw RemoteOffline("timeout")
    }

    private fun millis(v: Any?): Long = (v as? Timestamp)?.toDate()?.time ?: 0L

    @Suppress("UNCHECKED_CAST")
    private fun household(d: DocumentSnapshot): Household {
        val m = d.get("members") as? Map<String, Map<String, Any?>> ?: emptyMap()
        val members = m.map { (uid, v) -> Member(uid, v["name"] as? String ?: "", v["role"] as? String ?: ROLE_MEMBER, millis(v["joinedAt"])) }
            .sortedWith(compareBy({ !it.owner }, { it.joinedAt }))
        return Household(d.id, d.getString("name") ?: "", d.getString("ownerUid") ?: "", members, millis(d.get("createdAt")))
    }

    override suspend fun createHousehold(user: FamilyUser, name: String, myName: String): Household = call {
        val ref = fs.collection("households").document()
        ref.set(mapOf("name" to name, "ownerUid" to user.uid, "createdAt" to ts, "updatedAt" to ts,
            "members" to mapOf(user.uid to mapOf("name" to myName, "role" to ROLE_OWNER, "joinedAt" to ts)))).await()
        household(ref.get(Source.SERVER).await())
    }

    override suspend fun household(hid: String): Household = call {
        val d = house(hid).get(Source.SERVER).await()
        if (!d.exists()) throw RemoteDenied("gone")
        household(d)
    }

    override suspend fun findInvite(code: String): Invite? = call {
        val d = fs.collection("invites").document(code).get(Source.SERVER).await()
        if (!d.exists()) null else Invite(code, d.getString("hid") ?: "", d.getString("householdName") ?: "", d.getString("inviterName") ?: "",
            (d.getLong("memberCount") ?: 0).toInt(), millis(d.get("expiresAt")))
    }

    override suspend fun join(user: FamilyUser, invite: Invite, myName: String): Household = call {
        house(invite.hid).update(mapOf<String, Any>(
            "members.${user.uid}" to mapOf("name" to myName, "role" to ROLE_MEMBER, "joinedAt" to ts, "invite" to invite.code),
            "updatedAt" to ts,
        )).await()
        household(house(invite.hid).get(Source.SERVER).await())
    }

    override suspend fun createInvite(user: FamilyUser, h: Household, inviterName: String, validMs: Long): Invite = call {
        var last: Exception? = null
        repeat(5) {
            val code = Remote.newCode()
            val exp = System.currentTimeMillis() + validMs
            try {
                // 같은 코드가 이미 있으면 규칙이 덮어쓰기를 막음 → 다른 코드로 다시
                fs.collection("invites").document(code).set(mapOf("hid" to h.id, "createdBy" to user.uid, "expiresAt" to Timestamp(Date(exp)),
                    "householdName" to h.name, "inviterName" to inviterName, "memberCount" to h.members.size.toLong())).await()
                return@call Invite(code, h.id, h.name, inviterName, h.members.size, exp)
            } catch (e: FirebaseFirestoreException) {
                if (e.code != FirebaseFirestoreException.Code.PERMISSION_DENIED) throw e
                last = e
            }
        }
        throw last ?: RemoteDenied("invite")
    }

    override suspend fun deleteInvite(code: String) = call { fs.collection("invites").document(code).delete().await(); Unit }

    override suspend fun renameHousehold(hid: String, name: String) = call { house(hid).update(mapOf<String, Any>("name" to name, "updatedAt" to ts)).await(); Unit }

    override suspend fun renameMember(hid: String, uid: String, name: String) = call {
        house(hid).update(mapOf<String, Any>("members.$uid.name" to name, "updatedAt" to ts)).await(); Unit
    }

    override suspend fun removeMember(hid: String, uid: String) = call {
        house(hid).update(mapOf<String, Any>("members.$uid" to FieldValue.delete(), "updatedAt" to ts)).await(); Unit
    }

    override suspend fun deleteHousehold(hid: String, collections: List<String>) = call {
        for (c in collections) {
            while (true) {
                val docs = house(hid).collection(c).limit(400).get(Source.SERVER).await().documents
                if (docs.isEmpty()) break
                val b = fs.batch(); docs.forEach { b.delete(it.reference) }; b.commit().await()
            }
        }
        house(hid).delete().await(); Unit
    }

    override suspend fun meta(uid: String): String? = call {
        val d = fs.collection("users").document(uid).collection("meta").document("chagok").get(Source.SERVER).await()
        d.getString("householdId")?.takeIf { it.isNotBlank() }
    }

    override suspend fun setMeta(uid: String, hid: String?) = call {
        val ref = fs.collection("users").document(uid).collection("meta").document("chagok")
        if (hid == null) ref.delete().await() else ref.set(mapOf("householdId" to hid, "updatedAt" to ts)).await()
        Unit
    }

    override suspend fun push(hid: String, uid: String, collection: String, docs: List<Pair<String, Map<String, Any?>>>) = call {
        val b = fs.batch()
        for ((id, data) in docs) {
            val ref = house(hid).collection(collection).document(id)
            val full = data + mapOf("updatedAt" to ts, "updatedBy" to uid)
            if (data["deleted"] == true) b.set(ref, full, SetOptions.merge()) else b.set(ref, full)
        }
        b.commit().await(); Unit
    }

    /** 500건씩 나눠 받음 (내역 수천 건도 쪽마다 시간 제한 안에). 같은 시각 문서는 커서가 문서 id 로 이어 줌 */
    override suspend fun pull(hid: String, collection: String, sinceMs: Long): List<RemoteDoc> {
        val base = house(hid).collection(collection).whereGreaterThan("updatedAt", Timestamp(Date(sinceMs)))
            .orderBy("updatedAt", Query.Direction.ASCENDING).limit(PAGE.toLong())
        val out = ArrayList<RemoteDoc>()
        var last: DocumentSnapshot? = null
        while (true) {
            val page = call { (last?.let { base.startAfter(it) } ?: base).get(Source.SERVER).await().documents }
            page.mapTo(out) { d ->
                val data = (d.data ?: emptyMap()).mapValues { (_, v) -> if (v is Timestamp) v.toDate().time else v }
                RemoteDoc(d.id, data, millis(d.get("updatedAt")))
            }
            if (page.size < PAGE) break
            last = page.last()
        }
        return out
    }

    private companion object { const val PAGE = 500 }
}

/** Google 로그인 (Credential Manager) → Firebase Auth */
class GoogleAuth(private val context: Context) : Auth {
    override val user: FamilyUser?
        get() = FirebaseAuth.getInstance().currentUser?.let { FamilyUser(it.uid, it.displayName ?: "", it.email ?: "") }

    override suspend fun signIn(activity: Activity): FamilyUser {
        val clientId = FirebaseCheck.webClientId(context) ?: error("웹 클라이언트 id 없음")
        kr.co.chagok.ui.lock.AppLock.skipNext()
        val req = GetCredentialRequest.Builder().addCredentialOption(GetSignInWithGoogleOption.Builder(clientId).build()).build()
        val cred = CredentialManager.create(activity).getCredential(activity, req).credential
        require(cred is CustomCredential && cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) { "Google 계정이 아님" }
        val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
        FirebaseAuth.getInstance().signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
        return user ?: error("로그인 실패")
    }

    override suspend fun signOut(activity: Activity?) {
        FirebaseAuth.getInstance().signOut()
        runCatching { CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest()) }
    }
}
