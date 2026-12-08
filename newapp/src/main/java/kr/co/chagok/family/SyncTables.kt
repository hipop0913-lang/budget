package kr.co.chagok.family

import kr.co.chagok.data.AppDatabase
import kr.co.chagok.data.AssetEntity
import kr.co.chagok.data.AssetGroupEntity
import kr.co.chagok.data.AssetKind
import kr.co.chagok.data.BudgetEntity
import kr.co.chagok.data.CategoryEntity
import kr.co.chagok.data.EntryEntity
import kr.co.chagok.data.FavoriteEntity
import kr.co.chagok.data.InstallmentEntity
import kr.co.chagok.data.InstallmentPartEntity
import kr.co.chagok.data.Kind
import kr.co.chagok.data.NoteEntity
import kr.co.chagok.data.ScheduleRunEntity
import kr.co.chagok.data.SyncTriggers
import java.time.LocalDate

/** 한 번 맞추는 동안 쓰는 것들 */
internal class SyncCtx(val db: AppDatabase, val me: String, val today: LocalDate, val now: Long) {
    val dao = db.dao()
    val s = db.syncDao()
}

/**
 * 표 하나 ↔ Firestore 컬렉션 하나 (docs/family-sync.md 2·4절).
 * 문서 id 는 트리거와 같은 식(SyncTriggers.keyOf)으로 만든다.
 */
internal abstract class SyncTable(val collection: String) {
    /** 지금 있는 행을 모두 올릴 목록에 (가족 만들 때 · 날마다 정기지출) */
    val queueAllSql: String get() {
        val k = SyncTriggers.keyOf(collection, "t")
        return "INSERT OR REPLACE INTO sync_outbox(collection, docId, deleted, at) SELECT '$collection', $k, 0, ? FROM `$collection` t WHERE ($k) IS NOT NULL AND ($k) <> ''"
    }
    /** 올릴 문서 (행이 없으면 null → 지운 것으로 올림) */
    abstract suspend fun doc(c: SyncCtx, id: String): Map<String, Any?>?
    /** 받은 문서 적기. 적었으면 true */
    abstract suspend fun apply(c: SyncCtx, id: String, d: Map<String, Any?>): Boolean
    /** 받은 '지움' 적기 */
    abstract suspend fun remove(c: SyncCtx, id: String): Boolean
    /** 올린 뒤 (트리거 끈 채) */
    open suspend fun afterPush(c: SyncCtx, ids: List<String>) {}

    companion object {
        /**
         * 올리고 받는 순서: 가리킴을 받는 쪽이 먼저 (분류·자산 → 내역 → 정기·할부 → 그 기록).
         * 지울 때(가족 자료로 바꿀 때)는 반대 순서.
         */
        val ALL: List<SyncTable> by lazy {
            listOf(CategoryTable, GroupTable, AssetTable, EntryTable, ScheduleTable, InstallmentTable, RunTable, PartTable, BudgetTable, FavoriteTable, NoteTable)
        }
        fun of(collection: String) = ALL.first { it.collection == collection }
    }
}

internal fun Map<String, Any?>.bool(k: String, default: Boolean = false): Boolean = this[k] as? Boolean ?: default
internal fun Map<String, Any?>.int(k: String): Int = long(k).toInt()

/** SQLite hex() 와 같은 값 (UTF-8 바이트를 대문자 16진수로) */
internal fun hexOf(s: String): String = s.toByteArray(Charsets.UTF_8).joinToString("") { "%02X".format(it.toInt() and 0xff) }
internal fun unhex(h: String): String? = runCatching {
    String(h.chunked(2).map { it.toInt(16).toByte() }.toByteArray(), Charsets.UTF_8)
}.getOrNull()

