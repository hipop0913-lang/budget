package kr.co.chagok.ui.common

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * bud. 글자 로고 (Inter Bold · SIL OFL 을 경로로 바꾼 것). cal. · pic. 과 같은 모양이고 마침표만 앱 색.
 * 크기는 [heightDp] 높이 기준(폭은 비율대로 약 2.73배).
 */
object BudLogo {
    /** 코랄 바탕(시작 화면 · 잠금) 위의 마침표: 시작 모션 동전과 같은 금색 */
    val GOLD = Color(0xFFFFC346)
    const val RATIO = 2.7310f
    private const val WORD = "M754 19C1012 19 1209 -185 1209 -557C1209 -939 1004 -1132 756 -1132C566 -1132 478 -1019 437 -930H428V-1490H128V0H423V-179H437C479 -89 571 19 754 19ZM662 -222C509 -222 421 -356 421 -558C421 -761 508 -892 662 -892C819 -892 902 -754 902 -558C902 -361 818 -222 662 -222ZM1763.04 14C1933.04 14 2047.04 -74 2110.04 -232L2114.04 0H2398.04V-1118H2097.04V-471C2097.04 -323 2007.04 -237 1880.04 -237C1754.04 -237 1678.04 -320 1678.04 -459V-1118H1378.04V-407C1378.04 -145 1531.04 14 1763.04 14ZM3021.08 19C3203.08 19 3296.08 -89 3337.08 -179H3352.08V0H3647.08V-1490H3347.08V-930H3337.08C3297.08 -1019 3209.08 -1132 3019.08 -1132C2771.08 -1132 2565.08 -939 2565.08 -557C2565.08 -185 2763.08 19 3021.08 19ZM3113.08 -222C2957.08 -222 2873.08 -361 2873.08 -558C2873.08 -754 2955.08 -892 3113.08 -892C3267.08 -892 3353.08 -761 3353.08 -558C3353.08 -356 3266.08 -222 3113.08 -222Z"
    private const val DOT = "M4076.12 19C4174.12 19 4249.12 -56 4249.12 -153C4249.12 -250 4174.12 -325 4076.12 -325C3978.12 -325 3903.12 -250 3903.12 -153C3903.12 -56 3978.12 19 4076.12 19Z"
    fun vector(word: Color, dot: Color, heightDp: Float = 24f): ImageVector =
        ImageVector.Builder("bud", (heightDp * RATIO).dp, heightDp.dp, 4121.12f, 1509.00f)
            .addGroup(translationX = -128.00f, translationY = 1490.00f)
            .addPath(addPathNodes(WORD), fill = SolidColor(word))
            .addPath(addPathNodes(DOT), fill = SolidColor(dot))
            .clearGroup()
            .build()
}
