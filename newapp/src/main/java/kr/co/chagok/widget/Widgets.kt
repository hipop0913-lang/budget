package kr.co.chagok.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kr.co.chagok.ChagokApp
import kr.co.chagok.MainActivity
import kr.co.chagok.R
import kr.co.chagok.data.BudgetEntity
import kr.co.chagok.data.EntryEntity
import kr.co.chagok.data.Periods
import kr.co.chagok.ui.budget.BudgetCalc
import kr.co.chagok.ui.common.num
import kr.co.chagok.ui.lock.AppLock
import java.time.LocalDate
import java.time.YearMonth

/** 위젯에 보여줄 숫자 (화면과 따로 시험할 수 있게) */
data class WidgetSnapshot(
    val month: YearMonth,
    val spent: Long,
    val budget: Long,
    val today: Long,
    val perDay: Long,
    /** 앱 잠금 중이라 금액을 가림 */
    val hidden: Boolean = false,
) {
    val percent: Int get() = if (budget > 0) (spent * 100 / budget).toInt() else 0
}

object WidgetCalc {
    fun snapshot(entries: List<EntryEntity>, budgets: List<BudgetEntity>, p: Periods, today: LocalDate = LocalDate.now(), hidden: Boolean = false): WidgetSnapshot {
        val m = p.period(today)
        val s = p.start(m).toString(); val e = p.end(m).toString()
        val inMonth = entries.filter { it.date in s..e }
        val spent = inMonth.sumOf { it.expenseAmount }
        val budget = budgets.firstOrNull { it.month == m.toString() && it.category.isEmpty() }?.amount ?: 0
        val todaySpent = inMonth.filter { it.date == today.toString() }.sumOf { it.expenseAmount }
        val perDay = if (budget > 0) BudgetCalc.perDay(budget - spent, BudgetCalc.daysLeft(p, m, today)) else 0
        return WidgetSnapshot(m, spent, budget, todaySpent, perDay, hidden)
    }

    /** 예산 줄 문구 */
    fun budgetLine(s: WidgetSnapshot): String = when {
        s.hidden -> "앱 잠금 중 · 눌러서 열기"
        s.budget <= 0 -> "예산 없음 · 더보기에서 정하기"
        s.spent > s.budget -> "예산 ${num(s.spent - s.budget)}원 넘음"
        s.perDay > 0 -> "예산 ${s.percent}% · 하루 ${num(s.perDay)}원"
        else -> "예산 ${s.percent}%"
    }
}

/** 홈 화면 위젯 그리기 · 새로 고침 */
object Widgets {
    const val ACTION_NEW = "kr.co.chagok.NEW_ENTRY"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** 위젯이 하나라도 있으면 다시 그림 (내역이 바뀔 때마다 불러도 가벼움) */
    fun refresh(context: Context, done: () -> Unit = {}) {
        val app = context.applicationContext
        val mgr = AppWidgetManager.getInstance(app)
        val summary = mgr.getAppWidgetIds(ComponentName(app, SummaryWidget::class.java))
        val quick = mgr.getAppWidgetIds(ComponentName(app, QuickWidget::class.java))
        if (summary.isEmpty() && quick.isEmpty()) { done(); return }
        scope.launch {
            try {
                val snap = load(app)
                summary.forEach { mgr.updateAppWidget(it, summaryViews(app, snap)) }
                quick.forEach { mgr.updateAppWidget(it, quickViews(app, snap)) }
            } finally { done() }
        }
    }

    suspend fun load(context: Context, today: LocalDate = LocalDate.now()): WidgetSnapshot {
        val app = context.applicationContext as ChagokApp
        val s = app.settings
        val p = s.periods()
        val m = p.period(today)
        val dao = app.db.dao()
        val hidden = s.lockOn && !s.widgetShowLocked && AppLock.deviceSecure(app)
        return WidgetCalc.snapshot(dao.entriesBetween(p.start(m).toString(), p.end(m).toString()), dao.allBudgets(), p, today, hidden)
    }

    private fun open(context: Context, new: Boolean): PendingIntent {
        val i = Intent(context, MainActivity::class.java).apply {
            action = if (new) ACTION_NEW else Intent.ACTION_MAIN
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(context, if (new) 2 else 1, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    /** 앱 열기 · 새 내역 입력 (알림에서도 씀) */
    fun openApp(context: Context) = open(context, false)
    fun newEntry(context: Context) = open(context, true)

    fun summaryViews(context: Context, s: WidgetSnapshot, preview: Boolean = false): RemoteViews =
        RemoteViews(context.packageName, R.layout.widget_summary).apply {
            setTextViewText(R.id.w_title, "bud. · ${s.month.monthValue}월 쓴 돈")
            setTextViewText(R.id.w_amount, if (s.hidden) "••••••원" else "${num(s.spent)}원")
            setProgressBar(R.id.w_bar, 100, if (s.hidden) 0 else s.percent.coerceIn(0, 100), false)
            setTextViewText(R.id.w_budget, WidgetCalc.budgetLine(s))
            setTextViewText(R.id.w_today, if (s.hidden) "" else "오늘 " + (if (s.today > 0) "-${num(s.today)}" else "0"))
            setTextColor(R.id.w_budget, context.getColor(if (!s.hidden && s.budget > 0 && s.spent > s.budget) R.color.widget_coral_ink else R.color.widget_sub))
            if (!preview) {
                setOnClickPendingIntent(R.id.w_root, open(context, false))
                setOnClickPendingIntent(R.id.w_add, open(context, true))
            }
        }

    fun quickViews(context: Context, s: WidgetSnapshot, preview: Boolean = false): RemoteViews =
        RemoteViews(context.packageName, R.layout.widget_quick).apply {
            setTextViewText(R.id.w_amount, if (s.hidden) "••••" else if (s.today > 0) "-${num(s.today)}" else "0")
            if (!preview) {
                setOnClickPendingIntent(R.id.w_root, open(context, false))
                setOnClickPendingIntent(R.id.w_add, open(context, true))
            }
        }
}

/** 4×2: 이번 달 쓴 돈 · 예산 · 오늘 · 바로 입력 */
class SummaryWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        Widgets.refresh(context) { pending.finish() }
    }
}

/** 2×2: 오늘 쓴 돈 + 바로 입력 */
class QuickWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        Widgets.refresh(context) { pending.finish() }
    }
}
