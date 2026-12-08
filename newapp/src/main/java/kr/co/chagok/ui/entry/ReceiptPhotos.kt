package kr.co.chagok.ui.entry

import android.content.ActivityNotFoundException
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kr.co.chagok.data.Receipts
import kr.co.chagok.ui.common.Icon
import kr.co.chagok.ui.common.IconButton
import kr.co.chagok.ui.common.Icons
import kr.co.chagok.ui.common.card
import kr.co.chagok.ui.lock.AppLock
import kr.co.chagok.ui.theme.LocalAppColors

/** 사진 한 장 (앱 안 파일을 작게 읽어 옴). 기존 앱 사진 · 없는 파일은 안내 칸 */
@Composable
fun ReceiptImage(ref: String, maxPx: Int, modifier: Modifier = Modifier, scale: ContentScale = ContentScale.Crop, dark: Boolean = false) {
    val c = LocalAppColors.current
    val context = LocalContext.current
    var img by androidx.compose.runtime.remember(ref, maxPx) { androidx.compose.runtime.mutableStateOf<ImageBitmap?>(null) }
    androidx.compose.runtime.LaunchedEffect(ref, maxPx) {
        img = withContext(Dispatchers.IO) { runCatching { Receipts.load(context, ref, maxPx)?.asImageBitmap() }.getOrNull() }
    }
    val bmp = img
    if (bmp != null) Image(bmp, null, modifier, contentScale = scale)
    else Box(modifier.background(if (dark) Color(0xFF222222) else c.card2), contentAlignment = Alignment.Center) {
        Text(if (Receipts.isLegacy(ref)) "기존 앱\n사진" else if (Receipts.file(context, ref)?.exists() == false) "사진\n없음" else "",
            color = if (dark) Color(0xFFBBBBBB) else c.mut, fontSize = 11.sp, textAlign = TextAlign.Center, lineHeight = 14.sp)
    }
}

