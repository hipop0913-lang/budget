package kr.co.chagok.data

import android.content.Context
import java.time.LocalDate
import java.time.YearMonth

/** 앱 설정. 기존 앱 백업의 설정 중 기간 계산에 필요한 것도 여기로 옮긴다. */
class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("chagok_settings", Context.MODE_PRIVATE)

    init {
        // 0.30.0 시작 화면: 처음 설치는 홈, 이미 쓰던 사람은 하던 대로 달력 (명세 3.1). 한 번만 정해 둠
        if (!prefs.contains("start_screen")) {
            val existing = prefs.getBoolean("intro_seen", false) || prefs.contains("month_start") || prefs.contains("theme") || prefs.contains("last_entry_date") || prefs.contains("started") || context.getDatabasePath("chagok.db").exists()
            prefs.edit().putString("start_screen", if (existing) "calendar" else "home").apply()
        }
    }

    /** 통계 비교: 같은 날짜까지만 (false 면 달 전체) */
    var statsSameDay: Boolean
        get() = prefs.getBoolean("stats_same_day", false)
        set(v) = prefs.edit().putBoolean("stats_same_day", v).apply()

    /** 앱을 열면 처음 보이는 탭: "home" (홈) · "calendar" (달력) */
    var startScreen: String
        get() = if (prefs.getString("start_screen", "home") == "calendar") "calendar" else "home"
        set(v) = prefs.edit().putString("start_screen", if (v == "calendar") "calendar" else "home").apply()

    /** 한 달 시작일 (1~31). 기존 앱의 month_start */
    var monthStart: Int
        get() = prefs.getInt("month_start", 1).coerceIn(1, 31)
        set(v) = prefs.edit().putInt("month_start", v.coerceIn(1, 31)).apply()

    /** 한 주 시작 요일 (0=일요일 … 6=토요일). 기존 앱의 week_start */
    var weekStart: Int
        get() = prefs.getInt("week_start", 0).coerceIn(0, 6)
        set(v) = prefs.edit().putInt("week_start", v.coerceIn(0, 6)).apply()

    /** "system" | "light" | "dark" */
    var theme: String
        get() = prefs.getString("theme", "system") ?: "system"
        set(v) = prefs.edit().putString("theme", v).apply()

    /** 자산 화면: "list" 목록형(A-2) | "cards" 카드 넘기기(A-1) */
    var assetView: String
        get() = prefs.getString("asset_view", "list") ?: "list"
        set(v) = prefs.edit().putString("asset_view", v).apply()

    /** 마지막으로 새로 입력한 내역의 날짜와, 그걸 입력한 날 (yyyy-MM-dd) */
    var lastEntryDate: String
        get() = prefs.getString("last_entry_date", "") ?: ""
        set(v) = prefs.edit().putString("last_entry_date", v).apply()
    var lastEntrySavedOn: String
        get() = prefs.getString("last_entry_saved_on", "") ?: ""
        set(v) = prefs.edit().putString("last_entry_saved_on", v).apply()

    /** 기존 앱 반복 · 정기지출 · 할부 · 즐겨찾기를 옮겼는지 */
    var recurAdopted: Boolean
        get() = prefs.getBoolean("recur_adopted", false)
        set(v) = prefs.edit().putBoolean("recur_adopted", v).apply()

    var importedAt: String
        get() = prefs.getString("imported_at", "") ?: ""
        set(v) = prefs.edit().putString("imported_at", v).apply()

    /** 홈 지출 카드: 쓸 수 있는 돈 아래 남은 예산 · 지출 예정을 펼쳐 둘지 (기본 접음) */
    var homeSpendOpen: Boolean
        get() = prefs.getBoolean("home_spend_open", false)
        set(v) = prefs.edit().putBoolean("home_spend_open", v).apply()

    /** 통계 정기지출 카드를 펼쳐 둘지 */
    var statsFixedOpen: Boolean
        get() = prefs.getBoolean("stats_fixed_open", true)
        set(v) = prefs.edit().putBoolean("stats_fixed_open", v).apply()

    /** 마지막으로 백업 파일을 저장한 날 (yyyy-MM-dd) */
    var exportedAt: String
        get() = prefs.getString("exported_at", "") ?: ""
        set(v) = prefs.edit().putString("exported_at", v).apply()

    /** 첫 화면 모션을 한 번 다 봤는지 (다음부터 짧게) */
    var introSeen: Boolean
        get() = prefs.getBoolean("intro_seen", false)
        set(v) = prefs.edit().putBoolean("intro_seen", v).apply()

    /** 앱 잠금 (휴대폰 지문 · 얼굴 · 화면 잠금으로 열기) */
    var lockOn: Boolean
        get() = prefs.getBoolean("lock_on", false)
        set(v) = prefs.edit().putBoolean("lock_on", v).apply()

    /** 다른 앱 갔다 오면 다시 잠그는 시간(초). 0 바로, -1 앱을 끌 때만 */
    var lockDelay: Int
        get() = prefs.getInt("lock_delay", 60)
        set(v) = prefs.edit().putInt("lock_delay", v).apply()

    /** 최근 앱 목록 · 화면 캡처에서 가리기 */
    var hideRecent: Boolean
        get() = prefs.getBoolean("hide_recent", false)
        set(v) = prefs.edit().putBoolean("hide_recent", v).apply()

    /** 앱 잠금 중에도 홈 화면 위젯에 금액 보이기 */
    var widgetShowLocked: Boolean
        get() = prefs.getBoolean("widget_show_locked", false)
        set(v) = prefs.edit().putBoolean("widget_show_locked", v).apply()

    /** 매일 기록 알림 */
    var reminderOn: Boolean
        get() = prefs.getBoolean("reminder_on", false)
        set(v) = prefs.edit().putBoolean("reminder_on", v).apply()

    /** 알림 시각 (자정부터 분). 기본 오후 9시 */
    var reminderMinutes: Int
        get() = prefs.getInt("reminder_minutes", 21 * 60).coerceIn(0, 24 * 60 - 1)
        set(v) = prefs.edit().putInt("reminder_minutes", v).apply()

    /** 알림 요일 (비트 0=일요일 … 6=토요일). 기본 매일 */
    var reminderDays: Int
        get() = prefs.getInt("reminder_days", 0b1111111)
        set(v) = prefs.edit().putInt("reminder_days", v).apply()

    /** 이미 기록한 날은 안 보내기 */
    var reminderSkipRecorded: Boolean
        get() = prefs.getBoolean("reminder_skip_recorded", true)
        set(v) = prefs.edit().putBoolean("reminder_skip_recorded", v).apply()

    /** 최근 찾은 말 (최근 것 먼저, 최대 8개) */
    var recentSearches: List<String>
        get() = (prefs.getString("recent_searches", "") ?: "").split('\n').filter { it.isNotBlank() }
        set(v) = prefs.edit().putString("recent_searches", v.take(8).joinToString("\n")).apply()

    /** 백업 파일에 영수증 사진도 넣기 */
    var backupPhotos: Boolean
        get() = prefs.getBoolean("backup_photos", true)
        set(v) = prefs.edit().putBoolean("backup_photos", v).apply()

    /** 달력 탭: "month" 달력 · "week" 주간 */
    var calendarView: String
        get() = prefs.getString("calendar_view", "month") ?: "month"
        set(v) = prefs.edit().putString("calendar_view", v).apply()

    /** 고정지출 분류 정리(0.24.0)를 이 폰에서 했는지 */
    /** 정기지출 자동 연결 (0.55.0): 끄면 맞는 알림 · 내역도 묻지 않고 묶지 않음. 알림함에서 눌러서만 연결 */
    var recurAutoLink: Boolean
        get() = prefs.getBoolean("recur_auto_link", true)
        set(v) = prefs.edit().putBoolean("recur_auto_link", v).apply()

    /** 정기지출 자동 연결을 되돌린 알림 번호: 다시 자동으로 묶지 않음 (0.46.0) */
    var noAutoInbox: Set<Long>
        get() = prefs.getStringSet("no_auto_inbox", emptySet())!!.mapNotNull { it.toLongOrNull() }.toSet()
        set(v) = prefs.edit().putStringSet("no_auto_inbox", v.map { it.toString() }.toSet()).apply()

    /** 정기지출 자동 연결을 되돌린 내역 번호 (0.48.0): 다시 자동으로 묶지 않음 */
    var noAutoEntry: Set<Long>
        get() = prefs.getStringSet("no_auto_entry", emptySet())!!.mapNotNull { it.toLongOrNull() }.toSet()
        set(v) = prefs.edit().putStringSet("no_auto_entry", v.map { it.toString() }.toSet()).apply()

    var categorySplitDone: Boolean
        get() = prefs.getBoolean("category_split_done", false)
        set(v) = prefs.edit().putBoolean("category_split_done", v).apply()

    var started: Boolean
        get() = prefs.getBoolean("started", false)
        set(v) = prefs.edit().putBoolean("started", v).apply()

    fun periods(): Periods = Periods(monthStart, weekStart)
}

