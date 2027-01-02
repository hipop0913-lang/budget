package kr.co.chagok

import android.content.Context
import kotlinx.coroutines.runBlocking
import kr.co.chagok.collect.Collector
import kr.co.chagok.collect.Suggest
import kr.co.chagok.data.AssetEntity
import kr.co.chagok.data.CategoryEntity
import kr.co.chagok.data.EntryEntity
import kr.co.chagok.data.Kind
import kr.co.chagok.data.NotificationParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.LocalDateTime
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NotificationTest {
    private val zone = ZoneId.of("Asia/Seoul")
    private val at = LocalDateTime.of(2026, 12, 3, 12, 45).atZone(zone).toInstant().toEpochMilli()
    private fun p(title: String, body: String) = NotificationParser.parse(title, body, at, zone)

    /** 0.57.1 지출처 띄어쓰기: 두 칸 · 전각 공백은 한 칸 (웹 parser.test.ts 와 같은 장면) */
    @Test fun partySpaces() {
        val at = java.time.ZonedDateTime.of(2026, 12, 24, 14, 0, 0, 0, java.time.ZoneId.of("Asia/Seoul")).toInstant().toEpochMilli()
        val z = java.time.ZoneId.of("Asia/Seoul")
        for (gap in listOf("  ", "\u3000", " \u00A0 ")) {
            val r = NotificationParser.parsePasted("NH카드3*4*승인\n홍*동\n7,000원 일시불\n12/24 13:20\n하귀농협${gap}하나로마트", at, z)
            assertEquals("하귀농협 하나로마트", r?.party)
        }
        assertEquals("하귀농협 하나로마트", kr.co.chagok.data.oneSpace(" 하귀농협 \u3000하나로마트 "))
    }

    @Test fun cardApproval() {
        val r = p("KB국민카드", "[KB국민체크] 12,800원 승인\n홍*동\n12/03 12:41\n스타벅스 강남점\n누적 1,203,400원")!!
        assertEquals("expense", r.kind); assertEquals(12_800L, r.amount)
        assertEquals("스타벅스 강남점", r.party); assertEquals("2026-12-03", r.date); assertEquals("12:41", r.time); assertTrue(r.dateFromText)
    }

    /** 카드사마다 다른 승인 문자 모양 (웹 parser.test.ts EXPENSES 와 같은 문장) */
    @Test fun expenseMerchants() {
        val cases = listOf(
            listOf("", "[Web발신]\n신한카드(1234)승인 홍*동 12,000원(일시불)12/09 12:31 스타벅스강남점 누적1,234,560원", "expense", "스타벅스강남점", "12000"),
            listOf("", "[Web발신]\n신한체크승인 홍*동 8,500원 12/09 12:31 (주)이마트성수점 잔액123,000원", "expense", "(주)이마트성수점", "8500"),
            listOf("", "[Web발신]\n삼성1234승인 홍*동\n12,000원 일시불\n12/09 12:31 스타벅스\n누적1,234,560원", "expense", "스타벅스", "12000"),
            listOf("", "[Web발신]\n현대카드 ZERO 승인\n홍*동\n12,000원 일시불\n12/09 12:31\n스타벅스강남\n누적1,234,560원", "expense", "스타벅스강남", "12000"),
            listOf("", " 회원님, 현대카드 승인 안내입니다.\n\n현대 네이버 승인 \n12/09 12:31 \n12,000원 일시불 \n스타벅스강남               \n", "expense", "스타벅스강남", "12000"),
            listOf("", "[하나카드] 승인 안내\n◆ 사용금액 : 12,000원\n    - 손님명 : 홍*동님\n◆ 이용현황\n    - 이용카드 : 하나 12*\n    - 거래종류 : 신용\n    - 거래구분 : 일시불\n    - 가맹점명 : 스타벅스강남\n    - 거래시간 : 12/09 12:31\n◆ 누적금액 : 1,234,560원", "expense", "스타벅스강남", "12000"),
            listOf("", "삼성1234승인 홍*동\n12,000원 일시불\n12/09 12:31 스타벅스강남\n누적1,234,560원", "expense", "스타벅스강남", "12000"),
            listOf("", "KB국민카드1234승인\n홍*동님\n12,000원 일시불\n12/09 12:31\n스타벅스강남\n누적1,234,560원", "expense", "스타벅스강남", "12000"),
            listOf("", "[Web발신]\nNH카드12신용승인\n홍*동\n12,000원\n12/09 12:31\nApple\n총누적1,234,560원", "expense", "Apple", "12000"),
            listOf("", "[Web발신]\nNH카드12신용승인\n\n12,000원\n12/09 12:31\nApple\n총", "expense", "Apple", "12000"),
            listOf("현대카드", "자동납부 승인 홍*님 모아전력공사 12월-전기료 65,160원", "expense", "모아전력공사 전기료", "65160"),
            listOf("현대카드", "승인 홍*동님 스타벅스강남 12,000원 일시불", "expense", "스타벅스강남", "12000"),
            listOf("", "[Web발신]\n롯데카드 승인 12,000원 일시불 12/09 12:31 스타벅스강남점 홍*동", "expense", "스타벅스강남점", "12000"),
            listOf("", "[Web발신]\n하나(1234)홍*동님 12,000원 일시불 승인 12/09 12:31 스타벅스", "expense", "스타벅스", "12000"),
            listOf("", "[Web발신]\nNH카드1*2*승인\n홍*동\n12,000원 일시불\n12/09 12:31\n스타벅스", "expense", "스타벅스", "12000"),
            listOf("", "[Web발신]\n신한카드(1234)승인 홍*동 360,000원(03개월)12/09 12:31 하이마트 누적1,234,560원", "expense", "하이마트", "360000"),
            listOf("", "[Web발신]\n신한카드(1234)승인 홍*동 USD 12.50 12/09 12:31 AMAZON", "unknown", "AMAZON", "0"),
            listOf("카카오페이", "12,000원 결제 완료\n스타벅스", "expense", "스타벅스", "12000"),
            listOf("네이버페이", "결제 12,000원 | 스타벅스 강남점", "expense", "스타벅스 강남점", "12000"),
            listOf("", "[KB]12/09 12:31\n123456**789\n스타벅스\n체크카드출금\n12,000\n잔액1,234,567", "expense", "스타벅스", "12000"),
            listOf("", "[신한은행] 12/09 출금 55,000원 KT통신요금 잔액 1,000,000원", "expense", "KT통신요금", "55000"),
            listOf("결제", "[탐나는전] 카페오르덴 4,000원 결제 되었습니다. 12/10 17:54 잔액 128,664원", "expense", "카페오르덴", "4000"),
            listOf("결제", "[탐나는전] 씨유(CU) 제주외도중앙점 2,700원 결제 되었습니다. 12/10 18:15 잔액 105,214원", "expense", "씨유(CU) 제주외도중앙점", "2700"),
            listOf("", "[Web발신]\n[탐나는전] 카페오르덴 4,000원 결제 되었습니다. 12/10 17:54 잔액 128,664원", "expense", "카페오르덴", "4000"),
        )
        for ((title, body, kind, party, amount) in cases) {
            val r = if (title.isEmpty()) NotificationParser.parsePasted(body, at, zone) else p(title, body)
            assertEquals(body, listOf(kind, amount, party), listOf(r?.kind, r?.amount?.toString(), r?.party))
        }
    }

    /** 은행마다 다른 입금 문자 모양 (웹 parser.test.ts DEPOSITS 와 같은 문장) */
    @Test fun depositSenders() {
        val cases = listOf(
            listOf("", "[KB]12/09 14:05\n123456**789\n홍길동\n입금\n500,000\n잔액1,234,567", "income", "홍길동", "500000"),
            listOf("", "[신한은행] 12/09 14:05 입금 500,000원 홍길동 잔액 1,234,567원", "income", "홍길동", "500000"),
            listOf("", "[Web발신]\n신한12/09 14:05\n110-***-123456\n입금 500,000\n잔액 1,234,567\n 홍길동", "income", "홍길동", "500000"),
            listOf("", "농협 입금500,000원 12/09 14:05 352-****-1234-56 홍길동 잔액1,234,567원", "income", "홍길동", "500000"),
            listOf("", "하나,12/09,14:05 123-******-12345 입금500,000원 홍길동 잔액1,234,567원", "income", "홍길동", "500000"),
            listOf("", "[우리은행] 입금 500,000원 12/09 14:05 1002-***-123456 홍길동 잔액 1,234,567원", "income", "홍길동", "500000"),
            listOf("", "[IBK] 12/09 14:05 입금 500,000원 홍길동 잔액1,234,567원 123-******-01-011", "income", "홍길동", "500000"),
            listOf("입금 500,000원", "홍길동 → 내 입출금통장(1234)", "income", "홍길동", "500000"),
            listOf("출금 30,000원", "내 입출금통장(1234) → 홍길동", "expense", "홍길동", "30000"),
            listOf("토스", "홍길동님이 500,000원을 보냈어요", "income", "홍길동", "500000"),
            listOf("토스", "김철수님에게 30,000원을 보냈어요", "transfer", "김철수", "30000"),
            listOf("", "[신한은행] 12/25 09:00 입금 3,200,000원 (주)회사급여 잔액 4,000,000원", "income", "(주)회사급여", "3200000"),
        )
        for ((title, body, kind, party, amount) in cases) {
            val r = if (title.isEmpty()) NotificationParser.parsePasted(body, at, zone) else p(title, body)
            assertEquals(body, listOf(kind, amount, party), listOf(r?.kind, r?.amount?.toString(), r?.party))
        }
    }

    /** 통장에서 빠지는 자동 출금은 지출 (웹 parser.test.ts AUTO_DEBITS 와 같은 문장) */
    @Test fun autoDebits() {
        val cases = listOf(
            listOf("[Web발신]\n[국민] 12/13 09:02 자동이체 48,900원 코웨이 잔액 1,234,567원", "expense", "코웨이", "48900"),
            listOf("[신한은행] 12/13 CMS출금 61,200원 KT통신요금 잔액 1,000,000원", "expense", "KT통신요금", "61200"),
            listOf("[우리은행] 12/13 자동납부 120,000원 삼성화재 잔액 880,000원", "expense", "삼성화재", "120000"),
            listOf("[하나] 12/13 출금이체 550,000원 집주인 잔액 300,000원", "expense", "집주인", "550000"),
            listOf("[농협] 12/13 펌뱅킹 33,000원 도시가스 잔액 1,000원", "expense", "도시가스", "33000"),
            listOf("[국민] 12/25 자동이체 출금 예정 48,900원 코웨이", "unknown", "코웨이", "48900"),
        )
        for ((body, kind, party, amount) in cases) {
            val r = NotificationParser.parsePasted(body, at, zone)
            assertEquals(body, listOf(kind, amount, party), listOf(r?.kind, r?.amount?.toString(), r?.party))
        }
        assertEquals("expense", p("국민은행", "[국민] 12/13 09:02 자동이체 48,900원 코웨이")!!.kind)
        assertEquals("expense", p("신한 SOL", "12/13 CMS 61,200원 KT통신요금")!!.kind)
        assertEquals("transfer", NotificationParser.parsePasted("[하나] 12/13 이체 300,000원 받는 분 홍길동", at, zone)!!.kind)
    }

    /** 끝에 붙은 승인·사용은 뺌, 카드 이름 줄은 거래처가 아님 (웹과 같게) */
    @Test fun partyTrailingVerb() {
        fun party(b: String) = NotificationParser.parsePasted(b, at, zone)!!.party
        assertEquals("이마트성수", party("[Web발신]\nKB국민체크(5678)\n김*곡님\n12/03 19:41\n6,500원 이마트성수 사용"))
        assertEquals("올리브영", party("[Web발신]\n[KB국민카드]홍*동님\n12/03 14:02\n15,000원 일시불\n올리브영 승인"))
    }

    @Test fun depositIgnoresBalance() {
        val r = p("NH농협", "입금 3,200,000원 12/01 09:02\n입금자 (주)회사급여\n잔액 4,655,837원")!!
        assertEquals("income", r.kind); assertEquals(3_200_000L, r.amount); assertEquals("(주)회사급여", r.party); assertEquals("2026-12-01", r.date)
    }

    @Test fun ampmTimeFixed() {
        // 기존 앱은 오전/오후가 붙으면 시각을 비웠음
        assertEquals("14:05", NotificationParser.clock("오후 2:05 결제"))
        assertEquals("00:30", NotificationParser.clock("오전 12:30"))
        assertEquals("13:20", NotificationParser.clock("12/02 13:20 승인"))
        assertEquals("09:07", NotificationParser.clock("9:07 AM"))
    }

    @Test fun cancelTransferAndIgnored() {
        assertEquals("cancel", p("현대카드", "[현대카드] 54,320원 승인취소 이마트 성수점")!!.kind)
        assertEquals("transfer", p("토스", "300,000원 이체 완료 · 받는 분 홍길동")!!.kind)
        assertEquals("card_bill", p("농협", "카드대금 출금 412,300원")!!.kind)
        assertNull(p("은행", "인증번호 [123456]을 입력해주세요"))
        assertNull(p("카드", "[결제 거절] 잔액 부족 12,000원"))
        assertNull(p("광고", "이번 주 특가 소식")) // 거래 말이 없음
        assertEquals("unknown", p("카드", "결제 예정 금액 안내 30,000원")!!.kind)
    }

    @Test fun pastedSms() {
        val r = NotificationParser.parsePasted("[Web발신]\n신한카드(1234)승인 김*수 9,500원(일시불)12/03 12:10 김밥천국", at, zone)!!
        assertEquals(9_500L, r.amount); assertEquals("expense", r.kind)
    }

    @Test fun collectorFilters() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as ChagokApp
        val dao = app.db.dao()
        val prefs = app.getSharedPreferences("collect", Context.MODE_PRIVATE)
        app.db.openHelper.writableDatabase.execSQL("DELETE FROM inbox") // 다른 테스트가 남긴 자료 지우기
        val body = "12,800원 승인 스타벅스"
        // 꺼져 있으면 안 모음
        assertFalse(Collector.receive(app, dao, "com.kb.card", "KB국민카드", "KB국민카드", body, at, false))
        prefs.edit().putBoolean("enabled", true).putStringSet("apps", setOf("com.kb.card")).putLong("since", at - 60_000).apply()
        // 켜기 전 알림(지난 알림)은 안 가져옴
        assertFalse(Collector.receive(app, dao, "com.kb.card", "KB국민카드", "KB국민카드", body, at - 120_000, false))
        // 고르지 않은 앱 · 묶음 요약 알림은 안 모음
        assertFalse(Collector.receive(app, dao, "com.other", "다른앱", "다른앱", body, at, false))
        assertFalse(Collector.receive(app, dao, "com.kb.card", "KB국민카드", "KB국민카드", body, at, true))
        // 모음
        assertTrue(Collector.receive(app, dao, "com.kb.card", "KB국민카드", "KB국민카드", body, at, false))
        // 같은 알림이 다시 와도 한 번만
        assertFalse(Collector.receive(app, dao, "com.kb.card", "KB국민카드", "KB국민카드", body, at, false))
        assertEquals(1, dao.allInbox().size)
        // 시작 시각이 비어 있어도 버리지 않음 (기존 앱 버그 1)
        prefs.edit().remove("since").remove("since_com.kb.card").apply()
        assertTrue(Collector.receive(app, dao, "com.kb.card", "KB국민카드", "KB국민카드", "9,000원 승인 김밥", at + 1000, false))
    }

    @Test fun suggestions() {
        val cats = listOf(CategoryEntity(income = false, name = "간식,음료"), CategoryEntity(income = true, name = "급여"))
        val assets = listOf(AssetEntity(name = "체크카드", groupName = "카드"), AssetEntity(name = "월급통장", groupName = "은행"), AssetEntity(name = "미지정", groupName = "현금"))
        val past = listOf(EntryEntity(kind = Kind.EXPENSE, amount = 5000, category = "간식,음료", note = "", date = "2026-11-20", account = "체크카드", counterparty = "스타벅스 강남점"))
        val item = Collector.item("com.kb", "KB", "KB", "12,800원 승인 스타벅스 강남점", at, p("KB", "[KB] 12,800원 승인\n스타벅스 강남점")!!)
        val s = Suggest.of(item, past, cats, assets, "")
        assertTrue(s.quick); assertEquals("간식,음료", s.entry.category); assertEquals("체크카드", s.entry.account); assertEquals(12_800L, s.entry.amount)
        // 앱에 연결한 자산이 우선
        assertEquals("월급통장", Suggest.of(item, past, cats, assets, "월급통장").entry.account)
        // 급여 입금은 말로 짐작
        val pay = Collector.item("nh", "NH", "NH", "", at, p("NH농협", "입금 3,200,000원\n입금자 (주)회사급여")!!)
        assertEquals("급여", Suggest.of(pay, past, cats, assets, "").entry.category)
        // 취소는 바로 저장하지 않음
        val cancel = Collector.item("hd", "현대", "현대", "", at, p("현대카드", "54,320원 승인취소 이마트")!!)
        assertFalse(Suggest.of(cancel, past, cats, assets, "").quick)
        // 0.58.1: 모르는 결제수단은 마지막으로 쓴 카드가 아니라 미지정
        val tam = Collector.item("kr.tamna", "탐나는전", "결제", "[탐나는전] 예시삼계탕 32,000원 결제 되었습니다.\n01/02 18:25 잔액 67,004원", at,
            p("결제", "[탐나는전] 예시삼계탕 32,000원 결제 되었습니다.\n01/02 18:25 잔액 67,004원")!!)
        val recent = listOf(EntryEntity(kind = Kind.EXPENSE, amount = 9000, category = "간식,음료", note = "", date = "2026-12-01", account = "체크카드", counterparty = "편의점"))
        assertEquals("미지정", Suggest.of(tam, recent, cats, assets, "").entry.account)
        // 이름에 탐나는전이 든 자산이 있으면 그 자산
        val withTam = assets + AssetEntity(name = "탐나는전", groupName = "현금")
        assertEquals("탐나는전", Suggest.of(tam, recent, cats, withTam, "").entry.account)
        // 카드 끝 4자리 (KB국민카드 카톡)
        val kbBody = "KB국민카드1234승인\n홍*동님\n8,800원 일시불\n12/09 16:30\n쿠팡(쿠페이)\n누적123,456원"
        val kb = Collector.item("com.kakao.talk", "카카오톡", "KB국민카드", kbBody, at, p("KB국민카드", kbBody)!!)
        val kbAssets = assets + AssetEntity(name = "생활 신용카드", groupName = "카드", kind = kr.co.chagok.data.AssetKind.CARD, last4 = "1234")
        val ks = Suggest.of(kb, recent, cats, kbAssets, "")
        assertEquals("생활 신용카드", ks.entry.account); assertEquals("쿠팡(쿠페이)", ks.entry.counterparty)
        // 같은 날짜·금액은 중복 의심
        val dupe = past.first().copy(amount = 12_800, date = "2026-12-02")
        assertEquals(dupe, Suggest.duplicate(s.entry, listOf(dupe)))
    }
}