/**
 * 이름이 같은 행이 다른 uid 로 이미 있을 때 (두 폰에서 따로 '식비'를 만든 경우): **작은 uid 하나로** 합친다.
 * 모든 폰이 같은 규칙을 쓰므로 결국 같은 결과. 진 쪽 문서는 '지움'으로 올려 다른 폰에서도 정리됨.
 */
internal suspend fun mergeByName(
    c: SyncCtx, collection: String, id: String, oldRowId: Long?, clashUid: String?, clashRowId: Long?,
    deleteByUid: suspend (String) -> Unit, save: suspend (rowId: Long) -> Unit,
): Boolean {
    if (clashUid == null || clashUid == id) { save(oldRowId ?: 0); return true }
    if (oldRowId != null) deleteByUid(id)
    if (id < clashUid) {
        save(clashRowId!!) // 같은 이름 행이 받은 uid · 값을 가짐
        c.s.queue(collection, clashUid, true, c.now)
    } else {
        c.s.queue(collection, id, true, c.now) // 이 폰의 행(더 작은 uid)이 남음
    }
    return true
}

internal object EntryTable : SyncTable("entries") {
    override suspend fun doc(c: SyncCtx, id: String) = c.s.entry(id)?.let { e ->
        // 영수증 사진(photoUri)은 이 폰에만
        mapOf(
            "kind" to e.kind.toLong(), "amount" to e.amount, "category" to e.category, "note" to e.note, "date" to e.date,
            "account" to e.account, "toAccount" to e.toAccount, "counterparty" to e.counterparty, "fee" to e.fee,
            "memo" to e.memo, "remark" to e.remark, "time" to e.time, "tags" to e.tags, "autoDebit" to e.autoDebit,
            "createdAt" to e.createdAt, "createdBy" to e.createdBy.ifEmpty { c.me }, "deleted" to false,
        )
    }
    override suspend fun afterPush(c: SyncCtx, ids: List<String>) { ids.forEach { c.s.markEntryAuthor(it, c.me) } }
    override suspend fun apply(c: SyncCtx, id: String, d: Map<String, Any?>): Boolean {
        val date = runCatching { LocalDate.parse(d.str("date")) }.getOrNull() ?: return false
        val old = c.s.entry(id)
        c.dao.saveEntry(EntryEntity(
            id = old?.id ?: 0, uid = id, kind = d.int("kind").coerceIn(Kind.EXPENSE, Kind.TRANSFER), amount = d.long("amount"),
            category = d.str("category"), note = d.str("note"), date = date.toString(), account = d.str("account").ifBlank { "미지정" },
            toAccount = d.str("toAccount"), counterparty = d.str("counterparty"), fee = d.long("fee"), memo = d.str("memo"),
            remark = d.str("remark"), photoUri = old?.photoUri ?: "", time = d.str("time"), tags = d.str("tags"),
            autoDebit = d.bool("autoDebit"), createdAt = d.long("createdAt").takeIf { it > 0 } ?: old?.createdAt ?: c.now,
            createdBy = d.str("createdBy"), updatedBy = d.str("updatedBy"),
        ))
        return true
    }
    override suspend fun remove(c: SyncCtx, id: String): Boolean { c.s.entry(id) ?: return false; c.s.deleteEntry(id); return true }
}

internal object CategoryTable : SyncTable("categories") {
    override suspend fun doc(c: SyncCtx, id: String) = c.s.category(id)?.let {
        mapOf("income" to it.income, "name" to it.name, "icon" to it.icon, "archived" to it.archived, "position" to it.position.toLong(), "deleted" to false)
    }
    override suspend fun apply(c: SyncCtx, id: String, d: Map<String, Any?>): Boolean {
        val name = d.str("name").ifBlank { return false }
        val income = d.bool("income")
        val clash = c.s.categoryByName(income, name)
        return mergeByName(c, collection, id, c.s.category(id)?.id, clash?.uid, clash?.id, { c.s.deleteCategory(it) }) { rowId ->
            c.dao.saveCategory(CategoryEntity(rowId, id, income, name, d.str("icon"), d.bool("archived"), d.int("position")))
        }
    }
    override suspend fun remove(c: SyncCtx, id: String): Boolean { c.s.category(id) ?: return false; c.s.deleteCategory(id); return true }
}

