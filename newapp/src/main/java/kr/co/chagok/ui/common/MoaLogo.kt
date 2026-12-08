package kr.co.chagok.ui.common

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * moa. 글자 로고 (0.31.0). 굵기가 같은 둥근 선으로 직접 그린 m · o · a 와 코랄 마침표.
 * 좌표는 글자 단위: 소문자 높이 100, 선 굵기 26, 기준선 y = 100. o 와 a 는 같은 동그라미(동전).
 * 시작 화면(Intro) · 앱 아이콘(ic_launcher_foreground) 과 같은 모양.
 */
object MoaLogo {
    /** 코랄 바탕(잠금 화면) 위의 마침표: 금색 */
    val GOLD = Color(0xFFFFC346)
    const val W = 408f            // 그림 폭 (x -13 ~ 395)
    const val H = 100f
    const val RATIO = W / H
    const val STROKE = 26f
    const val M = "M0 87V35A22 22 0 0 1 44 35V87M44 35A22 22 0 0 1 88 35V87"
    const val O = "M136 50A37 37 0 1 1 210 50A37 37 0 1 1 136 50Z"
    const val A = "M258 50A37 37 0 1 1 332 50A37 37 0 1 1 258 50ZM332 13V87"
    const val DOT = "M365 85A15 15 0 1 1 395 85A15 15 0 1 1 365 85Z"
    const val O_X = 173f; const val O_Y = 50f; const val O_R = 37f
    const val DOT_X = 380f; const val DOT_Y = 85f; const val DOT_R = 15f

    /** 소문자 높이 [heightDp] 기준 (폭은 약 4.08배) */
    fun vector(word: Color, dot: Color, heightDp: Float = 20f): ImageVector =
        ImageVector.Builder("moa", (heightDp * RATIO).dp, heightDp.dp, W, H)
            .addGroup(translationX = 13f)
            .addPath(addPathNodes(M + O + A), stroke = SolidColor(word), strokeLineWidth = STROKE,
                strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
            .addPath(addPathNodes(DOT), fill = SolidColor(dot))
            .clearGroup()
            .build()
}
