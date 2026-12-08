package kr.co.chagok.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.UUID

/**
 * 영수증 사진 (시안 ②).
 * 내역의 photoUri 에 줄바꿈으로 여러 장. 새 앱 사진은 "receipt:<uuid>.jpg" (앱 안 receipts 폴더),
 * 그 밖의 값(기존 앱의 content://kr.co.pocketledger.receipts/…)은 기존 앱 사진이라 새 앱에서 열 수 없다.
 */
object Receipts {
    const val PREFIX = "receipt:"
    const val MAX = 5
    private val NAME = Regex("[a-f0-9-]{36}\\.jpg")

    fun list(photoUri: String): List<String> = photoUri.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
    fun join(list: List<String>): String = list.joinToString("\n")
    fun isLegacy(ref: String) = !ref.startsWith(PREFIX)
    fun nameOf(ref: String): String? = ref.removePrefix(PREFIX).takeIf { ref.startsWith(PREFIX) && NAME.matches(it) }
    fun validName(name: String) = NAME.matches(name)

    fun dir(context: Context) = File(context.filesDir, "receipts").also { it.mkdirs() }
    fun file(context: Context, ref: String): File? = nameOf(ref)?.let { File(dir(context), it) }

    /** 사진을 앱 안으로 옮김: 긴 변 1600px 이하, 돌려 찍은 방향 바로잡고 JPEG 로. 돌려주는 값을 photoUri 에 */
    fun import(context: Context, uri: Uri): String {
        val bmp = decode(context, uri, 1600) ?: throw IOException("사진을 읽을 수 없어요")
        val name = UUID.randomUUID().toString() + ".jpg"
        FileOutputStream(File(dir(context), name)).use { bmp.compress(Bitmap.CompressFormat.JPEG, 82, it) }
        bmp.recycle()
        return PREFIX + name
    }

    /** 작게 불러오기 (썸네일 · 크게 보기) */
    fun load(context: Context, ref: String, maxPx: Int): Bitmap? {
        val f = file(context, ref) ?: return null
        if (!f.exists()) return null
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, o)
        if (o.outWidth <= 0) return null
        return BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample(o.outWidth, o.outHeight, maxPx) })
    }

    fun sample(w: Int, h: Int, maxPx: Int): Int { var s = 1; while (w / (s * 2) >= maxPx || h / (s * 2) >= maxPx) s *= 2; return s }

    private fun decode(context: Context, uri: Uri, maxPx: Int): Bitmap? {
        val cr = context.contentResolver
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
        if (o.outWidth <= 0 || o.outHeight <= 0) return null
        val raw = cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample(o.outWidth, o.outHeight, maxPx) }) } ?: return null
        val orientation = runCatching { cr.openInputStream(uri)?.use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1) } }.getOrNull() ?: 1
        val m = Matrix()
        when (orientation) {
            2 -> m.setScale(-1f, 1f); 3 -> m.setRotate(180f); 4 -> m.setScale(1f, -1f)
            5 -> { m.setRotate(90f); m.postScale(-1f, 1f) }; 6 -> m.setRotate(90f)
            7 -> { m.setRotate(270f); m.postScale(-1f, 1f) }; 8 -> m.setRotate(270f)
        }
        var out = raw
        val longest = maxOf(raw.width, raw.height)
        if (longest > maxPx) m.postScale(maxPx.toFloat() / longest, maxPx.toFloat() / longest)
        if (!m.isIdentity) { out = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true); if (out != raw) raw.recycle() }
        return out
    }

    /** 카메라가 찍은 사진을 받을 자리 (앱 캐시, 가져온 뒤 지움) */
    fun cameraUri(context: Context): Uri {
        val d = File(context.cacheDir, "camera").also { it.mkdirs() }
        d.listFiles()?.forEach { it.delete() }
        return FileProvider.getUriForFile(context, context.packageName + ".files", File(d, UUID.randomUUID().toString() + ".jpg"))
    }

    fun clearCamera(context: Context) { File(context.cacheDir, "camera").listFiles()?.forEach { it.delete() } }

    /** 어느 내역에도 안 쓰는 사진 지우기 (저장 안 하고 닫은 입력 · 삭제한 내역). 막 붙인 사진은 남김 */
    fun cleanup(context: Context, referenced: Set<String>, olderThanMs: Long = 10 * 60_000, now: Long = System.currentTimeMillis()): Int {
        var n = 0
        dir(context).listFiles()?.forEach { f ->
            if (f.name !in referenced && now - f.lastModified() > olderThanMs) { if (f.delete()) n++ }
        }
        return n
    }

    /** 백업에서 되살리기 (이름이 맞는 것만) */
    fun restore(context: Context, name: String, bytes: ByteArray): Boolean {
        if (!validName(name) || bytes.isEmpty()) return false
        File(dir(context), name).writeBytes(bytes)
        return true
    }

    /** 내역들이 쓰는 새 앱 사진 파일 이름 */
    fun referenced(entries: List<EntryEntity>): Set<String> = entries.flatMap { list(it.photoUri) }.mapNotNull { nameOf(it) }.toSet()
}
