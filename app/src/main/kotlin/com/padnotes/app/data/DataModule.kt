package com.padnotes.app.data

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

@Module
@InstallIn(SingletonComponent::class)
object DataModule {
    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context): PadDatabase =
        Room.databaseBuilder(context, PadDatabase::class.java, PadDatabase.FILE)
            .setJournalMode(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
            .build()

    /** Lives as long as the app, so that leaving a screen never interrupts saving. */
    @Provides
    @Singleton
    fun pages(database: PadDatabase): PageRepository =
        PageRepository(database.pages(), CoroutineScope(SupervisorJob()), Dispatchers.IO)
}
