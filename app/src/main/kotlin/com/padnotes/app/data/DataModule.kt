package com.padnotes.app.data

import android.content.Context
import android.os.Process
import com.padnotes.app.paint.Gallery
import com.padnotes.app.paint.PaintingStore
import com.padnotes.app.pdf.Exporter
import com.padnotes.app.pdf.PdfStore
import com.padnotes.app.recognition.HandwritingIndex
import com.padnotes.app.recognition.MlKitReader
import com.padnotes.app.recognition.Search
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import java.util.concurrent.Executors
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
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
    fun pdfs(@ApplicationContext context: Context, library: LibraryRepository): PdfStore {
        PDFBoxResourceLoader.init(context)
        return PdfStore(File(context.filesDir, "pdf"), library)
    }

    @Provides
    @Singleton
    fun handwriting(@ApplicationContext context: Context, database: PadDatabase, settings: SettingsRepository): HandwritingIndex {
        // One thread that gives way to everything else, so that reading never slows down the pen.
        val thread = Executors.newSingleThreadExecutor { work ->
            Thread({
                Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
                work.run()
            }, "handwriting")
        }
        val scope = CoroutineScope(SupervisorJob() + thread.asCoroutineDispatcher())
        return HandwritingIndex(database.pages(), database.texts(), MlKitReader(context, thread), settings, scope)
    }

    @Provides
    fun search(library: LibraryRepository, database: PadDatabase) = Search(library, database.texts())

    @Provides
    fun documents(@ApplicationContext context: Context) = Documents(context)

    @Provides
    fun exporter(@ApplicationContext context: Context, library: LibraryRepository, pages: PageRepository, pdfs: PdfStore) =
        Exporter(library, pages, pdfs, File(context.cacheDir, "exports"))

    @Provides
    @Singleton
    fun thumbnails(@ApplicationContext context: Context, pages: PageRepository, pdfs: PdfStore) =
        Thumbnails(pages, pdfs, File(context.cacheDir, "thumbnails"))

    @Provides
    @Singleton
    fun paintings(@ApplicationContext context: Context) =
        PaintingStore(File(context.filesDir, "paintings"), CoroutineScope(SupervisorJob()), Dispatchers.IO)

    @Provides
    fun gallery(@ApplicationContext context: Context) = Gallery(context)
}
