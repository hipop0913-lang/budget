package kr.co.chagok.data

import android.app.KeyguardManager
import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.security.keystore.UserNotAuthenticatedException
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * 카드번호 · CVC · 유효기간 보관함.
 *
 * - 휴대폰 보안 칩(Android Keystore)의 AES-GCM 키로 암호화해 이 앱 안에만 저장한다. 키는 밖으로 꺼낼 수 없다.
 * - 키는 "지문·얼굴 또는 화면 잠금으로 인증한 뒤 10초 동안"만 쓸 수 있다. 그래서 저장·보기 둘 다 인증이 필요하다.
 * - 화면 잠금이 없는 폰에서는 저장하지 않는다.
 * - 백업 파일에는 넣지 않는다(앱 자동 백업도 꺼져 있음). 앱을 지우거나 폰을 바꾸면 다시 입력해야 한다.
 * - 화면 잠금을 바꾸거나 지우면 키가 무효가 되고, 저장한 값도 모두 지운다.
 */
class CardVault(context: Context) {
    enum class Secret(val prefix: String, val label: String) { NUMBER("num_", "카드번호"), CVC("cvc_", "CVC"), EXPIRY("exp_", "유효기간") }

    private val app = context.applicationContext
    // 0.2.0 에서 쓰던 파일 이름 그대로 (이미 넣은 CVC 유지)
    private val prefs = app.getSharedPreferences("cvc_vault", Context.MODE_PRIVATE)

    class LockedOut(message: String) : Exception(message)

    /** 화면 잠금(PIN·패턴·비밀번호)이 설정되어 있어야 쓸 수 있다 */
    fun deviceSecure(): Boolean = (app.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager).isDeviceSecure

    fun has(assetId: Long, s: Secret): Boolean = prefs.contains(s.prefix + assetId)
    fun hasAny(assetId: Long): Boolean = Secret.entries.any { has(assetId, it) }

    /** 이 카드의 카드번호·CVC·유효기간 모두 지움 */
    fun remove(assetId: Long) { prefs.edit().apply { Secret.entries.forEach { remove(it.prefix + assetId) } }.apply() }

    /** 백업을 불러오면 자산 번호가 바뀌므로 모두 지운다 */
    fun clearAll() { prefs.edit().clear().apply() }

    /** 인증 직후에 부른다. 빈 값은 건드리지 않는다 */
    fun save(assetId: Long, number: String, cvc: String, expiry: String = ""): Result<Unit> = guard {
        val n = cleanNumber(number)
        if (n.isNotEmpty()) require(validNumber(n)) { "카드번호를 다시 확인해주세요" }
        if (cvc.isNotEmpty()) require(cvc.length in 3..4 && cvc.all { it.isDigit() }) { "CVC는 숫자 3~4자리예요" }
        val exp = cleanNumber(expiry)
        if (exp.isNotEmpty()) require(validExpiry(exp)) { "유효기간은 월/년 4자리예요 (예: 08/29)" }
        val key = secretKey()
        val edit = prefs.edit()
        if (n.isNotEmpty()) edit.putString(Secret.NUMBER.prefix + assetId, encrypt(key, n))
        if (cvc.isNotEmpty()) edit.putString(Secret.CVC.prefix + assetId, encrypt(key, cvc))
        if (exp.isNotEmpty()) edit.putString(Secret.EXPIRY.prefix + assetId, encrypt(key, exp))
        edit.apply()
    }

    /** 인증 직후에 부른다. 없는 값은 빠진다 */
    fun read(assetId: Long): Result<Map<Secret, String>> = guard {
        val key = secretKey()
        Secret.entries.mapNotNull { s -> prefs.getString(s.prefix + assetId, null)?.let { s to decrypt(key, it) } }.toMap()
            .also { if (it.isEmpty()) throw LockedOut("저장한 카드 정보가 없어요") }
    }

    private fun encrypt(key: SecretKey, plain: String): String {
        val cipher = Cipher.getInstance(TRANSFORM)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        return Base64.encodeToString(cipher.iv + cipher.doFinal(plain.toByteArray()), Base64.NO_WRAP)
    }

