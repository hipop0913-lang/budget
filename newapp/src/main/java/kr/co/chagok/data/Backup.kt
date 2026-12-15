package kr.co.chagok.data

import android.content.Context
import androidx.room.withTransaction
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/** 백업 불러오기 결과 */
data class ImportResult(
    val entries: Int,
    val categories: Int,
    val assets: Int,
    val budgets: Int,
    val notes: Int,
    /** 새 앱에 아직 화면이 없어 원본만 보관한 표 → 건수 */
    val keptForLater: Map<String, Int>,
)

/**
 * 백업 파일 읽기/쓰기.
 * - 기존 "차곡 가계부" 백업(format = pocket-ledger)을 그대로 읽는다.
 * - 새 앱 백업(format = chagok)도 읽고 쓴다.
 * 기존 백업의 아직 지원하지 않는 표(정기지출·할부·즐겨찾기 등)는 원본을 파일로 보관해 두었다가
 * 해당 기능이 생기면 다시 묻지 않고 옮긴다.
 */
/** 새 앱 백업에 더한 표 */
private val NEW_TABLES = setOf("schedules", "schedule_runs", "installments_v2", "installment_parts", "favorites_v2", "receipts")

class Backup(private val context: Context, private val db: AppDatabase) {
    private val dao = db.dao()

    companion object {
        /** 이 앱이 쓰고 읽을 수 있는 새 앱 백업 판. 더 큰 판은 막는다 (암호화하지 않은 JSON 파일) */
        const val VERSION = 1
    }

    fun legacyFile(): File = File(context.filesDir, "legacy-backup.json")

    /** 백업 파일이 맞는지 미리 확인하고 들어 있는 건수를 센다 (손상 · 지원하지 않는 판은 여기서 막음, 아무것도 바꾸지 않음) */
    fun inspect(text: String): Map<String, Int> {
        val root = runCatching { JSONObject(text) }.getOrElse { throw IllegalArgumentException("파일이 손상됐거나 백업 파일이 아니에요") }
        val format = root.optString("format")
        require(format == "pocket-ledger" || format == "chagok") { "가계부 백업 파일이 아니에요" }
        checkVersion(root)
        val tables = root.optJSONObject("tables") ?: throw IllegalArgumentException("파일이 손상됐어요 (표가 없음)")
        val out = linkedMapOf<String, Int>()
        for (key in tables.keys()) out[key] = tables.getJSONArray(key).length()
        return out
    }

    private fun checkVersion(root: JSONObject) {
        if (root.optString("format") == "chagok" && root.optInt("version", 1) > VERSION)
            throw IllegalArgumentException("더 새로운 moa. 에서 만든 백업이에요. 앱을 업데이트한 뒤 불러와 주세요")
    }

    /** 지금 기기의 건수 (복원 전 비교용) */
    suspend fun currentCounts(): Map<String, Int> = linkedMapOf(
        "entries" to dao.allEntries().size, "assets" to dao.allAssets().size, "categories" to dao.allCategories().size,
        "schedules" to dao.allSchedules().size, "receipts" to (Receipts.dir(context).listFiles()?.size ?: 0),
    )

    private fun safetyDir() = File(context.filesDir, "restore-backups")

    /**
     * 복원 직전 지금 자료를 앱 안 restore-backups 폴더에 저장하고, 다시 읽어 검증한다. 실패하면 예외(복원 중단).
     * 최근 5개만 남긴다. 저장 공간이 부족하면 여기서 실패해 기존 자료를 건드리지 않는다.
     */
    suspend fun safetyCopy(settings: Settings): File {
        val dir = safetyDir().also { it.mkdirs() }
        val f = File(dir, "before-restore-${System.currentTimeMillis()}.json")
        val text = export(settings)
        f.writeText(text)
        val back = runCatching { inspect(f.readText()) }.getOrNull()
        if (back == null || back["entries"] != dao.allEntries().size) { f.delete(); throw IllegalStateException("지금 자료를 먼저 백업하지 못해 복원을 멈췄어요. 저장 공간을 확인해 주세요") }
        dir.listFiles()?.sortedByDescending { it.name }?.drop(5)?.forEach { it.delete() }
        return f
    }

    fun safetyCopies(): List<File> = safetyDir().listFiles()?.sortedByDescending { it.name }.orEmpty()

