package com.example

import android.app.Application
import android.content.Context
import androidx.room.Room
import com.example.data.local.LedgerDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.LedgerRepository
import com.example.domain.parser.NotificationIngestionPipeline

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: LedgerDatabase by lazy {
        Room.databaseBuilder(
            appContext,
            LedgerDatabase::class.java,
            "ledger_ink_clean_v2.db"
        ).fallbackToDestructiveMigration(dropAllTables = true).build()
    }

    val ledgerDao by lazy { database.ledgerDao() }

    val preferencesRepository by lazy {
        UserPreferencesRepository(appContext)
    }

    val ledgerRepository by lazy {
        LedgerRepository(
            context = appContext,
            ledgerDao = ledgerDao,
            preferencesRepository = preferencesRepository
        )
    }

    val notificationIngestionPipeline by lazy {
        NotificationIngestionPipeline(
            ledgerDao = ledgerDao,
            preferencesRepository = preferencesRepository
        )
    }
}

class LedgerInkApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