/** 기존 앱과 같은 기간 계산: 월 M은 M월 시작일부터 다음 달 시작일 전날까지. */
data class Periods(val monthStart: Int = 1, val weekStart: Int = 0) {
    fun start(month: YearMonth): LocalDate = month.atDay(minOf(monthStart, month.lengthOfMonth()))
    fun end(month: YearMonth): LocalDate = start(month.plusMonths(1)).minusDays(1)
    fun period(date: LocalDate): YearMonth {
        val m = YearMonth.from(date)
        return if (date.isBefore(start(m))) m.minusMonths(1) else m
    }
    fun weekStartOf(date: LocalDate): LocalDate =
        date.minusDays((((date.dayOfWeek.value % 7) - weekStart + 7) % 7).toLong())
}

/**
 * 새 내역의 처음 날짜.
 * 달력에서 오늘이 아닌 날을 골라 둔 채 추가하면 그날, 아니면 오늘 마지막으로 입력한 내역의 날짜,
 * 그것도 없으면(오늘 아직 입력 안 함) 오늘. 어제 입력한 날짜가 다음 날까지 남아 잘못 들어가지 않게 그날만 이어감.
 */
object EntryDate {
    fun default(today: LocalDate, calendarDay: LocalDate?, lastDate: String, savedOn: String): LocalDate {
        if (calendarDay != null && calendarDay != today) return calendarDay
        if (savedOn == today.toString()) runCatching { return LocalDate.parse(lastDate) }
        return today
    }
}