    /**
     * 기존 내용을 지우고 백업으로 바꾼다. 먼저 파일 전체를 읽어 검사하고(실패하면 아무것도 안 바꿈),
     * 지금 자료를 safetyCopy 로 저장 · 검증한 뒤, 한 트랜잭션으로 바꾼다(중간에 앱이 꺼지면 SQLite 가 되돌림).
     */
    suspend fun import(text: String, settings: Settings, keepSafetyCopy: Boolean = true): ImportResult {
        val root = runCatching { JSONObject(text) }.getOrElse { throw IllegalArgumentException("파일이 손상됐거나 백업 파일이 아니에요") }
        val format = root.optString("format")
        require(format == "pocket-ledger" || format == "chagok") { "가계부 백업 파일이 아니에요" }
        checkVersion(root)
        val tables = root.getJSONObject("tables")
        val legacy = format == "pocket-ledger"

        val entries = rows(tables, "entries").map { if (legacy) legacyEntry(it) else newEntry(it) }
        val categories = rows(tables, "categories").map {
            CategoryEntity(
                uid = it.optString("uid", ""),
                income = it.optInt("income", 0) == 1 || it.optBoolean("income", false),
                name = it.getString("name"),
                icon = it.optString("icon", ""),
                archived = it.optInt("archived", 0) == 1 || it.optBoolean("archived", false),
                position = it.optInt("position", 0),
            )
        }
        val groups = rows(tables, "asset_groups").map {
            AssetGroupEntity(
                uid = it.optString("uid", ""),
                name = it.getString("name"),
                isCard = flag(it, "is_card", "isCard"),
                position = it.optInt("position", 0),
                archived = flag(it, "archived", "archived"),
            )
        }
        val groupsCard = groups.filter { it.isCard }.map { it.name }.toSet() + "카드"
        val assets = rows(tables, "assets").map {
            AssetEntity(
                uid = it.optString("uid", ""),
                name = it.getString("name"),
                groupName = it.optString("group_name", it.optString("groupName", "현금")),
                openingBalance = it.optLong("opening_balance", it.optLong("openingBalance", 0)),
                memo = it.optString("memo", ""),
                position = it.optInt("position", 0),
                hidden = flag(it, "hidden", "hidden"),
                archived = flag(it, "archived", "archived"),
                kind = it.optString("kind", "").ifBlank { guessKind(it.optString("group_name", it.optString("groupName", "")), it.getString("name"), groupsCard) },
                bankName = it.optString("bankName", ""),
                color = it.optInt("color", 0),
                border = it.optInt("border", 0),
                last4 = it.optString("last4", ""),
                payDay = it.optInt("payDay", 0),
                payAccount = it.optString("payAccount", ""),
                owner = it.optString("owner", ""),
            )
        }
        val budgets = rows(tables, "budgets").map { BudgetEntity(it.getString("month"), it.getString("category"), it.getLong("amount")) }
        val notes = rows(tables, "notes").map { NoteEntity(month = it.getString("month"), body = it.getString("body"), uid = it.optString("uid", "")) }

        // 여기까지 오면 파일은 다 읽힘. 바꾸기 전에 지금 자료 백업 (실패하면 중단)
        if (keepSafetyCopy && dao.allEntries().isNotEmpty()) safetyCopy(settings)
        db.withTransaction {
            dao.clearEntries(); dao.clearCategories(); dao.clearAssets(); dao.clearAssetGroups(); dao.clearBudgets(); dao.clearNotes()
            dao.clearSchedules(); dao.clearScheduleRuns(); dao.clearInstallments(); dao.clearInstallmentParts(); dao.clearFavorites()
            dao.insertCategories(categories.ifEmpty { Defaults.categories() })
            dao.insertAssetGroups(groups.ifEmpty { Defaults.assetGroups() })
            dao.insertAssets(assets.ifEmpty { Defaults.assets() })
            dao.insertEntries(entries)
            dao.saveBudgets(budgets)
            dao.insertNotes(notes)
            if (!legacy) restoreRecur(tables)
        }
        // 영수증 사진 (새 앱 백업에 넣었을 때만)
        if (!legacy) for (o in rows(tables, "receipts")) runCatching {
            Receipts.restore(context, o.getString("name"), android.util.Base64.decode(o.getString("data"), android.util.Base64.NO_WRAP))
        }
        // 기존 앱 반복 · 정기지출 · 할부 · 즐겨찾기 옮기기
        if (legacy) { LegacyRecur(dao).adopt(tables); settings.recurAdopted = true } else settings.recurAdopted = true

        // 기간 설정 옮기기
        root.optJSONObject("settings")?.let { s ->
            if (s.has("month_start")) settings.monthStart = s.optInt("month_start", 1)
            if (s.has("week_start")) settings.weekStart = s.optInt("week_start", 0)
        }

        val supported = setOf("entries", "categories", "asset_groups", "assets", "budgets", "notes") + LegacyRecur.TABLES + NEW_TABLES
        val later = linkedMapOf<String, Int>()
        for (key in tables.keys()) {
            val n = tables.getJSONArray(key).length()
            if (key !in supported && n > 0) later[key] = n
        }
        if (legacy) {
            legacyFile().writeText(text)
        } else {
            // 새 앱 백업에 함께 담아 둔 기존 앱 원본 표도 되살린다
            root.optJSONObject("legacy_tables")?.let { extra ->
                legacyFile().writeText(JSONObject().put("format", "pocket-ledger").put("version", 4).put("tables", extra).toString())
                for (key in extra.keys()) {
                    val n = extra.getJSONArray(key).length()
                    if (key !in supported && n > 0) later[key] = n
                }
            }
        }
        settings.importedAt = ZonedDateTime.now(ZoneId.of("Asia/Seoul")).toString()
        settings.started = true
        return ImportResult(entries.size, categories.size, assets.size, budgets.size, notes.size, later)
    }

