package com.padnotes.app.data

import android.content.Context
import com.padnotes.app.paint.Gallery
import com.padnotes.app.paint.PaintingStore
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow

/** Whether a damaged database was replaced since the app started. The user must be told. */
@Singleton
class DatabaseHealth @Inject constructor() {
    val damaged = MutableStateFlow(false)
}

@Module
@InstallIn(SingletonComponent::class)
object DataModule {
    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context, health: DatabaseHealth): PadDatabase =
        openPadDatabase(context) { health.damaged.value = true }

    /** Lives as long as the app, so that leaving a screen never interrupts saving. */
    @Provides
    @Singleton
    fun pages(database: PadDatabase): PageRepository =
        PageRepository(database.pages(), CoroutineScope(SupervisorJob()), Dispatchers.IO)

    @Provides
    @Singleton
    fun library(database: PadDatabase) = LibraryRepository(database)

    @Provides
    @Singleton
    fun settings(@ApplicationContext context: Context) =
        SettingsRepository(context.getSharedPreferences("settings", Context.MODE_PRIVATE))

    @Provides
    @Singleton
    fun thumbnails(@ApplicationContext context: Context, pages: PageRepository) =
        Thumbnails(pages, File(context.cacheDir, "thumbnails"))

    @Provides
    @Singleton
    fun paintings(@ApplicationContext context: Context) =
        PaintingStore(File(context.filesDir, "paintings"), CoroutineScope(SupervisorJob()), Dispatchers.IO)

    @Provides
    fun gallery(@ApplicationContext context: Context) = Gallery(context)
}