/** 입력 화면 "영수증 사진" 칸 (시안 ②): 찍기 · 앨범 · 크게 보기 · 빼기 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReceiptSection(photos: List<String>, onChange: (List<String>) -> Unit) {
    val c = LocalAppColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var sheet by remember { mutableStateOf(false) }
    var viewing by remember { mutableStateOf(-1) }
    var busy by remember { mutableStateOf(0) }
    var cameraTarget by rememberSaveable { mutableStateOf("") }
    // 사진이 들어오는 동안 칸이 바뀌어도 최신 목록에 더함
    val latest = rememberUpdatedList(photos)
    val left = Receipts.MAX - photos.size

    fun add(uris: List<Uri>, fromCamera: Boolean) {
        if (uris.isEmpty()) return
        busy += uris.size
        scope.launch {
            val added = withContext(Dispatchers.IO) { uris.mapNotNull { runCatching { Receipts.import(context, it) }.getOrNull() } }
            if (fromCamera) withContext(Dispatchers.IO) { Receipts.clearCamera(context) }
            busy -= uris.size
            if (added.size < uris.size) Toast.makeText(context, "사진을 읽지 못했어요", Toast.LENGTH_SHORT).show()
            onChange((latest.value + added).take(Receipts.MAX))
        }
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val t = cameraTarget; cameraTarget = ""
        if (ok && t.isNotEmpty()) add(listOf(Uri.parse(t)), true) else Receipts.clearCamera(context)
    }
    val album = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(Receipts.MAX)) { uris ->
        add(uris.take(Receipts.MAX - latest.value.size), false)
    }

    Column(Modifier.fillMaxWidth().padding(top = 10.dp).card(c, 18.dp).padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("영수증 사진", color = c.sub, fontSize = 13.sp, modifier = Modifier.weight(1f))
            if (photos.isNotEmpty()) Text("${photos.size} / ${Receipts.MAX}", color = c.mut, fontSize = 12.sp)
        }
        Row(Modifier.fillMaxWidth().padding(top = 10.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            photos.forEachIndexed { i, ref ->
                ReceiptImage(ref, 240, Modifier.size(72.dp).clip(RoundedCornerShape(14.dp)).clickable(role = Role.Image) { viewing = i }
                    .semantics { contentDescription = "영수증 사진 ${i + 1}, 눌러서 크게 보기" })
            }
            repeat(busy.coerceAtMost(left)) {
                Box(Modifier.size(72.dp).clip(RoundedCornerShape(14.dp)).background(c.card2), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.size(22.dp), color = c.pri, strokeWidth = 2.5.dp)
                }
            }
            if (left - busy > 0) Column(Modifier.size(72.dp).clip(RoundedCornerShape(14.dp)).background(c.card2).clickable(role = Role.Button) { sheet = true }
                .semantics { contentDescription = "영수증 사진 넣기" }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Icon(Icons.Camera, c.sub, 24.dp)
                Text(if (photos.isEmpty()) "사진 넣기" else "더 넣기", color = c.sub, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 3.dp))
            }
        }
    }

    if (sheet) ModalBottomSheet(onDismissRequest = { sheet = false }, containerColor = c.card) {
        Column(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 24.dp)) {
            Text("영수증 사진 넣기", color = c.ink, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 8.dp, bottom = 8.dp))
            SheetRow(Icons.Camera, "사진 찍기", "카메라로 영수증 찍기") {
                sheet = false
                val uri = Receipts.cameraUri(context)
                cameraTarget = uri.toString()
                AppLock.skipNext()
                try { camera.launch(uri) } catch (e: ActivityNotFoundException) { cameraTarget = ""; Toast.makeText(context, "카메라 앱을 찾지 못했어요", Toast.LENGTH_SHORT).show() }
            }
            SheetRow(Icons.Photo, "앨범에서 고르기", "한 번에 ${left}장까지") {
                sheet = false
                AppLock.skipNext()
                try { album.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                catch (e: ActivityNotFoundException) { Toast.makeText(context, "사진 앱을 찾지 못했어요", Toast.LENGTH_SHORT).show() }
            }
            Text("사진은 이 앱 안에만 저장돼요. 백업 파일에 함께 넣을지는 더보기 › 백업에서 정해요.", color = c.mut, fontSize = 12.sp,
                modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 8.dp))
        }
    }

    if (viewing in photos.indices) ReceiptViewer(photos, viewing, onClose = { viewing = -1 }) { i ->
        onChange(photos.filterIndexed { j, _ -> j != i })
        viewing = -1
    }
}

@Composable
private fun rememberUpdatedList(v: List<String>): androidx.compose.runtime.State<List<String>> {
    val s = remember { mutableStateOf(v) }
    s.value = v
    return s
}

@Composable
private fun SheetRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, sub: String, onClick: () -> Unit) {
    val c = LocalAppColors.current
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 8.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(c.priSoft), contentAlignment = Alignment.Center) { Icon(icon, c.priInk, 22.dp) }
        Column(Modifier.padding(start = 12.dp)) {
            Text(title, color = c.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text(sub, color = c.sub, fontSize = 12.sp, modifier = Modifier.padding(top = 1.dp))
        }
    }
}

/** 크게 보기: 넘겨 보기 · 두 번 눌러 확대 · 빼기 */
@Composable
fun ReceiptViewer(photos: List<String>, start: Int, onClose: () -> Unit, onRemove: ((Int) -> Unit)? = null) {
    val pager = rememberPagerState(start) { photos.size }
    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            HorizontalPager(pager, Modifier.fillMaxSize(), userScrollEnabled = zoom == 1f) { page ->
                val z = if (page == pager.currentPage) zoom else 1f
                val p = if (page == pager.currentPage) pan else Offset.Zero
                ReceiptImage(photos[page], 2000, Modifier.fillMaxSize()
                    .pointerInput(page) {
                        detectTapGestures(onDoubleTap = { if (zoom > 1f) { zoom = 1f; pan = Offset.Zero } else zoom = 2.5f })
                    }
                    .pointerInput(page, z > 1f) {
                        if (z > 1f) detectDragGestures { ch, d -> ch.consume(); pan += d }
                    }
                    .graphicsLayer { scaleX = z; scaleY = z; translationX = p.x; translationY = p.y }
                    .semantics { contentDescription = "영수증 사진 ${page + 1} / ${photos.size}" }, scale = ContentScale.Fit, dark = true)
            }
            Row(Modifier.fillMaxWidth().background(Color(0x66000000)).statusBarsPadding().padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(Icons.Close, "크게 보기 닫기", onClose, tint = Color.White)
                Text(if (photos.size > 1) "${pager.currentPage + 1} / ${photos.size}" else "영수증 사진", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f).padding(start = 4.dp))
                if (onRemove != null) IconButton(Icons.Trash, "이 사진 빼기", { zoom = 1f; pan = Offset.Zero; onRemove(pager.currentPage) }, tint = Color.White)
            }
            Text("두 번 누르면 확대 · 저장해야 바뀐 사진이 남아요", color = Color(0xCCFFFFFF), fontSize = 12.sp,
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 18.dp).clip(RoundedCornerShape(12.dp)).background(Color(0x66000000))
                    .padding(horizontal = 12.dp, vertical = 6.dp))
        }
    }
    androidx.compose.runtime.LaunchedEffect(pager.currentPage) { zoom = 1f; pan = Offset.Zero }
}