internal object GroupTable : SyncTable("asset_groups") {
    override suspend fun doc(c: SyncCtx, id: String) = c.s.group(id)?.let {
        mapOf("name" to it.name, "isCard" to it.isCard, "position" to it.position.toLong(), "archived" to it.archived, "deleted" to false)
    }
    override suspend fun apply(c: SyncCtx, id: String, d: Map<String, Any?>): Boolean {
        val name = d.str("name").ifBlank { return false }
        val clash = c.s.groupByName(name)
        return mergeByName(c, collection, id, c.s.group(id)?.id, clash?.uid, clash?.id, { c.s.deleteGroup(it) }) { rowId ->
            c.s.saveGroup(AssetGroupEntity(rowId, id, name, d.bool("isCard"), d.int("position"), d.bool("archived")))
        }
    }
    override suspend fun remove(c: SyncCtx, id: String): Boolean { c.s.group(id) ?: return false; c.s.deleteGroup(id); return true }
}

internal object AssetTable : SyncTable("assets") {
    // 카드번호 · 유효기간 · CVC 는 이 표에 없음 (0.30.0부터 앱 어디에도 저장하지 않음)
    override suspend fun doc(c: SyncCtx, id: String) = c.s.asset(id)?.let {
        mapOf(
            "name" to it.name, "groupName" to it.groupName, "openingBalance" to it.openingBalance, "memo" to it.memo,
            "position" to it.position.toLong(), "hidden" to it.hidden, "archived" to it.archived, "kind" to it.kind,
            "bankName" to it.bankName, "color" to it.color.toLong(), "border" to it.border.toLong(), "last4" to it.last4,
            "payDay" to it.payDay.toLong(), "payAccount" to it.payAccount, "owner" to it.owner, "deleted" to false,
        )
    }
    override suspend fun apply(c: SyncCtx, id: String, d: Map<String, Any?>): Boolean {
        val name = d.str("name").ifBlank { return false }
        val clash = c.s.assetByName(name)
        return mergeByName(c, collection, id, c.s.asset(id)?.id, clash?.uid, clash?.id, { c.s.deleteAsset(it) }) { rowId ->
            c.dao.saveAsset(AssetEntity(
                id = rowId, uid = id, name = name, groupName = d.str("groupName").ifBlank { "현금" }, openingBalance = d.long("openingBalance"),
                memo = d.str("memo"), position = d.int("position"), hidden = d.bool("hidden"), archived = d.bool("archived"),
                kind = d.str("kind").takeIf { it in listOf(AssetKind.CASH, AssetKind.BANK, AssetKind.CARD) } ?: AssetKind.CASH,
                bankName = d.str("bankName"), color = d.int("color"), border = d.int("border"), last4 = d.str("last4").take(4),
                payDay = d.int("payDay"), payAccount = d.str("payAccount"), owner = d.str("owner"),
            ))
        }
    }
    override suspend fun remove(c: SyncCtx, id: String): Boolean { c.s.asset(id) ?: return false; c.s.deleteAsset(id); return true }
}

internal object ScheduleTable : SyncTable(ScheduleDocs.COLLECTION) {
    override suspend fun doc(c: SyncCtx, id: String) = c.s.schedule(id)?.let { ScheduleDocs.toDoc(it, c.today) }
    override suspend fun apply(c: SyncCtx, id: String, d: Map<String, Any?>): Boolean {
        c.dao.saveSchedule(ScheduleDocs.fromDoc(id, d, c.s.schedule(id), c.today)); return true
    }
    override suspend fun remove(c: SyncCtx, id: String): Boolean {
        val s = c.s.schedule(id) ?: return false
        c.dao.deleteRunsOf(s.id); c.dao.deleteSchedule(s); return true
    }
}