    private fun decrypt(key: SecretKey, stored: String): String {
        val packed = Base64.decode(stored, Base64.NO_WRAP)
        val cipher = Cipher.getInstance(TRANSFORM)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, packed.copyOfRange(0, 12)))
        return String(cipher.doFinal(packed.copyOfRange(12, packed.size)))
    }

    private fun <T> guard(block: () -> T): Result<T> = try {
        if (!deviceSecure()) throw LockedOut("휴대폰 화면 잠금(PIN·패턴·비밀번호)을 먼저 설정해야 카드 정보를 저장할 수 있어요")
        Result.success(block())
    } catch (e: KeyPermanentlyInvalidatedException) {
        wipe(); Result.failure(LockedOut("화면 잠금이 바뀌어 저장했던 카드 정보를 안전하게 지웠어요. 다시 입력해주세요"))
    } catch (e: UserNotAuthenticatedException) {
        Result.failure(LockedOut("인증이 끝난 지 오래됐어요. 다시 시도해주세요 (지문이 안 되면 화면 잠금 비밀번호로)"))
    } catch (e: LockedOut) {
        Result.failure(e)
    } catch (e: IllegalArgumentException) {
        Result.failure(LockedOut(e.message ?: "입력한 값을 확인해주세요"))
    } catch (e: Exception) {
        Result.failure(LockedOut("보안 저장소를 쓸 수 없어요 (${e.javaClass.simpleName})"))
    }

    private fun wipe() {
        prefs.edit().clear().apply()
        runCatching { KeyStore.getInstance(STORE).apply { load(null) }.deleteEntry(ALIAS) }
    }

    private fun secretKey(): SecretKey {
        val ks = KeyStore.getInstance(STORE).apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setUserAuthenticationRequired(true)
            .apply {
                if (Build.VERSION.SDK_INT >= 30) {
                    setUserAuthenticationParameters(AUTH_SECONDS, KeyProperties.AUTH_BIOMETRIC_STRONG or KeyProperties.AUTH_DEVICE_CREDENTIAL)
                } else {
                    @Suppress("DEPRECATION") setUserAuthenticationValidityDurationSeconds(AUTH_SECONDS)
                }
            }
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, STORE).apply { init(spec) }.generateKey()
    }

    companion object {
        private const val STORE = "AndroidKeyStore"
        private const val ALIAS = "chagok_cvc_v1"
        private const val TRANSFORM = "AES/GCM/NoPadding"
        private const val AUTH_SECONDS = 10
        /** 보여준 뒤 자동으로 가리는 시간 */
        const val REVEAL_SECONDS = 10

        fun cleanNumber(s: String): String = s.filter { it.isDigit() }

        /** 14~19자리 + 카드번호 검증식(Luhn) */
        fun validNumber(n: String): Boolean {
            if (n.length !in 14..19) return false
            var sum = 0
            n.reversed().forEachIndexed { i, ch ->
                var d = ch - '0'
                if (i % 2 == 1) { d *= 2; if (d > 9) d -= 9 }
                sum += d
            }
            return sum % 10 == 0
        }

        /** 유효기간 MMYY: 월 01~12 */
        fun validExpiry(e: String): Boolean = e.length == 4 && e.all { it.isDigit() } && e.substring(0, 2).toInt() in 1..12

        /** "0829" → "08/29" */
        fun formatExpiry(e: String): String = if (e.length >= 3) e.take(2) + "/" + e.drop(2) else e

        /** 이번 달이 지났으면 만료 (카드는 그 달 말일까지 유효) */
        fun expired(e: String, today: java.time.LocalDate = java.time.LocalDate.now()): Boolean {
            if (!validExpiry(e)) return false
            val ym = java.time.YearMonth.of(2000 + e.substring(2).toInt(), e.substring(0, 2).toInt())
            return java.time.YearMonth.from(today).isAfter(ym)
        }

        /** 1234 5678 9012 3456 (15자리 아멕스는 4-6-5) */
        fun format(n: String): String =
            if (n.length == 15) listOf(n.take(4), n.substring(4, 10), n.substring(10)).joinToString(" ")
            else n.chunked(4).joinToString(" ")
    }
}