    /** 새 앱 백업 만들기 */
    suspend fun export(settings: Settings): String {
        val tables = JSONObject()
        tables.put("entries", JSONArray(dao.allEntries().map {
            JSONObject().put("id", it.id).put("uid", it.uid).put("createdBy", it.createdBy).put("updatedBy", it.updatedBy).put("kind", it.kind).put("amount", it.amount).put("category", it.category)
                .put("note", it.note).put("date", it.date).put("account", it.account).put("toAccount", it.toAccount)
                .put("counterparty", it.counterparty).put("fee", it.fee).put("memo", it.memo).put("remark", it.remark)
                .put("photoUri", it.photoUri).put("time", it.time).put("tags", it.tags).put("autoDebit", it.autoDebit)
        }))
        tables.put("categories", JSONArray(dao.allCategories().map {
            JSONObject().put("uid", it.uid).put("income", it.income).put("name", it.name).put("icon", it.icon).put("archived", it.archived).put("position", it.position)
        }))
        tables.put("asset_groups", JSONArray(dao.allAssetGroups().map {
            JSONObject().put("uid", it.uid).put("name", it.name).put("isCard", it.isCard).put("position", it.position).put("archived", it.archived)
        }))
        tables.put("assets", JSONArray(dao.allAssets().map {
            JSONObject().put("uid", it.uid).put("name", it.name).put("groupName", it.groupName).put("openingBalance", it.openingBalance)
                .put("memo", it.memo).put("position", it.position).put("hidden", it.hidden).put("archived", it.archived)
                .put("kind", it.kind).put("bankName", it.bankName).put("color", it.color).put("border", it.border)
                .put("last4", it.last4).put("payDay", it.payDay).put("payAccount", it.payAccount).put("owner", it.owner)
            // 카드번호 · 유효기간 · CVC 는 0.30.0부터 저장하지 않고, 백업에도 넣지 않는다
        }))
        tables.put("budgets", JSONArray(dao.allBudgets().map { JSONObject().put("month", it.month).put("category", it.category).put("amount", it.amount) }))
        tables.put("notes", JSONArray(dao.allNotes().map { JSONObject().put("uid", it.uid).put("month", it.month).put("body", it.body) }))
        tables.put("schedules", JSONArray(dao.allSchedules().map {
            JSONObject().put("id", it.id).put("uid", it.uid).put("name", it.name).put("kind", it.kind).put("amount", it.amount).put("category", it.category).put("account", it.account)
                .put("toAccount", it.toAccount).put("note", it.note).put("counterparty", it.counterparty).put("fee", it.fee).put("freq", it.freq).put("anchor", it.anchor)
                .put("startDate", it.startDate).put("nextDate", it.nextDate).put("mode", it.mode).put("enabled", it.enabled).put("position", it.position).put("owner", it.owner)
        }))
        tables.put("schedule_runs", JSONArray(dao.allScheduleRuns().map { JSONObject().put("scheduleId", it.scheduleId).put("date", it.date).put("entryId", it.entryId) }))
        tables.put("installments_v2", JSONArray(dao.allInstallments().map {
            JSONObject().put("id", it.id).put("uid", it.uid).put("name", it.name).put("total", it.total).put("months", it.months).put("startDate", it.startDate).put("category", it.category)
                .put("account", it.account).put("note", it.note).put("counterparty", it.counterparty).put("closed", it.closed)
        }))
        tables.put("installment_parts", JSONArray(dao.allInstallmentParts().map { JSONObject().put("installmentId", it.installmentId).put("number", it.number).put("entryId", it.entryId).put("date", it.date) }))
        tables.put("favorites_v2", JSONArray(dao.allFavorites().map {
            JSONObject().put("uid", it.uid).put("name", it.name).put("kind", it.kind).put("amount", it.amount).put("category", it.category).put("account", it.account)
                .put("toAccount", it.toAccount).put("note", it.note).put("counterparty", it.counterparty).put("fee", it.fee).put("position", it.position)
        }))
        if (settings.backupPhotos) {
            val names = Receipts.referenced(dao.allEntries())
            tables.put("receipts", JSONArray(names.sorted().mapNotNull { n ->
                val f = File(Receipts.dir(context), n)
                if (!f.exists()) null else JSONObject().put("name", n).put("data", android.util.Base64.encodeToString(f.readBytes(), android.util.Base64.NO_WRAP))
            }))
        }
        val legacyExtra = if (legacyFile().exists()) JSONObject(legacyFile().readText()).optJSONObject("tables") else null
        return JSONObject()
            .put("format", "chagok").put("version", VERSION)
            .put("created", ZonedDateTime.now(ZoneId.of("Asia/Seoul")).toString())
            .put("tables", tables)
            .put("settings", JSONObject().put("month_start", settings.monthStart).put("week_start", settings.weekStart))
            .apply { if (legacyExtra != null) put("legacy_tables", legacyExtra) }
            .toString()
    }

