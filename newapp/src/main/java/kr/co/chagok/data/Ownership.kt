package kr.co.chagok.data

/**
 * 자산이 누구 것인지 (가족 가계부). owner "" 는 가족 공통, uid 면 그 사람 것.
 * me 가 비었으면(가족 가계부가 아니면) 모두 내 것처럼 씀. 나간 사람 것은 공통으로 봄.
 */
data class Ownership(val me: String = "", val names: Map<String, String> = emptyMap(), val ownerUid: String = "") {
    val inFamily: Boolean get() = me.isNotEmpty()
    /** 이미 적은 내역의 구성원(쓴 사람)을 바꿀 수 있는지 (0.49.9): 가족을 만든 사람만, 구성원이 둘 이상일 때 */
    val canReassign: Boolean get() = inFamily && me == ownerUid && names.size >= 2
    /** 입력 창에서 고르고, 고치고, 지울 수 있는지 */
    fun mine(a: AssetEntity): Boolean = me.isEmpty() || a.owner.isEmpty() || a.owner == me || a.owner !in names
    /** 다른 구성원 것이면 그 사람 이름 */
    fun ownerName(a: AssetEntity): String? = if (mine(a)) null else names[a.owner]
    /** 정기지출 주인 이름 (0.47.0): 가족 공통이거나 가족이 아니면 null. 나간 사람 것도 null(공통) */
    fun scheduleOwner(s: ScheduleEntity): String? = if (!inFamily || s.owner.isEmpty()) null else names[s.owner]?.ifBlank { null }
    /** "나만" 으로 표시할지 */
    fun onlyMe(a: AssetEntity): Boolean = inFamily && a.owner == me
    /** 이름이 겹칠 때 알림 */
    fun clashText(other: AssetEntity): String = ownerName(other)?.let {
        "${it}의 '${other.name}'와 이름이 같아요. '${names[me]?.take(4) ?: "내"} ${other.name}'처럼 다르게 지어 주세요"
    } ?: "같은 이름의 자산이 이미 있어요"
}
