package kr.co.chagok.data

import android.content.Context
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.UserNotAuthenticatedException
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * 예전(0.29.x 까지) 카드번호 · CVC · 유효기간 보관함의 정리 전용.
 *
 * 0.30.0 부터 카드번호 전체 · 유효기간 · CVC 는 새로 넣거나 보여 주거나 복사하지 않는다.
 * 남은 값은 아래 규칙으로 지운다.
 * - CVC · 유효기간: 앱을 열면 바로 지움
 * - 카드번호: 그 카드에 뒤 4자리가 이미 있으면 바로 지움. 없으면 카드 뒷면에서
 *   "뒤 4자리만 남기기"(본인 확인 후 뒤 4자리만 꺼내고 지움) 또는 "지우기"를 고를 때까지 둔다.
 *   (키가 본인 확인을 요구해 앱이 혼자서는 뒤 4자리를 꺼낼 수 없기 때문)
 * - 보관함이 비면 이 보관함 전용 키(chagok_cvc_v1)도 지운다. 앱 잠금 등 다른 기능은 이 키를 쓰지 않는다.
 * 값은 로그 · 오류 메시지 · 백업 · 가족 동기화 어디에도 넣지 않는다.
 */
class CardVault(context: Context) {
    private val app = context.applicationContext
    // 0.2.0 에서 쓰던 파일 이름 그대로
    private val prefs = app.getSharedPreferences("cvc_vault", Context.MODE_PRIVATE)

    /** 뒤 4자리를 아직 꺼내지 않은 예전 카드번호가 남아 있는지 */
    fun hasNumber(assetId: Long): Boolean = assetId != 0L && prefs.contains(NUMBER + assetId)

    /** 저장된 항목 수 (값은 보지 않음) */
    fun count(): Int = prefs.all.size

    /** 이 카드 값 모두 지움 */
    fun remove(assetId: Long) { prefs.edit().remove(NUMBER + assetId).remove(CVC + assetId).remove(EXPIRY + assetId).commit(); dropKeyIfEmpty() }

    /** 백업을 불러오면 자산 번호가 바뀌므로 모두 지운다 */
    fun clearAll() { prefs.edit().clear().commit(); dropKeyIfEmpty() }

    /**
     * 앱을 열 때 부른다. 지운 항목 수를 돌려준다 (값은 다루지 않음).
     * @param assets 지금 자산 목록. 뒤 4자리가 있는 카드, 없어진 자산의 카드번호는 지운다.
     */
    fun cleanup(assets: List<AssetEntity>): Int {
        val byId = assets.associateBy { it.id }
        val drop = prefs.all.keys.filter { k ->
            when {
                k.startsWith(CVC) || k.startsWith(EXPIRY) -> true
                k.startsWith(NUMBER) -> {
                    val a = k.removePrefix(NUMBER).toLongOrNull()?.let { byId[it] }
                    a == null || a.last4.isNotBlank()
                }
                else -> true
            }
        }
        if (drop.isNotEmpty()) prefs.edit().apply { drop.forEach { remove(it) } }.commit()
        dropKeyIfEmpty()
        return drop.size
    }

    /**
     * 본인 확인 직후에 부른다. 예전 카드번호에서 뒤 4자리만 돌려주고 원래 값은 지운다.
     * 실패해도 메시지에 카드 값은 넣지 않는다.
     */
    fun takeLast4(assetId: Long): Result<String> = try {
        val stored = prefs.getString(NUMBER + assetId, null) ?: throw IllegalStateException("저장된 카드번호가 없어요")
        val key = KeyStore.getInstance(STORE).apply { load(null) }.getKey(ALIAS, null) as? SecretKey
            ?: throw IllegalStateException("보관함 키가 없어 꺼낼 수 없어요. 지우기를 눌러 주세요")
        val packed = Base64.decode(stored, Base64.NO_WRAP)
        val cipher = Cipher.getInstance(TRANSFORM)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, packed.copyOfRange(0, 12)))
        val digits = String(cipher.doFinal(packed.copyOfRange(12, packed.size))).filter { it.isDigit() }
        remove(assetId)
        if (digits.length < 4) throw IllegalStateException("뒤 4자리를 찾지 못했어요") else Result.success(digits.takeLast(4))
    } catch (e: KeyPermanentlyInvalidatedException) {
        remove(assetId); Result.failure(IllegalStateException("화면 잠금이 바뀌어 꺼낼 수 없어 지웠어요. 뒤 4자리는 수정에서 직접 넣어 주세요"))
    } catch (e: UserNotAuthenticatedException) {
        Result.failure(IllegalStateException("인증이 끝난 지 오래됐어요. 다시 시도해 주세요"))
    } catch (e: IllegalStateException) {
        Result.failure(e)
    } catch (e: Exception) {
        Result.failure(IllegalStateException("보안 저장소를 쓸 수 없어요 (${e.javaClass.simpleName})"))
    }

    private fun dropKeyIfEmpty() {
        if (prefs.all.isNotEmpty()) return
        runCatching { KeyStore.getInstance(STORE).apply { load(null) }.takeIf { it.containsAlias(ALIAS) }?.deleteEntry(ALIAS) }
    }

    companion object {
        private const val STORE = "AndroidKeyStore"
        /** 이 보관함만 쓰던 키 */
        private const val ALIAS = "chagok_cvc_v1"
        private const val TRANSFORM = "AES/GCM/NoPadding"
        private const val NUMBER = "num_"
        private const val CVC = "cvc_"
        private const val EXPIRY = "exp_"
    }
}