    /** 기존 앱은 통장도 "현금" 그룹에 넣는 경우가 많아 이름으로도 짐작한다 (나중에 자산 수정에서 바꿀 수 있음) */
    private fun guessKind(group: String, name: String, cardGroups: Set<String>): String = when {
        group in cardGroups || name.contains("카드") -> AssetKind.CARD
        BANK_WORDS.any { name.contains(it) } -> AssetKind.BANK
        group == "현금" || name == "미지정" || name == "현금" || name == "기타" -> AssetKind.CASH
        else -> AssetKind.BANK
    }

    /** 새 앱 백업의 정기 · 할부 · 즐겨찾기 되살리기 */
    private suspend fun restoreRecur(tables: JSONObject) {
        for (o in rows(tables, "schedules")) dao.saveSchedule(ScheduleEntity(
            id = o.optLong("id"), uid = o.optString("uid", ""), name = o.getString("name"), kind = o.optInt("kind"), amount = o.getLong("amount"), category = o.optString("category"),
            account = o.optString("account", "미지정"), toAccount = o.optString("toAccount"), note = o.optString("note"), counterparty = o.optString("counterparty"),
            fee = o.optLong("fee"), freq = o.optString("freq", Freq.MONTHLY), anchor = o.optInt("anchor", 1), startDate = o.getString("startDate"),
            nextDate = o.getString("nextDate"), mode = o.optString("mode", ScheduleMode.AUTO), enabled = o.optBoolean("enabled", true), position = o.optInt("position"),
            owner = o.optString("owner", ""),
        ))
        for (o in rows(tables, "schedule_runs")) dao.saveRun(ScheduleRunEntity(o.getLong("scheduleId"), o.getString("date"), o.optLong("entryId")))
        for (o in rows(tables, "installments_v2")) dao.saveInstallment(InstallmentEntity(
            id = o.optLong("id"), uid = o.optString("uid", ""), name = o.getString("name"), total = o.getLong("total"), months = o.getInt("months"), startDate = o.getString("startDate"),
            category = o.optString("category"), account = o.optString("account", "미지정"), note = o.optString("note"), counterparty = o.optString("counterparty"), closed = o.optBoolean("closed"),
        ))
        for (o in rows(tables, "installment_parts")) dao.addPart(InstallmentPartEntity(o.getLong("installmentId"), o.getInt("number"), o.optLong("entryId"), o.getString("date")))
        for (o in rows(tables, "favorites_v2")) dao.saveFavorite(FavoriteEntity(
            uid = o.optString("uid", ""), name = o.getString("name"), kind = o.optInt("kind"), amount = o.optLong("amount"), category = o.optString("category"), account = o.optString("account"),
            toAccount = o.optString("toAccount"), note = o.optString("note"), counterparty = o.optString("counterparty"), fee = o.optLong("fee"), position = o.optInt("position"),
        ))
    }

