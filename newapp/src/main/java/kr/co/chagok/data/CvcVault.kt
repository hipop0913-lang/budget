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
 * 카드 CVC 보관함.
 *
 * - 휴대폰 보안 칩(Android Keystore)의 AES-GCM 키로 암호화해 이 앱 안에만 저장한다. 키는 밖으로 꺼낼 수 없다.
 * - 키는 "지문·얼굴 또는 화면 잠금으로 인증한 뒤 10초 동안"만 쓸 수 있다. 그래서 저장·보기 둘 다 인증이 필요하다.
 * - 화면 잠금이 없는 폰에서는 저장하지 않는다.
 * - 백업 파일에는 넣지 않는다(앱 자동 백업도 꺼져 있음). 앱을 지우거나 폰을 바꾸면 다시 입력해야 한다.
 * - 화면 잠금을 바꾸거나 지우면 키가 무효가 되고, 저장한 CVC도 모두 지운다.
 */
class CvcVault(context: Context) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("cvc_vault", Context.MODE_PRIVATE)

    class LockedOut(message: String) : Exception(message)

    /** 화면 잠금(PIN·패턴·비밀번호)이 설정되어 있어야 쓸 수 있다 */
    fun deviceSecure(): Boolean = (app.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager).isDeviceSecure

    fun has(assetId: Long): Boolean = prefs.contains(key(assetId))

    fun remove(assetId: Long) { prefs.edit().remove(key(assetId)).apply() }

    /** 인증 직후에 부른다 */
    fun save(assetId: Long, cvc: String): Result<Unit> = guard {
        require(cvc.length in 3..4 && cvc.all { it.isDigit() }) { "CVC는 숫자 3~4자리예요" }
        val cipher = Cipher.getInstance(TRANSFORM)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val ct = cipher.doFinal(cvc.toByteArray())
        val packed = cipher.iv + ct
        prefs.edit().putString(key(assetId), Base64.encodeToString(packed, Base64.NO_WRAP)).apply()
    }

    /** 인증 직후에 부른다 */
    fun read(assetId: Long): Result<String> = guard {
        val packed = Base64.decode(prefs.getString(key(assetId), null) ?: throw LockedOut("저장한 CVC가 없어요"), Base64.NO_WRAP)
        val iv = packed.copyOfRange(0, 12)
        val ct = packed.copyOfRange(12, packed.size)
        val cipher = Cipher.getInstance(TRANSFORM)
        cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, iv))
        String(cipher.doFinal(ct))
    }

    private fun <T> guard(block: () -> T): Result<T> = try {
        if (!deviceSecure()) throw LockedOut("휴대폰 화면 잠금(PIN·패턴·비밀번호)을 먼저 설정해야 CVC를 저장할 수 있어요")
        Result.success(block())
    } catch (e: KeyPermanentlyInvalidatedException) {
        wipe(); Result.failure(LockedOut("화면 잠금이 바뀌어 저장했던 CVC를 안전하게 지웠어요. 다시 입력해주세요"))
    } catch (e: UserNotAuthenticatedException) {
        Result.failure(LockedOut("인증이 끝난 지 오래됐어요. 다시 시도해주세요 (지문이 안 되면 화면 잠금 비밀번호로)"))
    } catch (e: LockedOut) {
        Result.failure(e)
    } catch (e: IllegalArgumentException) {
        Result.failure(LockedOut(e.message ?: "CVC를 확인해주세요"))
    } catch (e: Exception) {
        Result.failure(LockedOut("보안 저장소를 쓸 수 없어요 (${e.javaClass.simpleName})"))
    }

    /** 백업을 불러오면 자산 번호가 바뀌므로 모두 지운다 */
    fun clearAll() { prefs.edit().clear().apply() }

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

    private fun key(id: Long) = "cvc_$id"

    companion object {
        private const val STORE = "AndroidKeyStore"
        private const val ALIAS = "chagok_cvc_v1"
        private const val TRANSFORM = "AES/GCM/NoPadding"
        private const val AUTH_SECONDS = 10
        /** 보여준 뒤 자동으로 가리는 시간 */
        const val REVEAL_SECONDS = 10
    }
}