internal object InstallmentTable : SyncTable("installments") {
    override suspend fun doc(c: SyncCtx, id: String) = c.s.installment(id)?.let {
        mapOf(
            "name" to it.name, "total" to it.total, "months" to it.months.toLong(), "startDate" to it.startDate, "category" to it.category,
            "account" to it.account, "note" to it.note, "counterparty" to it.counterparty, "closed" to it.closed, "deleted" to false,
        )
    }
    override suspend fun apply(c: SyncCtx, id: String, d: Map<String, Any?>): Boolean {
        val start = runCatching { LocalDate.parse(d.str("startDate")) }.getOrNull() ?: return false
        c.dao.saveInstallment(InstallmentEntity(
            id = c.s.installment(id)?.id ?: 0, uid = id, name = d.str("name"), total = d.long("total"), months = d.int("months").coerceAtLeast(1),
            startDate = start.toString(), category = d.str("category"), account = d.str("account").ifBlank { "미지정" }, note = d.str("note"),
            counterparty = d.str("counterparty"), closed = d.bool("closed"),
        ))
        return true
    }
    override suspend fun remove(c: SyncCtx, id: String): Boolean {
        val i = c.s.installment(id) ?: return false
        c.dao.deletePartsOf(i.id); c.dao.deleteInstallment(i); return true
    }
}

/** 정기지출이 돌아온 날의 기록: {정기 uid}_{날짜}. 내역 번호는 내역 uid 로 바꿔 올림 */
internal object RunTable : SyncTable("schedule_runs") {
    private fun split(id: String) = id.substringBeforeLast('_') to id.substringAfterLast('_')
    override suspend fun doc(c: SyncCtx, id: String): Map<String, Any?>? {
        val (su, date) = split(id)
        val s = c.s.schedule(su) ?: return null
        val r = c.s.run(s.id, date) ?: return null
        val state = when { r.entryId == -1L -> "skipped"; r.entryId > 0 -> "done"; else -> "pending" }
        val entry = if (r.entryId > 0) c.s.entryUid(r.entryId) ?: "" else ""
        return mapOf("schedule" to su, "date" to date, "state" to state, "entry" to entry, "deleted" to false)
    }
    override suspend fun apply(c: SyncCtx, id: String, d: Map<String, Any?>): Boolean {
        val (su, date) = split(id)
        val s = c.s.schedule(su) ?: return false
        val entryId = when (d.str("state")) { "skipped" -> -1L; "done" -> c.s.entryId(d.str("entry")) ?: 0L; else -> 0L }
        val old = c.s.run(s.id, date)
        // 이미 입력했거나 건너뛴 날을 '확인 대기'로 되돌리지 않음 → 이 폰 기록을 다시 올림
        if (entryId == 0L && old != null && old.entryId != 0L) { c.s.queue(collection, id, false, c.now); return false }
        c.s.saveRun(ScheduleRunEntity(s.id, date, entryId)); return true
    }
    override suspend fun remove(c: SyncCtx, id: String): Boolean {
        val (su, date) = split(id)
        val s = c.s.schedule(su) ?: return false
        c.s.run(s.id, date) ?: return false
        c.s.deleteRun(s.id, date); return true
    }
}

