package com.sharesafe.app.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.Room
import com.sharesafe.app.data.device.DeviceSpecsReader
import com.sharesafe.app.data.history.AppDatabase
import com.sharesafe.app.data.history.HistoryDao
import com.sharesafe.app.domain.perf.DeviceSpecs
import com.sharesafe.app.domain.perf.PerformanceBudget
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

private val Context.settingsStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides @Singleton
    fun deviceSpecs(@ApplicationContext context: Context): DeviceSpecs = DeviceSpecsReader.read(context)

    @Provides @Singleton
    fun performanceBudget(specs: DeviceSpecs): PerformanceBudget = PerformanceBudget.forDevice(specs)

    @Provides @Singleton
    fun dataStore(@ApplicationContext context: Context): DataStore<Preferences> = context.settingsStore

    @Provides @Singleton
    fun database(@ApplicationContext context: Context): AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, "sharesafe.db")
            .fallbackToDestructiveMigration(dropAllTables = true)
            .build()

    @Provides
    fun historyDao(db: AppDatabase): HistoryDao = db.historyDao()
}
