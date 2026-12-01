package kr.co.chagok

import android.app.Application
import kr.co.chagok.data.AppDatabase
import kr.co.chagok.data.Backup
import kr.co.chagok.data.Settings

class ChagokApp : Application() {
    val db: AppDatabase by lazy { AppDatabase.get(this) }
    val settings: Settings by lazy { Settings(this) }
    val backup: Backup by lazy { Backup(this, db) }
}