/** 할부 회차: {할부 uid}_{회차} */
internal object PartTable : SyncTable("installment_parts") {
    private fun split(id: String) = id.substringBeforeLast('_') to id.substringAfterLast('_').toIntOrNull()
    override suspend fun doc(c: SyncCtx, id: String): Map<String, Any?>? {
        val (iu, n) = split(id)
        val i = c.s.installment(iu) ?: return null
        val p = c.s.part(i.id, n ?: return null) ?: return null
        val entry = if (p.entryId > 0) c.s.entryUid(p.entryId) ?: "" else ""
        return mapOf("installment" to iu, "number" to n.toLong(), "entry" to entry, "date" to p.date, "deleted" to false)
    }
    override suspend fun apply(c: SyncCtx, id: String, d: Map<String, Any?>): Boolean {
        val (iu, n) = split(id)
        val i = c.s.installment(iu) ?: return false
        val entryId = d.str("entry").takeIf { it.isNotEmpty() }?.let { c.s.entryId(it) } ?: 0L
        c.s.savePart(InstallmentPartEntity(i.id, n ?: return false, entryId, d.str("date"))); return true
    }
    override suspend fun remove(c: SyncCtx, id: String): Boolean {
        val (iu, n) = split(id)
        val i = c.s.installment(iu) ?: return false
        c.s.part(i.id, n ?: return false) ?: return false
        c.s.deletePart(i.id, n); return true
    }
}

/** 예산: {달}_{분류 16진수} (분류 이름에 '/' 가 있어 그대로는 문서 id 로 못 씀). 분류 ""은 전체 예산 */
internal object BudgetTable : SyncTable("budgets") {
    private fun split(id: String): Pair<String, String>? = unhex(id.substringAfter('_'))?.let { id.substringBefore('_') to it }
    override suspend fun doc(c: SyncCtx, id: String): Map<String, Any?>? {
        val (month, cat) = split(id) ?: return null
        val b = c.s.budget(month, cat) ?: return null
        return mapOf("month" to b.month, "category" to b.category, "amount" to b.amount, "deleted" to false)
    }
    override suspend fun apply(c: SyncCtx, id: String, d: Map<String, Any?>): Boolean {
        val (month, cat) = split(id) ?: return false
        c.s.saveBudget(BudgetEntity(month, cat, d.long("amount"))); return true
    }
    override suspend fun remove(c: SyncCtx, id: String): Boolean {
        val (month, cat) = split(id) ?: return false
        c.s.budget(month, cat) ?: return false
        c.dao.deleteBudget(month, cat); return true
    }
}

internal object FavoriteTable : SyncTable("favorites") {
    override suspend fun doc(c: SyncCtx, id: String) = c.s.favorite(id)?.let {
        mapOf(
            "name" to it.name, "kind" to it.kind.toLong(), "amount" to it.amount, "category" to it.category, "account" to it.account,
            "toAccount" to it.toAccount, "note" to it.note, "counterparty" to it.counterparty, "fee" to it.fee, "position" to it.position.toLong(), "deleted" to false,
        )
    }
    override suspend fun apply(c: SyncCtx, id: String, d: Map<String, Any?>): Boolean {
        c.dao.saveFavorite(FavoriteEntity(
            id = c.s.favorite(id)?.id ?: 0, uid = id, name = d.str("name"), kind = d.int("kind").coerceIn(Kind.EXPENSE, Kind.TRANSFER),
            amount = d.long("amount"), category = d.str("category"), account = d.str("account"), toAccount = d.str("toAccount"),
            note = d.str("note"), counterparty = d.str("counterparty"), fee = d.long("fee"), position = d.int("position"),
        ))
        return true
    }
    override suspend fun remove(c: SyncCtx, id: String): Boolean { c.s.favorite(id) ?: return false; c.s.deleteFavorite(id); return true }
}

internal object NoteTable : SyncTable("notes") {
    override suspend fun doc(c: SyncCtx, id: String) = c.s.note(id)?.let { mapOf("month" to it.month, "body" to it.body, "deleted" to false) }
    override suspend fun apply(c: SyncCtx, id: String, d: Map<String, Any?>): Boolean {
        c.dao.saveNote(NoteEntity(id = c.s.note(id)?.id ?: 0, month = d.str("month"), body = d.str("body"), uid = id)); return true
    }
    override suspend fun remove(c: SyncCtx, id: String): Boolean { c.s.note(id) ?: return false; c.s.deleteNote(id); return true }
}
