package kr.co.chagok

import android.app.Application
import kr.co.chagok.data.AppDatabase
import kr.co.chagok.data.Backup
import kr.co.chagok.data.Settings

class ChagokApp : Application() {
    val db: AppDatabase by lazy { AppDatabase.get(this) }
    val settings: Settings by lazy { Settings(this) }
    val backup: Backup by lazy { Backup(this, db) }

    override fun onCreate() {
        super.onCreate()
        // DB 파일이 생기기 전에 설정부터 읽어야 "처음 설치 / 쓰던 사람" 을 구분 (시작 화면 기본값)
        settings
    }

    private var familyOverride: kr.co.chagok.family.Family? = null
    /** 가족 가계부. Firebase 설정이 없는 빌드면 remote/auth 가 null (기기 안에서만) */
    var family: kr.co.chagok.family.Family
        get() = familyOverride ?: run {
            val ok = kr.co.chagok.family.FirebaseCheck.available(this)
            kr.co.chagok.family.Family(this, db, settings, backup,
                remote = if (ok) kr.co.chagok.family.FirebaseRemote() else null,
                auth = if (ok) kr.co.chagok.family.GoogleAuth(this) else null,
                scheduler = if (ok) kr.co.chagok.family.WorkSyncScheduler(this) else kr.co.chagok.family.SyncScheduler.None,
            ).also { familyOverride = it }
        }
        set(v) { familyOverride = v }
}
