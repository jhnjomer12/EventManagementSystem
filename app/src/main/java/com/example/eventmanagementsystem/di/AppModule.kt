package com.example.eventmanagementsystem.di

import android.content.Context
import androidx.room.Room
import com.example.eventmanagementsystem.data.local.AppDatabase
import com.example.eventmanagementsystem.data.local.AppDatabase.Companion.MIGRATION_1_2
import com.example.eventmanagementsystem.data.local.AppDatabase.Companion.MIGRATION_2_3
import com.example.eventmanagementsystem.data.local.AppDatabase.Companion.REGISTRATION_CONSTRAINTS_CALLBACK
import com.example.eventmanagementsystem.data.local.dao.EventDao
import com.example.eventmanagementsystem.data.local.dao.RegistrationDao
import com.example.eventmanagementsystem.data.local.dao.UserDao
import com.example.eventmanagementsystem.data.repository.EventStatusTicker
import com.example.eventmanagementsystem.data.repository.SystemEventStatusTicker
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideAppDatabase(@ApplicationContext context: Context): AppDatabase {
        return Room.databaseBuilder(
            context,
            AppDatabase::class.java,
            "event_management_db"
        ).addMigrations(MIGRATION_1_2, MIGRATION_2_3)
            .addCallback(REGISTRATION_CONSTRAINTS_CALLBACK)
            .build()
    }

    @Provides
    fun provideUserDao(database: AppDatabase): UserDao {
        return database.userDao()
    }

    @Provides
    fun provideEventDao(database: AppDatabase): EventDao {
        return database.eventDao()
    }

    @Provides
    fun provideRegistrationDao(database: AppDatabase): RegistrationDao {
        return database.registrationDao()
    }

    @Provides
    @Singleton
    fun provideEventStatusTicker(ticker: SystemEventStatusTicker): EventStatusTicker = ticker
}
