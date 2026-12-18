package kr.co.chagok.data

/** 새로 시작할 때 넣는 기본 분류 (기존 앱과 같은 구성) */
object Defaults {
    private val expense = listOf(
        Triple("주거/통신", "🏠", listOf("관리비", "전기세", "가스비", "수도세", "통신료")),
        Triple("식비", "🍜", listOf("외식", "식료품", "배달/식사", "간식,음료", "점심식대")),
        Triple("생활비", "🛒", listOf("생활용품", "가전/가구", "편의점")),
        Triple("문화/여가", "🖼️", listOf("공연/관람", "스포츠", "도서", "영화", "게임", "여행", "구독료")),
        Triple("교통/차량", "🚕", listOf("주유", "대중교통", "정비/수리", "렌트", "주차", "세차", "충전", "항공권", "용품")),
        Triple("패션/미용", "👔", listOf("의류", "세탁비", "패션잡화", "헤어/뷰티", "화장품")),
        Triple("경조사/회비", "🎁", listOf("용돈", "선물", "축의금", "부의금", "기부", "단체물품")),
        Triple("교육", "📙", listOf("학비", "유아", "학원비", "교재비")),
        Triple("건강", "🧘", listOf("운동", "약국", "다이어트", "병원", "영양제")),
        Triple("금융", "💵", listOf("저축", "이자/대출", "세금/과태료", "보험료")),
        Triple("육아", "👶", listOf("육아용품", "분유")),
        Triple("기타", "📦", emptyList()),
    )
    private val income = listOf("급여" to "💰", "부수입" to "💸")

    fun categories(): List<CategoryEntity> {
        val out = mutableListOf<CategoryEntity>()
        expense.forEachIndexed { i, (name, icon, children) ->
            out += CategoryEntity(income = false, name = name, icon = icon, position = i + 1)
            children.forEachIndexed { j, c -> out += CategoryEntity(income = false, name = "$name › $c", position = j + 1) }
        }
        income.forEachIndexed { i, (name, icon) -> out += CategoryEntity(income = true, name = name, icon = icon, position = i + 1) }
        return out
    }

    fun assetGroups(): List<AssetGroupEntity> = listOf(
        AssetGroupEntity(name = "현금", position = 1),
        AssetGroupEntity(name = "카드", isCard = true, position = 2),
    )

    fun assets(): List<AssetEntity> = listOf(AssetEntity(name = "미지정", groupName = "현금", position = 0, kind = AssetKind.CASH))
}