    /** 이미 기존 백업을 불러온 폰: 보관해 둔 원본에서 정기 · 할부 · 즐겨찾기를 한 번 옮김 */
    suspend fun adoptLegacyRecurOnce(settings: Settings): LegacyRecur.Result? {
        if (settings.recurAdopted) return null
        settings.recurAdopted = true
        val f = legacyFile()
        if (!f.exists()) return null
        if (dao.allSchedules().isNotEmpty() || dao.allInstallments().isNotEmpty() || dao.allFavorites().isNotEmpty()) return null
        val tables = runCatching { JSONObject(f.readText()).getJSONObject("tables") }.getOrNull() ?: return null
        return LegacyRecur(dao).adopt(tables)
    }

    private fun rows(tables: JSONObject, name: String): List<JSONObject> {
        val arr = tables.optJSONArray(name) ?: return emptyList()
        return (0 until arr.length()).map { arr.getJSONObject(it) }
    }

    private fun flag(o: JSONObject, a: String, b: String): Boolean =
        o.optInt(a, 0) == 1 || o.optBoolean(a, false) || o.optBoolean(b, false)

    /** 기존 앱 entries 표 한 줄 → 새 내역 */
    private fun legacyEntry(o: JSONObject): EntryEntity {
        val transfer = o.optInt("transfer", 0) == 1
        val income = o.optInt("income", 0) == 1
        return EntryEntity(
            kind = if (transfer) Kind.TRANSFER else if (income) Kind.INCOME else Kind.EXPENSE,
            amount = o.getLong("amount"),
            category = if (transfer) "" else o.optString("category", ""),
            note = o.optString("note", ""),
            date = LocalDate.parse(o.getString("date")).toString(),
            account = o.optString("account", "미지정"),
            toAccount = o.optString("to_account", ""),
            counterparty = o.optString("counterparty", ""),
            fee = o.optLong("fee", 0),
            memo = o.optString("memo", ""),
            remark = o.optString("remark", ""),
            photoUri = o.optString("photo_uri", ""),
            time = o.optString("entry_time", ""),
            tags = o.optString("tags", ""),
            autoDebit = o.optInt("auto_debit", 0) == 1,
        )
    }

    private fun newEntry(o: JSONObject): EntryEntity = EntryEntity(
        id = o.optLong("id", 0), // 할부 회차 · 일정 기록이 내역 번호로 이어져 있어 그대로 둠
        uid = o.optString("uid", ""), // 가족 가계부에서 같은 문서로 이어지게 그대로 둠 (없으면 새로 만들어짐)
        createdBy = o.optString("createdBy", ""),
        updatedBy = o.optString("updatedBy", ""),
        kind = o.getInt("kind"),
        amount = o.getLong("amount"),
        category = o.optString("category", ""),
        note = o.optString("note", ""),
        date = LocalDate.parse(o.getString("date")).toString(),
        account = o.optString("account", "미지정"),
        toAccount = o.optString("toAccount", ""),
        counterparty = o.optString("counterparty", ""),
        fee = o.optLong("fee", 0),
        memo = o.optString("memo", ""),
        remark = o.optString("remark", ""),
        photoUri = o.optString("photoUri", ""),
        time = o.optString("time", ""),
        tags = o.optString("tags", ""),
        autoDebit = o.optBoolean("autoDebit", false),
    )
}
