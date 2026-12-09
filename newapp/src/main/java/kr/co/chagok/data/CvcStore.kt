package kr.co.chagok.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * 카드 뒷면 CVC (0.33.0~). 카드번호 · 유효기간은 저장하지 않는다.
 * - 이 폰 안에만: 안드로이드 키 저장소의 AES 키(moa_cvc_v2)로 암호화해 앱 전용 설정 파일에 둔다
 * - 가족 동기화 · 백업 파일 · 휴대폰 백업(allowBackup=false) 어디에도 넣지 않는다
 * - 보여 줄 때는 화면에서 본인 확인(지문 · 얼굴 · 화면 잠금)을 먼저 받는다
 * - 값은 로그 · 오류 메시지에 넣지 않는다
 */
class CvcStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("moa_cvc", Context.MODE_PRIVATE)

    fun has(assetId: Long): Boolean = assetId != 0L && prefs.contains(KEY + assetId)

    /** 3~4자리 숫자만. 실패하면 false */
    fun save(assetId: Long, cvc: String): Boolean {
        if (assetId == 0L || !valid(cvc)) return false
        return runCatching {
            val cipher = Cipher.getInstance(TRANSFORM).apply { init(Cipher.ENCRYPT_MODE, key()) }
            val packed = cipher.iv + cipher.doFinal(cvc.toByteArray())
            prefs.edit().putString(KEY + assetId, Base64.encodeToString(packed, Base64.NO_WRAP)).commit()
        }.getOrDefault(false)
    }

    /** 화면에서 본인 확인을 받은 뒤에만 부른다 */
    fun read(assetId: Long): String? = runCatching {
        val packed = Base64.decode(prefs.getString(KEY + assetId, null) ?: return null, Base64.NO_WRAP)
        val cipher = Cipher.getInstance(TRANSFORM).apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, packed.copyOfRange(0, 12))) }
        String(cipher.doFinal(packed.copyOfRange(12, packed.size)))
    }.getOrNull()

    fun remove(assetId: Long) { prefs.edit().remove(KEY + assetId).commit() }

    /** 백업을 불러오면 자산 번호가 바뀌므로 모두 지운다 */
    fun clearAll() { prefs.edit().clear().commit() }

    /** 없어진 자산 · 카드가 아닌 자산의 값은 지운다 */
    fun cleanup(assets: List<AssetEntity>) {
        val cards = assets.filter { it.kind == AssetKind.CARD }.map { it.id }.toSet()
        val drop = prefs.all.keys.filter { k -> k.removePrefix(KEY).toLongOrNull()?.let { it !in cards } ?: true }
        if (drop.isNotEmpty()) prefs.edit().apply { drop.forEach { remove(it) } }.commit()
    }

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance(STORE).apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, STORE).apply {
            init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build())
        }.generateKey()
    }

    companion object {
        private const val STORE = "AndroidKeyStore"
        private const val ALIAS = "moa_cvc_v2"
        private const val TRANSFORM = "AES/GCM/NoPadding"
        private const val KEY = "c_"
        fun valid(cvc: String) = cvc.length in 3..4 && cvc.all { it.isDigit() }
    }
}

/** 카드 앞면 번호: 뒤 4자리만 보이고 나머지는 별 (16자리, 4자리씩) */
object CardMask {
    fun front(last4: String): String = "**** **** **** " + (last4.filter { it.isDigit() }.takeLast(4).takeIf { it.length == 4 } ?: "****")
}
