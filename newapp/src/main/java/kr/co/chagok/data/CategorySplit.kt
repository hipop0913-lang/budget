package kr.co.chagok.data

import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * 고정지출 분류 정리 (0.24.0). 정기지출은 예산 화면에 따로 모이니 "고정지출"이라는 분류는 없앤다.
 *  - 고정지출(큰 분류) → 주거/통신 🏠  (관리비 · 전기세 · 가스비 · 수도세 · 통신료 · 직접 만든 하위 분류)
 *  - 고정지출 › 보험료 → 금융 › 보험료
 *  - 고정지출 › 구독료 → 문화/여가 › 구독료
 * 분류 · 내역 · 예산 · 정기 일정 · 할부 · 즐겨찾기를 한꺼번에 옮긴다.
 *
 * 가족 가계부: 분류 행은 이름만 바꿔 전역 id(uid)를 그대로 두고, 새로 만드는 큰 분류는 이름으로 정한 uid 를 써서
 * 여러 폰이 각자 정리해도 같은 결과가 된다. 바뀐 행은 동기화 트리거가 알아서 올릴 목록에 넣는다.
 */
object CategorySplit {
    const val OLD = "고정지출"
    const val HOUSING = "주거/통신"
    private const val SEP = " › "
    private val MOVE = mapOf("보험료" to "금융", "구독료" to "문화/여가")
    private val ROOT_ICON = mapOf(HOUSING to "🏠", "금융" to "💵", "문화/여가" to "🖼️")

    /** 옮길 곳. 고정지출이 아니면 null */
    fun target(name: String): String? {
        if (name == OLD) return HOUSING
        if (!name.startsWith(OLD + SEP)) return null
        val rest = name.substring(OLD.length + SEP.length)
        val root = MOVE[rest.substringBefore(SEP)] ?: HOUSING
        return root + SEP + rest
    }

    /** 여러 폰이 같은 값을 만들도록 이름에서 정한 uid */
    fun uidFor(name: String): String = "cat_" + name.toByteArray(Charsets.UTF_8).joinToString("") { "%02x".format(it.toInt() and 0xff) }

    /** 정리했으면 true (옮길 것이 없으면 false) */
    fun run(db: AppDatabase): Boolean {
        var changed = false
        db.runInTransaction { changed = apply(db.openHelper.writableDatabase) }
        return changed
    }

    private fun strings(db: SupportSQLiteDatabase, sql: String, vararg args: Any?): List<String> =
        db.query(sql, args).use { c -> buildList { while (c.moveToNext()) add(c.getString(0) ?: "") } }

    private const val LIKE = "(category = '$OLD' OR category LIKE '$OLD$SEP%')"

    internal fun apply(db: SupportSQLiteDatabase): Boolean {
        var changed = false
        // 1) 분류 (지출만)
        data class Cat(val id: Long, val name: String, val position: Int)
        val cats = db.query("SELECT id, name, position FROM categories WHERE income = 0").use { c ->
            buildList { while (c.moveToNext()) add(Cat(c.getLong(0), c.getString(1), c.getInt(2))) }
        }
        val names = cats.map { it.name }.toMutableSet()
        val old = cats.filter { target(it.name) != null }.sortedBy { it.name.count { ch -> ch == '›' } } // 큰 분류 먼저
        fun ensureRoot(root: String) {
            if (root in names) return
            val pos = (strings(db, "SELECT MAX(position) FROM categories WHERE income = 0 AND name NOT LIKE '%$SEP%'").firstOrNull()?.toIntOrNull() ?: 0) + 1
            db.execSQL("INSERT INTO categories(uid, income, name, icon, archived, position) VALUES(?, 0, ?, ?, 0, ?)", arrayOf(uidFor(root), root, ROOT_ICON[root] ?: "", pos))
            names += root
        }
        for (c in old) {
            val t = target(c.name)!!
            if (t != HOUSING) ensureRoot(t.substringBefore(SEP))
            if (t in names) {
                db.execSQL("DELETE FROM categories WHERE id = ?", arrayOf(c.id))
            } else {
                // 금융 · 문화/여가 아래로 가는 것은 그 분류의 맨 뒤에
                val pos = if (t.startsWith(HOUSING)) c.position else
                    (strings(db, "SELECT MAX(position) FROM categories WHERE income = 0 AND name LIKE ? || '$SEP%'", t.substringBefore(SEP)).firstOrNull()?.toIntOrNull() ?: 0) + 1
                db.execSQL("UPDATE categories SET name = ?, position = ? WHERE id = ?", arrayOf(t, pos, c.id))
                names += t
            }
            names -= c.name
            changed = true
        }
        // 2) 내역 · 정기 일정 · 할부 · 즐겨찾기
        for (table in listOf("entries", "schedules", "installments", "favorites")) {
            for (from in strings(db, "SELECT DISTINCT category FROM `$table` WHERE $LIKE")) {
                val to = target(from) ?: continue
                db.execSQL("UPDATE `$table` SET category = ? WHERE category = ?", arrayOf(to, from))
                changed = true
            }
        }
        // 3) 예산: 같은 달 · 같은 분류 예산이 이미 있으면 더함
        data class B(val month: String, val category: String, val amount: Long)
        val budgets = db.query("SELECT month, category, amount FROM budgets WHERE $LIKE").use { c ->
            buildList { while (c.moveToNext()) add(B(c.getString(0), c.getString(1), c.getLong(2))) }
        }
        for (b in budgets) {
            val to = target(b.category) ?: continue
            val had = strings(db, "SELECT amount FROM budgets WHERE month = ? AND category = ?", b.month, to).firstOrNull()?.toLongOrNull() ?: 0
            db.execSQL("DELETE FROM budgets WHERE month = ? AND category = ?", arrayOf(b.month, b.category))
            db.execSQL("INSERT OR REPLACE INTO budgets(month, category, amount) VALUES(?, ?, ?)", arrayOf(b.month, to, had + b.amount))
            changed = true
        }
        return changed
    }
}
