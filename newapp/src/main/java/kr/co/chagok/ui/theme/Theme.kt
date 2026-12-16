package kr.co.chagok.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import kr.co.chagok.R

/** 시안 C-1(코랄 라이트) / C-3(소프트 다크) 색 */
data class AppColors(
    val dark: Boolean,
    val bg: Color, val card: Color, val card2: Color,
    val ink: Color, val sub: Color, val mut: Color, val line: Color,
    val pri: Color, val onPri: Color, val priSoft: Color, val priInk: Color,
    val expSoft: Color, val expInk: Color, val incSoft: Color, val incInk: Color, val inc: Color,
    val transfer: Color,
    val navBg: Color, val navInactive: Color, val navActiveBg: Color, val navActiveInk: Color,
    val sunday: Color, val saturday: Color,
    /** 줄어든 지출 · 남은 돈 · 절약 (민트) */
    val save: Color,
    /** 비교 막대 (평균 등 회색) */
    val compare: Color,
    /** 분류 파스텔 [배경, 글자] 6가지 */
    val tones: List<Pair<Color, Color>>,
)

val LightColors = AppColors(
    dark = false,
    bg = Color(0xFFF6F6F9), card = Color(0xFFFFFFFF), card2 = Color(0xFFF1F2F6),
    ink = Color(0xFF222428), sub = Color(0xFF666C76), mut = Color(0xFF9AA0AA), line = Color(0xFFECEDF1),
    pri = Color(0xFFF25B50), onPri = Color.White, priSoft = Color(0xFFFFECEA), priInk = Color(0xFFD94136),
    expSoft = Color(0xFFFFECEA), expInk = Color(0xFFC2382D), incSoft = Color(0xFFE8F0FE), incInk = Color(0xFF2F6FD6), inc = Color(0xFF4C8DF6),
    transfer = Color(0xFF7A808A),
    navBg = Color.White, navInactive = Color(0xFF9AA0AA), navActiveBg = Color(0xFFFFECEA), navActiveInk = Color(0xFFD94136),
    sunday = Color(0xFFF25B50), saturday = Color(0xFF4C8DF6),
    save = Color(0xFF16805B), compare = Color(0xFFB9BDC6),
    tones = listOf(
        Color(0xFFFFEBD6) to Color(0xFF9A4A0C), Color(0xFFFFF3CC) to Color(0xFF7A5600), Color(0xFFE3ECFF) to Color(0xFF2541A3),
        Color(0xFFEEE6FD) to Color(0xFF5B2E9E), Color(0xFFDDF4E8) to Color(0xFF16613B), Color(0xFFE0F3F5) to Color(0xFF1F6370),
    ),
)

val DarkColors = AppColors(
    dark = true,
    // 0.30.0 다크 팔레트 (명세 4장): 배경 #141416 · 카드 #202024 · 글자 #F4F4F5 · 보조 #B3B3B8 · 강조/지출 #FF6B5F(0.49.8, 웹과 같게 · 더 선명하게) · 수입/절약 #65BA9A · 비교 #88898F
    bg = Color(0xFF141416), card = Color(0xFF202024), card2 = Color(0xFF2B2B30),
    ink = Color(0xFFF4F4F5), sub = Color(0xFFB3B3B8), mut = Color(0xFF8A8A90), line = Color(0xFF303036),
    pri = Color(0xFFFF6B5F), onPri = Color.White, priSoft = Color(0x29FF6B5F), priInk = Color(0xFFFFB3AC),
    expSoft = Color(0x29FF6B5F), expInk = Color(0xFFFFB3AC), incSoft = Color(0x2E7EA8EC), incInk = Color(0xFFA3C2F2), inc = Color(0xFF7EA8EC),
    transfer = Color(0xFFB3B3B8),
    navBg = Color(0xFF202024), navInactive = Color(0xFFB3B3B8), navActiveBg = Color(0x29FF6B5F), navActiveInk = Color(0xFFFF6B5F),
    sunday = Color(0xFFFF6B5F), saturday = Color(0xFF7EA8EC),
    save = Color(0xFF65BA9A), compare = Color(0xFF88898F),
    tones = listOf(
        Color(0xFF4A3325) to Color(0xFFFFC79A), Color(0xFF463C22) to Color(0xFFFFDB85), Color(0xFF2C3A57) to Color(0xFFC8D8FF),
        Color(0xFF3D3254) to Color(0xFFDCCBFF), Color(0xFF2A4536) to Color(0xFFB0EBC9), Color(0xFF28414A) to Color(0xFFABE5EC),
    ),
)

val LocalAppColors = staticCompositionLocalOf { LightColors }

val Pretendard = FontFamily(
    Font(R.font.pretendard_regular, FontWeight.Normal),
    Font(R.font.pretendard_semibold, FontWeight.SemiBold),
    Font(R.font.pretendard_bold, FontWeight.Bold),
    Font(R.font.pretendard_extrabold, FontWeight.ExtraBold),
)

@Composable
fun ChagokTheme(theme: String = "system", content: @Composable () -> Unit) {
    val dark = when (theme) { "dark" -> true; "light" -> false; else -> isSystemInDarkTheme() }
    val c = if (dark) DarkColors else LightColors
    val scheme = if (dark) darkColorScheme(
        primary = c.pri, onPrimary = c.onPri, background = c.bg, surface = c.card, onSurface = c.ink, onBackground = c.ink,
        surfaceVariant = c.card2, onSurfaceVariant = c.sub, outline = c.line, surfaceContainerHigh = c.card, surfaceContainerHighest = c.card2,
        primaryContainer = c.priSoft, onPrimaryContainer = c.priInk,
    ) else lightColorScheme(
        primary = c.pri, onPrimary = c.onPri, background = c.bg, surface = c.card, onSurface = c.ink, onBackground = c.ink,
        surfaceVariant = c.card2, onSurfaceVariant = c.sub, outline = c.line, surfaceContainerHigh = c.card, surfaceContainerHighest = c.card2,
        primaryContainer = c.priSoft, onPrimaryContainer = c.priInk,
    )
    val base = Typography()
    val t = TextStyle(fontFamily = Pretendard)
    val typography = Typography(
        displayLarge = base.displayLarge.merge(t), displayMedium = base.displayMedium.merge(t), displaySmall = base.displaySmall.merge(t),
        headlineLarge = base.headlineLarge.merge(t), headlineMedium = base.headlineMedium.merge(t), headlineSmall = base.headlineSmall.merge(t),
        titleLarge = base.titleLarge.merge(t), titleMedium = base.titleMedium.merge(t), titleSmall = base.titleSmall.merge(t),
        bodyLarge = base.bodyLarge.merge(t), bodyMedium = base.bodyMedium.merge(t), bodySmall = base.bodySmall.merge(t),
        labelLarge = base.labelLarge.merge(t), labelMedium = base.labelMedium.merge(t), labelSmall = base.labelSmall.merge(t),
    )
    CompositionLocalProvider(LocalAppColors provides c) {
        MaterialTheme(colorScheme = scheme, typography = typography, content = content)
    }
}
