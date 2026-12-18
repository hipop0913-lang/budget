package kr.co.chagok

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import kr.co.chagok.data.AssetEntity
import kr.co.chagok.data.AssetKind
import kr.co.chagok.data.Ownership
import kr.co.chagok.ui.common.LocalOwnership
import kr.co.chagok.ui.entry.AssetPicker
import kr.co.chagok.ui.theme.ChagokTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 0.50.6: 구성원이 등록한 카드도 입력 화면 자산 고르기에 'OO 것' 아래로 나오고 고를 수 있음 (수정은 소유자만) */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xxhdpi")
class MemberCardsTest {
    @get:Rule val rule = createComposeRule()

    @Test fun pickerShowsMemberCards() {
        val own = Ownership("mom", mapOf("mom" to "엄마", "dad" to "아빠"), "mom")
        val assets = listOf(
            AssetEntity(id = 1, name = "생활비통장", groupName = "은행", kind = AssetKind.BANK),
            AssetEntity(id = 2, name = "엄마 카드", groupName = "카드", kind = AssetKind.CARD, owner = "mom"),
            AssetEntity(id = 3, name = "아빠 신용카드", groupName = "카드", kind = AssetKind.CARD, owner = "dad"),
        )
        var picked = ""
        var edited: AssetEntity? = null
        rule.setContent {
            ChagokTheme {
                CompositionLocalProvider(LocalOwnership provides own) {
                    AssetPicker(assets, listOf("은행", "카드"), "생활비통장", onEdit = { edited = it }, others = true) { picked = it }
                }
            }
        }
        rule.onNodeWithText("아빠 것").assertExists()
        rule.onNodeWithText("아빠 신용카드").performClick()
        assertEquals("아빠 신용카드", picked)
        // 편집 모드: 아빠 카드는 눌러도 고칠 수 없음
        rule.onNodeWithText("편집").performClick()
        rule.onNodeWithText("아빠 신용카드").performClick()
        assertEquals(null, edited)
        rule.onNodeWithText("엄마 카드").performClick()
        assertEquals("엄마 카드", edited?.name)
        assertEquals(1, rule.onAllNodesWithText("아빠 신용카드").fetchSemanticsNodes().size)
    }
}
